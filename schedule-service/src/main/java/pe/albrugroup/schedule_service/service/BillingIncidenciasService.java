package pe.albrugroup.schedule_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.schedule_service.entity.Asistencia;
import pe.albrugroup.schedule_service.entity.AsistenciaTramo;
import pe.albrugroup.schedule_service.entity.DiaNoLaborable;
import pe.albrugroup.schedule_service.entity.ExcepcionHorario;
import pe.albrugroup.schedule_service.entity.enums.AlcanceDiaNoLaborable;
import pe.albrugroup.schedule_service.entity.enums.TipoExcepcionHorario;
import pe.albrugroup.schedule_service.entity.response.asistencia.BillingEmpleadoIncidenciasResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.BillingIncidenciaDiaResponse;
import pe.albrugroup.schedule_service.entity.request.asistencia.ConsultaCumplimientoRequest;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleDiaResponse;
import pe.albrugroup.schedule_service.usecase.IAsistencia;
import pe.albrugroup.schedule_service.repository.AsistenciaRepository;
import pe.albrugroup.schedule_service.repository.AsistenciaTramoRepository;
import pe.albrugroup.schedule_service.repository.DiaNoLaborableRepository;
import pe.albrugroup.schedule_service.repository.ExcepcionHorarioRepository;
import pe.albrugroup.schedule_service.repository.HorarioRepository;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BillingIncidenciasService {

    private final AsistenciaRepository asistenciaRepository;
    private final AsistenciaTramoRepository asistenciaTramoRepository;
    private final ParametroAsistenciaResolver parametroResolver;
    private final DiaNoLaborableRepository diaNoLaborableRepository;
    private final ExcepcionHorarioRepository excepcionHorarioRepository;
    private final HorarioRepository horarioRepository;
    private final JornadaEfectivaResolver jornadaResolver;
    /** Detalle diario del expediente: fuente unica de objetivo / marcacionales / operativas (rework 70). */
    private final IAsistencia asistenciaService;

    @Transactional(readOnly = true)
    public List<BillingEmpleadoIncidenciasResponse> obtenerIncidencias(Integer anio, Integer mes, List<Long> empleados) {
        YearMonth periodo = YearMonth.of(anio, mes);
        LocalDate desde = periodo.atDay(1);
        LocalDate hasta = periodo.atEndOfMonth();

        List<Asistencia> asistencias = asistenciaRepository.findByIdEmpleadoInAndFechaBetweenOrderByIdEmpleadoAscFechaAsc(
                empleados, desde, hasta);
        int tolerancia = parametroResolver.resolve(List.of()).toleranciaTardanzaMin();

        // Tramos archivados (dias partidos) en una sola query, para sumar presencia por marcaciones.
        List<Long> asistenciaIds = asistencias.stream().map(Asistencia::getId).toList();
        Map<Long, List<AsistenciaTramo>> tramosPorAsistencia = asistenciaIds.isEmpty()
                ? Map.of()
                : asistenciaTramoRepository.findByAsistenciaIdInOrderByAsistenciaIdAscIdAsc(asistenciaIds).stream()
                        .collect(Collectors.groupingBy(t -> t.getAsistencia().getId()));

        Map<Long, List<BillingIncidenciaDiaResponse>> porEmpleado = asistencias.stream()
                .collect(Collectors.groupingBy(
                        Asistencia::getIdEmpleado,
                        Collectors.mapping(
                                a -> toIncidencia(a, tolerancia, tramosPorAsistencia.getOrDefault(a.getId(), List.of())),
                                Collectors.toCollection(ArrayList::new))
                ));

        // Faltas de dias laborables efectivos SIN fila de asistencia. El resumen mensual ya las cuenta
        // (dia laborable + sin registro -> falta), pero el map de arriba solo recorre filas existentes:
        // sin esto, una ausencia que nunca se marco no llega a billing y la planilla subcuenta faltas
        // (sobrepago). Se usa la MISMA definicion de laborable que el resumen (JornadaEfectivaResolver):
        // excluye descansos, feriados, permisos, vacaciones, descanso medico y dias libres puntuales.
        Map<Long, Set<LocalDate>> fechasConFila = asistencias.stream()
                .collect(Collectors.groupingBy(
                        Asistencia::getIdEmpleado,
                        Collectors.mapping(Asistencia::getFecha, Collectors.toSet())));
        for (Long idEmpleado : empleados) {
            Set<LocalDate> conFila = fechasConFila.getOrDefault(idEmpleado, Set.of());
            List<BillingIncidenciaDiaResponse> incidencias =
                    porEmpleado.computeIfAbsent(idEmpleado, k -> new ArrayList<>());
            for (LocalDate fecha = desde; !fecha.isAfter(hasta); fecha = fecha.plusDays(1)) {
                if (conFila.contains(fecha)) {
                    continue;
                }
                boolean laborable = jornadaResolver.resolverSiExiste(idEmpleado, fecha)
                        .map(jornada -> Boolean.TRUE.equals(jornada.getLaborableBase()))
                        .orElse(false);
                if (laborable) {
                    incidencias.add(new BillingIncidenciaDiaResponse(fecha, true, false, false, 0, 0, 0, 0,
                            null, null, null, null));
                }
            }
        }

        agregarHorasDelExpediente(empleados, desde, hasta, porEmpleado);
        porEmpleado.values().forEach(lista -> lista.sort(Comparator.comparing(BillingIncidenciaDiaResponse::fecha)));

        Map<Long, List<LocalDate>> diasLibresPorEmpleado = calcularDiasLibres(empleados, asistencias, desde, hasta);

        return empleados.stream()
                .map(idEmpleado -> new BillingEmpleadoIncidenciasResponse(
                        idEmpleado,
                        porEmpleado.getOrDefault(idEmpleado, List.of()),
                        diasLibresPorEmpleado.getOrDefault(idEmpleado, List.of())
                ))
                .toList();
    }

    private Map<Long, List<LocalDate>> calcularDiasLibres(
            List<Long> empleados,
            List<Asistencia> asistencias,
            LocalDate desde,
            LocalDate hasta
    ) {
        // DiaNoLaborable del período (una sola query)
        List<DiaNoLaborable> diasNoLab = diaNoLaborableRepository.findByFechaBetween(desde, hasta);
        Map<LocalDate, List<DiaNoLaborable>> diasNoLabPorFecha = diasNoLab.stream()
                .collect(Collectors.groupingBy(DiaNoLaborable::getFecha));

        // Horarios por empleado: desde asistencias + consulta para los que no tienen registro
        Map<Long, Set<Long>> horariosPorEmpleado = asistencias.stream()
                .collect(Collectors.groupingBy(
                        Asistencia::getIdEmpleado,
                        Collectors.mapping(Asistencia::getIdHorario, Collectors.toSet())
                ));
        for (Long idEmpleado : empleados) {
            if (!horariosPorEmpleado.containsKey(idEmpleado)) {
                horarioRepository.findHorarioVigente(idEmpleado, desde)
                        .ifPresent(h -> horariosPorEmpleado.computeIfAbsent(idEmpleado, k -> new HashSet<>()).add(h.getId()));
            }
        }

        // ExcepcionHorario DIA_LIBRE para todos los horarios (una sola query)
        List<Long> todosHorarioIds = horariosPorEmpleado.values().stream()
                .flatMap(Set::stream).distinct().toList();
        Map<Long, Set<LocalDate>> diaLibrePorHorario = todosHorarioIds.isEmpty()
                ? Map.of()
                : excepcionHorarioRepository.findByHorarioIdInAndFechaBetween(todosHorarioIds, desde, hasta).stream()
                        .filter(e -> e.getTipo() == TipoExcepcionHorario.DIA_LIBRE)
                        .collect(Collectors.groupingBy(
                                e -> e.getHorario().getId(),
                                Collectors.mapping(ExcepcionHorario::getFecha, Collectors.toSet())
                        ));

        // Resolver días libres por empleado
        Map<Long, List<LocalDate>> result = new HashMap<>();
        for (Long idEmpleado : empleados) {
            // TreeSet mantiene orden y elimina duplicados
            Set<LocalDate> libres = new TreeSet<>();

            // DiaNoLaborable: EMPLEADO > GLOBAL (misma precedencia que JornadaEfectivaResolver)
            for (Map.Entry<LocalDate, List<DiaNoLaborable>> entry : diasNoLabPorFecha.entrySet()) {
                DiaNoLaborable override = resolverDiaNoLaborable(entry.getValue(), idEmpleado);
                if (override != null && Boolean.FALSE.equals(override.getLaborable())) {
                    libres.add(entry.getKey());
                }
            }

            // ExcepcionHorario DIA_LIBRE
            for (Long hId : horariosPorEmpleado.getOrDefault(idEmpleado, Set.of())) {
                libres.addAll(diaLibrePorHorario.getOrDefault(hId, Set.of()));
            }

            result.put(idEmpleado, new ArrayList<>(libres));
        }
        return result;
    }

    private DiaNoLaborable resolverDiaNoLaborable(List<DiaNoLaborable> dias, Long idEmpleado) {
        return dias.stream()
                .filter(d -> d.getAlcance() == AlcanceDiaNoLaborable.EMPLEADO && idEmpleado.equals(d.getRefId()))
                .findFirst()
                .orElseGet(() -> dias.stream()
                        .filter(d -> d.getAlcance() == AlcanceDiaNoLaborable.GLOBAL)
                        .findFirst()
                        .orElse(null));
    }

    /**
     * Rework 70: completa cada incidencia con las horas del dia tal como las ve el expediente (drawer de
     * Personal), y agrega los dias con objetivo que no traian fila (p. ej. PERMISO: no es falta pero sus
     * horas siguen debiendose, asi que su objetivo cuenta). No cambia falta/tardanza de ningun dia.
     */
    private void agregarHorasDelExpediente(List<Long> empleados, LocalDate desde, LocalDate hasta,
                                           Map<Long, List<BillingIncidenciaDiaResponse>> porEmpleado) {
        if (empleados.isEmpty()) {
            return;
        }
        Map<Long, List<CumplimientoDetalleDiaResponse>> detalle = asistenciaService
                .getCumplimientoDetalle(ConsultaCumplimientoRequest.builder()
                        .empleadoIds(empleados).desde(desde).hasta(hasta).build())
                .getEmpleados().stream()
                .collect(Collectors.toMap(e -> e.getIdEmpleado(), e -> e.getDias(), (a, b) -> a));
        for (Long idEmpleado : empleados) {
            List<BillingIncidenciaDiaResponse> incidencias = porEmpleado.computeIfAbsent(idEmpleado, k -> new ArrayList<>());
            Map<LocalDate, Integer> indicePorFecha = new HashMap<>();
            for (int i = 0; i < incidencias.size(); i++) {
                indicePorFecha.put(incidencias.get(i).fecha(), i);
            }
            for (CumplimientoDetalleDiaResponse dia : detalle.getOrDefault(idEmpleado, List.of())) {
                int objetivo = nvl(dia.getMinutosObjetivoDia());
                // Cierre forzado = falta: no aporta horas (su objetivo se excluye del deficit en billing).
                boolean forzado = Boolean.TRUE.equals(dia.getSalidaForzada());
                int marcacionales = forzado ? 0 : Math.max(nvl(dia.getMinutosTrabajadosMarcacion()), 0);
                int operativos = forzado ? 0 : Math.max(nvl(dia.getMinutosTrabajados()), 0);
                Integer indice = indicePorFecha.get(dia.getFecha());
                if (indice != null) {
                    incidencias.set(indice, incidencias.get(indice).conHoras(objetivo, marcacionales, operativos, dia.getLaborable()));
                } else if (objetivo > 0 || marcacionales > 0 || operativos > 0) {
                    incidencias.add(new BillingIncidenciaDiaResponse(dia.getFecha(), false, false, false, 0, 0, 0, 0,
                            objetivo, marcacionales, operativos, dia.getLaborable()));
                }
            }
        }
    }

    private BillingIncidenciaDiaResponse toIncidencia(Asistencia asistencia, int tolerancia, List<AsistenciaTramo> tramosArchivados) {
        // Rework 70 (decision del usuario): un dia con cierre forzado (salida sin marca real) es FALTA,
        // igual que en el expediente. Antes contaba como trabajado completo.
        boolean cierreForzado = Boolean.TRUE.equals(asistencia.getSalidaForzada());
        boolean falta = asistencia.getMinutosObjetivoDia() != null
                && asistencia.getMinutosObjetivoDia() > 0
                && (asistencia.getFechaHoraIngreso() == null || cierreForzado);
        if (cierreForzado) {
            return new BillingIncidenciaDiaResponse(asistencia.getFecha(), falta, false, false, 0,
                    nvl(asistencia.getMinutosExtra()), 0, 0, null, null, null, null);
        }
        // Minutos crudos de retraso (sin tolerancia). La tardanza DESCONTABLE aplica la tolerancia;
        // el ingreso tarde del bono es el hecho crudo (cualquier minuto > 0).
        // Umbral de tardanza: ingreso >= tolerancia (p.ej. >= 5 min). NO es > tolerancia: un ingreso
        // de exactamente la tolerancia YA es tardanza descontable (el tramo 5-9 de la matriz empieza en 5).
        // Se mide contra el INGRESO BASE del dia (el mas temprano), no el tramo activo: en dias con
        // tramo "Extra" por la tarde, el fecha_hora_ingreso de la asistencia es el de la tarde y daria
        // una tardanza falsa de varias horas.
        int minutosTardeBruto = calcularMinutosTardeBruto(asistencia, tramosArchivados);
        int minutosTarde = minutosTardeBruto >= tolerancia ? minutosTardeBruto : 0;
        boolean ingresoTarde = minutosTardeBruto > 0;
        // Presencia bruta por marcaciones (ingreso->salida, incluye almuerzo). El bono de puntualidad
        // la compara contra el objetivo: el almuerzo es tiempo valido, no descuenta.
        int minutosJornada = PresenciaMarcacion.bruta(asistencia, tramosArchivados);
        return new BillingIncidenciaDiaResponse(
                asistencia.getFecha(),
                falta,
                minutosTarde > 0,
                ingresoTarde,
                minutosTarde,
                nvl(asistencia.getMinutosExtra()),
                nvl(asistencia.getMinutosTrabajados()),
                minutosJornada,
                null, null, null, null
        );
    }

    private int calcularMinutosTardeBruto(Asistencia asistencia, List<AsistenciaTramo> tramosArchivados) {
        LocalDateTime ingresoBase = ingresoBaseDelDia(asistencia, tramosArchivados);
        if (asistencia.getEntradaProgramada() == null || ingresoBase == null) {
            return 0;
        }
        long minutos = Duration.between(
                asistencia.getFecha().atTime(asistencia.getEntradaProgramada()),
                ingresoBase
        ).toMinutes();
        return (int) Math.max(minutos, 0);
    }

    /**
     * Ingreso base del dia: la marca de ingreso mas temprana entre la asistencia (tramo activo) y sus
     * tramos archivados. La tardanza se mide contra el PRIMER ingreso real, que corresponde a la entrada
     * programada de la manana; el tramo "Extra" de la tarde no debe contar como tardanza.
     */
    private LocalDateTime ingresoBaseDelDia(Asistencia asistencia, List<AsistenciaTramo> tramosArchivados) {
        LocalDateTime base = asistencia.getFechaHoraIngreso();
        if (tramosArchivados != null) {
            for (AsistenciaTramo tramo : tramosArchivados) {
                LocalDateTime ingreso = tramo.getFechaHoraIngreso();
                if (ingreso != null && (base == null || ingreso.isBefore(base))) {
                    base = ingreso;
                }
            }
        }
        return base;
    }

    private int nvl(Integer value) {
        return value == null ? 0 : value;
    }
}
