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
              AND (:porCorte = false
                   OR (c.mesCorteBase = :mesCorteBase AND c.numeroCorteBase = :numeroCorteBase))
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
                   OR (CASE
                         WHEN l.plataformaDigitalOfrecida IS NULL THEN 'NO_REQUIERE'
                         ELSE COALESCE((
                             SELECT CASE
                                      WHEN ent.estado IN (
                                          pe.albrugroup.lead_service.entity.enums.EstadoEntregaCredencial.CANCELADA,
                                          pe.albrugroup.lead_service.entity.enums.EstadoEntregaCredencial.REEMPLAZADA,
                                          pe.albrugroup.lead_service.entity.enums.EstadoEntregaCredencial.EXPIRADA
                                      ) THEN 'PENDIENTES'
                                      WHEN cred.estado IN (
                                          pe.albrugroup.lead_service.entity.enums.EstadoCredencialPlataforma.EXPIRADA,
                                          pe.albrugroup.lead_service.entity.enums.EstadoCredencialPlataforma.SUSPENDIDA
                                      ) THEN 'PENDIENTES'
                                      ELSE 'ENTREGADAS'
                                    END
                             FROM EntregaCredencialPlataforma ent
                             JOIN ent.credencial cred
                             WHERE ent.lead = l
                               AND NOT EXISTS (
                                   SELECT 1 FROM EntregaCredencialPlataforma ent2
                                   WHERE ent2.lead = l
                                     AND (ent2.createdAt > ent.createdAt
                                          OR (ent2.createdAt = ent.createdAt AND ent2.id > ent.id)))
                         ), 'PENDIENTES')
                       END) IN :estadoCredenciales)
              AND (:filtrarPago = false
                   OR COALESCE((
                         SELECT CASE
                                  WHEN per.estado IN (
                                      pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa.CERRADO_PAGO_CLIENTE,
                                      pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa.CERRADO_PAGO_EMPRESA
                                  ) THEN 'PAGADA'
                                  WHEN per.estado IN (
                                      pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa.CERRADO_BAJA,
                                      pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa.CERRADO_BAJA_ADEUDO
                                  ) THEN 'VENCIDA'
                                  WHEN COALESCE(per.fechaVencimientoConfirmado, per.fechaVencimientoEstimado) < :hoy
                                      THEN 'VENCIDA'
                                  WHEN COALESCE(per.fechaEmisionConfirmada, per.fechaEmisionEstimada) > :hoy
                                      THEN 'POR_EMITIR'
                                  ELSE 'PENDIENTE_PAGO'
                                END
                         FROM PeriodoFacturacionPostventa per
                         WHERE per.lead = l
                           AND per.numeroPeriodo = (
                               SELECT MAX(per2.numeroPeriodo) FROM PeriodoFacturacionPostventa per2
                               WHERE per2.lead = l)
                       ), 'POR_EMITIR') IN :estadoPago)
              AND (:filtrarServicio = false
                   OR COALESCE((
                         SELECT CASE
                                  WHEN enc.calificacion IS NULL THEN 'SIN_CALIFICAR'
                                  WHEN enc.calificacion <= 6 THEN 'INSATISFECHO'
                                  WHEN enc.calificacion <= 8 THEN 'SATISFECHO'
                                  ELSE 'MUY_SATISFECHO'
                                END
                         FROM EncuestaPostventa enc
                         WHERE enc.lead = l
                           AND NOT EXISTS (
                               SELECT 1 FROM EncuestaPostventa enc2
                               WHERE enc2.lead = l
                                 AND (enc2.createdAt > enc.createdAt
                                      OR (enc2.createdAt = enc.createdAt AND enc2.id > enc.id)))
                       ), 'SIN_CALIFICAR') IN :estadoServicio)
            """)
    Page<CalendarioFacturacionPostventa> listarBandejaPostventa(
            @Param("etapa") Etapa etapa,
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
