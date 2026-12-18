package pe.albrugroup.lead_service.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import pe.albrugroup.lead_service.entity.LeadEtapaResumen;
import pe.albrugroup.lead_service.entity.enums.Accion;
import pe.albrugroup.lead_service.entity.enums.Etapa;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface LeadEtapaResumenRepository extends JpaRepository<LeadEtapaResumen, Long> {

    Optional<LeadEtapaResumen> findByIdLeadAndEtapa(Long idLead, Etapa etapa);

    boolean existsByIdLeadAndEtapaAndIdAsesorMerito(Long idLead, Etapa etapa, Long idAsesorMerito);

    List<LeadEtapaResumen> findByIdLead(Long idLead);

    List<LeadEtapaResumen> findByIdLeadInAndEtapa(Collection<Long> leadIds, Etapa etapa);

    @Query("""
            SELECT r.idLead, COALESCE(r.totalAsignaciones, 0)
            FROM LeadEtapaResumen r
            WHERE r.idLead IN :leadIds
              AND r.etapa = :etapa
            """)
    List<Object[]> contarAsignacionesPorLeadIdsYEtapa(
            @Param("leadIds") Collection<Long> leadIds,
            @Param("etapa") Etapa etapa
    );

    // Re-ejecutabilidad del backfill: se borran las filas del lead antes de reconstruirlas.
    void deleteByIdLead(Long idLead);

    @Query("""
            SELECT r, l
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            WHERE r.idAsesorMerito = :idAsesor
              AND r.fechaMerito >= :fechaDesde
              AND r.fechaMerito < :fechaHasta
            ORDER BY r.fechaMerito DESC, r.id DESC
            """)
    Page<Object[]> listarMisPreventasPorMerito(
            @Param("idAsesor") Long idAsesor,
            @Param("etapa") Etapa etapa,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            Pageable pageable
    );

    @Query("""
            SELECT l.etapa, COUNT(r.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            WHERE r.idAsesorMerito = :idAsesor
              AND r.fechaMerito >= :fechaDesde
              AND r.fechaMerito < :fechaHasta
            GROUP BY l.etapa
            """)
    List<Object[]> resumirMisPreventasPorMerito(
            @Param("idAsesor") Long idAsesor,
            @Param("etapa") Etapa etapa,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta
    );

    @Query("""
            SELECT r, l, c.fechaInstalacion, rv.fechaUltimaGestion
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapaPreventa
            LEFT JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            LEFT JOIN LeadEtapaResumen rv ON rv.idLead = l.id AND rv.etapa = :etapaVenta
            WHERE r.idAsesorMerito = :idAsesor
              AND (
                    (l.etapa = :etapaPostventa
                     AND c.fechaInstalacion >= :fechaDesdeDate
                     AND c.fechaInstalacion < :fechaHastaDate)
                 OR (l.etapa = :etapaVenta
                     AND r.fechaMerito >= :fechaDesde
                     AND r.fechaMerito < :fechaHasta)
                 OR (l.etapa = :etapaPreventa
                     AND r.fechaMerito IS NULL
                     AND rv.fechaUltimaGestion >= :fechaDesde
                     AND rv.fechaUltimaGestion < :fechaHasta)
              )
            """)
    List<Object[]> listarMisPreventasPorFechaVista(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPostventa") Etapa etapaPostventa,
            @Param("fechaDesde") Instant fechaDesde,
            @Param("fechaHasta") Instant fechaHasta,
            @Param("fechaDesdeDate") java.time.LocalDate fechaDesdeDate,
            @Param("fechaHastaDate") java.time.LocalDate fechaHastaDate
    );

    // ===== Reporte "gestión por campaña" (DASHBOARD del ADMIN) =====
    // Cada método agrupa por (equipo, campaña, código de tipificación) contando leads distintos,
    // usando el par código/fecha del punto de tipificación elegido. El período filtra por la FECHA
    // de esa tipificación (no por el registro del lead), para no perder conteos entre meses.
    //
    // Las queries nacen en Lead (no en LeadEtapaResumen) para que el @Filter "equipoFilter" acote el
    // resultado al scope del usuario, igual que las demás métricas por equipo. Filas [idEquipo,
    // idCampana, nombreCampana, codigoTipificacion, cantidad].

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre, r.primeraCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id
            LEFT JOIN l.campana c
            WHERE r.etapa = :etapa
              AND r.primeraCodigoTipificacion IS NOT NULL
              AND r.primeraTipificacionAt >= :inicio
              AND r.primeraTipificacionAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre, r.primeraCodigoTipificacion
            """)
    List<Object[]> gestionPorCampanaPrimera(
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre, r.ultimaCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id
            LEFT JOIN l.campana c
            WHERE r.etapa = :etapa
              AND r.ultimaCodigoTipificacion IS NOT NULL
              AND r.ultimaTipificacionAt >= :inicio
              AND r.ultimaTipificacionAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre, r.ultimaCodigoTipificacion
            """)
    List<Object[]> gestionPorCampanaUltima(
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre, r.mayorRangoCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id
            LEFT JOIN l.campana c
            WHERE r.etapa = :etapa
              AND r.mayorRangoCodigoTipificacion IS NOT NULL
              AND r.mayorRangoAt >= :inicio
              AND r.mayorRangoAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre, r.mayorRangoCodigoTipificacion
            """)
    List<Object[]> gestionPorCampanaMayor(
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // ===== Modo INGRESADOS: cohorte de leads con evento de ingreso en el período =====
    // Igual que "leads del día": la cohorte se define por REGISTRO o NUEVA_OPORTUNIDAD (un lead
    // re-ingresado o una oportunidad adicional cuenta aunque el contacto sea antiguo), no por
    // Lead.createdAt. Se agrupan por su tipificación ACTUAL del campo elegido (excluyendo los que aún
    // no tienen tipificación). Rooteadas en Evento + JOIN Lead para que el equipoFilter acote, igual
    // que las métricas diarias por equipo.

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre, r.primeraCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            LEFT JOIN l.campana c
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre, r.primeraCodigoTipificacion
            """)
    List<Object[]> ingresadosPorCampanaPrimera(
            @Param("accionesIngreso") Collection<Accion> accionesIngreso,
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre, r.ultimaCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            LEFT JOIN l.campana c
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre, r.ultimaCodigoTipificacion
            """)
    List<Object[]> ingresadosPorCampanaUltima(
            @Param("accionesIngreso") Collection<Accion> accionesIngreso,
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre, r.mayorRangoCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            LEFT JOIN l.campana c
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre, r.mayorRangoCodigoTipificacion
            """)
    List<Object[]> ingresadosPorCampanaMayor(
            @Param("accionesIngreso") Collection<Accion> accionesIngreso,
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // ===== RESUMEN DIARIO tabla 4: subtipificación × campaña =====
    // Igual que "gestión por campaña" pero un nivel más fino: agrupa por (equipo, campaña, código de
    // tipificación, código de subtipificación). Se conserva la tipificación para poder anteponer su
    // orden en la etiqueta. Filas [idEquipo, idCampana, nombreCampana, codigoTipificacion,
    // codigoSubtipificacion, cantidad].

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre,
                   r.primeraCodigoTipificacion, r.primeraCodigoSubtipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id
            LEFT JOIN l.campana c
            WHERE r.etapa = :etapa
              AND r.primeraCodigoTipificacion IS NOT NULL
              AND r.primeraTipificacionAt >= :inicio
              AND r.primeraTipificacionAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre, r.primeraCodigoTipificacion, r.primeraCodigoSubtipificacion
            """)
    List<Object[]> gestionSubtipPorCampanaPrimera(
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre,
                   r.ultimaCodigoTipificacion, r.ultimaCodigoSubtipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id
            LEFT JOIN l.campana c
            WHERE r.etapa = :etapa
              AND r.ultimaCodigoTipificacion IS NOT NULL
              AND r.ultimaTipificacionAt >= :inicio
              AND r.ultimaTipificacionAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre, r.ultimaCodigoTipificacion, r.ultimaCodigoSubtipificacion
            """)
    List<Object[]> gestionSubtipPorCampanaUltima(
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre,
                   r.mayorRangoCodigoTipificacion, r.mayorRangoCodigoSubtipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id
            LEFT JOIN l.campana c
            WHERE r.etapa = :etapa
              AND r.mayorRangoCodigoTipificacion IS NOT NULL
              AND r.mayorRangoAt >= :inicio
              AND r.mayorRangoAt < :fin
            GROUP BY l.idEquipo, c.id, c.nombre, r.mayorRangoCodigoTipificacion, r.mayorRangoCodigoSubtipificacion
            """)
    List<Object[]> gestionSubtipPorCampanaMayor(
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre,
                   r.primeraCodigoTipificacion, r.primeraCodigoSubtipificacion, COUNT(DISTINCT l.id)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            LEFT JOIN l.campana c
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.primeraCodigoTipificacion IS NOT NULL
            GROUP BY l.idEquipo, c.id, c.nombre, r.primeraCodigoTipificacion, r.primeraCodigoSubtipificacion
            """)
    List<Object[]> ingresadosSubtipPorCampanaPrimera(
            @Param("accionesIngreso") Collection<Accion> accionesIngreso,
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre,
                   r.ultimaCodigoTipificacion, r.ultimaCodigoSubtipificacion, COUNT(DISTINCT l.id)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            LEFT JOIN l.campana c
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.ultimaCodigoTipificacion IS NOT NULL
            GROUP BY l.idEquipo, c.id, c.nombre, r.ultimaCodigoTipificacion, r.ultimaCodigoSubtipificacion
            """)
    List<Object[]> ingresadosSubtipPorCampanaUltima(
            @Param("accionesIngreso") Collection<Accion> accionesIngreso,
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, c.id, c.nombre,
                   r.mayorRangoCodigoTipificacion, r.mayorRangoCodigoSubtipificacion, COUNT(DISTINCT l.id)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            LEFT JOIN l.campana c
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.mayorRangoCodigoTipificacion IS NOT NULL
            GROUP BY l.idEquipo, c.id, c.nombre, r.mayorRangoCodigoTipificacion, r.mayorRangoCodigoSubtipificacion
            """)
    List<Object[]> ingresadosSubtipPorCampanaMayor(
            @Param("accionesIngreso") Collection<Accion> accionesIngreso,
            @Param("etapa") Etapa etapa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // ===== RESUMEN DIARIO: preventas reales por mérito de PREVENTA =====
    // Fuente de verdad del cierre PREVENTA -> VENTA: LeadEtapaResumen.fechaMerito de la etapa PREVENTA.
    // Se excluyen leads que volvieron a PREVENTA, porque el mérito histórico queda permanente.

    @Query("""
            SELECT l.idEquipo, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            WHERE r.mayorRangoCodigoTipificacion = :codigoTipificacion
              AND (r.mayorRangoCodigoSubtipificacion IS NULL OR r.mayorRangoCodigoSubtipificacion <> 'INCOMPLETA')
              AND r.fechaMerito >= :inicio
              AND r.fechaMerito < :fin
              AND l.etapa <> :etapa
            GROUP BY l.idEquipo
            """)
    List<Object[]> contarPreventasGestionadasPorMerito(
            @Param("etapa") Etapa etapa,
            @Param("codigoTipificacion") String codigoTipificacion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.idEquipo, COUNT(DISTINCT l.id)
            FROM Evento e
            JOIN Lead l ON l.id = e.idLead
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            WHERE e.accion IN :accionesIngreso
              AND l.origen.esOrganico = true
              AND e.createdAt >= :inicio
              AND e.createdAt < :fin
              AND r.mayorRangoCodigoTipificacion = :codigoTipificacion
              AND (r.mayorRangoCodigoSubtipificacion IS NULL OR r.mayorRangoCodigoSubtipificacion <> 'INCOMPLETA')
              AND r.fechaMerito >= :inicio
              AND r.fechaMerito < :fin
              AND l.etapa <> :etapa
            GROUP BY l.idEquipo
            """)
    List<Object[]> contarPreventasIngresadasPorMerito(
            @Param("accionesIngreso") Collection<Accion> accionesIngreso,
            @Param("etapa") Etapa etapa,
            @Param("codigoTipificacion") String codigoTipificacion,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    @Query("""
            SELECT l.id, l.lead, l.usermeta, dp.numeroDocumentoTitularServicio, dp.nombreTitularServicio,
                   r.nombreAsesorMerito,
                   CASE
                       WHEN :campo = 'PRIMERA' THEN r.primeraTipificacionAt
                       WHEN :campo = 'MAYOR' THEN r.mayorRangoAt
                       ELSE r.ultimaTipificacionAt
                   END,
                   c.nombre,
                   CASE
                       WHEN EXISTS (
                           SELECT 1
                           FROM Evento valido
                           WHERE valido.idLead = l.id
                             AND valido.accion = :accionTipificacion
                             AND valido.etapa = :etapaVenta
                             AND valido.tipificacion IN :codigosPreventa
                       ) THEN 'VALIDA'
                       WHEN venta.ultimaCodigoTipificacion = 'NO RECUPERABLE' THEN 'DESAPROBADA'
                       ELSE 'PENDIENTE'
                   END
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            LEFT JOIN LeadEtapaResumen venta ON venta.idLead = l.id AND venta.etapa = :etapaVenta
            LEFT JOIN l.datosPreventa dp
            LEFT JOIN l.campana c
            WHERE (
                    (:campo = 'PRIMERA'
                     AND r.primeraCodigoTipificacion = :codigoTipificacion
                     AND r.primeraTipificacionAt >= :inicio
                     AND r.primeraTipificacionAt < :fin)
                 OR (:campo = 'ULTIMA'
                     AND r.ultimaCodigoTipificacion = :codigoTipificacion
                     AND r.ultimaTipificacionAt >= :inicio
                     AND r.ultimaTipificacionAt < :fin)
                 OR (:campo = 'MAYOR'
                     AND r.mayorRangoCodigoTipificacion = :codigoTipificacion
                     AND r.mayorRangoAt >= :inicio
                     AND r.mayorRangoAt < :fin)
              )
              AND (:soloValidas = false OR EXISTS (
                  SELECT 1
                  FROM Evento valido
                  WHERE valido.idLead = l.id
                    AND valido.accion = :accionTipificacion
                    AND valido.etapa = :etapaVenta
                    AND valido.tipificacion IN :codigosPreventa
              ))
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            ORDER BY r.fechaMerito DESC
            """)
    List<Object[]> preventasDetalleGestionadasPorMerito(
            @Param("etapa") Etapa etapa,
            @Param("codigoTipificacion") String codigoTipificacion,
            @Param("campo") String campo,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("accionTipificacion") Accion accionTipificacion,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("codigosPreventa") Collection<String> codigosPreventa,
            @Param("soloValidas") boolean soloValidas,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") java.util.Collection<Long> equipoIds
    );

    @Query("""
            SELECT l.id, l.lead, l.usermeta, dp.numeroDocumentoTitularServicio, dp.nombreTitularServicio,
                   r.nombreAsesorMerito,
                   CASE
                       WHEN :campo = 'PRIMERA' THEN r.primeraTipificacionAt
                       WHEN :campo = 'MAYOR' THEN r.mayorRangoAt
                       ELSE r.ultimaTipificacionAt
                   END,
                   c.nombre,
                   CASE
                       WHEN EXISTS (
                           SELECT 1
                           FROM Evento valido
                           WHERE valido.idLead = l.id
                             AND valido.accion = :accionTipificacion
                             AND valido.etapa = :etapaVenta
                             AND valido.tipificacion IN :codigosPreventa
                       ) THEN 'VALIDA'
                       WHEN venta.ultimaCodigoTipificacion = 'NO RECUPERABLE' THEN 'DESAPROBADA'
                       ELSE 'PENDIENTE'
                   END
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            LEFT JOIN LeadEtapaResumen venta ON venta.idLead = l.id AND venta.etapa = :etapaVenta
            LEFT JOIN l.datosPreventa dp
            LEFT JOIN l.campana c
            WHERE l.origen.esOrganico = true
              AND EXISTS (
                  SELECT 1
                  FROM Evento ingreso
                  WHERE ingreso.idLead = l.id
                    AND ingreso.accion IN :accionesIngreso
                    AND ingreso.createdAt >= :inicio
                    AND ingreso.createdAt < :fin
              )
              AND (
                    (:campo = 'PRIMERA'
                     AND r.primeraCodigoTipificacion = :codigoTipificacion
                     AND r.primeraTipificacionAt >= :inicio
                     AND r.primeraTipificacionAt < :fin)
                 OR (:campo = 'ULTIMA'
                     AND r.ultimaCodigoTipificacion = :codigoTipificacion
                     AND r.ultimaTipificacionAt >= :inicio
                     AND r.ultimaTipificacionAt < :fin)
                 OR (:campo = 'MAYOR'
                     AND r.mayorRangoCodigoTipificacion = :codigoTipificacion
                     AND r.mayorRangoAt >= :inicio
                     AND r.mayorRangoAt < :fin)
              )
              AND (:soloValidas = false OR EXISTS (
                  SELECT 1
                  FROM Evento valido
                  WHERE valido.idLead = l.id
                    AND valido.accion = :accionTipificacion
                    AND valido.etapa = :etapaVenta
                    AND valido.tipificacion IN :codigosPreventa
              ))
              AND (:filtrarEquipos = false OR l.idEquipo IN :equipoIds)
            ORDER BY r.fechaMerito DESC
            """)
    List<Object[]> preventasDetalleIngresadasPorMerito(
            @Param("accionesIngreso") Collection<Accion> accionesIngreso,
            @Param("etapa") Etapa etapa,
            @Param("codigoTipificacion") String codigoTipificacion,
            @Param("campo") String campo,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("accionTipificacion") Accion accionTipificacion,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("codigosPreventa") Collection<String> codigosPreventa,
            @Param("soloValidas") boolean soloValidas,
            @Param("filtrarEquipos") boolean filtrarEquipos,
            @Param("equipoIds") java.util.Collection<Long> equipoIds
    );

    // ===== DASHBOARD de VENTA (docs/PLAN_DASHBOARD_VENTA.md §10) =====
    // Scope por PROVEEDOR y, cuando corresponde a SUPERVISOR_VENTAS, por equipo: JOIN
    // l.plan.proveedor.id = :idProveedor + l.idEquipo = :idEquipo. Un idEquipo nulo conserva el
    // comportamiento histórico de ADMIN/BACKOFFICE. Universo = fila VENTA con fechaIngresoEtapa ∈ período.
    // El prefijo de ubigeo (SUBSTRING 1,2) se pliega a Lima ('15'/'07') / Provincia / SinUbigeo en Java.

    // Q1 — cohorte por (última tipificación, mayor rango). Anclada en fechaIngresoEtapa ∈ período. Da:
    // preventasCompletas (todos menos NO RECUPERABLE que nunca ingresó), el breakdown "Por tipificación"
    // (por última) y TODOS los absolutos de embudo para las conversiones (por mayor rango). El mayor rango
    // entra en el GROUP BY porque tanto "preventa genuina" como el embudo se deciden con el high-water mark.
    // Las zonas ya NO salen de aquí (registradas se ancla en ultimaTipificacionAt → Q2).
    @Query("""
            SELECT r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            JOIN l.plan pl
            JOIN pl.proveedor pr
            WHERE pr.id = :idProveedor
              AND (:idEquipo IS NULL OR l.idEquipo = :idEquipo)
              AND r.fechaIngresoEtapa >= :inicio
              AND r.fechaIngresoEtapa < :fin
            GROUP BY r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion
            """)
    List<Object[]> dashboardVentaUniverso(
            @Param("etapa") Etapa etapa,
            @Param("idProveedor") Long idProveedor,
            @Param("idEquipo") Long idEquipo,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // Q2 — estado por (última tipificación, mayor rango, prefijo de ubigeo). Anclada en ultimaTipificacionAt
    // ∈ período (foto de "gestionadas en el período que quedaron en ese estado"). Da: REGISTRADAS
    // (última == INGRESADO), PROGRAMADAS (última == PROGRAMADO), RECHAZADAS (última ∈ rechazo Y mayor rango
    // ∈ {INGRESADO,PROGRAMADO,INSTALADO}) y zonas.registradas. Lee la fila del resumen VENTA, no lead.etapa
    // (un NO RECUPERABLE devuelve el lead a PREVENTA pero su resumen VENTA conserva la última).
    @Query("""
            SELECT r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion, SUBSTRING(d.ubigeoDomicilio, 1, 2), COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            JOIN l.plan pl
            JOIN pl.proveedor pr
            LEFT JOIN l.direccion d
            WHERE pr.id = :idProveedor
              AND (:idEquipo IS NULL OR l.idEquipo = :idEquipo)
              AND r.ultimaTipificacionAt >= :inicio
              AND r.ultimaTipificacionAt < :fin
            GROUP BY r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion, SUBSTRING(d.ubigeoDomicilio, 1, 2)
            """)
    List<Object[]> dashboardVentaEstado(
            @Param("etapa") Etapa etapa,
            @Param("idProveedor") Long idProveedor,
            @Param("idEquipo") Long idEquipo,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // Q3 — zonas: instaladas EN EL PERÍODO (fechaInstalacion) por prefijo de ubigeo, con CF (SUM/AVG del
    // precioPlanSnapshot) y registradasEInstaladas = de esas instaladas, las que ADEMÁS tienen un evento de
    // tipificación INGRESADO cuyo createdAt cae en el período (registró e instaló en el mismo período). Es la
    // única métrica que necesita el log de eventos: el resumen guarda una sola última, no "fue INGRESADO Y
    // luego INSTALADO". Subconjunto de las instaladas, así que la fila cuadra por debajo de INSTALADAS.
    @Query("""
            SELECT SUBSTRING(d.ubigeoDomicilio, 1, 2),
                   COUNT(DISTINCT l.id),
                   SUM(l.precioPlanSnapshot),
                   AVG(l.precioPlanSnapshot),
                   SUM(CASE WHEN EXISTS (
                       SELECT 1 FROM Evento e
                       WHERE e.idLead = l.id AND e.etapa = :etapa AND e.accion = :accionTip
                         AND e.tipificacion = :codigoIngresado
                         AND e.createdAt >= :inicio AND e.createdAt < :fin
                   ) THEN 1 ELSE 0 END)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            JOIN l.proveedor pr
            LEFT JOIN l.direccion d
            JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE pr.id = :idProveedor
              AND (:idEquipo IS NULL OR l.idEquipo = :idEquipo)
              AND r.ultimaCodigoTipificacion = :codigoInstalado
              AND c.fechaInstalacion >= :desdeDate
              AND c.fechaInstalacion < :hastaDateExcl
            GROUP BY SUBSTRING(d.ubigeoDomicilio, 1, 2)
            """)
    List<Object[]> dashboardVentaZonasInstaladas(
            @Param("etapa") Etapa etapa,
            @Param("idProveedor") Long idProveedor,
            @Param("idEquipo") Long idEquipo,
            @Param("codigoInstalado") String codigoInstalado,
            @Param("codigoIngresado") String codigoIngresado,
            @Param("accionTip") Accion accionTip,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // Q7 — GESTIÓN GENERAL (estados vivos acumulados): cartera que ACTUALMENTE sigue en INGRESADO/PROGRAMADO/
    // SUBSANABLE en la etapa consultada AL CIERRE del período. Ancla en ultimaTipificacionAt < :fin ("entró a
    // ese estado antes del cierre"); SIN cota inferior, porque es un acumulado de todos los cohortes.
    // l.etapa = :etapa excluye leads que ya volvieron a PREVENTA u otra etapa (p.ej. rechazados subsanables
    // que se devolvieron). Alineado con Q7b (SIN INGRESAR) que ya tenía ese filtro. Agrupada por última.
    @Query("""
            SELECT r.ultimaCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            JOIN l.plan pl
            JOIN pl.proveedor pr
            WHERE pr.id = :idProveedor
              AND (:idEquipo IS NULL OR l.idEquipo = :idEquipo)
              AND l.etapa = :etapa
              AND r.ultimaCodigoTipificacion IN :codigos
              AND r.ultimaTipificacionAt < :fin
            GROUP BY r.ultimaCodigoTipificacion
            """)
    List<Object[]> dashboardVentaGeneralVivos(
            @Param("etapa") Etapa etapa,
            @Param("idProveedor") Long idProveedor,
            @Param("idEquipo") Long idEquipo,
            @Param("codigos") java.util.Collection<String> codigos,
            @Param("fin") Instant fin
    );

    // Q7b — GESTIÓN GENERAL · sin ingresar (acumulado): leads que al cierre siguen sin ingresarse — última
    // nula (nunca gestionado) o el literal 'SIN INGRESAR' — y que actualmente siguen en la etapa consultada.
    // Se ancla en fechaIngresoEtapa < :fin (no en ultimaTipificacionAt, que es NULL para la última nula).
    // Va aparte de Q7 por ese anclaje distinto.
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            JOIN l.plan pl
            JOIN pl.proveedor pr
            WHERE pr.id = :idProveedor
              AND (:idEquipo IS NULL OR l.idEquipo = :idEquipo)
              AND l.etapa = :etapa
              AND (r.ultimaCodigoTipificacion IS NULL OR r.ultimaCodigoTipificacion = :codigoSinIngresar)
              AND r.fechaIngresoEtapa < :fin
            """)
    long dashboardVentaGeneralSinIngresar(
            @Param("etapa") Etapa etapa,
            @Param("idProveedor") Long idProveedor,
            @Param("idEquipo") Long idEquipo,
            @Param("codigoSinIngresar") String codigoSinIngresar,
            @Param("fin") Instant fin
    );

    // Q8 — PREVENTAS DEL DÍA · instaladas EN LA VENTANA (dato auxiliar Q1): del cohorte (fechaIngresoEtapa ∈
    // período), las que ADEMÁS instalaron dentro del período (fechaInstalacion ∈ período). Subconjunto de las
    // instaladas del cohorte; coincide con ellas cuando el período termina hoy.
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            JOIN l.proveedor pr
            JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE pr.id = :idProveedor
              AND (:idEquipo IS NULL OR l.idEquipo = :idEquipo)
              AND r.ultimaCodigoTipificacion = :codigoInstalado
              AND r.fechaIngresoEtapa >= :inicio
              AND r.fechaIngresoEtapa < :fin
              AND c.fechaInstalacion >= :desdeDate
              AND c.fechaInstalacion < :hastaDateExcl
            """)
    long dashboardVentaDiaInstaladasEnVentana(
            @Param("etapa") Etapa etapa,
            @Param("idProveedor") Long idProveedor,
            @Param("idEquipo") Long idEquipo,
            @Param("codigoInstalado") String codigoInstalado,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // Q5 — programación actual: cartera viva de PROGRAMADO por subtipificación (estado actual, sin período).
    @Query("""
            SELECT r.ultimaCodigoSubtipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            JOIN l.plan pl
            JOIN pl.proveedor pr
            WHERE pr.id = :idProveedor
              AND (:idEquipo IS NULL OR l.idEquipo = :idEquipo)
              AND l.etapa = :etapa
              AND r.ultimaCodigoTipificacion = :codigoProgramado
            GROUP BY r.ultimaCodigoSubtipificacion
            """)
    List<Object[]> dashboardVentaProgramacionActual(
            @Param("etapa") Etapa etapa,
            @Param("idProveedor") Long idProveedor,
            @Param("idEquipo") Long idEquipo,
            @Param("codigoProgramado") String codigoProgramado
    );

    // Q6 — ranking por asesor de mérito de PREVENTA, métricas independientes por fecha real de cada hecho.
    // Columnas: [0] idAsesor, [1] nombre, [2] prefijoUbigeo,
    //           [3] preventas     (rv.fechaIngresoEtapa ∈ período),
    //           [4] registradas   (rv.mayorRangoAt ∈ período + mayorRangoOrden >= :ordenIngresado),
    //           [5] instaladas    (c.fechaInstalacion ∈ período),
    //           [6] regEInstaladas (registradas ∩ instaladas del mismo período).
    // Universo = OR de las 3 condiciones de fecha para acotar el scan sin usar embudo.
    @Query("""
            SELECT rp.idAsesorMerito, rp.nombreAsesorMerito, SUBSTRING(d.ubigeoDomicilio, 1, 2),
                   COUNT(l.id),
                   SUM(CASE WHEN rv.ultimaCodigoTipificacion = :codigoIngresado THEN 1 ELSE 0 END),
                   SUM(CASE WHEN rv.ultimaCodigoTipificacion = :codigoProgramado THEN 1 ELSE 0 END),
                   SUM(CASE WHEN rv.ultimaCodigoTipificacion = :codigoSubsanable THEN 1 ELSE 0 END),
                   SUM(CASE WHEN rv.ultimaCodigoTipificacion = :codigoNoRecuperable
                                  AND rv.mayorRangoCodigoTipificacion IN :codigosIngresadoOMas
                            THEN 1 ELSE 0 END),
                   SUM(CASE WHEN rv.ultimaCodigoTipificacion = :codigoInstalado THEN 1 ELSE 0 END),
                   SUM(CASE WHEN rv.ultimaCodigoTipificacion = :codigoInstalado THEN 1 ELSE 0 END),
                   SUM(CASE WHEN SUBSTRING(d.ubigeoDomicilio, 1, 2) IN ('15', '07') THEN 1 ELSE 0 END),
                   SUM(CASE WHEN SUBSTRING(d.ubigeoDomicilio, 1, 2) IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoIngresado THEN 1 ELSE 0 END),
                   SUM(CASE WHEN SUBSTRING(d.ubigeoDomicilio, 1, 2) IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoProgramado THEN 1 ELSE 0 END),
                   SUM(CASE WHEN SUBSTRING(d.ubigeoDomicilio, 1, 2) IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoSubsanable THEN 1 ELSE 0 END),
                   SUM(CASE WHEN SUBSTRING(d.ubigeoDomicilio, 1, 2) IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoNoRecuperable
                                  AND rv.mayorRangoCodigoTipificacion IN :codigosIngresadoOMas
                            THEN 1 ELSE 0 END),
                   SUM(CASE WHEN SUBSTRING(d.ubigeoDomicilio, 1, 2) IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoInstalado THEN 1 ELSE 0 END),
                   SUM(CASE WHEN d.ubigeoDomicilio IS NOT NULL AND d.ubigeoDomicilio <> ''
                                  AND SUBSTRING(d.ubigeoDomicilio, 1, 2) NOT IN ('15', '07')
                            THEN 1 ELSE 0 END),
                   SUM(CASE WHEN d.ubigeoDomicilio IS NOT NULL AND d.ubigeoDomicilio <> ''
                                  AND SUBSTRING(d.ubigeoDomicilio, 1, 2) NOT IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoIngresado THEN 1 ELSE 0 END),
                   SUM(CASE WHEN d.ubigeoDomicilio IS NOT NULL AND d.ubigeoDomicilio <> ''
                                  AND SUBSTRING(d.ubigeoDomicilio, 1, 2) NOT IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoProgramado THEN 1 ELSE 0 END),
                   SUM(CASE WHEN d.ubigeoDomicilio IS NOT NULL AND d.ubigeoDomicilio <> ''
                                  AND SUBSTRING(d.ubigeoDomicilio, 1, 2) NOT IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoSubsanable THEN 1 ELSE 0 END),
                   SUM(CASE WHEN d.ubigeoDomicilio IS NOT NULL AND d.ubigeoDomicilio <> ''
                                  AND SUBSTRING(d.ubigeoDomicilio, 1, 2) NOT IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoNoRecuperable
                                  AND rv.mayorRangoCodigoTipificacion IN :codigosIngresadoOMas
                            THEN 1 ELSE 0 END),
                   SUM(CASE WHEN d.ubigeoDomicilio IS NOT NULL AND d.ubigeoDomicilio <> ''
                                  AND SUBSTRING(d.ubigeoDomicilio, 1, 2) NOT IN ('15', '07')
                                  AND rv.ultimaCodigoTipificacion = :codigoInstalado THEN 1 ELSE 0 END)
            FROM Lead l
            JOIN LeadEtapaResumen rv ON rv.idLead = l.id AND rv.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            JOIN l.plan pl
            JOIN pl.proveedor pr
            LEFT JOIN l.direccion d
            WHERE pr.id = :idProveedor
              AND (:idEquipo IS NULL OR l.idEquipo = :idEquipo)
              AND rp.idAsesorMerito IS NOT NULL
              AND rp.fechaMerito >= :inicio
              AND rp.fechaMerito < :fin
            GROUP BY rp.idAsesorMerito, rp.nombreAsesorMerito, SUBSTRING(d.ubigeoDomicilio, 1, 2)
            """)
    List<Object[]> dashboardVentaRanking(
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("idProveedor") Long idProveedor,
            @Param("idEquipo") Long idEquipo,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("codigoIngresado") String codigoIngresado,
            @Param("codigoProgramado") String codigoProgramado,
            @Param("codigoSubsanable") String codigoSubsanable,
            @Param("codigoNoRecuperable") String codigoNoRecuperable,
            @Param("codigoInstalado") String codigoInstalado,
            @Param("codigosIngresadoOMas") Collection<String> codigosIngresadoOMas
    );

    // Mis Preventas — resumen escalar para el asesor autenticado; métricas alineadas con Q6 del dashboard.
    // Columnas: [0] preventas, [1] registradas, [2] instaladas, [3] regEInstaladas, [4] rechazadas.
    // rechazadas = del cohort preventas: lead volvió a PREVENTA o quedó en orden 1 de VENTA.
    @Query("""
            SELECT
                SUM(CASE WHEN rv.fechaIngresoEtapa >= :inicio AND rv.fechaIngresoEtapa < :fin
                             THEN 1 ELSE 0 END),
                SUM(CASE WHEN rv.mayorRangoAt >= :inicio AND rv.mayorRangoAt < :fin
                              AND rv.mayorRangoOrden >= :ordenIngresado THEN 1 ELSE 0 END),
                SUM(CASE WHEN c.fechaInstalacion >= :desdeDate AND c.fechaInstalacion < :hastaDateExcl
                             THEN 1 ELSE 0 END),
                SUM(CASE WHEN rv.mayorRangoAt >= :inicio AND rv.mayorRangoAt < :fin
                              AND rv.mayorRangoOrden >= :ordenIngresado
                              AND c.fechaInstalacion >= :desdeDate AND c.fechaInstalacion < :hastaDateExcl
                             THEN 1 ELSE 0 END),
                SUM(CASE WHEN rv.fechaIngresoEtapa >= :inicio AND rv.fechaIngresoEtapa < :fin
                              AND (l.etapa = :etapaPreventa OR rv.ultimaTipificacionOrden = 1)
                             THEN 1 ELSE 0 END)
            FROM Lead l
            JOIN LeadEtapaResumen rv ON rv.idLead = l.id AND rv.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            LEFT JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE rp.idAsesorMerito = :idAsesor
              AND (
                    (rv.fechaIngresoEtapa >= :inicio AND rv.fechaIngresoEtapa < :fin)
                 OR (rv.mayorRangoAt >= :inicio AND rv.mayorRangoAt < :fin AND rv.mayorRangoOrden >= :ordenIngresado)
                 OR (c.fechaInstalacion >= :desdeDate AND c.fechaInstalacion < :hastaDateExcl)
              )
            """)
    List<Object[]> resumirMisPreventas(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("ordenIngresado") int ordenIngresado,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // ===== MIS PREVENTAS — CUADRANTE (asesor autenticado) =====
    // Réplica de las queries del Dashboard VENTA, scope por rp.idAsesorMerito = :idAsesor (resumen
    // PREVENTA) en vez de pr.id = :idProveedor. Misma semántica de anclaje y agrupación.

    // Q1 asesor — ventana de actividad (3-condition OR): ingresó en período, o alcanzó INGRESADO+
    // en período, o se instaló en período. Alineado con dashboardVentaRanking.
    @Query("""
            SELECT r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            LEFT JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE rp.idAsesorMerito = :idAsesor
              AND (
                    (r.fechaIngresoEtapa >= :inicio AND r.fechaIngresoEtapa < :fin)
                 OR (r.mayorRangoAt >= :inicio AND r.mayorRangoAt < :fin AND r.mayorRangoOrden >= :ordenIngresado)
                 OR (c.fechaInstalacion >= :desdeDate AND c.fechaInstalacion < :hastaDateExcl)
              )
            GROUP BY r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion
            """)
    List<Object[]> cuadranteAsesorUniverso(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("ordenIngresado") int ordenIngresado,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // Q7 asesor — GENERAL vivos: última ∈ codigos Y ultimaTipificacionAt < fin (acumulado al cierre).
    @Query("""
            SELECT r.ultimaCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            WHERE rp.idAsesorMerito = :idAsesor
              AND r.ultimaCodigoTipificacion IN :codigos
              AND r.ultimaTipificacionAt < :fin
            GROUP BY r.ultimaCodigoTipificacion
            """)
    List<Object[]> cuadranteAsesorGeneralVivos(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("codigos") Collection<String> codigos,
            @Param("fin") Instant fin
    );

    // Q7b asesor — GENERAL sin ingresar: última nula o 'SIN INGRESAR', ancla fechaIngresoEtapa < fin.
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            WHERE rp.idAsesorMerito = :idAsesor
              AND (r.ultimaCodigoTipificacion IS NULL OR r.ultimaCodigoTipificacion = :codigoSinIngresar)
              AND r.fechaIngresoEtapa < :fin
            """)
    long cuadranteAsesorGeneralSinIngresar(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("codigoSinIngresar") String codigoSinIngresar,
            @Param("fin") Instant fin
    );

    // Q8 asesor — DEL MES instaladas en ventana: del cohorte (fechaIngresoEtapa ∈ período), también
    // instalaron en el período (fechaInstalacion ∈ período). Subconjunto de diaInstaladas del cohorte.
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE rp.idAsesorMerito = :idAsesor
              AND r.ultimaCodigoTipificacion = :codigoInstalado
              AND r.fechaIngresoEtapa >= :inicio
              AND r.fechaIngresoEtapa < :fin
              AND c.fechaInstalacion >= :desdeDate
              AND c.fechaInstalacion < :hastaDateExcl
            """)
    long cuadranteAsesorInstaladasEnVentana(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("codigoInstalado") String codigoInstalado,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // Q2b asesor — GENERAL rechazadas: NO RECUPERABLE ∈ período (ultimaTipAt) que además alcanzoRegistrado.
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            WHERE rp.idAsesorMerito = :idAsesor
              AND r.ultimaCodigoTipificacion = :codigoNoRecuperable
              AND r.mayorRangoCodigoTipificacion IN :codigosAlcanzoRegistrado
              AND r.ultimaTipificacionAt >= :inicio
              AND r.ultimaTipificacionAt < :fin
            """)
    long cuadranteAsesorGeneralRechazadas(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("codigoNoRecuperable") String codigoNoRecuperable,
            @Param("codigosAlcanzoRegistrado") Collection<String> codigosAlcanzoRegistrado,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // Q3b asesor — GENERAL instaladas: ancla fechaInstalacion ∈ período (sin desglose de zonas).
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE rp.idAsesorMerito = :idAsesor
              AND r.ultimaCodigoTipificacion = :codigoInstalado
              AND c.fechaInstalacion >= :desdeDate
              AND c.fechaInstalacion < :hastaDateExcl
            """)
    long cuadranteAsesorInstaladas(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("codigoInstalado") String codigoInstalado,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // Q3b asesor con proveedor — misma lógica que cuadranteAsesorInstaladas + filtro de proveedor.
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            JOIN l.plan pl
            JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE rp.idAsesorMerito = :idAsesor
              AND pl.proveedor.id = :idProveedor
              AND r.ultimaCodigoTipificacion = :codigoInstalado
              AND c.fechaInstalacion >= :desdeDate
              AND c.fechaInstalacion < :hastaDateExcl
            """)
    long misPreventasV2InstaladasPorProveedor(
            @Param("idAsesor") Long idAsesor,
            @Param("idProveedor") Long idProveedor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("codigoInstalado") String codigoInstalado,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // ===== MIS PREVENTAS V2 — variantes con filtro de proveedor (para asesores multi-proveedor) =====

    // Q1 V2 con proveedor — misma lógica que cuadranteAsesorUniverso + AND pl.proveedor.id = :idProveedor.
    @Query("""
            SELECT r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            JOIN l.plan pl
            LEFT JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE rp.idAsesorMerito = :idAsesor
              AND pl.proveedor.id = :idProveedor
              AND (
                    (r.fechaIngresoEtapa >= :inicio AND r.fechaIngresoEtapa < :fin)
                 OR (r.mayorRangoAt >= :inicio AND r.mayorRangoAt < :fin AND r.mayorRangoOrden >= :ordenIngresado)
                 OR (c.fechaInstalacion >= :desdeDate AND c.fechaInstalacion < :hastaDateExcl)
              )
            GROUP BY r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion
            """)
    List<Object[]> misPreventasV2UniversoPorProveedor(
            @Param("idAsesor") Long idAsesor,
            @Param("idProveedor") Long idProveedor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("ordenIngresado") int ordenIngresado,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // Q8 V2 con proveedor — misma lógica que cuadranteAsesorInstaladasEnVentana + filtro de proveedor.
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            JOIN l.plan pl
            JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE rp.idAsesorMerito = :idAsesor
              AND pl.proveedor.id = :idProveedor
              AND r.ultimaCodigoTipificacion = :codigoInstalado
              AND r.fechaIngresoEtapa >= :inicio
              AND r.fechaIngresoEtapa < :fin
              AND c.fechaInstalacion >= :desdeDate
              AND c.fechaInstalacion < :hastaDateExcl
            """)
    long misPreventasV2InstaladasEnVentanaPorProveedor(
            @Param("idAsesor") Long idAsesor,
            @Param("idProveedor") Long idProveedor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("codigoInstalado") String codigoInstalado,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // Q1 V2 cohorte — scope SOLO por fechaIngresoEtapa (sin 3-condition OR). Alineado con
    // dashboardVentaUniverso para que preventas cuadre con el ranking del Dashboard VENTA.
    @Query("""
            SELECT r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            WHERE rp.idAsesorMerito = :idAsesor
              AND r.fechaIngresoEtapa >= :inicio
              AND r.fechaIngresoEtapa < :fin
            GROUP BY r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion
            """)
    List<Object[]> misPreventasV2Cohorte(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // Q1 V2 cohorte con proveedor — misma lógica que misPreventasV2Cohorte + filtro de proveedor.
    @Query("""
            SELECT r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            JOIN l.plan pl
            WHERE rp.idAsesorMerito = :idAsesor
              AND pl.proveedor.id = :idProveedor
              AND r.fechaIngresoEtapa >= :inicio
              AND r.fechaIngresoEtapa < :fin
            GROUP BY r.ultimaCodigoTipificacion, r.mayorRangoCodigoTipificacion
            """)
    List<Object[]> misPreventasV2CohortePorProveedor(
            @Param("idAsesor") Long idAsesor,
            @Param("idProveedor") Long idProveedor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // Lista de proveedores para los que el asesor tiene al menos un lead en VENTA (dropdown del filtro).
    @Query("""
            SELECT DISTINCT pl.proveedor.id, pl.proveedor.nombre
            FROM Lead l
            JOIN LeadEtapaResumen r  ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN LeadEtapaResumen rp ON rp.idLead = l.id AND rp.etapa = :etapaPreventa
            JOIN l.plan pl
            WHERE rp.idAsesorMerito = :idAsesor
            ORDER BY pl.proveedor.nombre ASC
            """)
    List<Object[]> misPreventasV2Proveedores(
            @Param("idAsesor") Long idAsesor,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("etapaPreventa") Etapa etapaPreventa
    );

    // Q4 (endpoint auxiliar) — tramos: cartera viva de PROGRAMADO cuyo evento de programación VIGENTE cae en
    // uno de los días pedidos (hoy/mañana/pasado). Devuelve [fechaProgramacion, horaProgramada, cantidad]; el
    // servicio agrupa por tramo horario × día. El evento vigente = el último PROGRAMADO con hora (MAX createdAt).
    @Query("""
            SELECT e.fechaProgramacion, e.horaProgramada, COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            JOIN l.plan pl
            JOIN pl.proveedor pr
            JOIN Evento e ON e.idLead = l.id AND e.etapa = :etapa AND e.tipificacion = :codigoProgramado
                         AND e.horaProgramada IS NOT NULL AND e.fechaProgramacion IS NOT NULL
            WHERE pr.id = :idProveedor
              AND (:idEquipo IS NULL OR l.idEquipo = :idEquipo)
              AND l.etapa = :etapa
              AND r.ultimaCodigoTipificacion = :codigoProgramado
              AND e.fechaProgramacion IN :dias
              AND e.createdAt = (
                  SELECT MAX(es.createdAt) FROM Evento es
                  WHERE es.idLead = l.id AND es.etapa = :etapa AND es.tipificacion = :codigoProgramado
                    AND es.horaProgramada IS NOT NULL
              )
            GROUP BY e.fechaProgramacion, e.horaProgramada
            """)
    List<Object[]> dashboardVentaTramos(
            @Param("etapa") Etapa etapa,
            @Param("idProveedor") Long idProveedor,
            @Param("idEquipo") Long idEquipo,
            @Param("codigoProgramado") String codigoProgramado,
            @Param("dias") Collection<java.time.LocalDate> dias
    );


    // Proyección banner — instaladas del equipo (scope por equipoFilter automático).
    // Rootea en Lead para que el @Filter("equipoFilter") acote al scope del usuario.
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE r.ultimaCodigoTipificacion = :codigoInstalado
              AND c.fechaInstalacion >= :desdeDate
              AND c.fechaInstalacion < :hastaDateExcl
            """)
    long proyeccionEquipoInstaladas(
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("codigoInstalado") String codigoInstalado,
            @Param("desdeDate") java.time.LocalDate desdeDate,
            @Param("hastaDateExcl") java.time.LocalDate hastaDateExcl
    );

    // ── DASHBOARD FUNNEL ──

    // Funnel Q1: cohorte por lead.createdAt, agrupada por mayorRangoCodigoTipificacion de PREVENTA.
    // LEFT JOIN: leads sin resumen PREVENTA retornan NULL → el servicio los mapea a SIN CONTACTO.
    @Query("""
            SELECT r.mayorRangoCodigoTipificacion, COUNT(DISTINCT l.id)
            FROM Lead l
            LEFT JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapa
            WHERE l.proveedorOrigen.id = :idProveedor
              AND l.createdAt >= :inicio
              AND l.createdAt < :fin
            GROUP BY r.mayorRangoCodigoTipificacion
            """)
    List<Object[]> dashboardFunnelPorMayorRango(
            @Param("etapa") Etapa etapa,
            @Param("idProveedor") Long idProveedor,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

    // Funnel Q2: instaladas del cohorte de VENTA. La cohorte canónica del dashboard es la entrada a VENTA
    // (fechaIngresoEtapa), y "instalada" exige además fechaInstalacion activa dentro de la misma ventana.
    // Se usa el proveedor operativo directo del Lead, no proveedorOrigen ni Plan.proveedor.
    @Query("""
            SELECT COUNT(DISTINCT l.id)
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapaVenta
            JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE l.proveedor.id = :idProveedor
              AND r.ultimaCodigoTipificacion = :codigoInstalado
              AND r.fechaIngresoEtapa >= :inicio
              AND r.fechaIngresoEtapa < :fin
              AND c.fechaInstalacion >= :desdeDate
              AND c.fechaInstalacion < :hastaDateExcl
            """)
    long dashboardFunnelInstaladas(
            @Param("idProveedor") Long idProveedor,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin,
            @Param("etapaVenta") Etapa etapaVenta,
            @Param("codigoInstalado") String codigoInstalado,
            @Param("desdeDate") LocalDate desdeDate,
            @Param("hastaDateExcl") LocalDate hastaDateExcl
    );

    @Query("""
            SELECT r.fechaMerito,
                   l.etapa,
                   l.id,
                   l.lead,
                   COALESCE(dp.numeroDocumentoTitularServicio, l.numeroDocumentoTitularServicioSnapshot),
                   dp.nombreTitularServicio,
                   COALESCE(c.planSnapshot, l.nombrePlanSnapshot, p.nombre),
                   COALESCE(c.montoPlanSnapshot, l.precioFinal, l.precioPlanSnapshot,
                            p.precioPromocional, p.precio),
                   COALESCE(z.nombre, pz.nombre),
                   c.fechaInstalacion
            FROM Lead l
            JOIN LeadEtapaResumen r ON r.idLead = l.id AND r.etapa = :etapaPreventa
            LEFT JOIN l.datosPreventa dp
            LEFT JOIN l.plan p
            LEFT JOIN l.zona z
            LEFT JOIN p.zona pz
            LEFT JOIN CalendarioFacturacionPostventa c ON c.lead = l AND c.activo = true
            WHERE r.idAsesorMerito = :idEmpleado
              AND r.fechaMerito IS NOT NULL
              AND r.fechaMerito >= :inicio
              AND r.fechaMerito < :fin
            ORDER BY r.fechaMerito, l.id
            """)
    List<Object[]> metricasEmpleadoPorMerito(
            @Param("idEmpleado") Long idEmpleado,
            @Param("etapaPreventa") Etapa etapaPreventa,
            @Param("inicio") Instant inicio,
            @Param("fin") Instant fin
    );

}
