package pe.albrugroup.lead_service.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class ReporteConversionVentasQueryRepository {

    private final EntityManager entityManager;

    /**
     * Cada métrica se ancla en su propia fecha de negocio. Los actores se unen por mérito para
     * preventas/ventas/comisiones y por idActor para gestionados; por eso un lead gestionado por
     * varios asesores suma una vez para cada uno, pero el mérito solo se atribuye a su asesor.
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> consultar(
            Instant desde,
            Instant hasta,
            LocalDate desdeDate,
            LocalDate hastaDate,
            List<Long> idsExcluidos
    ) {
        String sql = """
                WITH gestionados AS (
                    SELECT e.id_actor AS id_asesor,
                           COALESCE(l.id_proveedor, l.id_proveedor_origen) AS id_proveedor,
                           COUNT(DISTINCT e.id_lead) AS cantidad
                    FROM evento e
                    JOIN lead l ON l.id = e.id_lead
                    WHERE e.accion = 'TIPIFICACION'
                      AND e.id_actor IS NOT NULL
                      AND e.created_at >= :desde
                      AND e.created_at < :hasta
                    GROUP BY e.id_actor, COALESCE(l.id_proveedor, l.id_proveedor_origen)
                ),
                preventas AS (
                    -- El mérito de una preventa es histórico y permanece en LeadEtapaResumen.
                    -- La etapa actual no debe excluirla cuando ya avanzó a postventa o cobranza.
                    SELECT rp.id_asesor_merito AS id_asesor,
                           COALESCE(l.id_proveedor, l.id_proveedor_origen) AS id_proveedor,
                           COUNT(DISTINCT l.id) AS cantidad
                    FROM lead l
                    JOIN lead_etapa_resumen rp
                      ON rp.id_lead = l.id AND rp.etapa = 'PREVENTA'
                    JOIN lead_etapa_resumen rv
                      ON rv.id_lead = l.id AND rv.etapa = 'VENTA'
                    WHERE rp.id_asesor_merito IS NOT NULL
                      AND rp.fecha_merito >= :desde
                      AND rp.fecha_merito < :hasta
                      AND rv.mayor_rango_codigo_tipificacion IN ('INGRESADO', 'PROGRAMADO', 'INSTALADO')
                    GROUP BY rp.id_asesor_merito, COALESCE(l.id_proveedor, l.id_proveedor_origen)
                ),
                ventas AS (
                    SELECT rp.id_asesor_merito AS id_asesor,
                           l.id_proveedor AS id_proveedor,
                           COUNT(DISTINCT l.id) AS cantidad
                    FROM lead l
                    JOIN lead_etapa_resumen rp
                      ON rp.id_lead = l.id AND rp.etapa = 'PREVENTA'
                    JOIN calendario_facturacion_postventa c
                      ON c.id_lead = l.id AND c.activo = TRUE
                    WHERE l.etapa IN ('POSTVENTA', 'COBRANZA')
                      AND rp.id_asesor_merito IS NOT NULL
                      AND c.fecha_instalacion >= :desdeDate
                      AND c.fecha_instalacion < :hastaDate
                    GROUP BY rp.id_asesor_merito, l.id_proveedor
                ),
                comisionados AS (
                    SELECT rp.id_asesor_merito AS id_asesor,
                           l.id_proveedor AS id_proveedor,
                           COUNT(DISTINCT l.id) AS cantidad
                    FROM lead l
                    JOIN lead_etapa_resumen rp
                      ON rp.id_lead = l.id AND rp.etapa = 'PREVENTA'
                    JOIN lead_etapa_resumen rpost
                      ON rpost.id_lead = l.id AND rpost.etapa = 'POSTVENTA'
                    WHERE l.etapa = 'COBRANZA'
                      AND rp.id_asesor_merito IS NOT NULL
                      AND rpost.fecha_salida_etapa >= :desde
                      AND rpost.fecha_salida_etapa < :hasta
                    GROUP BY rp.id_asesor_merito, l.id_proveedor
                ),
                actores AS (
                    SELECT id_asesor, id_proveedor FROM gestionados
                    UNION
                    SELECT id_asesor, id_proveedor FROM preventas
                    UNION
                    SELECT id_asesor, id_proveedor FROM ventas
                    UNION
                    SELECT id_asesor, id_proveedor FROM comisionados
                ),
                metadata AS (
                    SELECT DISTINCT ON (e.id_actor)
                           e.id_actor,
                           e.nombre_actor,
                           e.rol_actor
                    FROM evento e
                    WHERE e.id_actor IS NOT NULL
                    ORDER BY e.id_actor, e.created_at DESC NULLS LAST, e.id DESC
                )
                SELECT a.id_asesor,
                       a.id_proveedor,
                       pr.nombre,
                       m.nombre_actor,
                       COALESCE(g.cantidad, 0),
                       COALESCE(p.cantidad, 0),
                       COALESCE(v.cantidad, 0),
                       COALESCE(c.cantidad, 0)
                FROM actores a
                LEFT JOIN metadata m ON m.id_actor = a.id_asesor
                LEFT JOIN proveedor pr ON pr.id = a.id_proveedor
                LEFT JOIN gestionados g ON g.id_asesor = a.id_asesor
                                         AND g.id_proveedor IS NOT DISTINCT FROM a.id_proveedor
                LEFT JOIN preventas p ON p.id_asesor = a.id_asesor
                                       AND p.id_proveedor IS NOT DISTINCT FROM a.id_proveedor
                LEFT JOIN ventas v ON v.id_asesor = a.id_asesor
                                   AND v.id_proveedor IS NOT DISTINCT FROM a.id_proveedor
                LEFT JOIN comisionados c ON c.id_asesor = a.id_asesor
                                         AND c.id_proveedor IS NOT DISTINCT FROM a.id_proveedor
                WHERE UPPER(m.rol_actor) = 'ASESOR_VENTAS'
                  AND a.id_asesor NOT IN (:idsExcluidos)
                  AND (
                       COALESCE(g.cantidad, 0) > 0
                    OR COALESCE(p.cantidad, 0) > 0
                    OR COALESCE(v.cantidad, 0) > 0
                    OR COALESCE(c.cantidad, 0) > 0
                  )
                ORDER BY COALESCE(m.nombre_actor, ''), a.id_asesor
                """;

        return entityManager.createNativeQuery(sql)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .setParameter("desdeDate", desdeDate)
                .setParameter("hastaDate", hastaDate)
                .setParameter("idsExcluidos", idsExcluidos)
                .getResultList();
    }
}
