package pe.albrugroup.lead_service.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import pe.albrugroup.lead_service.entity.Evento;
import pe.albrugroup.lead_service.entity.enums.Accion;
import pe.albrugroup.lead_service.entity.enums.ComportamientoTipificacion;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.response.LeadDiarioResponse;
import pe.albrugroup.lead_service.entity.response.RegistroDiarioLeadResponse;
import pe.albrugroup.lead_service.entity.response.ResumenRankingAsesorDetalleResponse;
import pe.albrugroup.lead_service.repository.projection.AsesorCantidadProjection;
import pe.albrugroup.lead_service.repository.projection.AsesorProveedorCantidadProjection;
import pe.albrugroup.lead_service.repository.projection.AsesorUltimoEventoProjection;
import pe.albrugroup.lead_service.repository.projection.CampanaTipificacionCantidadProjection;
import pe.albrugroup.lead_service.repository.projection.TipificacionCantidadProjection;
import pe.albrugroup.lead_service.repository.projection.LeadGtrAgrupacionProjection;
import pe.albrugroup.lead_service.repository.projection.LeadUltimaAsignacionProjection;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface EventoRepository extends JpaRepository<Evento, Long> {

    Page<Evento> findByIdLeadOrderByCreatedAtDesc(Long idLead, Pageable pageable);

    @Modifying
    @Query("DELETE FROM Evento e WHERE e.idLead = :idLead")
    void deleteByIdLead(@Param("idLead") Long idLead);

    // Correccion ADMIN: recupera los eventos indicados que realmente pertenecen al lead, para validar
    // pertenencia (y que ninguno sea CORRECCION) antes de eliminarlos.
    List<Evento> findByIdInAndIdLead(Collection<Long> ids, Long idLead);

    long countByIdLead(Long idLead);

    @Modifying
    @Query("UPDATE Evento e SET e.idCampana = :idCampana WHERE e.idLead = :idLead")
    int actualizarCampanaPorLead(@Param("idLead") Long idLead, @Param("idCampana") Long idCampana);

    @Modifying
    @Query("""
            UPDATE Evento e
            SET e.idCampana = :idCampana
            WHERE e.idLead = :idLead
              AND (
                    e.createdAt > :desde
                    OR (e.createdAt = :desde AND e.id >= :idEventoDesde)
              )
            """)
    int actualizarCampanaPorLeadDesdeEvento(
            @Param("idLead") Long idLead,
            @Param("idCampana") Long idCampana,
            @Param("desde") Instant desde,
            @Param("idEventoDesde") Long idEventoDesde
    );

    Page<Evento> findByIdLeadAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
            Long idLead,
            Instant fechaDesde,
            Instant fechaHasta,
            Pageable pageable
    );
    Page<Evento> findByIdLeadAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
            Long idLead,
            Instant fechaDesde,
            Pageable pageable
    );
    Page<Evento> findByIdLeadAndCreatedAtLessThanOrderByCreatedAtDesc(
            Long idLead,
            Instant fechaHasta,
            Pageable pageable
    );
    Page<Evento> findByIdLeadAndAccionOrderByCreatedAtDesc(
            Long idLead,
            Accion accion,
            Pageable pageable
    );
    Optional<Evento> findTopByIdLeadAndAccionOrderByCreatedAtDescIdDesc(Long idLead, Accion accion);
    Optional<Evento> findTopByIdLeadAndAccionAndEtapaOrderByCreatedAtDescIdDesc(
            Long idLead, Accion accion, Etapa etapa);
    Optional<Evento> findTopByIdLeadAndAccionAndEtapaOrderByCreatedAtAscIdAsc(
            Long idLead, Accion accion, Etapa etapa);
    Optional<Evento> findTopByIdLeadAndAccionOrderByCreatedAtAscIdAsc(Long idLead, Accion accion);
    Optional<Evento> findTopByIdLeadAndAccionAndEtapaAndCreatedAtOrderByIdDesc(
            Long idLead, Accion accion, Etapa etapa, Instant createdAt);
    Optional<Evento> findTopByIdLeadAndAccionAndEtapaAndTipificacionOrderByCreatedAtDescIdDesc(
            Long idLead,
            Accion accion,
            Etapa etapa,
            String tipificacion
    );
    Page<Evento> findByIdLeadAndAccionAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
            Long idLead,
            Accion accion,
            Instant fechaDesde,
            Instant fechaHasta,
            Pageable pageable
    );
    Page<Evento> findByIdLeadAndAccionAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
            Long idLead,
            Accion accion,
            Instant fechaDesde,
            Pageable pageable
    );
    Page<Evento> findByIdLeadAndAccionAndCreatedAtLessThanOrderByCreatedAtDesc(
            Long idLead,
            Accion accion,
            Instant fechaHasta,
            Pageable pageable
    );
    List<Evento> findAllByIdLeadOrderByCreatedAtDesc(Long idLead);
    // Orden cronologico ascendente para el replay del backfill de LeadEtapaResumen.
    List<Evento> findAllByIdLeadOrderByCreatedAtAscIdAsc(Long idLead);

    boolean existsByIdLeadAndAccionInAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            Long idLead,
            Collection<Accion> acciones,
            Instant fechaDesde,
            Instant fechaHasta
    );

    @Query("""
            SELECT e.idActor AS idAsesor, MAX(e.createdAt) AS ultimo
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idActor IN :idsAsesor
              AND e.accion = :accion
              AND l.idEquipo = :idEquipo
            GROUP BY e.idActor
            """)
    List<AsesorUltimoEventoProjection> ultimoEventoPorActorYAccion(
            @Param("idsAsesor") Collection<Long> idsAsesor,
            @Param("accion") Accion accion,
            @Param("idEquipo") Long idEquipo
    );

    // Resuelve el nombre denormalizado de un conjunto de actores (empleados) por su id.
    // Usado para nombrar asesores cuyo id viene del Lead (idAsesorPreventa) sin cruzar conteos.
    @Query("""
            SELECT e.idActor, MAX(e.nombreActor)
            FROM Evento e
            WHERE e.idActor IN :ids
            GROUP BY e.idActor
            """)
    List<Object[]> resolverNombresActores(@Param("ids") Collection<Long> ids);

    @Query("""
            SELECT e.idLead, COUNT(e.id)
            FROM Evento e
            WHERE e.idLead IN :leadIds
              AND e.accion = :accion
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
            GROUP BY e.idLead
            """)
    List<Object[]> contarPorLeadIdsYAccionYFechas(
            @Param("leadIds") Collection<Long> leadIds,
            @Param("accion") Accion accion,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta
    );

    @Query("""
            SELECT e.idLead, COUNT(e.id)
            FROM Evento e
            WHERE e.idLead IN :leadIds
              AND e.accion = :accion
              AND e.etapa = :etapa
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
            GROUP BY e.idLead
            """)
    List<Object[]> contarPorLeadIdsYAccionYEtapaYFechas(
            @Param("leadIds") Collection<Long> leadIds,
            @Param("accion") Accion accion,
            @Param("etapa") Etapa etapa,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta
    );

    @Query("""
            SELECT e.idLead, e.idCampana, COUNT(e.id)
            FROM Evento e
            WHERE e.idLead IN :leadIds
              AND e.accion = :accion
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
            GROUP BY e.idLead, e.idCampana
            HAVING COUNT(e.id) > 1
            """)
    List<Object[]> listarCampanasDuplicadasPorLeadIdsYAccionYFechas(
            @Param("leadIds") Collection<Long> leadIds,
            @Param("accion") Accion accion,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta
    );

    Page<Evento> findByIdActorOrderByCreatedAtDesc(Long idActor, Pageable pageable);
    Page<Evento> findByIdActorAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDesc(
            Long idActor,
            Instant fechaDesde,
            Instant fechaHasta,
            Pageable pageable
    );
    Page<Evento> findByIdActorAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
            Long idActor,
            Instant fechaDesde,
            Pageable pageable
    );
    Page<Evento> findByIdActorAndCreatedAtLessThanOrderByCreatedAtDesc(
            Long idActor,
            Instant fechaHasta,
            Pageable pageable
    );

    @Query(value = """
            SELECT e
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idLead = :idLead
              AND (:filtrarAccion = false OR e.accion = :accion)
              AND (:filtrarFechaDesde = false OR e.createdAt >= :fechaDesde)
              AND (:filtrarFechaHasta = false OR e.createdAt < :fechaHasta)
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """,
            countQuery = """
            SELECT COUNT(e)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idLead = :idLead
              AND (:filtrarAccion = false OR e.accion = :accion)
              AND (:filtrarFechaDesde = false OR e.createdAt >= :fechaDesde)
              AND (:filtrarFechaHasta = false OR e.createdAt < :fechaHasta)
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """)
    Page<Evento> listarEventosLeadVisibles(
            @Param("idLead") Long idLead,
            @Param("filtrarAccion") boolean filtrarAccion,
            @Param("accion") Accion accion,
            @Param("filtrarFechaDesde") boolean filtrarFechaDesde,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("filtrarFechaHasta") boolean filtrarFechaHasta,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            Pageable pageable
    );

    @Query(value = """
            SELECT e
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idLead = :idLead
              AND e.accion = :accion
              AND e.etapa = :etapa
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """,
            countQuery = """
            SELECT COUNT(e)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idLead = :idLead
              AND e.accion = :accion
              AND e.etapa = :etapa
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """)
    Page<Evento> listarEventosLeadVisiblesPorAccionYEtapa(
            @Param("idLead") Long idLead,
            @Param("accion") Accion accion,
            @Param("etapa") Etapa etapa,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            Pageable pageable
    );

    @Query(value = """
            SELECT e
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idLead = :idLead
              AND e.accion IN :acciones
              AND e.etapa = :etapa
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """,
            countQuery = """
            SELECT COUNT(e)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idLead = :idLead
              AND e.accion IN :acciones
              AND e.etapa = :etapa
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """)
    Page<Evento> listarEventosLeadVisiblesPorAccionesYEtapa(
            @Param("idLead") Long idLead,
            @Param("acciones") Collection<Accion> acciones,
            @Param("etapa") Etapa etapa,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            Pageable pageable
    );

    @Query(value = """
            SELECT e
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idActor = :idActor
              AND (:filtrarFechaDesde = false OR e.createdAt >= :fechaDesde)
              AND (:filtrarFechaHasta = false OR e.createdAt < :fechaHasta)
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """,
            countQuery = """
            SELECT COUNT(e)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idActor = :idActor
              AND (:filtrarFechaDesde = false OR e.createdAt >= :fechaDesde)
              AND (:filtrarFechaHasta = false OR e.createdAt < :fechaHasta)
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """)
    Page<Evento> listarEventosActorVisibles(
            @Param("idActor") Long idActor,
            @Param("filtrarFechaDesde") boolean filtrarFechaDesde,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("filtrarFechaHasta") boolean filtrarFechaHasta,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            Pageable pageable
    );

    @Query(value = """
            SELECT new pe.albrugroup.lead_service.entity.response.LeadDiarioResponse(
                       e.idLead,
                       l.prefijo,
                       l.lead,
                       l.usermeta,
                       e.nombreActor,
                       e.rolActor,
                       e.accion,
                       e.createdAt,
                       l.idEquipo,
                       c.nombre,
                        r.primeraCodigoTipificacion,
                        r.primeraCodigoSubtipificacion,
                        r.mayorRangoCodigoTipificacion,
                        r.mayorRangoCodigoSubtipificacion,
                        r.ultimaCodigoTipificacion,
                        r.ultimaCodigoSubtipificacion,
                       r.nombreAsesorUltimaGestion,
                       NULL,
                       CAST((
                            SELECT COUNT(asignacion.id)
                            FROM Evento asignacion
                            WHERE asignacion.idLead = e.idLead
                              AND asignacion.accion = :accionAsignacion
                              AND asignacion.etapa = :etapaResumen
                              AND asignacion.createdAt >= :inicio
                              AND asignacion.createdAt < :fin
                       ) AS long),
                       CAST(COALESCE(r.totalAsignaciones, 0) AS long),
                       CAST((
                            SELECT COUNT(asignacion.id)
                            FROM Evento asignacion
                            WHERE asignacion.idLead = e.idLead
                              AND asignacion.accion = :accionAsignacion
                              AND asignacion.etapa = :etapaResumen
                              AND asignacion.createdAt >= :inicio
                              AND asignacion.createdAt < :fin
                       ) AS long),
                       0L)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            LEFT JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            LEFT JOIN Tipificacion tPrimera ON tPrimera.codigo = r.primeraCodigoTipificacion AND tPrimera.matriz.etapa = :etapaResumen AND tPrimera.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
            LEFT JOIN Subtipificacion sPrimera ON sPrimera.tipificacion = tPrimera AND sPrimera.codigo = r.primeraCodigoSubtipificacion
            LEFT JOIN Tipificacion tMayor ON tMayor.codigo = r.mayorRangoCodigoTipificacion AND tMayor.matriz.etapa = :etapaResumen AND tMayor.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
            LEFT JOIN Subtipificacion sMayor ON sMayor.tipificacion = tMayor AND sMayor.codigo = r.mayorRangoCodigoSubtipificacion
            LEFT JOIN Tipificacion tUltima ON tUltima.codigo = r.ultimaCodigoTipificacion AND tUltima.matriz.etapa = :etapaResumen AND tUltima.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
            LEFT JOIN Subtipificacion sUltima ON sUltima.tipificacion = tUltima AND sUltima.codigo = r.ultimaCodigoSubtipificacion
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND NOT EXISTS (
                    SELECT 1 FROM Evento anterior
                    WHERE anterior.idLead = e.idLead
                      AND anterior.accion = :accion
                      AND anterior.createdAt >= :inicio
                      AND anterior.createdAt < :fin
                      AND (
                            anterior.createdAt < e.createdAt
                            OR (anterior.createdAt = e.createdAt AND anterior.id < e.id)
                      )
              )
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
              AND (
                    :filtrarAsesor = false
                    OR (:sinValor = true AND e.idActor IS NULL)
                    OR (:sinValor = false AND e.idActor = :idGrupo)
              )
              AND (
                    :filtrarCampana = false
                    OR (:sinValor = true AND c.id IS NULL)
                    OR (:sinValor = false AND c.id = :idGrupo)
              )
              AND (
                    :filtrarEquipo = false
                    OR (:sinValor = true AND l.idEquipo IS NULL)
                    OR (:sinValor = false AND l.idEquipo = :idGrupo)
              )
              AND (
                    :filtrarPrimeraTipificacion = false
                    OR (
                        :sinValor = true
                        AND r.primeraCodigoTipificacion IS NULL
                        AND r.primeraCodigoSubtipificacion IS NULL
                    )
                    OR (
                        :sinValor = false
                        AND r.primeraCodigoTipificacion = :codigoTipificacion
                        AND (
                            (:codigoSubtipificacion IS NULL AND r.primeraCodigoSubtipificacion IS NULL)
                            OR r.primeraCodigoSubtipificacion = :codigoSubtipificacion
                        )
                    )
              )
              AND (
                    :filtrarUltimaTipificacion = false
                    OR (
                        :sinValor = true
                        AND r.ultimaCodigoTipificacion IS NULL
                        AND r.ultimaCodigoSubtipificacion IS NULL
                    )
                    OR (
                        :sinValor = false
                        AND r.ultimaCodigoTipificacion = :codigoTipificacion
                        AND (
                            (:codigoSubtipificacion IS NULL AND r.ultimaCodigoSubtipificacion IS NULL)
                            OR r.ultimaCodigoSubtipificacion = :codigoSubtipificacion
                        )
                    )
              )
              AND (
                    :filtrarMayorTipificacion = false
                    OR (
                        :sinValor = true
                        AND r.mayorRangoCodigoTipificacion IS NULL
                        AND r.mayorRangoCodigoSubtipificacion IS NULL
                    )
                    OR (
                        :sinValor = false
                        AND r.mayorRangoCodigoTipificacion = :codigoTipificacion
                        AND (
                            (:codigoSubtipificacion IS NULL AND r.mayorRangoCodigoSubtipificacion IS NULL)
                            OR r.mayorRangoCodigoSubtipificacion = :codigoSubtipificacion
                        )
                    )
              )
            ORDER BY
              CASE WHEN :sortBy = 'createdAt' AND :sortDesc = false THEN e.createdAt END ASC,
              CASE WHEN :sortBy = 'createdAt' AND :sortDesc = true THEN e.createdAt END DESC,
              CASE WHEN :sortBy IN ('totalAsignacionesDia', 'totalAsignacionesHoyPreventa') AND :sortDesc = false THEN (
                    SELECT COUNT(asignacionOrden.id)
                    FROM Evento asignacionOrden
                    WHERE asignacionOrden.idLead = e.idLead
                      AND asignacionOrden.accion = :accionAsignacion
                      AND asignacionOrden.etapa = :etapaResumen
                      AND asignacionOrden.createdAt >= :inicio
                      AND asignacionOrden.createdAt < :fin
              ) END ASC,
              CASE WHEN :sortBy IN ('totalAsignacionesDia', 'totalAsignacionesHoyPreventa') AND :sortDesc = true THEN (
                    SELECT COUNT(asignacionOrden.id)
                    FROM Evento asignacionOrden
                    WHERE asignacionOrden.idLead = e.idLead
                      AND asignacionOrden.accion = :accionAsignacion
                      AND asignacionOrden.etapa = :etapaResumen
                      AND asignacionOrden.createdAt >= :inicio
                      AND asignacionOrden.createdAt < :fin
              ) END DESC,

              CASE WHEN :sortBy = 'primeraTipificacion' THEN CASE WHEN tPrimera.orden IS NULL THEN 1 ELSE 0 END ELSE 0 END ASC,
              CASE WHEN :sortBy = 'primeraTipificacion' AND :sortDesc = false THEN tPrimera.orden END ASC,
              CASE WHEN :sortBy = 'primeraTipificacion' AND :sortDesc = true THEN tPrimera.orden END DESC,
              CASE WHEN :sortBy = 'primeraTipificacion' AND :sortDesc = false THEN sPrimera.orden END ASC,
              CASE WHEN :sortBy = 'primeraTipificacion' AND :sortDesc = true THEN sPrimera.orden END DESC,
              CASE WHEN :sortBy = 'primeraTipificacion' AND :sortDesc = false THEN r.primeraCodigoTipificacion END ASC,
              CASE WHEN :sortBy = 'primeraTipificacion' AND :sortDesc = true THEN r.primeraCodigoTipificacion END DESC,
              CASE WHEN :sortBy = 'primeraTipificacion' AND :sortDesc = false THEN r.primeraCodigoSubtipificacion END ASC,
              CASE WHEN :sortBy = 'primeraTipificacion' AND :sortDesc = true THEN r.primeraCodigoSubtipificacion END DESC,

              CASE WHEN :sortBy = 'mayorTipificacion' THEN CASE WHEN tMayor.orden IS NULL THEN 1 ELSE 0 END ELSE 0 END ASC,
              CASE WHEN :sortBy = 'mayorTipificacion' AND :sortDesc = false THEN tMayor.orden END ASC,
              CASE WHEN :sortBy = 'mayorTipificacion' AND :sortDesc = true THEN tMayor.orden END DESC,
              CASE WHEN :sortBy = 'mayorTipificacion' AND :sortDesc = false THEN sMayor.orden END ASC,
              CASE WHEN :sortBy = 'mayorTipificacion' AND :sortDesc = true THEN sMayor.orden END DESC,
              CASE WHEN :sortBy = 'mayorTipificacion' AND :sortDesc = false THEN r.mayorRangoCodigoTipificacion END ASC,
              CASE WHEN :sortBy = 'mayorTipificacion' AND :sortDesc = true THEN r.mayorRangoCodigoTipificacion END DESC,
              CASE WHEN :sortBy = 'mayorTipificacion' AND :sortDesc = false THEN r.mayorRangoCodigoSubtipificacion END ASC,
              CASE WHEN :sortBy = 'mayorTipificacion' AND :sortDesc = true THEN r.mayorRangoCodigoSubtipificacion END DESC,

              CASE WHEN :sortBy = 'ultimaTipificacion' THEN CASE WHEN tUltima.orden IS NULL THEN 1 ELSE 0 END ELSE 0 END ASC,
              CASE WHEN :sortBy = 'ultimaTipificacion' AND :sortDesc = false THEN tUltima.orden END ASC,
              CASE WHEN :sortBy = 'ultimaTipificacion' AND :sortDesc = true THEN tUltima.orden END DESC,
              CASE WHEN :sortBy = 'ultimaTipificacion' AND :sortDesc = false THEN sUltima.orden END ASC,
              CASE WHEN :sortBy = 'ultimaTipificacion' AND :sortDesc = true THEN sUltima.orden END DESC,
              CASE WHEN :sortBy = 'ultimaTipificacion' AND :sortDesc = false THEN r.ultimaCodigoTipificacion END ASC,
              CASE WHEN :sortBy = 'ultimaTipificacion' AND :sortDesc = true THEN r.ultimaCodigoTipificacion END DESC,
              CASE WHEN :sortBy = 'ultimaTipificacion' AND :sortDesc = false THEN r.ultimaCodigoSubtipificacion END ASC,
              CASE WHEN :sortBy = 'ultimaTipificacion' AND :sortDesc = true THEN r.ultimaCodigoSubtipificacion END DESC,

              e.createdAt DESC,
              e.id DESC,
              l.id DESC
            """,
            countQuery = """
            SELECT COUNT(e)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.campana c
            LEFT JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND NOT EXISTS (
                    SELECT 1 FROM Evento anterior
                    WHERE anterior.idLead = e.idLead
                      AND anterior.accion = :accion
                      AND anterior.createdAt >= :inicio
                      AND anterior.createdAt < :fin
                      AND (
                            anterior.createdAt < e.createdAt
                            OR (anterior.createdAt = e.createdAt AND anterior.id < e.id)
                      )
              )
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
              AND (
                    :filtrarAsesor = false
                    OR (:sinValor = true AND e.idActor IS NULL)
                    OR (:sinValor = false AND e.idActor = :idGrupo)
              )
              AND (
                    :filtrarCampana = false
                    OR (:sinValor = true AND c.id IS NULL)
                    OR (:sinValor = false AND c.id = :idGrupo)
              )
              AND (
                    :filtrarEquipo = false
                    OR (:sinValor = true AND l.idEquipo IS NULL)
                    OR (:sinValor = false AND l.idEquipo = :idGrupo)
              )
              AND (
                    :filtrarPrimeraTipificacion = false
                    OR (
                        :sinValor = true
                        AND r.primeraCodigoTipificacion IS NULL
                        AND r.primeraCodigoSubtipificacion IS NULL
                    )
                    OR (
                        :sinValor = false
                        AND r.primeraCodigoTipificacion = :codigoTipificacion
                        AND (
                            (:codigoSubtipificacion IS NULL AND r.primeraCodigoSubtipificacion IS NULL)
                            OR r.primeraCodigoSubtipificacion = :codigoSubtipificacion
                        )
                    )
              )
              AND (
                    :filtrarUltimaTipificacion = false
                    OR (
                        :sinValor = true
                        AND r.ultimaCodigoTipificacion IS NULL
                        AND r.ultimaCodigoSubtipificacion IS NULL
                    )
                    OR (
                        :sinValor = false
                        AND r.ultimaCodigoTipificacion = :codigoTipificacion
                        AND (
                            (:codigoSubtipificacion IS NULL AND r.ultimaCodigoSubtipificacion IS NULL)
                            OR r.ultimaCodigoSubtipificacion = :codigoSubtipificacion
                        )
                    )
              )
              AND (
                    :filtrarMayorTipificacion = false
                    OR (
                        :sinValor = true
                        AND r.mayorRangoCodigoTipificacion IS NULL
                        AND r.mayorRangoCodigoSubtipificacion IS NULL
                    )
                    OR (
                        :sinValor = false
                        AND r.mayorRangoCodigoTipificacion = :codigoTipificacion
                        AND (
                            (:codigoSubtipificacion IS NULL AND r.mayorRangoCodigoSubtipificacion IS NULL)
                            OR r.mayorRangoCodigoSubtipificacion = :codigoSubtipificacion
                        )
                    )
              )
            """)
    Page<LeadDiarioResponse> listarRegistrosDiarios(
            @Param("accion") Accion accion,
            @Param("accionAsignacion") Accion accionAsignacion,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarAsesor") boolean filtrarAsesor,
            @Param("filtrarCampana") boolean filtrarCampana,
            @Param("filtrarEquipo") boolean filtrarEquipo,
            @Param("filtrarPrimeraTipificacion") boolean filtrarPrimeraTipificacion,
            @Param("filtrarMayorTipificacion") boolean filtrarMayorTipificacion,
            @Param("filtrarUltimaTipificacion") boolean filtrarUltimaTipificacion,
            @Param("idGrupo") Long idGrupo,
            @Param("codigoTipificacion") String codigoTipificacion,
            @Param("codigoSubtipificacion") String codigoSubtipificacion,
            @Param("filtrarLead") boolean filtrarLead,
            @Param("lead") String lead,
            @Param("sinValor") boolean sinValor,
            @Param("sortBy") String sortBy,
            @Param("sortDesc") boolean sortDesc,
            Pageable pageable
    );

    @Query("""
            SELECT e.idLead AS idLead,
                   e.nombreAsesorAsignado AS nombreAsesorAsignado
            FROM Evento e
            WHERE e.accion = :accion
              AND e.idLead IN :idsLead
              AND NOT EXISTS (
                    SELECT 1
                    FROM Evento posterior
                    WHERE posterior.idLead = e.idLead
                      AND posterior.accion = :accion
                      AND (
                            posterior.createdAt > e.createdAt
                            OR (posterior.createdAt = e.createdAt AND posterior.id > e.id)
                      )
              )
            """)
    List<LeadUltimaAsignacionProjection> listarUltimosAsesoresAsignados(
            @Param("idsLead") Collection<Long> idsLead,
            @Param("accion") Accion accion
    );

    @Query("""
            SELECT e.idActor AS idGrupo,
                   e.nombreActor AS etiqueta,
                   NULL AS codigoTipificacion,
                   NULL AS codigoSubtipificacion,
                   COUNT(e.id) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND NOT EXISTS (
                    SELECT 1 FROM Evento anterior
                    WHERE anterior.idLead = e.idLead
                      AND anterior.accion = :accion
                      AND anterior.createdAt >= :inicio
                      AND anterior.createdAt < :fin
                      AND (
                            anterior.createdAt < e.createdAt
                            OR (anterior.createdAt = e.createdAt AND anterior.id < e.id)
                      )
              )
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
            GROUP BY e.idActor, e.nombreActor
            """)
    List<LeadGtrAgrupacionProjection> agruparRegistrosDiariosPorAsesor(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarLead") boolean filtrarLead,
            @Param("lead") String lead
    );

    @Query("""
            SELECT l.idEquipo AS idGrupo,
                   NULL AS etiqueta,
                   NULL AS codigoTipificacion,
                   NULL AS codigoSubtipificacion,
                   COUNT(e.id) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND NOT EXISTS (
                    SELECT 1 FROM Evento anterior
                    WHERE anterior.idLead = e.idLead
                      AND anterior.accion = :accion
                      AND anterior.createdAt >= :inicio
                      AND anterior.createdAt < :fin
                      AND (
                            anterior.createdAt < e.createdAt
                            OR (anterior.createdAt = e.createdAt AND anterior.id < e.id)
                      )
              )
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
            GROUP BY l.idEquipo
            """)
    List<LeadGtrAgrupacionProjection> agruparRegistrosDiariosPorEquipo(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarLead") boolean filtrarLead,
            @Param("lead") String lead
    );

    @Query("""
            SELECT c.id AS idGrupo,
                   c.nombre AS etiqueta,
                   NULL AS codigoTipificacion,
                   NULL AS codigoSubtipificacion,
                   COUNT(e.id) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.campana c
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND NOT EXISTS (
                    SELECT 1 FROM Evento anterior
                    WHERE anterior.idLead = e.idLead
                      AND anterior.accion = :accion
                      AND anterior.createdAt >= :inicio
                      AND anterior.createdAt < :fin
                      AND (
                            anterior.createdAt < e.createdAt
                            OR (anterior.createdAt = e.createdAt AND anterior.id < e.id)
                      )
              )
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
            GROUP BY c.id, c.nombre
            """)
    List<LeadGtrAgrupacionProjection> agruparRegistrosDiariosPorCampana(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarLead") boolean filtrarLead,
            @Param("lead") String lead
    );

    @Query("""
            SELECT NULL AS idGrupo,
                   NULL AS etiqueta,
                   r.primeraCodigoTipificacion AS codigoTipificacion,
                   r.primeraCodigoSubtipificacion AS codigoSubtipificacion,
                   COUNT(e.id) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = e.etapa
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND NOT EXISTS (
                    SELECT 1 FROM Evento anterior
                    WHERE anterior.idLead = e.idLead
                      AND anterior.accion = :accion
                      AND anterior.createdAt >= :inicio
                      AND anterior.createdAt < :fin
                      AND (
                            anterior.createdAt < e.createdAt
                            OR (anterior.createdAt = e.createdAt AND anterior.id < e.id)
                      )
              )
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
            GROUP BY r.primeraCodigoTipificacion, r.primeraCodigoSubtipificacion
            """)
    List<LeadGtrAgrupacionProjection> agruparRegistrosDiariosPorPrimeraTipificacion(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarLead") boolean filtrarLead,
            @Param("lead") String lead
    );

    @Query("""
            SELECT NULL AS idGrupo,
                   NULL AS etiqueta,
                   r.mayorRangoCodigoTipificacion AS codigoTipificacion,
                   r.mayorRangoCodigoSubtipificacion AS codigoSubtipificacion,
                   COUNT(e.id) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = e.etapa
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND NOT EXISTS (
                    SELECT 1 FROM Evento anterior
                    WHERE anterior.idLead = e.idLead
                      AND anterior.accion = :accion
                      AND anterior.createdAt >= :inicio
                      AND anterior.createdAt < :fin
                      AND (
                            anterior.createdAt < e.createdAt
                            OR (anterior.createdAt = e.createdAt AND anterior.id < e.id)
                      )
              )
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
            GROUP BY r.mayorRangoCodigoTipificacion, r.mayorRangoCodigoSubtipificacion
            """)
    List<LeadGtrAgrupacionProjection> agruparRegistrosDiariosPorMayorTipificacion(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarLead") boolean filtrarLead,
            @Param("lead") String lead
    );

    @Query("""
            SELECT NULL AS idGrupo,
                   NULL AS etiqueta,
                   r.ultimaCodigoTipificacion AS codigoTipificacion,
                   r.ultimaCodigoSubtipificacion AS codigoSubtipificacion,
                   COUNT(e.id) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = e.etapa
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND NOT EXISTS (
                    SELECT 1 FROM Evento anterior
                    WHERE anterior.idLead = e.idLead
                      AND anterior.accion = :accion
                      AND anterior.createdAt >= :inicio
                      AND anterior.createdAt < :fin
                      AND (
                            anterior.createdAt < e.createdAt
                            OR (anterior.createdAt = e.createdAt AND anterior.id < e.id)
                      )
              )
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
            GROUP BY r.ultimaCodigoTipificacion, r.ultimaCodigoSubtipificacion
            """)
    List<LeadGtrAgrupacionProjection> agruparRegistrosDiariosPorUltimaTipificacion(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarLead") boolean filtrarLead,
            @Param("lead") String lead
    );

    @Query("""
            SELECT new pe.albrugroup.lead_service.entity.response.RegistroDiarioLeadResponse(
                       e.createdAt,
                       e.nombreActor,
                       c.nombre)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN Campana c ON c.id = e.idCampana
            WHERE e.idLead = :idLead
              AND e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            ORDER BY e.createdAt ASC, e.id ASC
            """)
    List<RegistroDiarioLeadResponse> listarRegistrosDiariosDeLead(
            @Param("idLead") Long idLead,
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT COUNT(e.id)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
            """)
    long contarRegistrosDiarios(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarLead") boolean filtrarLead,
            @Param("lead") String lead
    );

    @Query("""
            SELECT e.idLead, COUNT(e.id)
            FROM Evento e
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND e.idLead IN :idsLead
            GROUP BY e.idLead
            """)
    List<Object[]> contarRegistrosDiariosPorLead(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("idsLead") Collection<Long> idsLead
    );

    @Query("""
            SELECT l.idEquipo, COUNT(e.id)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND (
                    :filtrarLead = false
                    OR LOWER(REPLACE(COALESCE(l.lead, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
                    OR LOWER(REPLACE(COALESCE(l.usermeta, ''), ' ', '')) LIKE CONCAT('%', :lead, '%')
              )
            GROUP BY l.idEquipo
            """)
    List<Object[]> contarRegistrosDiariosPorEquipo(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarLead") boolean filtrarLead,
            @Param("lead") String lead
    );

    @Query("""
            SELECT COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """)
    long contarLeadsUnicosRegistrados(
            @Param("accionesIngreso") java.util.Collection<Accion> accionesIngreso,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    // --- Métricas de "Leads del día" (día completo, scope por equipo vía JOIN Lead) ---

    // B: leads únicos registrados en el día.
    @Query("""
            SELECT COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            """)
    long contarLeadsUnicosDiarios(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // D: leads con más de un registro en el día. Devuelve una fila por lead repetido; su tamaño = D.
    @Query("""
            SELECT e.idLead
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            GROUP BY e.idLead
            HAVING COUNT(e.id) > 1
            """)
    List<Long> listarLeadsDiariosConRepeticion(
            @Param("accion") Accion accion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // F: leads registrados hoy que tienen última tipificación en su resumen de la etapa indicada.
    @Query("""
            SELECT COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.ultimaCodigoTipificacion IS NOT NULL
            """)
    long contarLeadsDiariosTipificados(
            @Param("accion") Accion accion,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // G: leads registrados hoy agrupados por el orden de su última tipificación (para los bloques).
    @Query("""
            SELECT r.ultimaTipificacionOrden, COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.ultimaTipificacionOrden IS NOT NULL
            GROUP BY r.ultimaTipificacionOrden
            """)
    List<Object[]> agruparLeadsDiariosPorOrdenUltimaTipificacion(
            @Param("accion") Accion accion,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // H: leads registrados hoy cuya última tipificación de la etapa es la preventa. Se EXCLUYE la
    // subtipi INCOMPLETA (no pasa el lead de etapa, no es venta); COMPLETA/DESAPROBADA/PENDIENTE sí cuentan.
    @Query("""
            SELECT COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion = :accion
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.ultimaCodigoTipificacion = :codigoTipificacion
              AND (r.ultimaCodigoSubtipificacion IS NULL OR r.ultimaCodigoSubtipificacion <> 'INCOMPLETA')
              AND r.ultimaTipificacionAt >= :inicio
            """)
    long contarLeadsDiariosPorUltimaTipificacion(
            @Param("accion") Accion accion,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("codigoTipificacion") String codigoTipificacion
    );

    // --- Métricas de "Leads del día" DESGLOSADAS por equipo (idEquipo null = "Sin equipo") ---

    // A + B por equipo: [idEquipo, registros, leadsUnicos].
    @Query("""
            SELECT l.idEquipo, COUNT(e.id), COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            GROUP BY l.idEquipo
            """)
    List<Object[]> metricasBaseRegistrosDiariosPorEquipo(
            @Param("accionesIngreso") java.util.Collection<Accion> accionesIngreso,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // D por equipo: filas [idEquipo, idLead] de leads con más de un registro; se cuenta por equipo.
    @Query("""
            SELECT l.idEquipo, e.idLead
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            GROUP BY l.idEquipo, e.idLead
            HAVING COUNT(e.id) > 1
            """)
    List<Object[]> listarLeadsDiariosConRepeticionPorEquipo(
            @Param("accionesIngreso") java.util.Collection<Accion> accionesIngreso,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // F por equipo: [idEquipo, leadsTipificados]. Una variante por punto de tipificación
    // (primera/última/mayor rango), igual que en LeadEtapaResumenRepository: JPQL no permite
    // parametrizar el nombre de la columna.
    @Query("""
            SELECT l.idEquipo, COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.ultimaCodigoTipificacion IS NOT NULL
            GROUP BY l.idEquipo
            """)
    List<Object[]> contarLeadsDiariosTipificadosPorEquipoUltima(
            @Param("accionesIngreso") java.util.Collection<Accion> accionesIngreso,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.primeraCodigoTipificacion IS NOT NULL
            GROUP BY l.idEquipo
            """)
    List<Object[]> contarLeadsDiariosTipificadosPorEquipoPrimera(
            @Param("accionesIngreso") java.util.Collection<Accion> accionesIngreso,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.mayorRangoCodigoTipificacion IS NOT NULL
            GROUP BY l.idEquipo
            """)
    List<Object[]> contarLeadsDiariosTipificadosPorEquipoMayor(
            @Param("accionesIngreso") java.util.Collection<Accion> accionesIngreso,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // G por equipo: [idEquipo, orden, cantidad] para armar los bloques por equipo.
    @Query("""
            SELECT l.idEquipo, r.ultimaTipificacionOrden, COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.ultimaTipificacionOrden IS NOT NULL
            GROUP BY l.idEquipo, r.ultimaTipificacionOrden
            """)
    List<Object[]> agruparLeadsDiariosPorOrdenPorEquipoUltima(
            @Param("accionesIngreso") java.util.Collection<Accion> accionesIngreso,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, r.primeraTipificacionOrden, COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.primeraTipificacionOrden IS NOT NULL
            GROUP BY l.idEquipo, r.primeraTipificacionOrden
            """)
    List<Object[]> agruparLeadsDiariosPorOrdenPorEquipoPrimera(
            @Param("accionesIngreso") java.util.Collection<Accion> accionesIngreso,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, r.mayorRangoOrden, COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = e.idLead AND r.etapa = :etapaResumen
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.mayorRangoOrden IS NOT NULL
            GROUP BY l.idEquipo, r.mayorRangoOrden
            """)
    List<Object[]> agruparLeadsDiariosPorOrdenPorEquipoMayor(
            @Param("accionesIngreso") java.util.Collection<Accion> accionesIngreso,
            @Param("etapaResumen") Etapa etapaResumen,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // --- Modo GESTIONADOS: mide la OPERACIÓN del período, no la cohorte de ingesta ---

    /**
     * Cartera del período por equipo: leads que estuvieron disponibles para trabajar, es decir los
     * ingresados más los traídos de otros días (ASIGNACION). Se incluye TIPIFICACION como blindaje:
     * garantiza que los gestionados sean siempre un subconjunto de la cartera, de modo que el
     * indicador de gestión no pueda superar el 100% si algún lead se tipifica sin asignación previa.
     */
    @Query("""
            SELECT l.idEquipo, COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion IN :acciones
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            GROUP BY l.idEquipo
            """)
    List<Object[]> contarCarteraDelPeriodoPorEquipo(
            @Param("acciones") Collection<Accion> acciones,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    /** Gestionados del período por equipo: leads con al menos una tipificación ocurrida en el rango. */
    @Query("""
            SELECT l.idEquipo, COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.etapa = :etapa
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            GROUP BY l.idEquipo
            """)
    List<Object[]> contarGestionadosDelPeriodoPorEquipo(
            @Param("accion") Accion accion,
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    /**
     * Desglose de PREVENTA para el resumen diario. La fila elegida por lead sigue la misma
     * semántica que "Estado leads del día": primera, última o mayor tipificación del período.
     * INGRESADOS agrega la cohorte orgánica de REGISTRO/NUEVA_OPORTUNIDAD; GESTIONADOS omite esa
     * condición. La tipificación/subtipificación se obtiene del evento y la etapa actual del lead.
     * Columnas: [idEquipo, completas, validas, preventas].
     * Válidas sigue siendo una métrica de la cohorte del dashboard, pero su condición de
     * conversión usa el mismo hito que Finanzas: TIPIFICACION en VENTA con código INGRESADO,
     * PROGRAMADO o INSTALADO. No exige atribución a campaña porque este resumen incluye todos
     * los orígenes.
     */
    @Query(value = """
            SELECT seleccion.id_equipo,
                   COUNT(*) FILTER (WHERE BTRIM(seleccion.subtipificacion) = 'COMPLETA') AS completas,
                   COUNT(*) FILTER (WHERE EXISTS (
                       SELECT 1
                         FROM evento valido
                        WHERE valido.id_lead = seleccion.id_lead
                          AND valido.accion = 'TIPIFICACION'
                          AND valido.etapa = 'VENTA'
                          AND valido.tipificacion IN (:codigosPreventa)
                   )) AS validas,
                   COUNT(*) AS preventas
            FROM (
                SELECT DISTINCT ON (e.id_lead)
                       e.id_lead,
                       l.id_equipo,
                       e.tipificacion,
                       e.subtipificacion,
                       l.etapa AS etapa_actual
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                LEFT JOIN equipo_proveedor ep
                    ON ep.id_equipo = l.id_equipo AND ep.fallback_lead_sin_campana = true
                LEFT JOIN matriz_tipificacion m
                    ON m.id_proveedor = COALESCE(
                        (SELECT c.id_proveedor FROM campana c WHERE c.id = l.id_campana),
                        ep.id_proveedor)
                    AND m.etapa = 'PREVENTA'
                LEFT JOIN tipificacion t ON t.matriz_id = m.id AND t.codigo = e.tipificacion
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :inicio
                  AND e.created_at < :fin
                  AND e.tipificacion IS NOT NULL
                  AND BTRIM(e.tipificacion) <> ''
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o
                                   WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg
                                       WHERE reg.id_lead = e.id_lead
                                         AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                         AND reg.created_at >= :inicio
                                         AND reg.created_at < :fin)))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead,
                         CASE WHEN :campo = 'PRIMERA' THEN e.created_at END ASC,
                         CASE WHEN :campo = 'ULTIMA' THEN e.created_at END DESC,
                         CASE WHEN :campo = 'MAYOR' THEN COALESCE(t.orden, -1) END DESC,
                         e.created_at DESC,
                         e.id DESC
            ) seleccion
            WHERE BTRIM(seleccion.tipificacion) = 'PREVENTA'
            GROUP BY seleccion.id_equipo
            """, nativeQuery = true)
    List<Object[]> resumirPreventasParaResumenDiario(
            @Param("ingresados") boolean ingresados,
            @Param("campo") String campo,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("codigosPreventa") Collection<String> codigosPreventa,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    Optional<Evento> findTopByIdLeadAndAccionOrderByCreatedAtDesc(Long idLead, Accion accion);

    Optional<Evento> findTopByIdLeadAndAccionAndTipificacionOrderByCreatedAtDesc(Long idLead, Accion accion, String tipificacion);

    @Query(value = """
            SELECT e, l
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.idActor = :idAsesor
              AND e.accion = :accion
              AND e.etapa = :etapa
              AND EXISTS (
                  SELECT 1 FROM Subtipificacion sc
                  JOIN sc.tipificacion tc
                  WHERE tc.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
                    AND tc.matriz.etapa = e.etapa
                    AND tc.codigo = e.tipificacion
                    AND sc.codigo = e.subtipificacion
                    AND :comportamientoCierre MEMBER OF sc.comportamientos
              )
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
            ORDER BY e.createdAt DESC, e.id DESC
            """,
            countQuery = """
            SELECT COUNT(e)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.idActor = :idAsesor
              AND e.accion = :accion
              AND e.etapa = :etapa
              AND EXISTS (
                  SELECT 1 FROM Subtipificacion sc
                  JOIN sc.tipificacion tc
                  WHERE tc.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
                    AND tc.matriz.etapa = e.etapa
                    AND tc.codigo = e.tipificacion
                    AND sc.codigo = e.subtipificacion
                    AND :comportamientoCierre MEMBER OF sc.comportamientos
              )
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
            """)
    Page<Object[]> listarCierresMisPreventas(
            @Param("idAsesor") Long idAsesor,
            @Param("accion") Accion accion,
            @Param("etapa") Etapa etapa,
            @Param("comportamientoCierre") ComportamientoTipificacion comportamientoCierre,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            Pageable pageable
    );

    @Query("""
            SELECT e
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.idActor = :idAsesor
              AND e.accion = :accion
              AND e.etapa = :etapa
              AND EXISTS (
                  SELECT 1 FROM Subtipificacion sc
                  JOIN sc.tipificacion tc
                  WHERE tc.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
                    AND tc.matriz.etapa = e.etapa
                    AND tc.codigo = e.tipificacion
                    AND sc.codigo = e.subtipificacion
                    AND :comportamientoCierre MEMBER OF sc.comportamientos
              )
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
            ORDER BY e.createdAt DESC, e.id DESC
            """)
    List<Evento> listarCierresMisPreventasResumen(
            @Param("idAsesor") Long idAsesor,
            @Param("accion") Accion accion,
            @Param("etapa") Etapa etapa,
            @Param("comportamientoCierre") ComportamientoTipificacion comportamientoCierre,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta
    );

    @Query("""
            SELECT MIN(e.createdAt)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.idLead = :idLead
              AND e.accion = :accion
              AND e.etapa = :etapa
              AND EXISTS (
                  SELECT 1 FROM Subtipificacion sc
                  JOIN sc.tipificacion tc
                  WHERE tc.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
                    AND tc.matriz.etapa = e.etapa
                    AND tc.codigo = e.tipificacion
                    AND sc.codigo = e.subtipificacion
                    AND :comportamientoCierre MEMBER OF sc.comportamientos
              )
              AND e.createdAt > :fechaCierre
            """)
    Optional<Instant> buscarFechaSiguienteCierrePreventa(
            @Param("idLead") Long idLead,
            @Param("accion") Accion accion,
            @Param("etapa") Etapa etapa,
            @Param("comportamientoCierre") ComportamientoTipificacion comportamientoCierre,
            @Param("fechaCierre") Instant fechaCierre
    );

    @Query("""
            SELECT e, s.etapaCambio
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            JOIN Tipificacion t ON t.matriz.etapa = e.etapa AND t.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id) AND t.codigo = e.tipificacion
            JOIN Subtipificacion s ON s.tipificacion = t AND s.codigo = e.subtipificacion
            WHERE e.idLead = :idLead
              AND e.accion = :accion
              AND e.etapa = :etapa
              AND e.createdAt > :fechaDesde
              AND e.createdAt < :fechaHasta
              AND s.etapaCambio IN :etapasDestino
            ORDER BY e.createdAt ASC, e.id ASC
            """)
    List<Object[]> buscarResultadoIntentoVenta(
            @Param("idLead") Long idLead,
            @Param("accion") Accion accion,
            @Param("etapa") Etapa etapa,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("etapasDestino") Collection<Etapa> etapasDestino,
            Pageable pageable
    );

    @Query("""
            SELECT e
            FROM Evento e
            WHERE e.idLead = :idLead
              AND e.accion = :accion
              AND e.etapa = :etapa
              AND e.createdAt > :fechaDesde
              AND e.createdAt < :fechaHasta
            ORDER BY e.createdAt DESC, e.id DESC
            """)
    List<Evento> buscarUltimaGestionVentaIntento(
            @Param("idLead") Long idLead,
            @Param("accion") Accion accion,
            @Param("etapa") Etapa etapa,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            Pageable pageable
    );

    Optional<Evento> findTopByIdLeadAndIdActorAndAccionInOrderByCreatedAtDesc(
            Long idLead,
            Long idActor,
            Collection<Accion> acciones
    );

    boolean existsByIdLeadAndIdActorAndAccionIn(Long idLead, Long idActor, Collection<Accion> acciones);

    @Query("""
            SELECT e.idLead, MAX(e.createdAt)
            FROM Evento e
            WHERE e.idLead IN :leadIds
              AND e.accion = :accion
            GROUP BY e.idLead
            """)
    List<Object[]> listarUltimaFechaPorLeadIdsYAccion(
            @Param("leadIds") Collection<Long> leadIds,
            @Param("accion") Accion accion
    );

    @Query("""
            SELECT e.idLead, COUNT(e.id)
            FROM Evento e
            WHERE e.idLead IN :leadIds
              AND e.accion = :accion
            GROUP BY e.idLead
            """)
    List<Object[]> contarPorLeadIdsYAccion(
            @Param("leadIds") Collection<Long> leadIds,
            @Param("accion") Accion accion
    );

    @Query("""
            SELECT e.idLead, e.nombreActor
            FROM Evento e
            WHERE e.idLead IN :leadIds
              AND e.etapa = :etapa
              AND e.accion = :accion
              AND e.createdAt = (
                  SELECT MAX(em.createdAt)
                  FROM Evento em
                  WHERE em.idLead = e.idLead
                    AND em.etapa = :etapa
                    AND em.accion = :accion
              )
            """)
    List<Object[]> listarUltimoActorPorLeadIdsEtapaYAccion(
            @Param("leadIds") Collection<Long> leadIds,
            @Param("etapa") Etapa etapa,
            @Param("accion") Accion accion
    );

    @Query("""
            SELECT e.idLead, e.nombreActor, e.createdAt
            FROM Evento e
            WHERE e.idLead IN :leadIds
              AND e.etapa = :etapa
              AND e.accion IN :acciones
              AND NOT EXISTS (
                    SELECT 1
                    FROM Evento posterior
                    WHERE posterior.idLead = e.idLead
                      AND posterior.etapa = :etapa
                      AND posterior.accion IN :acciones
                      AND (
                            posterior.createdAt > e.createdAt
                            OR (posterior.createdAt = e.createdAt AND posterior.id > e.id)
                      )
              )
            """)
    List<Object[]> listarUltimaGestionPorLeadIdsEtapaYAcciones(
            @Param("leadIds") Collection<Long> leadIds,
            @Param("etapa") Etapa etapa,
            @Param("acciones") Collection<Accion> acciones
    );

    @Query("""
            SELECT e.idLead, e.fechaInstalacion
            FROM Evento e
            WHERE e.idLead IN :leadIds
              AND e.etapa = :etapa
              AND e.fechaInstalacion IS NOT NULL
              AND e.createdAt = (
                  SELECT MAX(em.createdAt)
                  FROM Evento em
                  WHERE em.idLead = e.idLead
                    AND em.etapa = :etapa
                    AND em.fechaInstalacion IS NOT NULL
              )
            """)
    List<Object[]> listarUltimaFechaInstalacionPorLeadIds(
            @Param("leadIds") Collection<Long> leadIds,
            @Param("etapa") Etapa etapa
    );

    @Query("""
            SELECT e.idActor AS idAsesor,
                   e.nombreActor AS nombreAsesor,
                   COUNT(DISTINCT e.idLead) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND l.idEquipo = :idEquipo
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:filtrarAsesores = false OR e.idActor IN :asesorIds)
            GROUP BY e.idActor, e.nombreActor
            """)
    List<AsesorCantidadProjection> resumirTipificacionesPorAsesor(
            @Param("accion") Accion accion,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("filtrarAsesores") boolean filtrarAsesores,
            @Param("asesorIds") Collection<Long> asesorIds,
            @Param("idEquipo") Long idEquipo
    );

    @Query("""
            SELECT e.idActor AS idAsesor,
                   e.nombreActor AS nombreAsesor,
                   COUNT(DISTINCT e.idLead) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.accion = :accion
              AND EXISTS (
                  SELECT 1 FROM Subtipificacion sc
                  JOIN sc.tipificacion tc
                  WHERE tc.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
                    AND tc.matriz.etapa = e.etapa
                    AND tc.codigo = e.tipificacion
                    AND sc.codigo = e.subtipificacion
                    AND :comportamientoCierre MEMBER OF sc.comportamientos
              )
              AND (e.subtipificacion IS NULL OR e.subtipificacion <> 'INCOMPLETA')
              AND l.idEquipo = :idEquipo
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:filtrarAsesores = false OR e.idActor IN :asesorIds)
            GROUP BY e.idActor, e.nombreActor
            """)
    List<AsesorCantidadProjection> resumirPreventasPorAsesor(
            @Param("accion") Accion accion,
            @Param("comportamientoCierre") ComportamientoTipificacion comportamientoCierre,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("filtrarAsesores") boolean filtrarAsesores,
            @Param("asesorIds") Collection<Long> asesorIds,
            @Param("idEquipo") Long idEquipo
    );

    @Query("""
            SELECT COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.etapa = :etapa
              AND e.accion IN :acciones
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND NOT EXISTS (
                  SELECT 1 FROM Subtipificacion sc
                  JOIN sc.tipificacion tc
                  WHERE tc.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
                    AND tc.matriz.etapa = e.etapa
                    AND tc.codigo = e.tipificacion
                    AND sc.codigo = e.subtipificacion
                    AND :comportamientoCierre MEMBER OF sc.comportamientos
              )
              AND (:idProveedor IS NULL OR l.proveedorOrigen.id = :idProveedor)
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """)
    long contarGestionadosGtr(
            @Param("etapa") Etapa etapa,
            @Param("acciones") Collection<Accion> acciones,
            @Param("comportamientoCierre") ComportamientoTipificacion comportamientoCierre,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("idProveedor") Long idProveedor,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    @Query("""
            SELECT COUNT(e)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.accion = :accion
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:idProveedor IS NULL OR l.proveedorOrigen.id = :idProveedor)
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """)
    long contarIngresosGtr(
            @Param("accion") Accion accion,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("idProveedor") Long idProveedor,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    @Query("""
            SELECT COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.accion = :accion
              AND EXISTS (
                  SELECT 1 FROM Subtipificacion sc
                  JOIN sc.tipificacion tc
                  WHERE tc.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
                    AND tc.matriz.etapa = e.etapa
                    AND tc.codigo = e.tipificacion
                    AND sc.codigo = e.subtipificacion
                    AND :comportamientoCierre MEMBER OF sc.comportamientos
              )
              AND (e.subtipificacion IS NULL OR e.subtipificacion <> 'INCOMPLETA')
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:idProveedor IS NULL OR l.proveedorOrigen.id = :idProveedor)
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """)
    long contarPreventasGtr(
            @Param("accion") Accion accion,
            @Param("comportamientoCierre") ComportamientoTipificacion comportamientoCierre,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("idProveedor") Long idProveedor,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    @Query("""
            SELECT COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.plan pl
            LEFT JOIN pl.proveedor pp
            LEFT JOIN l.campana c
            LEFT JOIN c.proveedor cp
            LEFT JOIN EquipoProveedor epFallback
                ON epFallback.idEquipo = l.idEquipo
               AND epFallback.fallbackLeadSinCampana = true
            LEFT JOIN epFallback.proveedor fp
            WHERE e.idCampana = :idCampana
              AND e.accion = :accion
              AND EXISTS (
                  SELECT 1 FROM Subtipificacion sc
                  JOIN sc.tipificacion tc
                  WHERE tc.matriz.proveedor.id = COALESCE(pp.id, fp.id, cp.id)
                    AND tc.matriz.etapa = e.etapa
                    AND tc.codigo = e.tipificacion
                    AND sc.codigo = e.subtipificacion
                    AND :comportamientoCierre MEMBER OF sc.comportamientos
              )
              AND e.createdAt >= :fechaDesde
              AND e.createdAt <= :fechaHasta
            """)
    long contarVentasCerradasPorCampanaYRango(
            @Param("idCampana") Long idCampana,
            @Param("accion") Accion accion,
            @Param("comportamientoCierre") ComportamientoTipificacion comportamientoCierre,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta
    );

    @Query("""
            SELECT e.idActor AS idAsesor,
                   e.nombreActor AS nombreAsesor,
                   p.id AS idProveedor,
                   p.nombre AS nombreProveedor,
                   COUNT(e.id) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN Plan pl ON pl.id = e.idPlanOfrecido
            JOIN pl.proveedor p
            WHERE e.accion = :accion
              AND EXISTS (
                  SELECT 1 FROM Subtipificacion sc
                  JOIN sc.tipificacion tc
                  WHERE tc.matriz.proveedor.id = p.id
                    AND tc.matriz.etapa = e.etapa
                    AND tc.codigo = e.tipificacion
                    AND sc.codigo = e.subtipificacion
                    AND :comportamientoCierre MEMBER OF sc.comportamientos
              )
              AND (e.subtipificacion IS NULL OR e.subtipificacion <> 'INCOMPLETA')
              AND l.idEquipo = :idEquipo
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:filtrarAsesores = false OR e.idActor IN :asesorIds)
            GROUP BY e.idActor, e.nombreActor, p.id, p.nombre
            """)
    List<AsesorProveedorCantidadProjection> resumirPreventasMensualesPorProveedor(
            @Param("accion") Accion accion,
            @Param("comportamientoCierre") ComportamientoTipificacion comportamientoCierre,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("filtrarAsesores") boolean filtrarAsesores,
            @Param("asesorIds") Collection<Long> asesorIds,
            @Param("idEquipo") Long idEquipo
    );

    // ── Queries específicos GTR (usan soloActivos con EXISTS para asesores) ────

    // Ids de actores que actuaron con un rol de la operación (ventas/GTR) en el período y scope,
    // más asesores que recibieron asignaciones en el mismo scope (aparecen en el ranking aunque
    // aún no hayan gestionado ningún lead).
    @Query("""
            SELECT DISTINCT id FROM (
                SELECT e.idActor AS id
                FROM Evento e
                JOIN Lead l ON l.id = e.idLead
                WHERE e.idActor IS NOT NULL
                  AND e.rolActor IN :rolesPermitidos
                  AND e.createdAt >= :fechaDesde
                  AND e.createdAt < :fechaHasta
                  AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
                UNION
                SELECT e.idAsesorAsignado AS id
                FROM Evento e
                JOIN Lead l ON l.id = e.idLead
                WHERE e.accion = 'ASIGNACION'
                  AND e.idAsesorAsignado IS NOT NULL
                  AND e.createdAt >= :fechaDesde
                  AND e.createdAt < :fechaHasta
                  AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            )
            """)
    List<Long> idsAsesoresRankingGtr(
            @Param("rolesPermitidos") Collection<String> rolesPermitidos,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    // Ids de actores que actuaron con un rol concreto (p. ej. OJT) en el período y scope. Se usa para
    // colapsar en el RESUMEN DIARIO las filas del ranking cuyo actor no es un usuario individual.
    @Query("""
            SELECT DISTINCT e.idActor
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.idActor IS NOT NULL
              AND e.rolActor = :rol
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            """)
    List<Long> idsActoresPorRolGtr(
            @Param("rol") String rol,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    @Query("""
            SELECT e.idActor AS idAsesor,
                   e.nombreActor AS nombreAsesor,
                   COUNT(DISTINCT e.idLead) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:soloIngresados = false
                   OR EXISTS (SELECT 1 FROM Evento reg
                              WHERE reg.idLead = e.idLead
                                AND reg.accion = :accionRegistro
                                AND reg.createdAt >= :fechaDesde
                                AND reg.createdAt < :fechaHasta))
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
              AND (:soloActivos = false
                   OR EXISTS (SELECT 1 FROM Lead la
                              WHERE la.idAsesorAsignado = e.idActor
                                AND la.etapa = 'PREVENTA'))
            GROUP BY e.idActor, e.nombreActor
            """)
    List<AsesorCantidadProjection> resumirTipificacionesPorAsesorGtr(
            @Param("accion") Accion accion,
            @Param("soloIngresados") boolean soloIngresados,
            @Param("accionRegistro") Accion accionRegistro,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("soloActivos") boolean soloActivos,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    @Query("""
            SELECT e.idActor AS idAsesor,
                   e.nombreActor AS nombreAsesor,
                   COUNT(DISTINCT e.idLead) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND EXISTS (SELECT 1 FROM Evento reg
                          WHERE reg.idLead = e.idLead
                            AND reg.accion = :accionRegistro
                            AND reg.createdAt >= :fechaDesde
                            AND reg.createdAt < :fechaHasta)
              AND NOT EXISTS (SELECT 1 FROM Evento ant
                              WHERE ant.idLead = e.idLead
                                AND ant.accion = :accion
                                AND ant.createdAt >= :fechaDesde
                                AND ant.createdAt < e.createdAt)
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
              AND (:soloActivos = false
                   OR EXISTS (SELECT 1 FROM Lead la
                              WHERE la.idAsesorAsignado = e.idActor
                                AND la.etapa = 'PREVENTA'))
            GROUP BY e.idActor, e.nombreActor
            """)
    List<AsesorCantidadProjection> resumirNuevosGestionadosPorAsesorGtr(
            @Param("accion") Accion accion,
            @Param("accionRegistro") Accion accionRegistro,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("soloActivos") boolean soloActivos,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    @Query("""
            SELECT e.idAsesorAsignado AS idAsesor,
                   e.nombreAsesorAsignado AS nombreAsesor,
                   COUNT(DISTINCT e.idLead) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.idAsesorAsignado IS NOT NULL
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:soloIngresados = false
                   OR EXISTS (SELECT 1 FROM Evento reg
                              WHERE reg.idLead = e.idLead
                                AND reg.accion = :accionRegistro
                                AND reg.createdAt >= :fechaDesde
                                AND reg.createdAt < :fechaHasta))
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
              AND (:soloActivos = false
                   OR EXISTS (SELECT 1 FROM Lead la
                              WHERE la.idAsesorAsignado = e.idAsesorAsignado
                                AND la.etapa = 'PREVENTA'))
            GROUP BY e.idAsesorAsignado, e.nombreAsesorAsignado
            """)
    List<AsesorCantidadProjection> resumirAsignacionesPorAsesorDestinoGtr(
            @Param("accion") Accion accion,
            @Param("soloIngresados") boolean soloIngresados,
            @Param("accionRegistro") Accion accionRegistro,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("soloActivos") boolean soloActivos,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    @Query("""
            SELECT new pe.albrugroup.lead_service.entity.response.ResumenRankingAsesorDetalleResponse(
                   l.id,
                   MAX(reg.createdAt),
                   MAX(e.createdAt),
                   l.lead,
                   l.usermeta,
                   gest.tipificacion,
                   gest.subtipificacion,
                   gest.createdAt,
                   true,
                   false)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN Evento reg ON reg.idLead = l.id AND reg.accion = :accionRegistro
            LEFT JOIN Evento gest ON gest.id = (
                SELECT MAX(g2.id)
                FROM Evento g2
                WHERE g2.idLead = l.id
                  AND g2.accion = :accionTipificacion
                  AND g2.etapa = 'PREVENTA'
                  AND g2.createdAt >= :fechaDesde
                  AND g2.createdAt < :fechaHasta
                  AND ((:grupoOjt = false AND g2.idActor = :idAsesor)
                       OR (:grupoOjt = true AND g2.rolActor = 'OJT'))
            )
            WHERE e.accion = :accionAsignacion
              AND e.idAsesorAsignado IS NOT NULL
              AND ((:grupoOjt = false AND e.idAsesorAsignado = :idAsesor)
                   OR (:grupoOjt = true AND e.idAsesorAsignado IN (
                       SELECT ojt.idActor
                       FROM Evento ojt
                       JOIN Lead lo ON lo.id = ojt.idLead
                       WHERE ojt.idActor IS NOT NULL
                         AND ojt.rolActor = 'OJT'
                         AND ojt.createdAt >= :fechaDesde
                         AND ojt.createdAt < :fechaHasta
                         AND (:filtrarEquipos = false OR lo.idEquipo IN :equipoIds)
                   )))
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:soloIngresados = false
                   OR EXISTS (SELECT 1 FROM Evento ing
                              WHERE ing.idLead = e.idLead
                                AND ing.accion = :accionRegistro
                                AND ing.createdAt >= :fechaDesde
                                AND ing.createdAt < :fechaHasta))
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
              AND (:soloActivos = false
                   OR EXISTS (SELECT 1 FROM Lead la
                              WHERE la.idAsesorAsignado = e.idAsesorAsignado
                                AND la.etapa = 'PREVENTA'))
            GROUP BY l.id, l.lead, l.usermeta, gest.tipificacion, gest.subtipificacion, gest.createdAt
            """)
    List<ResumenRankingAsesorDetalleResponse> detalleRankingAsignadosGtr(
            @Param("idAsesor") Long idAsesor,
            @Param("grupoOjt") boolean grupoOjt,
            @Param("accionAsignacion") Accion accionAsignacion,
            @Param("accionTipificacion") Accion accionTipificacion,
            @Param("soloIngresados") boolean soloIngresados,
            @Param("accionRegistro") Accion accionRegistro,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("soloActivos") boolean soloActivos,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    @Query("""
            SELECT e.idActor AS idAsesor,
                   e.nombreActor AS nombreAsesor,
                   COUNT(e.id) AS cantidad
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND (:soloIngresados = false
                   OR EXISTS (SELECT 1 FROM Evento reg
                              WHERE reg.idLead = e.idLead
                                AND reg.accion = :accionRegistro
                                AND reg.createdAt >= :fechaDesde
                                AND reg.createdAt < :fechaHasta))
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
              AND (:soloActivos = false
                   OR EXISTS (SELECT 1 FROM Lead la
                              WHERE la.idAsesorAsignado = e.idActor
                                AND la.etapa = 'PREVENTA'))
            GROUP BY e.idActor, e.nombreActor
            """)
    List<AsesorCantidadProjection> resumirNuevasOportunidadesPorAsesorGtr(
            @Param("accion") Accion accion,
            @Param("soloIngresados") boolean soloIngresados,
            @Param("accionRegistro") Accion accionRegistro,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("soloActivos") boolean soloActivos,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    @Query("""
            SELECT e.idCampana AS idCampana,
                   c.nombre AS nombreCampana,
                   e.tipificacion AS tipificacion,
                   e.subtipificacion AS subtipificacion,
                   COUNT(DISTINCT e.idLead) AS cantidad
            FROM Evento e
            JOIN Campana c ON c.id = e.idCampana
            JOIN Lead l ON l.id = e.idLead
            WHERE e.accion = :accion
              AND e.createdAt >= :fechaDesde
              AND e.createdAt < :fechaHasta
              AND e.idCampana IS NOT NULL
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
              AND (:soloActivos = false OR c.activo = true)
            GROUP BY e.idCampana, c.nombre, e.tipificacion, e.subtipificacion
            """)
    List<CampanaTipificacionCantidadProjection> resumirTipificacionesPorCampanaGtr(
            @Param("accion") Accion accion,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("soloActivos") boolean soloActivos,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds
    );

    // Los rankings de tipificaciones/subtipificaciones GTR se mudaron a LeadRepository: ahora cuentan
    // LEADS distintos por su Tipificacion de Mayor Rango (LeadEtapaResumen), no eventos TIPIFICACION.

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre,
                   FUNCTION('date_part', 'hour',
                            FUNCTION('timezone', 'America/Lima', e.createdAt)),
                   COUNT(e), COUNT(DISTINCT e.idLead)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            LEFT JOIN l.campana c
            WHERE e.accion = :accion
              AND e.etapa = :etapa
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre,
                     FUNCTION('date_part', 'hour',
                              FUNCTION('timezone', 'America/Lima', e.createdAt))
            """)
    List<Object[]> afluenciaPorHora(
            @Param("accion") Accion accion,
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query(value = """
            SELECT COUNT(*)
            FROM evento e
            JOIN lead l ON l.id = e.id_lead
            WHERE e.accion = 'TIPIFICACION'
              AND e.etapa = 'PREVENTA'
              AND e.created_at >= :inicio
              AND e.created_at < :fin
              AND (e.tipificacion IS NULL OR BTRIM(e.tipificacion) = '')
              AND (:filtrarEquipos = false OR l.id_equipo IN (:equipoIds))
              AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
            """, nativeQuery = true)
    long contarTipificacionesIncompletasPorHora(
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    @Query(value = """
            WITH tipificaciones_hora AS (
                SELECT DISTINCT ON (
                    e.id_lead,
                    DATE_PART('hour', TIMEZONE('America/Lima', e.created_at))
                )
                    DATE_PART('hour', TIMEZONE('America/Lima', e.created_at))::int AS hora,
                    BTRIM(e.tipificacion) AS tipificacion
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :inicio
                  AND e.created_at < :fin
                  AND e.tipificacion IS NOT NULL
                  AND BTRIM(e.tipificacion) <> ''
                  AND (:filtrarEquipos = false OR l.id_equipo IN (:equipoIds))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY
                    e.id_lead,
                    DATE_PART('hour', TIMEZONE('America/Lima', e.created_at)),
                    e.created_at DESC,
                    e.id DESC
            )
            SELECT hora, tipificacion, COUNT(*) AS cantidad
            FROM tipificaciones_hora
            GROUP BY hora, tipificacion
            ORDER BY hora ASC, tipificacion ASC
            """, nativeQuery = true)
    List<Object[]> resumirTipificacionesPorHora(
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    // --- Estado leads del día: fuente de verdad = eventos TIPIFICACION del rango ---

    @Query(value = """
            SELECT TRIM(sub.tipificacion) AS tipificacion, COUNT(*) AS cantidad
            FROM (
                SELECT DISTINCT ON (e.id_lead) e.tipificacion
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :desde AND e.created_at < :hasta
                  AND e.tipificacion IS NOT NULL AND TRIM(e.tipificacion) <> ''
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg WHERE reg.id_lead = e.id_lead
                                       AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                       AND reg.created_at >= :desde AND reg.created_at < :hasta)))
                  AND (:filtrarEquipos = false OR l.id_equipo IN (:equipoIds))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead, e.created_at DESC
            ) sub
            GROUP BY TRIM(sub.tipificacion)
            """, nativeQuery = true)
    List<TipificacionCantidadProjection> estadoLeadsPorUltima(
            @Param("ingresados") boolean ingresados,
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    @Query(value = """
            SELECT TRIM(sub.tipificacion) AS tipificacion, COUNT(*) AS cantidad
            FROM (
                SELECT DISTINCT ON (e.id_lead) e.tipificacion
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :desde AND e.created_at < :hasta
                  AND e.tipificacion IS NOT NULL AND TRIM(e.tipificacion) <> ''
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg WHERE reg.id_lead = e.id_lead
                                       AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                       AND reg.created_at >= :desde AND reg.created_at < :hasta)))
                  AND (:filtrarEquipos = false OR l.id_equipo IN (:equipoIds))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead, e.created_at ASC
            ) sub
            GROUP BY TRIM(sub.tipificacion)
            """, nativeQuery = true)
    List<TipificacionCantidadProjection> estadoLeadsPorPrimera(
            @Param("ingresados") boolean ingresados,
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    @Query(value = """
            SELECT TRIM(sub.tipificacion) AS tipificacion, COUNT(*) AS cantidad
            FROM (
                SELECT DISTINCT ON (e.id_lead) e.tipificacion
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                LEFT JOIN equipo_proveedor ep
                    ON ep.id_equipo = l.id_equipo AND ep.fallback_lead_sin_campana = true
                LEFT JOIN matriz_tipificacion m
                    ON m.id_proveedor = COALESCE(
                        (SELECT c.id_proveedor FROM campana c WHERE c.id = l.id_campana),
                        ep.id_proveedor)
                    AND m.etapa = 'PREVENTA'
                LEFT JOIN tipificacion t ON t.matriz_id = m.id AND t.codigo = e.tipificacion
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :desde AND e.created_at < :hasta
                  AND e.tipificacion IS NOT NULL AND TRIM(e.tipificacion) <> ''
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg WHERE reg.id_lead = e.id_lead
                                       AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                       AND reg.created_at >= :desde AND reg.created_at < :hasta)))
                  AND (:filtrarEquipos = false OR l.id_equipo IN (:equipoIds))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead, COALESCE(t.orden, -1) DESC, e.created_at DESC
            ) sub
            GROUP BY TRIM(sub.tipificacion)
            """, nativeQuery = true)
    List<TipificacionCantidadProjection> estadoLeadsPorMayor(
            @Param("ingresados") boolean ingresados,
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    // --- Detalle Estado Leads: devuelve los leads individuales detrás de un código de tipificación ---
    // Columnas: [0] idLead, [1] fechaIngresoAt, [2] lead, [3] usermeta, [4] nombreCampana,
    //           [5] nombreActor (quien tipificó), [6] subtipificacion, [7] fechaTipificacionAt,
    //           [8] nombreAsesorUltimaGestion, [9] fechaUltimaGestion (resumen PREVENTA)

    @Query(value = """
            SELECT sub.id_lead, sub.fecha_ingreso, sub.lead, sub.usermeta,
                   sub.nombre_campana, sub.nombre_actor, sub.subtipificacion,
                   sub.created_at AS fecha_tipi,
                   sub.nombre_asesor_ultima_gestion, sub.fecha_ultima_gestion
            FROM (
                SELECT DISTINCT ON (e.id_lead)
                       e.id_lead, l.lead, l.usermeta, c.nombre AS nombre_campana,
                       e.nombre_actor, e.subtipificacion, e.created_at, e.tipificacion,
                       r.nombre_asesor_ultima_gestion, r.fecha_ultima_gestion,
                       (SELECT MAX(reg.created_at) FROM evento reg
                        WHERE reg.id_lead = e.id_lead
                          AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                          AND reg.created_at >= :desde AND reg.created_at < :hasta
                       ) AS fecha_ingreso
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                LEFT JOIN lead_etapa_resumen r
                    ON r.id_lead = e.id_lead AND r.etapa = 'PREVENTA'
                LEFT JOIN campana c ON c.id = l.id_campana
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :desde AND e.created_at < :hasta
                  AND e.tipificacion IS NOT NULL AND TRIM(e.tipificacion) <> ''
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg WHERE reg.id_lead = e.id_lead
                                       AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                       AND reg.created_at >= :desde AND reg.created_at < :hasta)))
                  AND (:filtrarEquipos = false OR l.id_equipo IN (:equipoIds))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead, e.created_at DESC
            ) sub
            WHERE TRIM(sub.tipificacion) = :codigoTipificacion
            """, nativeQuery = true)
    List<Object[]> detalleEstadoLeadsPorUltima(
            @Param("codigoTipificacion") String codigoTipificacion,
            @Param("ingresados") boolean ingresados,
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    @Query(value = """
            SELECT sub.id_lead, sub.fecha_ingreso, sub.lead, sub.usermeta,
                   sub.nombre_campana, sub.nombre_actor, sub.subtipificacion,
                   sub.created_at AS fecha_tipi,
                   sub.nombre_asesor_ultima_gestion, sub.fecha_ultima_gestion
            FROM (
                SELECT DISTINCT ON (e.id_lead)
                       e.id_lead, l.lead, l.usermeta, c.nombre AS nombre_campana,
                       e.nombre_actor, e.subtipificacion, e.created_at, e.tipificacion,
                       r.nombre_asesor_ultima_gestion, r.fecha_ultima_gestion,
                       (SELECT MAX(reg.created_at) FROM evento reg
                        WHERE reg.id_lead = e.id_lead
                          AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                          AND reg.created_at >= :desde AND reg.created_at < :hasta
                       ) AS fecha_ingreso
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                LEFT JOIN lead_etapa_resumen r
                    ON r.id_lead = e.id_lead AND r.etapa = 'PREVENTA'
                LEFT JOIN campana c ON c.id = l.id_campana
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :desde AND e.created_at < :hasta
                  AND e.tipificacion IS NOT NULL AND TRIM(e.tipificacion) <> ''
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg WHERE reg.id_lead = e.id_lead
                                       AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                       AND reg.created_at >= :desde AND reg.created_at < :hasta)))
                  AND (:filtrarEquipos = false OR l.id_equipo IN (:equipoIds))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead, e.created_at ASC
            ) sub
            WHERE TRIM(sub.tipificacion) = :codigoTipificacion
            """, nativeQuery = true)
    List<Object[]> detalleEstadoLeadsPorPrimera(
            @Param("codigoTipificacion") String codigoTipificacion,
            @Param("ingresados") boolean ingresados,
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    @Query(value = """
            SELECT sub.id_lead, sub.fecha_ingreso, sub.lead, sub.usermeta,
                   sub.nombre_campana, sub.nombre_actor, sub.subtipificacion,
                   sub.created_at AS fecha_tipi,
                   sub.nombre_asesor_ultima_gestion, sub.fecha_ultima_gestion
            FROM (
                SELECT DISTINCT ON (e.id_lead)
                       e.id_lead, l.lead, l.usermeta, c.nombre AS nombre_campana,
                       e.nombre_actor, e.subtipificacion, e.created_at, e.tipificacion,
                       r.nombre_asesor_ultima_gestion, r.fecha_ultima_gestion,
                       (SELECT MAX(reg.created_at) FROM evento reg
                        WHERE reg.id_lead = e.id_lead
                          AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                          AND reg.created_at >= :desde AND reg.created_at < :hasta
                       ) AS fecha_ingreso
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                LEFT JOIN lead_etapa_resumen r
                    ON r.id_lead = e.id_lead AND r.etapa = 'PREVENTA'
                LEFT JOIN campana c ON c.id = l.id_campana
                LEFT JOIN equipo_proveedor ep
                    ON ep.id_equipo = l.id_equipo AND ep.fallback_lead_sin_campana = true
                LEFT JOIN matriz_tipificacion m
                    ON m.id_proveedor = COALESCE(
                        (SELECT ca.id_proveedor FROM campana ca WHERE ca.id = l.id_campana),
                        ep.id_proveedor)
                    AND m.etapa = 'PREVENTA'
                LEFT JOIN tipificacion t ON t.matriz_id = m.id AND t.codigo = e.tipificacion
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :desde AND e.created_at < :hasta
                  AND e.tipificacion IS NOT NULL AND TRIM(e.tipificacion) <> ''
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg WHERE reg.id_lead = e.id_lead
                                       AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                       AND reg.created_at >= :desde AND reg.created_at < :hasta)))
                  AND (:filtrarEquipos = false OR l.id_equipo IN (:equipoIds))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead, COALESCE(t.orden, -1) DESC, e.created_at DESC
            ) sub
            WHERE TRIM(sub.tipificacion) = :codigoTipificacion
            """, nativeQuery = true)
    List<Object[]> detalleEstadoLeadsPorMayor(
            @Param("codigoTipificacion") String codigoTipificacion,
            @Param("ingresados") boolean ingresados,
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    @Query(value = """
            SELECT l.id AS id_lead,
                   MAX(reg.created_at) AS fecha_ingreso,
                   l.lead, l.usermeta, c.nombre AS nombre_campana,
                   r.nombre_asesor_ultima_gestion, r.fecha_ultima_gestion
            FROM evento reg
            JOIN lead l ON l.id = reg.id_lead
            JOIN origen o ON o.id = l.id_origen AND o.es_organico = true
            LEFT JOIN campana c ON c.id = l.id_campana
            LEFT JOIN lead_etapa_resumen r
                ON r.id_lead = l.id AND r.etapa = 'PREVENTA'
            WHERE reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
              AND reg.created_at >= :desde AND reg.created_at < :hasta
              AND NOT EXISTS (
                  SELECT 1 FROM evento tip
                  WHERE tip.id_lead = l.id
                    AND tip.accion = 'TIPIFICACION'
                    AND tip.etapa = 'PREVENTA'
                    AND tip.created_at >= :desde AND tip.created_at < :hasta
                    AND tip.tipificacion IS NOT NULL AND TRIM(tip.tipificacion) <> ''
              )
              AND (:filtrarEquipos = false OR l.id_equipo IN (:equipoIds))
              AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
            GROUP BY l.id, l.lead, l.usermeta, c.nombre,
                     r.nombre_asesor_ultima_gestion, r.fecha_ultima_gestion
            """, nativeQuery = true)
    List<Object[]> detalleEstadoLeadsSinTipificar(
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") Collection<Long> equipoIds,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    // --- Subtip × Campaña: fuente de verdad = eventos TIPIFICACION del rango ---
    // Columnas: [0] idEquipo, [1] idCampana, [2] nombreCampana, [3] codigoTipificacion,
    //           [4] codigoSubtipificacion, [5] cantidad

    @Query(value = """
            SELECT sub.id_equipo, sub.id_campana, sub.nombre_campana,
                   sub.tipificacion, sub.subtipificacion, COUNT(*)
            FROM (
                SELECT DISTINCT ON (e.id_lead)
                       l.id_equipo, l.id_campana, c.nombre AS nombre_campana,
                       e.tipificacion, e.subtipificacion
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                LEFT JOIN campana c ON c.id = l.id_campana
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :desde AND e.created_at < :hasta
                  AND e.tipificacion IS NOT NULL
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg WHERE reg.id_lead = e.id_lead
                                       AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                       AND reg.created_at >= :desde AND reg.created_at < :hasta)))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead, e.created_at DESC
            ) sub
            GROUP BY sub.id_equipo, sub.id_campana, sub.nombre_campana,
                     sub.tipificacion, sub.subtipificacion
            """, nativeQuery = true)
    List<Object[]> subtipCampanaPorUltima(
            @Param("ingresados") boolean ingresados,
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    @Query(value = """
            SELECT sub.id_equipo, sub.id_campana, sub.nombre_campana,
                   sub.tipificacion, sub.subtipificacion, COUNT(*)
            FROM (
                SELECT DISTINCT ON (e.id_lead)
                       l.id_equipo, l.id_campana, c.nombre AS nombre_campana,
                       e.tipificacion, e.subtipificacion
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                LEFT JOIN campana c ON c.id = l.id_campana
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :desde AND e.created_at < :hasta
                  AND e.tipificacion IS NOT NULL
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg WHERE reg.id_lead = e.id_lead
                                       AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                       AND reg.created_at >= :desde AND reg.created_at < :hasta)))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead, e.created_at ASC
            ) sub
            GROUP BY sub.id_equipo, sub.id_campana, sub.nombre_campana,
                     sub.tipificacion, sub.subtipificacion
            """, nativeQuery = true)
    List<Object[]> subtipCampanaPorPrimera(
            @Param("ingresados") boolean ingresados,
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );

    @Query(value = """
            SELECT sub.id_equipo, sub.id_campana, sub.nombre_campana,
                   sub.tipificacion, sub.subtipificacion, COUNT(*)
            FROM (
                SELECT DISTINCT ON (e.id_lead)
                       l.id_equipo, l.id_campana, c.nombre AS nombre_campana,
                       e.tipificacion, e.subtipificacion
                FROM evento e
                JOIN lead l ON l.id = e.id_lead
                LEFT JOIN campana c ON c.id = l.id_campana
                LEFT JOIN equipo_proveedor ep
                    ON ep.id_equipo = l.id_equipo AND ep.fallback_lead_sin_campana = true
                LEFT JOIN matriz_tipificacion m
                    ON m.id_proveedor = COALESCE(c.id_proveedor, ep.id_proveedor)
                    AND m.etapa = 'PREVENTA'
                LEFT JOIN tipificacion t ON t.matriz_id = m.id AND t.codigo = e.tipificacion
                WHERE e.accion = 'TIPIFICACION'
                  AND e.etapa = 'PREVENTA'
                  AND e.created_at >= :desde AND e.created_at < :hasta
                  AND e.tipificacion IS NOT NULL
                  AND (:ingresados = false
                       OR (EXISTS (SELECT 1 FROM origen o WHERE o.id = l.id_origen AND o.es_organico = true)
                           AND EXISTS (SELECT 1 FROM evento reg WHERE reg.id_lead = e.id_lead
                                       AND reg.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
                                       AND reg.created_at >= :desde AND reg.created_at < :hasta)))
                  AND (:filtrarProveedores = false OR l.id_proveedor_origen IN (:proveedorIds))
                ORDER BY e.id_lead, COALESCE(t.orden, -1) DESC, e.created_at DESC
            ) sub
            GROUP BY sub.id_equipo, sub.id_campana, sub.nombre_campana,
                     sub.tipificacion, sub.subtipificacion
            """, nativeQuery = true)
    List<Object[]> subtipCampanaPorMayor(
            @Param("ingresados") boolean ingresados,
            @Param("desde") Instant desde,
            @Param("hasta") Instant hasta,
            @Param("filtrarProveedores") boolean filtrarProveedores,
            @Param("proveedorIds") Collection<Long> proveedorIds
    );
}
