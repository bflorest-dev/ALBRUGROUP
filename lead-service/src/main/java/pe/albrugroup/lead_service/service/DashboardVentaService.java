package pe.albrugroup.lead_service.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.configuration.CurrentUser;
import pe.albrugroup.lead_service.entity.Proveedor;
import pe.albrugroup.lead_service.entity.enums.Accion;
import pe.albrugroup.lead_service.entity.enums.EnfoqueVenta;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.enums.MetricaVentaDetalle;
import pe.albrugroup.lead_service.entity.request.PageRequest;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.Contadores;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.EnfoqueDia;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.EnfoqueGeneral;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.EstadoLead;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.ProgramacionActual;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.ProveedorRef;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.RankingAsesor;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.SubtipCount;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.Zona;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.ZonaSinUbigeo;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.Zonas;
import pe.albrugroup.lead_service.entity.response.DashboardVentaTramosResponse;
import pe.albrugroup.lead_service.entity.response.DashboardVentaTramosResponse.Tramo;
import pe.albrugroup.lead_service.entity.response.VentaDetallePage;
import pe.albrugroup.lead_service.exception.ForbiddenException;
import pe.albrugroup.lead_service.exception.NotFoundException;
import pe.albrugroup.lead_service.repository.LeadEtapaResumenRepository;
import pe.albrugroup.lead_service.repository.ProveedorRepository;
import pe.albrugroup.lead_service.repository.VentaDetalleQueryRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * DASHBOARD de la etapa VENTA. ADMIN/BACKOFFICE conservan su scope actual por proveedor. Para
 * SUPERVISOR_VENTAS se exige además el equipo seleccionado y todas las consultas se acotan por
 * {@code Lead.idEquipo}. Todo se lee de {@link LeadEtapaResumen} (contadores/estado/ranking anclados en
 * {@code fechaIngresoEtapa}); el ranking de asesores usa {@code fechaMerito} como cohorte y clasifica el
 * estado actual del resumen VENTA. La programación es foto del estado actual y las instaladas de zonas
 * anclan en {@code fechaInstalacion}.
 * Ver docs/PLAN_DASHBOARD_VENTA.md.
 */
@Service
@RequiredArgsConstructor
public class DashboardVentaService {

    private static final String SUPERVISOR_VENTAS = "SUPERVISOR_VENTAS";
    private static final String TIPIFICACION_INSTALADO = "INSTALADO";
    private static final String TIPIFICACION_PROGRAMADO = "PROGRAMADO";
    private static final String TIPIFICACION_INGRESADO = "INGRESADO";
    private static final String TIPIFICACION_NO_RECUPERABLE = "NO RECUPERABLE";
    private static final String TIPIFICACION_SUBSANABLE = "SUBSANABLE";
    // GESTIÓN GENERAL, estados vivos acumulados (cartera al cierre del período): los que hay que seguir
    // gestionando para que no se queden ahí. Los terminales (rechazadas/instaladas) van por su fecha, aparte.
    private static final Set<String> TIPIFICACIONES_VIVAS_GENERAL =
            Set.of(TIPIFICACION_INGRESADO, TIPIFICACION_PROGRAMADO, TIPIFICACION_SUBSANABLE);
    // Estado de ingreso: puede venir como última tipificación NULL (nunca gestionado) o como el código
    // literal "SIN INGRESAR" de la matriz. Ambos son "sin ingresar": NO cuentan como venta registrada.
    private static final String TIPIFICACION_SIN_INGRESAR = "SIN INGRESAR";
    private static final Set<String> TIPIFICACIONES_RECHAZO = Set.of("SUBSANABLE", "NO RECUPERABLE");
    // "Programada alguna vez" = el mayor rango llegó al menos a PROGRAMADO. Como no hay instalación
    // directa (todo INSTALADO pasó antes por PROGRAMADO), basta con estos dos códigos.
    private static final Set<String> TIPIFICACIONES_PROGRAMADA_O_MAS = Set.of(TIPIFICACION_PROGRAMADO, TIPIFICACION_INSTALADO);
    // "Preventa genuina": el mayor rango (high-water mark) llegó al menos a INGRESADO. Tras el reorden de
    // la matriz (V50), los rechazos (NO RECUPERABLE, SUBSANABLE) quedan por debajo de INGRESADO, así que un
    // rechazo solo es mayor rango cuando el lead nunca avanzó. Excluye a los rechazados sin haber ingresado.
    private static final Set<String> TIPIFICACIONES_INGRESADO_O_MAS =
            Set.of(TIPIFICACION_INGRESADO, TIPIFICACION_PROGRAMADO, TIPIFICACION_INSTALADO);
    private static final Set<String> PREFIJOS_LIMA = Set.of("15", "07"); // Lima + Callao
    private static final LocalTime T08 = LocalTime.of(8, 0);
    private static final LocalTime T12 = LocalTime.of(12, 0);
    private static final LocalTime T16 = LocalTime.of(16, 0);
    private static final LocalTime T20 = LocalTime.of(20, 0);

    private final LeadEtapaResumenRepository resumenRepository;
    private final VentaDetalleQueryRepository ventaDetalleQueryRepository;
    private final ProveedorRepository proveedorRepository;
    private final ProveedorScopeService proveedorScopeService;
    private final EquipoProveedorService equipoProveedorService;
    private final CurrentUser currentUser;
    private final EntityManager entityManager;

    /**
     * Proveedores que el usuario puede elegir en el dashboard: por el equipo seleccionado para
     * SUPERVISOR_VENTAS, por asignación directa si está acotado por proveedor (BACKOFFICE), o todos los
     * activos si no lo está.
     */
    @Transactional(readOnly = true)
    public List<ProveedorRef> proveedoresSeleccionables(Long idEquipo) {
        Long equipoScope = resolverEquipoSupervisor(idEquipo);
        if (equipoScope != null) {
            Set<Long> proveedorIds = equipoProveedorService.proveedorIdsVisibles(equipoScope);
            if (proveedorIds.isEmpty()) {
                return List.of();
            }
            return proveedorRepository.findAllById(proveedorIds).stream()
                    .filter(p -> Boolean.TRUE.equals(p.getActivo()))
                    .sorted(Comparator.comparing(Proveedor::getNombre, Comparator.nullsLast(String::compareToIgnoreCase)))
                    .map(p -> new ProveedorRef(p.getId(), p.getNombre()))
                    .toList();
        }
        List<Proveedor> asignados = proveedorScopeService.misProveedores();
        List<Proveedor> lista = asignados.isEmpty() ? proveedorRepository.listarPorActivo(true) : asignados;
        List<ProveedorRef> out = new ArrayList<>(lista.size());
        for (Proveedor p : lista) {
            out.add(new ProveedorRef(p.getId(), p.getNombre()));
        }
        return out;
    }

    /**
     * DETALLE UNIFICADO (drill-down) de cualquier contador del dashboard: una fila superset por lead, con
     * búsqueda, orden y agrupación server-side (lista plana + resumen de grupos). El anclaje/predicado de la
     * métrica sale de {@link VentaMetricaSpec} (misma fuente que los contadores → el total cuadra con el card).
     */
    @Transactional(readOnly = true)
    public VentaDetallePage obtenerDetalle(
            Long idProveedor, Long idEquipo, MetricaVentaDetalle metrica, EnfoqueVenta enfoque, String zona,
            String subtipificacion, String tipificacion, Long idAsesor, LocalDate desde, LocalDate hasta,
            String search, String groupBy, PageRequest pageRequest) {
        Long equipoScope = validarProveedorVisibleParaSupervisorVentas(idProveedor, idEquipo);
        desactivarEquipoFilter();

        LocalDate desdeR = desde != null ? desde : OperationalDateTime.currentMonth().atDay(1);
        LocalDate hastaR = hasta != null ? hasta : OperationalDateTime.today();
        Instant inicio = OperationalDateTime.startOfDay(desdeR);
        Instant fin = OperationalDateTime.endExclusiveOfDay(hastaR);
        LocalDate hastaExcl = hastaR.plusDays(1);

        LocalDate hoy = OperationalDateTime.today();
        List<LocalDate> tramoDias = List.of(hoy, hoy.plusDays(1), hoy.plusDays(2));

        VentaMetricaSpec.Ctx ctx = new VentaMetricaSpec.Ctx(
                inicio, fin, desdeR, hastaExcl, subtipificacion, idAsesor, tramoDias, tipificacion);

        return ventaDetalleQueryRepository.buscar(
                idProveedor, equipoScope, metrica, enfoque, zona, ctx, search, groupBy,
                pageRequest.getSortBy(), pageRequest.getDirection(),
                pageRequest.getPageNumber(), pageRequest.getPageSize());
    }

    private void desactivarEquipoFilter() {
        Session session = entityManager.unwrap(Session.class);
        if (session.getEnabledFilter("equipoFilter") != null) {
            session.disableFilter("equipoFilter");
        }
    }

    @Transactional(readOnly = true)
    public DashboardVentaResponse obtener(Long idProveedor, Long idEquipo, LocalDate desde, LocalDate hasta) {
        Long equipoScope = validarProveedorVisibleParaSupervisorVentas(idProveedor, idEquipo);
        Proveedor proveedor = proveedorRepository.findById(idProveedor)
                .orElseThrow(() -> new NotFoundException(Proveedor.class, idProveedor));

        // Las consultas reciben el scope explícito de SUPERVISOR_VENTAS. El filtro Hibernate se desactiva
        // porque el proveedor/equipo se aplica en cada query; para BACKOFFICE se conserva proveedorFilter.
        Session session = entityManager.unwrap(Session.class);
        if (session.getEnabledFilter("equipoFilter") != null) {
            session.disableFilter("equipoFilter");
        }

        LocalDate desdeR = desde != null ? desde : OperationalDateTime.currentMonth().atDay(1);
        LocalDate hastaR = hasta != null ? hasta : OperationalDateTime.today();
        Instant inicio = OperationalDateTime.startOfDay(desdeR);
        Instant fin = OperationalDateTime.endExclusiveOfDay(hastaR);
        LocalDate hastaExcl = hastaR.plusDays(1);

        // Q1 cohorte (fechaIngresoEtapa): PREVENTAS + breakdown + embudo para conversiones.
        // Q2 estado (ultimaTipificacionAt): REGISTRADAS/PROGRAMADAS/RECHAZADAS + zonas.registradas.
        Acumulador acc = new Acumulador()
                .universo(resumenRepository.dashboardVentaUniverso(Etapa.VENTA, idProveedor, equipoScope, inicio, fin))
                .estado(resumenRepository.dashboardVentaEstado(Etapa.VENTA, idProveedor, equipoScope, inicio, fin));

        // Zonas primero: ancla las instaladas en fechaInstalacion y de paso fija el total de instaladas del
        // período (card "Instaladas"), que ya no es la cohorte por fechaIngresoEtapa. registradasEInstaladas
        // sale del EXISTS sobre Evento (INGRESADO en el período).
        Zonas zonas = construirZonas(
                acc,
                resumenRepository.dashboardVentaZonasInstaladas(
                        Etapa.VENTA, idProveedor, equipoScope, TIPIFICACION_INSTALADO, TIPIFICACION_INGRESADO,
                        Accion.TIPIFICACION, inicio, fin, desdeR, hastaExcl));
        Contadores contadores = acc.build();

        // ── Rediseño 2 enfoques ──
        // PREVENTAS DEL DÍA sale del cohorte (Q1) ya acumulado; solo falta la auxiliar Q1 (instaló en ventana).
        long diaInstaladasEnVentana = resumenRepository.dashboardVentaDiaInstaladasEnVentana(
                Etapa.VENTA, idProveedor, equipoScope, TIPIFICACION_INSTALADO, inicio, fin, desdeR, hastaExcl);
        EnfoqueDia enfoqueDia = acc.enfoqueDia(diaInstaladasEnVentana);

        // GESTIÓN GENERAL: vivos acumulados (≤ hasta) por Q7; rechazadas ∈ período (Q2, solo NO RECUPERABLE);
        // instaladas ∈ período = total de instaladas por fechaInstalacion (ya fijado en construirZonas).
        Map<String, Long> vivos = new LinkedHashMap<>();
        for (Object[] r : resumenRepository.dashboardVentaGeneralVivos(
                Etapa.VENTA, idProveedor, equipoScope, TIPIFICACIONES_VIVAS_GENERAL, fin)) {
            vivos.merge((String) r[0], asLong(r[1]), Long::sum);
        }
        // Sin ingresar acumulado (última nula o 'SIN INGRESAR' que aún no ingresaron al cierre): ancla en
        // fechaIngresoEtapa porque la última nula no tiene ultimaTipificacionAt. Query aparte.
        long generalSinIngresar = resumenRepository.dashboardVentaGeneralSinIngresar(
                Etapa.VENTA, idProveedor, equipoScope, TIPIFICACION_SIN_INGRESAR, fin);
        EnfoqueGeneral enfoqueGeneral = new EnfoqueGeneral(
                generalSinIngresar,
                vivos.getOrDefault(TIPIFICACION_INGRESADO, 0L),
                vivos.getOrDefault(TIPIFICACION_PROGRAMADO, 0L),
                vivos.getOrDefault(TIPIFICACION_SUBSANABLE, 0L),
                acc.generalRechazadas,
                acc.ventasInstaladas);

        ProgramacionActual programacion = construirProgramacion(
                resumenRepository.dashboardVentaProgramacionActual(Etapa.VENTA, idProveedor, equipoScope, TIPIFICACION_PROGRAMADO));

        List<RankingAsesor> ranking = construirRanking(
                resumenRepository.dashboardVentaRanking(
                        Etapa.VENTA, Etapa.PREVENTA, idProveedor, equipoScope, inicio, fin, desdeR, hastaExcl,
                        TIPIFICACION_INGRESADO, TIPIFICACION_PROGRAMADO, TIPIFICACION_SUBSANABLE,
                        TIPIFICACION_NO_RECUPERABLE, TIPIFICACION_INSTALADO,
                        TIPIFICACIONES_INGRESADO_O_MAS));

        return new DashboardVentaResponse(
                new ProveedorRef(proveedor.getId(), proveedor.getNombre()),
                new DashboardVentaResponse.PeriodoRef(desdeR, hastaR),
                contadores,
                acc.estadoLeads(),
                zonas,
                programacion,
                ranking,
                acc.preventasCompletas,
                enfoqueDia,
                enfoqueGeneral
        );
    }

    /** Endpoint auxiliar (bloque 4): matriz tramo horario × día (hoy/mañana/pasado). Relativo a HOY. */
    @Transactional(readOnly = true)
    public DashboardVentaTramosResponse obtenerTramos(Long idProveedor, Long idEquipo) {
        Long equipoScope = validarProveedorVisibleParaSupervisorVentas(idProveedor, idEquipo);
        Proveedor proveedor = proveedorRepository.findById(idProveedor)
                .orElseThrow(() -> new NotFoundException(Proveedor.class, idProveedor));
        Session session = entityManager.unwrap(Session.class);
        if (session.getEnabledFilter("equipoFilter") != null) {
            session.disableFilter("equipoFilter");
        }

        LocalDate hoy = OperationalDateTime.today();
        LocalDate manana = hoy.plusDays(1);
        LocalDate pasado = hoy.plusDays(2);

        long[][] m = new long[4][3]; // [tramo 0..3 (OTROS=3)][día 0=hoy,1=mañana,2=pasado]
        List<Object[]> rows = resumenRepository.dashboardVentaTramos(
                Etapa.VENTA, idProveedor, equipoScope, TIPIFICACION_PROGRAMADO, List.of(hoy, manana, pasado));
        for (Object[] r : rows) {
            LocalDate fecha = (LocalDate) r[0];
            LocalTime hora = (LocalTime) r[1];
            long n = asLong(r[2]);
            int dia = fecha.equals(hoy) ? 0 : fecha.equals(manana) ? 1 : fecha.equals(pasado) ? 2 : -1;
            if (dia < 0) continue;
            m[tramoIndex(hora)][dia] += n;
        }

        List<Tramo> tramos = List.of(
                new Tramo("TRAMO_1", T08, T12, m[0][0], m[0][1], m[0][2]),
                new Tramo("TRAMO_2", T12, T16, m[1][0], m[1][1], m[1][2]),
                new Tramo("TRAMO_3", T16, T20, m[2][0], m[2][1], m[2][2]),
                new Tramo("OTROS", null, null, m[3][0], m[3][1], m[3][2])
        );
        return new DashboardVentaTramosResponse(
                new ProveedorRef(proveedor.getId(), proveedor.getNombre()), hoy, manana, pasado, tramos);
    }

    private static int tramoIndex(LocalTime h) {
        if (h == null) return 3;
        if (!h.isBefore(T08) && h.isBefore(T12)) return 0;
        if (!h.isBefore(T12) && h.isBefore(T16)) return 1;
        if (!h.isBefore(T16) && h.isBefore(T20)) return 2;
        return 3;
    }

    private Long validarProveedorVisibleParaSupervisorVentas(Long idProveedor, Long idEquipo) {
        Long equipoScope = resolverEquipoSupervisor(idEquipo);
        if (equipoScope == null) {
            return null;
        }
        Set<Long> proveedorIds = equipoProveedorService.proveedorIdsVisibles(equipoScope);
        if (!proveedorIds.contains(idProveedor)) {
            throw new ForbiddenException("No tienes acceso al proveedor seleccionado", idProveedor);
        }
        return equipoScope;
    }

    private Long resolverEquipoSupervisor(Long idEquipo) {
        List<String> roles = currentUser.roles();
        if (roles == null || !roles.contains(SUPERVISOR_VENTAS)) {
            return null;
        }
        List<Long> equipos = currentUser.equipos();
        if (idEquipo == null || equipos == null || !equipos.contains(idEquipo)) {
            throw new ForbiddenException("No tienes acceso al equipo seleccionado", idEquipo);
        }
        return idEquipo;
    }

    // ── Contadores + estado (Q1 cohorte por fechaIngresoEtapa + Q2 estado por ultimaTipificacionAt) ──────
    private static final class Acumulador {
        // Cards (contadores): PREVENTAS por mayor rango (cohorte) · REG/PROG/RECH por última (Q2) ·
        // INSTALADAS por fechaInstalacion (zonas).
        long preventasCompletas, ventasRegistradas, ventasInstaladas, ventasRechazadas, ventasProgramadasActual;
        // Embudo (solo para las 6 conversiones, NO son los cards): "alcanzó X alguna vez" por mayor rango.
        long registradasFunnel, instaladasFunnel, rechazadasFunnel;
        long programadasTotal, programadasInstaladas, programadasRechazadas;
        final Map<String, Long> porUltima = new LinkedHashMap<>();
        final long[] registradasZona = new long[Zona3.values().length];
        // PREVENTAS DEL DÍA (cohorte fechaIngresoEtapa, por última actual). Partición de PREVENTAS: la suma
        // de estos 6 == preventasCompletas. diaInstaladas = Q2 (última == INSTALADO); la auxiliar Q1 llega aparte.
        long diaSinIngresar, diaRegistradas, diaProgramadas, diaSubsanables, diaRechazadas, diaInstaladas;
        // GESTIÓN GENERAL · rechazadas (terminal ∈ período, solo NO RECUPERABLE — SUBSANABLE es su propio bucket).
        long generalRechazadas;

        // Q1 — cohorte por fechaIngresoEtapa, agrupada por (última, mayor rango). Da PREVENTAS, el breakdown
        // "Por tipificación" (por última) y todos los absolutos de embudo para las conversiones.
        Acumulador universo(List<Object[]> rows) {
            for (Object[] r : rows) {
                String ultima = (String) r[0];
                String mayor = (String) r[1];
                long n = asLong(r[2]);
                boolean sinIngresar = esSinIngresar(ultima);
                boolean alcanzoRegistrado = mayor != null && TIPIFICACIONES_INGRESADO_O_MAS.contains(mayor);
                // Breakdown: fusiona null y "SIN INGRESAR" en un solo bucket "sin ingresar".
                porUltima.merge(sinIngresar ? null : ultima, n, Long::sum);
                // PREVENTAS (card): todos MENOS el NO RECUPERABLE que nunca ingresó. Incluye INGRESADO/PROG/
                // INST, los rechazados que sí ingresaron, y SUBSANABLE/SIN INGRESAR/no-gestionados.
                if (!(TIPIFICACION_NO_RECUPERABLE.equals(ultima) && !alcanzoRegistrado)) preventasCompletas += n;

                // PREVENTAS DEL DÍA: partición del cohorte por última actual (suma == preventasCompletas).
                if (sinIngresar) diaSinIngresar += n;
                else if (TIPIFICACION_INGRESADO.equals(ultima)) diaRegistradas += n;
                else if (TIPIFICACION_PROGRAMADO.equals(ultima)) diaProgramadas += n;
                else if (TIPIFICACION_SUBSANABLE.equals(ultima)) diaSubsanables += n;
                else if (TIPIFICACION_INSTALADO.equals(ultima)) diaInstaladas += n;
                else if (TIPIFICACION_NO_RECUPERABLE.equals(ultima) && alcanzoRegistrado) diaRechazadas += n;
                // (NO RECUPERABLE sin ingresar queda fuera, igual que de preventasCompletas.)

                // Embudo (conversiones): monotónico y anidado en el mayor rango.
                if (alcanzoRegistrado) registradasFunnel += n;                 // registró alguna vez
                if (TIPIFICACION_INSTALADO.equals(ultima)) instaladasFunnel += n; // instaló (terminal)
                if (alcanzoRegistrado && esRechazo(ultima)) rechazadasFunnel += n; // registró y luego cayó
                if (mayor != null && TIPIFICACIONES_PROGRAMADA_O_MAS.contains(mayor)) {
                    programadasTotal += n;                                     // programó alguna vez
                    if (TIPIFICACION_INSTALADO.equals(ultima)) programadasInstaladas += n;
                    if (esRechazo(ultima)) programadasRechazadas += n;
                }
            }
            return this;
        }

        // Q2 — estado por ultimaTipificacionAt, agrupado por (última, mayor rango, zona). Da los cards
        // REGISTRADAS/PROGRAMADAS/RECHAZADAS (foto: gestionadas en el período que quedaron en ese estado) y
        // el desglose geográfico de registradas.
        Acumulador estado(List<Object[]> rows) {
            for (Object[] r : rows) {
                String ultima = (String) r[0];
                String mayor = (String) r[1];
                String prefijo = (String) r[2];
                long n = asLong(r[3]);
                if (TIPIFICACION_INGRESADO.equals(ultima)) {
                    ventasRegistradas += n;
                    registradasZona[Zona3.de(prefijo).ordinal()] += n;
                }
                if (TIPIFICACION_PROGRAMADO.equals(ultima)) ventasProgramadasActual += n;
                // RECHAZADAS: rechazado TRAS haber ingresado (mayor rango ≥ INGRESADO).
                boolean alcanzoRegistrado = mayor != null && TIPIFICACIONES_INGRESADO_O_MAS.contains(mayor);
                if (esRechazo(ultima) && alcanzoRegistrado) ventasRechazadas += n;
                // GESTIÓN GENERAL · rechazadas: mismo anclaje (ultimaTipificacionAt ∈ período) pero SOLO
                // NO RECUPERABLE (en el nuevo modelo SUBSANABLE es su propio bucket, no un rechazo).
                if (TIPIFICACION_NO_RECUPERABLE.equals(ultima) && alcanzoRegistrado) generalRechazadas += n;
            }
            return this;
        }

        // PREVENTAS DEL DÍA: los 6 buckets del cohorte (suman preventasCompletas) + la auxiliar Q1 (instaladas
        // que además cayeron dentro de la ventana; se calcula con su propia query y se inyecta aquí).
        EnfoqueDia enfoqueDia(long instaladasEnVentana) {
            return new EnfoqueDia(diaSinIngresar, diaRegistradas, diaProgramadas, diaSubsanables,
                    diaRechazadas, diaInstaladas, instaladasEnVentana);
        }

        Contadores build() {
            return new Contadores(preventasCompletas, ventasRegistradas, ventasInstaladas, ventasRechazadas,
                    ventasProgramadasActual, registradasFunnel, instaladasFunnel, rechazadasFunnel,
                    programadasTotal, programadasInstaladas, programadasRechazadas);
        }

        List<EstadoLead> estadoLeads() {
            List<EstadoLead> out = new ArrayList<>(porUltima.size());
            porUltima.forEach((codigo, cantidad) -> out.add(new EstadoLead(codigo, cantidad)));
            out.sort(Comparator.comparingLong(EstadoLead::cantidad).reversed());
            return out;
        }
    }

    // ── Zonas (Q2 registradas + Q3 instaladas/CF/registradasEInstaladas) ──────────────────────────
    private Zonas construirZonas(Acumulador acc, List<Object[]> instaladasRows) {
        long[] instaladas = new long[Zona3.values().length];
        long[] regEInst = new long[Zona3.values().length];
        BigDecimal[] cfTotal = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        BigDecimal[] cfProm = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        for (Object[] r : instaladasRows) {
            int z = Zona3.de((String) r[0]).ordinal();
            instaladas[z] += asLong(r[1]);
            cfTotal[z] = cfTotal[z].add(asBigDecimal(r[2]));
            cfProm[z] = asBigDecimal(r[3]).setScale(2, RoundingMode.HALF_UP);
            regEInst[z] += asLong(r[4]);
        }
        // Card "Instaladas" = instaladas del período por fechaInstalacion (todas las zonas; una instalada sin
        // ubigeo es anomalía pero se cuenta para no perderla).
        acc.ventasInstaladas = instaladas[Zona3.LIMA.ordinal()]
                + instaladas[Zona3.PROVINCIA.ordinal()]
                + instaladas[Zona3.SIN_UBIGEO.ordinal()];
        return new Zonas(
                zonaDe(Zona3.LIMA, acc, instaladas, regEInst, cfTotal, cfProm),
                zonaDe(Zona3.PROVINCIA, acc, instaladas, regEInst, cfTotal, cfProm),
                new ZonaSinUbigeo(acc.registradasZona[Zona3.SIN_UBIGEO.ordinal()])
        );
    }

    private Zona zonaDe(Zona3 z, Acumulador acc, long[] instaladas, long[] regEInst, BigDecimal[] cfTotal, BigDecimal[] cfProm) {
        int i = z.ordinal();
        return new Zona(acc.registradasZona[i], instaladas[i], regEInst[i], cfTotal[i], cfProm[i]);
    }

    // ── Programación actual (Q5) ──────────────────────────────────────────────────────────────────
    private ProgramacionActual construirProgramacion(List<Object[]> rows) {
        long total = 0;
        List<SubtipCount> subtips = new ArrayList<>(rows.size());
        for (Object[] r : rows) {
            long n = asLong(r[1]);
            total += n;
            subtips.add(new SubtipCount((String) r[0], n));
        }
        subtips.sort(Comparator.comparingLong(SubtipCount::cantidad).reversed());
        return new ProgramacionActual(total, subtips);
    }

    // ── Ranking (Q6) ──────────────────────────────────────────────────────────────────────────────
    private List<RankingAsesor> construirRanking(List<Object[]> rows) {
        Map<Long, RankingAcc> porAsesor = new LinkedHashMap<>();
        for (Object[] r : rows) {
            Long idAsesor = (Long) r[0];
            RankingAcc a = porAsesor.computeIfAbsent(idAsesor, k -> new RankingAcc(idAsesor, (String) r[1]));
            Zona3 z = Zona3.de((String) r[2]);
            long preventas    = asLong(r[3]);
            long registradas  = asLong(r[4]);
            long programadas  = asLong(r[5]);
            long subsanables  = asLong(r[6]);
            long rechazadas   = asLong(r[7]);
            long instaladas   = asLong(r[8]);
            long regEInst     = asLong(r[9]);
            a.preventas += preventas;
            a.registradas += registradas;
            a.programadas += programadas;
            a.subsanables += subsanables;
            a.rechazadas += rechazadas;
            a.instaladas += instaladas;
            a.registradasEInstaladas += regEInst;
            if (z == Zona3.LIMA) {
                a.preventasLima += preventas;
                a.registradasLima += registradas;
                a.programadasLima += programadas;
                a.subsanablesLima += subsanables;
                a.rechazadasLima += rechazadas;
                a.instaladasLima += instaladas;
            } else if (z == Zona3.PROVINCIA) {
                a.preventasProv += preventas;
                a.registradasProv += registradas;
                a.programadasProv += programadas;
                a.subsanablesProv += subsanables;
                a.rechazadasProv += rechazadas;
                a.instaladasProv += instaladas;
            }
        }
        List<RankingAsesor> out = new ArrayList<>(porAsesor.size());
        porAsesor.values().forEach(a -> out.add(new RankingAsesor(
                a.idAsesor, a.nombre,
                a.preventas, a.registradas, a.programadas, a.subsanables, a.rechazadas, a.instaladas,
                a.registradasEInstaladas,
                a.preventasLima, a.registradasLima, a.programadasLima, a.subsanablesLima,
                a.rechazadasLima, a.instaladasLima,
                a.preventasProv, a.registradasProv, a.programadasProv, a.subsanablesProv,
                a.rechazadasProv, a.instaladasProv)));
        out.sort(Comparator.comparingLong(RankingAsesor::preventas).reversed()
                .thenComparing(Comparator.comparingLong(RankingAsesor::instaladas).reversed()));
        return out;
    }

    private static final class RankingAcc {
        final Long idAsesor;
        final String nombre;
        long preventas, registradas, programadas, subsanables, rechazadas, instaladas, registradasEInstaladas;
        long preventasLima, registradasLima, programadasLima, subsanablesLima, rechazadasLima, instaladasLima;
        long preventasProv, registradasProv, programadasProv, subsanablesProv, rechazadasProv, instaladasProv;
        RankingAcc(Long idAsesor, String nombre) { this.idAsesor = idAsesor; this.nombre = nombre; }
    }

    private enum Zona3 {
        LIMA, PROVINCIA, SIN_UBIGEO;
        static Zona3 de(String prefijo) {
            if (prefijo == null || prefijo.isBlank()) return SIN_UBIGEO;
            return PREFIJOS_LIMA.contains(prefijo) ? LIMA : PROVINCIA;
        }
    }

    // Set.of(...) lanza NPE ante contains(null); un lead SIN INGRESAR tiene última = null.
    private static boolean esRechazo(String codigo) {
        return codigo != null && TIPIFICACIONES_RECHAZO.contains(codigo);
    }

    private static boolean esSinIngresar(String codigo) {
        return codigo == null || TIPIFICACION_SIN_INGRESAR.equals(codigo);
    }

    private static long asLong(Object o) {
        return o == null ? 0L : ((Number) o).longValue();
    }

    private static BigDecimal asBigDecimal(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal b) return b;
        return BigDecimal.valueOf(((Number) o).doubleValue());
    }
}
