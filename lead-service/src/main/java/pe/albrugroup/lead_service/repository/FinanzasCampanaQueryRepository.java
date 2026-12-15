package pe.albrugroup.lead_service.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Embudo de Finanzas calculado en vivo (plan reworks/63).
 *
 * <ul>
 *   <li><b>Clic de campaña:</b> evento {@code REGISTRO} con campaña y cuyo origen de ingreso
 *       ({@code evento.id_origen}) es de campaña ({@code origen.es_campana}). Cada ingreso cuenta: si una
 *       persona escribe tres veces, son tres clics, porque Meta cobra los tres.</li>
 *   <li><b>Preventa:</b> el lead tuvo alguna tipificación de VENTA con código INGRESADO, PROGRAMADO o
 *       INSTALADO (llegó como mínimo a INGRESADO). Se usa el código y no el orden: el orden cambia entre
 *       matrices (en WIN, SUBSANABLE y RECUPERABLE están por encima de INGRESADO).</li>
 *   <li><b>Venta:</b> el lead tuvo INSTALADO. Toda venta es también preventa.</li>
 *   <li><b>Atribución (último clic):</b> cada preventa/venta se atribuye al último clic de campaña anterior a
 *       su primer hito de preventa. La campaña y la fecha de ESE clic deciden dónde cuenta, así cada
 *       conversión cuenta una sola vez y las sumas por día/campaña cuadran con el total.</li>
 * </ul>
 *
 * <p>Ojo: {@code evento.tipificacion} guarda el código como texto al momento del evento. Si un código se
 * renombra en la matriz, los eventos viejos conservan el nombre viejo.</p>
 *
 * <p>Las consultas devuelven filas por clic/conversión (no agregadas) para que el servicio pueda sumarlas
 * en cualquier ventana (día completo o hasta la hora de un reporte) con una sola ida a la base.</p>
 */
@Repository
public class FinanzasCampanaQueryRepository {

    public static final String CODIGO_INGRESADO = "INGRESADO";
    public static final String CODIGO_PROGRAMADO = "PROGRAMADO";
    public static final String CODIGO_INSTALADO = "INSTALADO";
    public static final List<String> CODIGOS_PREVENTA = List.of(CODIGO_INGRESADO, CODIGO_PROGRAMADO, CODIGO_INSTALADO);

    @PersistenceContext
    private EntityManager em;

    /** {@code idLead} permite contar leads unicos ademas de contactos (un lead que reingresa cuenta una vez). */
    public record ClicCampana(Long idCampana, Long idLead, Instant clicAt) {
    }

    public record ConversionAtribuida(Long idCampana, Instant clicAt, boolean venta) {
    }

    /** Clics de campaña con fecha en {@code [inicio, fin)}. Filtros opcionales por proveedor y campaña. */
    @SuppressWarnings("unchecked")
    public List<ClicCampana> listarClics(Instant inicio, Instant fin, Long idProveedor, Long idCampana) {
        Map<String, Object> params = new LinkedHashMap<>();
        String sql = "SELECT e.id_campana, e.id_lead, e.created_at " + fromClics(inicio, fin, idProveedor, idCampana, params);
        List<Object[]> filas = bind(em.createNativeQuery(sql), params).getResultList();
        return filas.stream()
                .map(f -> new ClicCampana(((Number) f[0]).longValue(), ((Number) f[1]).longValue(), toInstant(f[2])))
                .toList();
    }

    /**
     * Preventas/ventas atribuidas a un clic de campaña con fecha en {@code [inicio, fin)}. Una fila por lead
     * convertido, con la campaña y la fecha del clic atribuido.
     */
    @SuppressWarnings("unchecked")
    public List<ConversionAtribuida> listarConversionesAtribuidas(
            Instant inicio, Instant fin, Long idProveedor, Long idCampana) {
        Map<String, Object> params = new LinkedHashMap<>();
        String clics = fromClics(inicio, fin, idProveedor, idCampana, params);
        params.put("codigosPreventa", CODIGOS_PREVENTA);
        params.put("codigoInstalado", CODIGO_INSTALADO);
        // Los leads candidatos son los que tuvieron un clic en la ventana: su clic atribuido, si cae en la
        // ventana, tiene que ser uno de esos. Despues se filtra por la fecha y campaña del clic atribuido.
        String sql = """
                WITH clic AS MATERIALIZED (
                    SELECT DISTINCT e.id_lead %s
                ),
                hito AS (
                    SELECT t.id_lead,
                           MIN(t.created_at) AS preventa_at,
                           MIN(t.created_at) FILTER (WHERE t.tipificacion = :codigoInstalado) AS venta_at
                      FROM clic cl
                      JOIN evento t ON t.id_lead = cl.id_lead AND t.accion = 'TIPIFICACION'
                     WHERE t.etapa = 'VENTA'
                       AND t.tipificacion IN (:codigosPreventa)
                     GROUP BY t.id_lead
                )
                SELECT a.id_campana, a.created_at, (h.venta_at IS NOT NULL)
                  FROM hito h
                 CROSS JOIN LATERAL (
                       SELECT e.id_campana, e.created_at
                         FROM evento e
                         JOIN origen o ON o.id = e.id_origen AND o.es_campana
                        WHERE e.id_lead = h.id_lead
                          AND e.accion = 'REGISTRO'
                          AND e.id_campana IS NOT NULL
                          AND e.created_at <= h.preventa_at
                        ORDER BY e.created_at DESC, e.id DESC
                        LIMIT 1
                 ) a
                  JOIN campana c ON c.id = a.id_campana
                 WHERE a.created_at >= :inicio
                   AND a.created_at < :fin
                """.formatted(clics)
                + (idProveedor == null ? "" : " AND c.id_proveedor = :idProveedor")
                + (idCampana == null ? "" : " AND a.id_campana = :idCampana");
        List<Object[]> filas = bind(em.createNativeQuery(sql), params).getResultList();
        return filas.stream()
                .map(f -> new ConversionAtribuida(((Number) f[0]).longValue(), toInstant(f[1]), (Boolean) f[2]))
                .toList();
    }

    /**
     * Cashback de promociones de PREVENTA de los leads instalados entre {@code desde} y {@code hasta}
     * (inclusive). Misma fórmula que {@code ResumenFinancieroDiaRepository.cashbackPorEtapa} (fila "Cashback
     * promocional · Preventa" del dashboard financiero), pero en vivo y por rango, para que no dependa de que
     * alguien haya recalculado el resumen diario. Proveedor opcional: {@code null} suma todos.
     */
    public BigDecimal cashbackPreventa(LocalDate desde, LocalDate hasta, Long idProveedor) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("desde", desde);
        params.put("hasta", hasta);
        String sql = """
                SELECT COALESCE(SUM(cp.monto), 0)
                  FROM lead l
                  JOIN lead_seguimiento ls ON ls.id_lead = l.id
                  JOIN lead_promocion_comercial lpc ON lpc.id_lead = l.id
                  JOIN promocion_comercial p ON p.id = lpc.id_promocion_comercial
                  JOIN promocion_cashback_periodo cp ON cp.id_promocion_comercial = p.id
                 WHERE p.etapa = 'PREVENTA'
                   AND ls.fecha_instalacion BETWEEN :desde AND :hasta
                """;
        if (idProveedor != null) {
            sql += " AND l.id_proveedor = :idProveedor";
            params.put("idProveedor", idProveedor);
        }
        Object total = bind(em.createNativeQuery(sql), params).getSingleResult();
        return total instanceof BigDecimal monto ? monto : BigDecimal.ZERO;
    }

    private static String fromClics(
            Instant inicio, Instant fin, Long idProveedor, Long idCampana, Map<String, Object> params) {
        params.put("inicio", inicio);
        params.put("fin", fin);
        StringBuilder sql = new StringBuilder("""
                FROM evento e
                JOIN origen o ON o.id = e.id_origen AND o.es_campana
                JOIN campana c ON c.id = e.id_campana
               WHERE e.accion = 'REGISTRO'
                 AND e.created_at >= :inicio
                 AND e.created_at < :fin
                """);
        if (idProveedor != null) {
            sql.append(" AND c.id_proveedor = :idProveedor");
            params.put("idProveedor", idProveedor);
        }
        if (idCampana != null) {
            sql.append(" AND e.id_campana = :idCampana");
            params.put("idCampana", idCampana);
        }
        return sql.toString();
    }

    private static Query bind(Query query, Map<String, Object> params) {
        params.forEach(query::setParameter);
        return query;
    }

    private static Instant toInstant(Object valor) {
        if (valor instanceof Instant instant) return instant;
        if (valor instanceof OffsetDateTime odt) return odt.toInstant();
        if (valor instanceof Timestamp ts) return ts.toInstant();
        throw new IllegalStateException("Tipo de fecha inesperado: " + (valor == null ? null : valor.getClass()));
    }
}
