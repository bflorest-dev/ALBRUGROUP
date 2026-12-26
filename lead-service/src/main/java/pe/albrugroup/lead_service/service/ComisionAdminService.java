package pe.albrugroup.lead_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.Proveedor;
import pe.albrugroup.lead_service.entity.request.PageRequest;
import pe.albrugroup.lead_service.entity.response.ComisionMensualAdminResponse;
import pe.albrugroup.lead_service.entity.response.ComisionSemanalAdminResponse;
import pe.albrugroup.lead_service.entity.response.ComisionVentaResponse;
import pe.albrugroup.lead_service.entity.response.ComisionVentaResponse.ComisionVentaAsesorResponse;
import pe.albrugroup.lead_service.entity.response.ComisionVentaResponse.ComisionVentaCorteResponse;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.ProveedorRef;
import pe.albrugroup.lead_service.entity.response.LeadPreventaInstalacionAsesorResponse;
import pe.albrugroup.lead_service.entity.response.LeadPreventaInstalacionReporteResponse;
import pe.albrugroup.lead_service.entity.response.MiComisionMensualResponse.TramoContrato;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.repository.ProveedorRepository;
import pe.albrugroup.lead_service.service.ComisionIntegracionClient.DiaCumplimiento;
import pe.albrugroup.lead_service.service.ComisionIntegracionClient.ModalidadMes;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.FaltasTardanzas;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.ResultadoMensual;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.ResultadoSemanal;

import java.text.Collator;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Comision Mensual y Comision Semanal de TODOS los asesores (tabs de admin), con el mismo calculo que "Mi
 * comision" del asesor ({@link ComisionCalculadora} + reglas de bajas compartidas). Los datos de contratos y
 * asistencia se piden en bulk por clave interna SOLO para los asesores que ya devolvio la consulta de ventas,
 * que es la que aplica el permiso y el scoping del usuario (ver controller).
 */
@Service
@RequiredArgsConstructor
public class ComisionAdminService {

    private static final Locale ES = Locale.forLanguageTag("es");

    private final ComisionVentaService comisionVentaService;
    private final LeadPreventaInstalacionService preventaInstalacionService;
    private final MetricasPeriodoGuard metricasPeriodoGuard;
    private final ProveedorRepository proveedorRepository;
    private final ComisionIntegracionClient integracion;

    // ── Mensual ──

    @Transactional(readOnly = true)
    public ComisionMensualAdminResponse mensual(LocalDate mesComisionParam, LocalDate fechaLimiteMorosidad) {
        ComisionVentaResponse win = comisionVentaService.calcularVentasPorCorte(mesComisionParam, "WIN", fechaLimiteMorosidad);
        ComisionVentaResponse claro = comisionVentaService.calcularVentasPorCorte(mesComisionParam, "CLARO", fechaLimiteMorosidad);
        YearMonth mesComision = YearMonth.from(win.mesComision());
        YearMonth mesSiguiente = mesComision.plusMonths(1);
        LocalDate hoy = OperationalDateTime.today();

        Map<Long, String> nombres = new LinkedHashMap<>();
        for (ComisionVentaCorteResponse c : concat(win.cortes(), claro.cortes())) {
            for (ComisionVentaAsesorResponse a : c.asesores()) nombres.put(a.idAsesor(), a.nombreAsesor());
        }
        Set<Long> ids = nombres.keySet();

        // Meses de asistencia de los cortes (el de cada corte WIN; el corte CLARO usa el del WIN equivalente).
        Set<YearMonth> mesesAsistencia = new LinkedHashSet<>();
        for (ComisionVentaCorteResponse c : win.cortes()) {
            mesesAsistencia.add(YearMonth.of(c.anioAsistencia(), c.mesAsistencia()));
        }
        Map<YearMonth, Map<Long, ModalidadMes>> modalidades = new HashMap<>();
        Map<YearMonth, Map<Long, FaltasTardanzas>> asistencias = new HashMap<>();
        Map<Long, ModalidadMes> contratoMesComision = Map.of();
        Map<Long, ModalidadMes> contratoMesSiguiente = Map.of();
        if (!ids.isEmpty()) {
            // Llamadas HTTP independientes (rrhh/schedule por clave interna): en paralelo, como lo hacia el front.
            // Si alguna falla, join() propaga la excepcion: nunca se calcula con datos parciales.
            Set<Long> idsFijos = Set.copyOf(ids);
            try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
                Map<YearMonth, CompletableFuture<Map<Long, ModalidadMes>>> modF = new LinkedHashMap<>();
                Map<YearMonth, CompletableFuture<Map<Long, List<DiaCumplimiento>>>> diasF = new LinkedHashMap<>();
                for (YearMonth m : mesesAsistencia) {
                    modF.put(m, CompletableFuture.supplyAsync(() -> integracion.modalidadesMes(idsFijos, m), pool));
                    diasF.put(m, CompletableFuture.supplyAsync(
                            () -> integracion.cumplimientos(idsFijos, m.atDay(1), m.atEndOfMonth()), pool));
                }
                CompletableFuture<Map<Long, ModalidadMes>> mesF =
                        CompletableFuture.supplyAsync(() -> integracion.modalidadesMes(idsFijos, mesComision), pool);
                CompletableFuture<Map<Long, ModalidadMes>> sigF =
                        CompletableFuture.supplyAsync(() -> integracion.modalidadesMes(idsFijos, mesSiguiente), pool);
                for (YearMonth m : mesesAsistencia) {
                    modalidades.put(m, esperar(modF.get(m)));
                    Map<Long, FaltasTardanzas> resumen = new HashMap<>();
                    esperar(diasF.get(m)).forEach((id, d) -> resumen.put(id, ComisionCalculadora.resumirFaltasTardanzas(d, hoy)));
                    asistencias.put(m, resumen);
                }
                contratoMesComision = esperar(mesF);
                contratoMesSiguiente = esperar(sigF);
            }
        }

        // Bajas: sin contrato el dia 1 del mes siguiente al de comision = no aparece ese mes.
        List<ComisionMensualAdminResponse.Excluido> excluidos = new ArrayList<>();
        for (Map.Entry<Long, String> e : nombres.entrySet()) {
            Long id = e.getKey();
            if (!ComisionCalculadora.excluidoPorBajaMensual(contratoMesSiguiente.get(id), mesSiguiente)) continue;
            List<ModalidadMes> fuentes = new ArrayList<>();
            fuentes.add(contratoMesComision.get(id));
            for (Map<Long, ModalidadMes> porId : modalidades.values()) fuentes.add(porId.get(id));
            excluidos.add(new ComisionMensualAdminResponse.Excluido(id, e.getValue(),
                    ComisionCalculadora.ultimoDiaConContrato(fuentes)));
        }
        excluidos.sort(Comparator.comparing(ComisionMensualAdminResponse.Excluido::fechaBaja,
                Comparator.nullsFirst(Comparator.naturalOrder())));
        Set<Long> idsExcluidos = new java.util.HashSet<>();
        excluidos.forEach(x -> idsExcluidos.add(x.idAsesor()));

        List<ComisionMensualAdminResponse.Corte> cortes = new ArrayList<>();
        for (ComisionVentaCorteResponse corteWin : win.cortes()) {
            ComisionVentaCorteResponse corteClaro = claro.cortes().stream()
                    .filter(c -> Objects.equals(c.mesCorteBase(), corteWin.mesCorteBase())
                            && Objects.equals(c.numeroCorteBase(), corteWin.numeroCorteBase()))
                    .findFirst()
                    .orElse(null);
            YearMonth mesAsistencia = YearMonth.of(corteWin.anioAsistencia(), corteWin.mesAsistencia());
            Map<Long, ModalidadMes> modMes = modalidades.getOrDefault(mesAsistencia, Map.of());
            Map<Long, FaltasTardanzas> asis = asistencias.getOrDefault(mesAsistencia, Map.of());
            cortes.add(new ComisionMensualAdminResponse.Corte(
                    corteWin.mesCorteBase(),
                    corteWin.numeroCorteBase(),
                    corteWin.etiqueta(),
                    corteWin.mesAsistencia(),
                    corteWin.anioAsistencia(),
                    filasMensual(corteWin.asesores(), "WIN", idsExcluidos, modMes, asis),
                    filasMensual(corteClaro == null ? List.of() : corteClaro.asesores(), "CLARO", idsExcluidos, modMes, asis)));
        }

        return new ComisionMensualAdminResponse(
                mesComision.atDay(1),
                cortes,
                excluidos,
                totales(cortes, ComisionMensualAdminResponse.Corte::asesoresWin),
                totales(cortes, ComisionMensualAdminResponse.Corte::asesoresClaro));
    }

    private static List<ComisionMensualAdminResponse.Asesor> filasMensual(
            List<ComisionVentaAsesorResponse> asesores, String proveedor, Set<Long> excluidos,
            Map<Long, ModalidadMes> modalidades, Map<Long, FaltasTardanzas> asistencias) {
        return asesores.stream()
                .filter(a -> !excluidos.contains(a.idAsesor()))
                .map(a -> filaMensual(a, proveedor, modalidades.get(a.idAsesor()), asistencias.get(a.idAsesor())))
                .toList();
    }

    private static ComisionMensualAdminResponse.Asesor filaMensual(ComisionVentaAsesorResponse a, String proveedor,
                                                                  ModalidadMes modMes, FaltasTardanzas asistencia) {
        int validas = ComisionCalculadora.ventasValidasMensual(proveedor, a.ventasLima(), a.ventasCorte());
        ResultadoMensual r = ComisionCalculadora.calcularMensual(a.ventasTotales(), validas, modMes, asistencia);
        return new ComisionMensualAdminResponse.Asesor(
                a.idAsesor(),
                a.nombreAsesor(),
                a.ventasTotales(),
                validas,
                r.modalidad(),
                tramosContrato(modMes),
                modMes == null ? 0 : modMes.diasMes(),
                modMes == null ? 0 : modMes.diasConContrato(),
                r.prorrateado(),
                r.cuota(),
                r.cumpleCuota(),
                r.factor(),
                ComisionCalculadora.redondear2(r.comisionBruta()),
                r.faltas(),
                r.pctDsctoFaltas(),
                r.minutosTardanza(),
                r.pctDsctoTardanzas(),
                ComisionCalculadora.redondear2(r.comisionFinal()));
    }

    private static List<ComisionMensualAdminResponse.Total> totales(
            List<ComisionMensualAdminResponse.Corte> cortes,
            java.util.function.Function<ComisionMensualAdminResponse.Corte, List<ComisionMensualAdminResponse.Asesor>> filas) {
        Map<Long, double[]> sumas = new LinkedHashMap<>();
        Map<Long, String> nombres = new HashMap<>();
        for (ComisionMensualAdminResponse.Corte c : cortes) {
            for (ComisionMensualAdminResponse.Asesor a : filas.apply(c)) {
                double[] s = sumas.computeIfAbsent(a.idAsesor(), k -> new double[2]);
                s[0] += a.comisionBruta();
                s[1] += a.comisionFinal();
                nombres.putIfAbsent(a.idAsesor(), a.nombreAsesor());
            }
        }
        return sumas.entrySet().stream()
                .map(e -> new ComisionMensualAdminResponse.Total(e.getKey(), nombres.get(e.getKey()),
                        ComisionCalculadora.redondear2(e.getValue()[0]), ComisionCalculadora.redondear2(e.getValue()[1])))
                .sorted(Comparator.comparingDouble(ComisionMensualAdminResponse.Total::comisionFinal).reversed())
                .toList();
    }

    // ── Semanal ──

    @Transactional(readOnly = true)
    public ComisionSemanalAdminResponse semanal(LocalDate fecha, Long idProveedor) {
        Proveedor proveedor = proveedorRepository.findById(idProveedor)
                .orElseThrow(() -> new BadRequestException("Proveedor no encontrado"));
        String nombre = proveedor.getNombre() == null ? "" : proveedor.getNombre().trim().toUpperCase(ES);
        DayOfWeek inicioRegla = switch (nombre) {
            case "WIN" -> DayOfWeek.SATURDAY;
            case "CLARO" -> DayOfWeek.FRIDAY;
            default -> throw new BadRequestException("El proveedor " + proveedor.getNombre() + " no tiene Comision Semanal");
        };
        LocalDate hoy = OperationalDateTime.today();
        LocalDate referencia = fecha == null ? hoy : fecha;
        LocalDate inicio = referencia.minusDays((referencia.getDayOfWeek().getValue() - inicioRegla.getValue() + 7) % 7);
        if (inicio.isAfter(hoy)) {
            throw new BadRequestException("No puedes consultar una semana futura");
        }
        LocalDate fin = inicio.plusDays(ComisionCalculadora.DIAS_SEMANA - 1);
        LocalDate diaSiguiente = fin.plusDays(1);

        // Mismo filtro, permiso y scoping que GET /venta/preventa-instalacion (guard de periodo + proveedor visible).
        MetricasPeriodoGuard.Rango rango = metricasPeriodoGuard.protegerRango(inicio, fin);
        LeadPreventaInstalacionReporteResponse reporte = preventaInstalacionService.listar(
                rango.desde(), rango.hasta(), rango.desde(), rango.hasta(), idProveedor, null,
                null, false, true, null,
                PageRequest.builder().pageNumber(0).pageSize(1).sortBy("fechaPreventa").direction("desc").build());
        List<LeadPreventaInstalacionAsesorResponse> porAsesor = reporte.getPorAsesor();

        List<Long> ids = porAsesor.stream().map(LeadPreventaInstalacionAsesorResponse::getIdAsesor)
                .filter(Objects::nonNull).toList();
        Map<YearMonth, Map<Long, ModalidadMes>> modalidades = new HashMap<>();
        if (!ids.isEmpty()) {
            for (YearMonth m : new LinkedHashSet<>(List.of(YearMonth.from(inicio), YearMonth.from(fin), YearMonth.from(diaSiguiente)))) {
                modalidades.put(m, integracion.modalidadesMes(ids, m));
            }
        }

        Collator collator = Collator.getInstance(ES);
        List<ComisionSemanalAdminResponse.Asesor> asesores = new ArrayList<>();
        List<ComisionSemanalAdminResponse.Excluido> excluidos = new ArrayList<>();
        int ventasSinAsesor = 0;
        for (LeadPreventaInstalacionAsesorResponse a : porAsesor) {
            if (a.getIdAsesor() == null) {
                ventasSinAsesor += (int) a.getCumplenMismaSemana();
                continue;
            }
            Map<YearMonth, ModalidadMes> delAsesor = new TreeMap<>();
            modalidades.forEach((m, porId) -> delAsesor.put(m, porId.get(a.getIdAsesor())));
            Map<LocalDate, String> modalidadPorDia = ComisionCalculadora.modalidadPorDia(delAsesor, inicio, diaSiguiente);
            String nombreAsesor = a.getNombreAsesor() == null ? "—" : a.getNombreAsesor();
            if (ComisionCalculadora.excluidoPorBajaSemanal(modalidadPorDia, fin)) {
                excluidos.add(new ComisionSemanalAdminResponse.Excluido(a.getIdAsesor(), nombreAsesor,
                        ComisionCalculadora.fechaBajaSemanal(modalidadPorDia)));
                continue;
            }
            if (a.getCumplenMismaSemana() <= 0) continue;
            ResultadoSemanal r = ComisionCalculadora.calcularSemanal(
                    (int) a.getCumplenMismaSemana(), inicio, fin, modalidadPorDia);
            asesores.add(new ComisionSemanalAdminResponse.Asesor(
                    a.getIdAsesor(),
                    nombreAsesor,
                    r.ventas(),
                    r.tramos().stream().map(t -> new TramoContrato(t.modalidad(), t.desde(), t.hasta(), t.dias())).toList(),
                    r.diasConContrato(),
                    r.prorrateado(),
                    r.cuota(),
                    r.cumpleCuota(),
                    r.pago()));
        }
        asesores.sort(Comparator.comparingInt(ComisionSemanalAdminResponse.Asesor::pago).reversed()
                .thenComparing(Comparator.comparingInt(ComisionSemanalAdminResponse.Asesor::ventas).reversed())
                .thenComparing(ComisionSemanalAdminResponse.Asesor::nombreAsesor, collator));

        return new ComisionSemanalAdminResponse(
                new ProveedorRef(proveedor.getId(), proveedor.getNombre()),
                inicio,
                fin,
                !hoy.isAfter(fin),
                new TreeMap<>(ComisionCalculadora.CUOTA_SEMANAL),
                ComisionCalculadora.PAGO_POR_VENTA_SEMANAL,
                asesores,
                excluidos,
                ventasSinAsesor,
                asesores.stream().mapToInt(ComisionSemanalAdminResponse.Asesor::ventas).sum(),
                asesores.stream().mapToInt(ComisionSemanalAdminResponse.Asesor::pago).sum(),
                (int) asesores.stream().filter(ComisionSemanalAdminResponse.Asesor::cumpleCuota).count());
    }

    // ── Helpers ──

    /** join() que relanza la causa original (p. ej. el error HTTP de rrhh/schedule) en vez de CompletionException. */
    private static <T> T esperar(CompletableFuture<T> f) {
        try {
            return f.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException re) throw re;
            throw e;
        }
    }

    private static List<TramoContrato> tramosContrato(ModalidadMes modMes) {
        if (modMes == null || modMes.tramos() == null) return List.of();
        return modMes.tramos().stream()
                .map(t -> new TramoContrato(t.modalidad(), t.desde(), t.hasta(), t.dias()))
                .toList();
    }

    private static <T> List<T> concat(List<T> a, List<T> b) {
        List<T> r = new ArrayList<>(a);
        r.addAll(b);
        return r;
    }
}
