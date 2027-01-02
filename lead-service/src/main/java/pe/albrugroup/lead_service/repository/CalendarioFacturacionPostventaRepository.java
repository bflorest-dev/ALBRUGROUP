package pe.albrugroup.lead_service.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import pe.albrugroup.lead_service.entity.CalendarioFacturacionPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoClientePostventa;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.response.CortePostventaResponse;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface CalendarioFacturacionPostventaRepository extends JpaRepository<CalendarioFacturacionPostventa, Long> {

    Optional<CalendarioFacturacionPostventa> findByLeadId(Long idLead);
    long countByLeadId(Long idLead);

    @Modifying
    @Query("DELETE FROM CalendarioFacturacionPostventa c WHERE c.lead.id = :idLead")
    void deleteByLeadId(@Param("idLead") Long idLead);

    @EntityGraph(attributePaths = {
            "lead",
            "lead.datosPreventa",
            "lead.plan",
            "lead.plataformaDigitalOfrecida"
    })
    Optional<CalendarioFacturacionPostventa> findWithLeadByLeadId(Long idLead);

    @EntityGraph(attributePaths = {"lead"})
    @Query("SELECT c FROM CalendarioFacturacionPostventa c WHERE c.id = :id")
    Optional<CalendarioFacturacionPostventa> findWithLeadById(@Param("id") Long id);

    /**
     * Bandeja POSTVENTA paginada. Los filtros de semaforo (estado cliente, credenciales, pago y
     * servicio) se aplican aqui, antes de paginar, replicando las derivaciones de
     * PostventaBandejaService (resolverEstadoCliente/Credenciales/Pago/Servicio). Si se cambia una
     * derivacion alla, hay que cambiarla aqui tambien.
     *
     * Los subqueries de "ultimo registro" usan NOT EXISTS / MAX en vez de ORDER BY + LIMIT: Spring
     * deriva el count query quitando los ORDER BY y deja el LIMIT colgado (no parsea).
     *
     * Cada filtro opcional va con su bandera (filtrarX / porCorte / restringido); cuando la bandera
     * es false la lista o valor asociado se ignora (se manda un placeholder no vacio).
     */
    @EntityGraph(attributePaths = {
            "lead",
            "lead.datosPreventa",
            "lead.plan",
            "lead.plan.proveedor",
            "lead.plataformaDigitalOfrecida"
    })
    @Query("""
            SELECT c
            FROM CalendarioFacturacionPostventa c
            JOIN c.lead l
            LEFT JOIN l.datosPreventa dp
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            WHERE l.etapa = :etapa
              AND c.activo = true
              AND (:porCiclo = false OR
                   (CASE WHEN c.tipoReglaProveedor = pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion.CLARO THEN c.diaCorte
                         WHEN c.tipoReglaProveedor = pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion.WIN THEN c.numeroCorteBase
                         ELSE NULL END) = :ciclo)
              AND (:porCorte = false
                   OR (c.tipoReglaProveedor = pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion.WIN
                       AND c.mesCorteBase = :mesCorteBase AND c.numeroCorteBase = :numeroCorteBase))
              AND (:restringido = false
                   OR pp.id IN :proveedorIds
                   OR UPPER(TRIM(COALESCE(c.proveedorSnapshot, ''))) IN :proveedorNombres)
              AND (:buscar <> '' OR c.fechaInstalacion >= :fechaDesde)
              AND (:buscar <> '' OR c.fechaInstalacion <= :fechaHasta)
              AND (:buscar = ''
                   OR l.lead LIKE CONCAT('%', :buscar, '%')
                   OR dp.numeroDocumentoTitularServicio LIKE CONCAT('%', :buscar, '%'))
              AND (:filtrarCliente = false
                   OR l.estadoClientePostventa IN :estadoCliente
                   OR (l.estadoClientePostventa IS NULL AND :clienteIncluyeActivo = true))
              AND (:filtrarCredenciales = false
                   OR """ + " " + PostventaSemaforoJpql.CREDENCIALES + """
                    IN :estadoCredenciales)
              AND (:filtrarPago = false
                   OR """ + " " + PostventaSemaforoJpql.PAGO + """
                    IN :estadoPago)
              AND (:filtrarServicio = false
                   OR """ + " " + PostventaSemaforoJpql.SATISFACCION + """
                    IN :estadoServicio)
            """)
    Page<CalendarioFacturacionPostventa> listarBandejaPostventa(
            @Param("etapa") Etapa etapa,
            @Param("porCiclo") boolean porCiclo,
            @Param("ciclo") Integer ciclo,
            @Param("porCorte") boolean porCorte,
            @Param("mesCorteBase") LocalDate mesCorteBase,
            @Param("numeroCorteBase") Integer numeroCorteBase,
            @Param("restringido") boolean restringido,
            @Param("proveedorIds") java.util.Collection<Long> proveedorIds,
            @Param("proveedorNombres") java.util.Collection<String> proveedorNombres,
            @Param("buscar") String buscar,
            @Param("fechaDesde") LocalDate fechaDesde,
            @Param("fechaHasta") LocalDate fechaHasta,
            @Param("filtrarCliente") boolean filtrarCliente,
            @Param("estadoCliente") java.util.Collection<EstadoClientePostventa> estadoCliente,
            @Param("clienteIncluyeActivo") boolean clienteIncluyeActivo,
            @Param("filtrarCredenciales") boolean filtrarCredenciales,
            @Param("estadoCredenciales") java.util.Collection<String> estadoCredenciales,
            @Param("filtrarPago") boolean filtrarPago,
            @Param("estadoPago") java.util.Collection<String> estadoPago,
            @Param("filtrarServicio") boolean filtrarServicio,
            @Param("estadoServicio") java.util.Collection<String> estadoServicio,
            @Param("hoy") LocalDate hoy,
            Pageable pageable
    );

    @Query("""
            SELECT new pe.albrugroup.lead_service.entity.response.CortePostventaResponse(
                    c.mesCorteBase, c.numeroCorteBase
            )
            FROM CalendarioFacturacionPostventa c
            JOIN c.lead l
            WHERE l.etapa = :etapa
              AND c.activo = true
              AND c.tipoReglaProveedor = pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion.WIN
              AND c.mesCorteBase IS NOT NULL
              AND c.numeroCorteBase IS NOT NULL
            GROUP BY c.mesCorteBase, c.numeroCorteBase
            ORDER BY c.mesCorteBase DESC, c.numeroCorteBase DESC
            """)
    List<CortePostventaResponse> listarCortesPostventa(@Param("etapa") Etapa etapa);

    @Query("""
            SELECT new pe.albrugroup.lead_service.entity.response.CortePostventaResponse(
                    c.mesCorteBase, c.numeroCorteBase
            )
            FROM CalendarioFacturacionPostventa c
            JOIN c.lead l
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            WHERE l.etapa = :etapa
              AND c.activo = true
              AND c.tipoReglaProveedor = pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion.WIN
              AND c.mesCorteBase IS NOT NULL
              AND c.numeroCorteBase IS NOT NULL
              AND (
                    pp.id IN :proveedorIds
                    OR UPPER(TRIM(COALESCE(c.proveedorSnapshot, ''))) IN :proveedorNombres
                  )
            GROUP BY c.mesCorteBase, c.numeroCorteBase
            ORDER BY c.mesCorteBase DESC, c.numeroCorteBase DESC
            """)
    List<CortePostventaResponse> listarCortesPostventaPorProveedores(
            @Param("etapa") Etapa etapa,
            @Param("proveedorIds") java.util.Collection<Long> proveedorIds,
            @Param("proveedorNombres") java.util.Collection<String> proveedorNombres
    );
}
