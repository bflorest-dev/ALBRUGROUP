package pe.albrugroup.schedule_service.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.FlushMode;
import org.hibernate.Session;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.schedule_service.configuration.OperationalDateTime;
import pe.albrugroup.schedule_service.entity.AjusteJornada;
import pe.albrugroup.schedule_service.entity.Asistencia;
import pe.albrugroup.schedule_service.entity.Horario;
import pe.albrugroup.schedule_service.entity.ResumenAsistenciaMensual;
import pe.albrugroup.schedule_service.entity.enums.Dia;
import pe.albrugroup.schedule_service.entity.enums.EstadoAjusteJornada;
import pe.albrugroup.schedule_service.entity.enums.EstadoDia;
import pe.albrugroup.schedule_service.entity.enums.RazonAjuste;
import pe.albrugroup.schedule_service.entity.request.asistencia.ConsultaCumplimientoRequest;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleDiaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.ResumenMensualResponse;
import pe.albrugroup.schedule_service.exception.BadRequestException;
import pe.albrugroup.schedule_service.repository.AjusteJornadaRepository;
import pe.albrugroup.schedule_service.repository.AsistenciaRepository;
import pe.albrugroup.schedule_service.repository.HorarioRepository;
import pe.albrugroup.schedule_service.repository.ResumenAsistenciaMensualRepository;
import pe.albrugroup.schedule_service.usecase.IAsistencia;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Cierre / reporte mensual (Fase 3.4.a). Materializa perezosamente el {@link ResumenAsistenciaMensual}
 * de un mes PASADO al primer acceso (cierre automatico a fin de mes) y lo devuelve inmutable; el mes en
 * curso/futuro no tiene resumen final (se consulta en vivo por {@code /asistencia/mes}). Los hechos se
 * DERIVAN de los dias (Fork 4: el status del dia no es columna). Sin dinero: el ms de calculo aplica
 * tarifas/descuentos sobre este snapshot (hand-off por API, no DB compartida).
 */
@Service
@RequiredArgsConstructor
public class ResumenMensualService {

    private final ResumenAsistenciaMensualRepository resumenRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final AjusteJornadaRepository ajusteRepository;
    private final HorarioRepository horarioRepository;
    private final JornadaEfectivaResolver jornadaResolver;
    private final ObjectMapper objectMapper;
    /**
     * Detalle diario del expediente (el mismo del drawer de Personal). Perezoso: AsistenciaService
     * depende de MarcacionService, que depende de este servicio.
     */
    private final ObjectProvider<IAsistencia> asistenciaProvider;
    private final EntityManager entityManager;

    /**
     * Resumen cerrado de (empleado, anio, mes). Mes en curso/futuro -> excepcion. Mes pasado con
     * snapshot -> lo devuelve; sin snapshot -> calcula, persiste (cierre perezoso) y devuelve.
     */
    @Transactional
    public ResumenMensualResponse obtener(Long idEmpleado, int anio, int mes) {
        YearMonth periodo = YearMonth.of(anio, mes);
        if (!periodo.isBefore(OperationalDateTime.currentMonth())) {
            throw new BadRequestException(
                    "El mes en curso o futuro no tiene resumen final; consulta el mes en vivo en /asistencia/mes");
        }
        return toResponse(resumenRepository.findByIdEmpleadoAndAnioAndMes(idEmpleado, anio, mes)
                .orElseGet(() -> materializar(idEmpleado, periodo)));
    }

    /**
     * Reabre y recalcula el resumen de un mes cerrado (correccion, caso raro): borra el snapshot y lo
     * recomputa desde los hechos. El snapshot es materializado, no legalmente inmutable.
     */
    @Transactional
    public ResumenMensualResponse recalcular(Long idEmpleado, int anio, int mes) {
        YearMonth periodo = YearMonth.of(anio, mes);
        if (!periodo.isBefore(OperationalDateTime.currentMonth())) {
            throw new BadRequestException("Solo se puede recalcular un mes ya cerrado (pasado)");
        }
        resumenRepository.deleteByIdEmpleadoAndAnioAndMes(idEmpleado, anio, mes);
        resumenRepository.flush();
        return toResponse(materializar(idEmpleado, periodo));
    }

    /**
     * Recalcula el snapshot únicamente cuando una corrección afecta un mes ya cerrado. El mes en curso
     * no materializa resumen mensual: sus consumidores consultan el cálculo en vivo.
     */
    @Transactional
    public void recalcularSiCorresponde(Long idEmpleado, LocalDate fecha) {
        YearMonth periodo = YearMonth.from(fecha);
        if (periodo.isBefore(OperationalDateTime.currentMonth())) {
            recalcular(idEmpleado, periodo.getYear(), periodo.getMonthValue());
        }
    }

    private ResumenAsistenciaMensual materializar(Long idEmpleado, YearMonth periodo) {
        return materializar(idEmpleado, periodo, detalleDiario(List.of(idEmpleado), periodo));
    }

    private ResumenAsistenciaMensual materializar(Long idEmpleado, YearMonth periodo,
                                                  Map<Long, Map<LocalDate, CumplimientoDetalleDiaResponse>> detalle) {
        ResumenAsistenciaMensual calculado = calcular(idEmpleado, periodo, detalle.getOrDefault(idEmpleado, Map.of()));
        try {
            return resumenRepository.saveAndFlush(calculado);
        } catch (DataIntegrityViolationException carreraDeCierre) {
            // Otro acceso concurrente ya lo cerro (uk_resumen_mensual): reusar el suyo.
            return resumenRepository.findByIdEmpleadoAndAnioAndMes(
                            idEmpleado, periodo.getYear(), periodo.getMonthValue())
                    .orElseThrow(() -> carreraDeCierre);
        }
    }

    /**
     * Resumen bulk para el reporte de asistencia mensual (grilla). Mes pasado: lee/materializa
     * el snapshot persistido. Mes actual: calcula en vivo sin persistir.
     */
    @Transactional
    public List<ResumenMensualResponse> obtenerBulk(List<Long> idEmpleados, int anio, int mes) {
        YearMonth periodo = YearMonth.of(anio, mes);
        boolean mesPasado = periodo.isBefore(OperationalDateTime.currentMonth());

        if (!mesPasado) {
            Map<Long, Map<LocalDate, CumplimientoDetalleDiaResponse>> detalle = detalleDiario(idEmpleados, periodo);
            return idEmpleados.stream()
                    .map(id -> toResponse(calcular(id, periodo, detalle.getOrDefault(id, Map.of()))))
                    .toList();
        }
        Map<Long, ResumenAsistenciaMensual> existentes = resumenRepository
                .findByIdEmpleadoInAndAnioAndMes(idEmpleados, anio, mes).stream()
                .collect(Collectors.toMap(ResumenAsistenciaMensual::getIdEmpleado, r -> r, (a, b) -> a));
        List<Long> faltantes = idEmpleados.stream().filter(id -> !existentes.containsKey(id)).distinct().toList();
        // Un solo detalle diario para todos los faltantes: llamarlo por empleado dentro de la misma
        // transaccion hace crecer el contexto de persistencia y el costo se vuelve cuadratico.
        Map<Long, Map<LocalDate, CumplimientoDetalleDiaResponse>> detalle = faltantes.isEmpty()
                ? Map.of() : detalleDiario(faltantes, periodo);
        return idEmpleados.stream()
                .map(id -> toResponse(existentes.computeIfAbsent(id, k -> materializar(k, periodo, detalle))))
                .toList();
    }

    /**
     * Recalcula en bulk (borra snapshots existentes y recomputa). Solo meses pasados.
     */
    @Transactional
    public List<ResumenMensualResponse> recalcularBulk(List<Long> idEmpleados, int anio, int mes) {
        YearMonth periodo = YearMonth.of(anio, mes);
        if (!periodo.isBefore(OperationalDateTime.currentMonth())) {
            throw new BadRequestException("Solo se puede recalcular un mes ya cerrado (pasado)");
        }
        resumenRepository.deleteByIdEmpleadoInAndAnioAndMes(idEmpleados, anio, mes);
        resumenRepository.flush();
        Map<Long, Map<LocalDate, CumplimientoDetalleDiaResponse>> detalle = detalleDiario(idEmpleados, periodo);
        return idEmpleados.stream()
                .map(id -> toResponse(materializar(id, periodo, detalle)))
                .toList();
    }

    /**
     * Detalle diario del expediente (el mismo del drawer de Personal), por empleado y fecha. Falta,
     * tardanza, minutos de tardanza, laborable y objetivo del resumen salen de aqui: asi el cierre
     * mensual no diverge de lo que RRHH ve dia por dia.
     */
    private Map<Long, Map<LocalDate, CumplimientoDetalleDiaResponse>> detalleDiario(List<Long> idEmpleados, YearMonth periodo) {
        // El detalle carga miles de entidades. Dentro de esta transaccion de escritura Hibernate haria
        // dirty-check de todo el contexto antes de cada consulta (costo cuadratico: 10 s -> 70 s+).
        // Se lee en la MISMA transaccion (debe ver cambios aun no confirmados, p. ej. el dia no laborable
        // recien declarado) pero sin auto-flush y en solo lectura, como el endpoint de metricas.
        Session session = entityManager.unwrap(Session.class);
        session.flush();
        FlushMode flushPrevio = session.getHibernateFlushMode();
        boolean readOnlyPrevio = session.isDefaultReadOnly();
        session.setHibernateFlushMode(FlushMode.MANUAL);
        session.setDefaultReadOnly(true);
        try {
            return cargarDetalleDiario(idEmpleados, periodo);
        } finally {
            session.setDefaultReadOnly(readOnlyPrevio);
            session.setHibernateFlushMode(flushPrevio);
        }
    }

    private Map<Long, Map<LocalDate, CumplimientoDetalleDiaResponse>> cargarDetalleDiario(List<Long> idEmpleados, YearMonth periodo) {
        return asistenciaProvider.getObject()
                .getCumplimientoDetalle(ConsultaCumplimientoRequest.builder()
                        .empleadoIds(idEmpleados).desde(periodo.atDay(1)).hasta(periodo.atEndOfMonth()).build())
                .getEmpleados().stream()
                .collect(Collectors.toMap(e -> e.getIdEmpleado(),
                        e -> e.getDias().stream().collect(Collectors.toMap(
                                CumplimientoDetalleDiaResponse::getFecha, d -> d, (a, b) -> a)),
                        (a, b) -> a));
    }

    private ResumenAsistenciaMensual calcular(Long idEmpleado, YearMonth periodo,
                                              Map<LocalDate, CumplimientoDetalleDiaResponse> detallePorFecha) {
        LocalDate desde = periodo.atDay(1);
        LocalDate hasta = periodo.atEndOfMonth();

        Map<LocalDate, Asistencia> asistenciasPorFecha = asistenciaRepository
                .findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(idEmpleado, desde, hasta).stream()
                .collect(Collectors.toMap(Asistencia::getFecha, a -> a, (a, b) -> a));
        Map<LocalDate, List<AjusteJornada>> ajustesPorFecha = ajusteRepository
                .findByIdEmpleadoAndFechaOperativaBetweenAndEstado(
                        idEmpleado, desde, hasta, EstadoAjusteJornada.ACTIVO).stream()
                .collect(Collectors.groupingBy(AjusteJornada::getFechaOperativa));
        LocalDate hoy = OperationalDateTime.today();
        int diasLaborables = 0, diasPresente = 0, diasTardanza = 0, diasCompensable = 0, diasJustificada = 0, diasFalta = 0;
        int minutosObjetivo = 0, minutosTrabajados = 0, minutosExtra = 0, sumaBalance = 0, sumaCompensados = 0, sumaMinutosTardanza = 0;
        List<String> estados = new ArrayList<>(hasta.getDayOfMonth());

        for (LocalDate fecha = desde; !fecha.isAfter(hasta); fecha = fecha.plusDays(1)) {
            CumplimientoDetalleDiaResponse dia = detallePorFecha.get(fecha);
            boolean laborable = dia != null && Boolean.TRUE.equals(dia.getLaborable());
            // Objetivo (concepto 1) se acumula SIEMPRE (0 para liberados; horas de modalidad para
            // laborables Y permisos/descansos secundarios), antes del gate de laborable.
            minutosObjetivo += dia != null ? safe(dia.getMinutosObjetivoDia()) : 0;
            if (!laborable) {
                boolean tieneHorario = jornadaResolver.resolverSiExiste(idEmpleado, fecha).isPresent();
                estados.add(tieneHorario ? "NL" : null);
                continue;
            }
            diasLaborables++;
            if (fecha.isAfter(hoy)) {
                estados.add("ND");
                continue;
            }
            Asistencia asistencia = asistenciasPorFecha.get(fecha);

            // Mismo orden que MetricasAsistenciaResponse.desdeDias: cierre forzado = falta; sin
            // entrada = falta (salvo hoy, que aun esta en curso).
            if (Boolean.TRUE.equals(dia.getSalidaForzada())
                    || asistencia == null || dia.getHoraEntradaAsistencia() == null) {
                if (fecha.isBefore(hoy) || Boolean.TRUE.equals(dia.getSalidaForzada())) {
                    diasFalta++;
                    estados.add("F");
                } else {
                    estados.add("ND");
                }
                continue;
            }
            minutosTrabajados += safe(asistencia.getMinutosTrabajados());
            minutosExtra += safe(asistencia.getMinutosExtra());
            sumaCompensados += safe(asistencia.getMinutosCompensados());
            sumaBalance += safe(asistencia.getMinutosBalance());

            EstadoDia estadoDia = clasificar(asistencia, ajustesPorFecha.get(fecha), dia);
            switch (estadoDia) {
                case PRESENTE -> diasPresente++;
                case TARDANZA -> diasTardanza++;
                case TARDANZA_COMPENSABLE -> { diasTardanza++; diasCompensable++; }
                case TARDANZA_JUSTIFICADA -> { diasTardanza++; diasJustificada++; }
                case FALTA, NO_LABORABLE -> { /* no alcanzable aqui */ }
            }
            if (estadoDia != EstadoDia.PRESENTE) {
                sumaMinutosTardanza += safe(dia.getMinutosTardanzaDia());
            }
            estados.add(estadoDia.name().charAt(0) == 'T' && estadoDia != EstadoDia.TARDANZA
                    ? (estadoDia == EstadoDia.TARDANZA_COMPENSABLE ? "TC" : "TJ")
                    : estadoDia.name().substring(0, 1));
        }

        int deficitBruto = -sumaBalance;
        int minutosCompensados = Math.min(sumaCompensados, deficitBruto);
        int balanceFinal = Math.min(sumaBalance + minutosCompensados, 0);

        return ResumenAsistenciaMensual.builder()
                .idEmpleado(idEmpleado)
                .anio(periodo.getYear())
                .mes(periodo.getMonthValue())
                .fechaCierre(OperationalDateTime.now())
                .cerradoPor(null)
                .diasLaborables(diasLaborables)
                .diasPresente(diasPresente)
                .diasTardanza(diasTardanza)
                .diasTardanzaCompensable(diasCompensable)
                .diasTardanzaJustificada(diasJustificada)
                .diasFalta(diasFalta)
                .minutosObjetivo(minutosObjetivo)
                .minutosTrabajados(minutosTrabajados)
                .balanceFinal(balanceFinal)
                .minutosExtra(minutosExtra)
                .minutosCompensados(minutosCompensados)
                .cantidadTardanzas(diasTardanza)
                .minutosTardanza(sumaMinutosTardanza)
                .estadosDiarios(serializarEstados(estados))
                .build();
    }

    private String serializarEstados(List<String> estados) {
        try {
            return objectMapper.writeValueAsString(estados);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Error serializando estadosDiarios", e);
        }
    }

    private List<String> deserializarEstados(String json) {
        if (json == null) return List.of();
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    /**
     * Status del dia para un dia trabajado (ya se descarto NO_LABORABLE y FALTA). El corrimiento manda
     * sobre la marca: un dia con ajuste de corrimiento es COMPENSADA/JUSTIFICADA aunque la marca sobre
     * el horario ya desplazado sea puntual (el status lo fija la razon, no el reloj).
     */
    private EstadoDia clasificar(Asistencia asistencia, List<AjusteJornada> ajustesDelDia,
                                 CumplimientoDetalleDiaResponse dia) {
        if (tieneRazon(ajustesDelDia, RazonAjuste.CORRIMIENTO_JUSTIFICADA)) {
            return EstadoDia.TARDANZA_JUSTIFICADA;
        }
        if (tieneRazon(ajustesDelDia, RazonAjuste.CORRIMIENTO_COMPENSABLE)) {
            return EstadoDia.TARDANZA_COMPENSABLE;
        }
        return Boolean.TRUE.equals(dia.getTardanza()) ? EstadoDia.TARDANZA : EstadoDia.PRESENTE;
    }

    private boolean tieneRazon(List<AjusteJornada> ajustes, RazonAjuste razon) {
        return ajustes != null && ajustes.stream().anyMatch(a -> a.getRazon() == razon);
    }

    private int safe(Integer valor) {
        return valor == null ? 0 : valor;
    }

    private ResumenMensualResponse toResponse(ResumenAsistenciaMensual r) {
        return ResumenMensualResponse.builder()
                .idEmpleado(r.getIdEmpleado())
                .anio(r.getAnio())
                .mes(r.getMes())
                .fechaCierre(r.getFechaCierre())
                .diasLaborables(r.getDiasLaborables())
                .diasPresente(r.getDiasPresente())
                .diasTardanza(r.getDiasTardanza())
                .diasTardanzaCompensable(r.getDiasTardanzaCompensable())
                .diasTardanzaJustificada(r.getDiasTardanzaJustificada())
                .diasFalta(r.getDiasFalta())
                .minutosObjetivo(r.getMinutosObjetivo())
                .minutosTrabajados(r.getMinutosTrabajados())
                .balanceFinal(r.getBalanceFinal())
                .minutosExtra(r.getMinutosExtra())
                .minutosCompensados(r.getMinutosCompensados())
                .cantidadTardanzas(r.getCantidadTardanzas())
                .minutosTardanza(r.getMinutosTardanza() != null ? r.getMinutosTardanza() : 0)
                .estadosDiarios(deserializarEstados(r.getEstadosDiarios()))
                .build();
    }
}
