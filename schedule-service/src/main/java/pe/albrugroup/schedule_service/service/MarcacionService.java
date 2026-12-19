package pe.albrugroup.schedule_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.schedule_service.configuration.CurrentUser;
import pe.albrugroup.schedule_service.configuration.OperationalDateTime;
import pe.albrugroup.schedule_service.entity.AjusteJornada;
import pe.albrugroup.schedule_service.entity.Asistencia;
import pe.albrugroup.schedule_service.entity.AsistenciaTramo;
import pe.albrugroup.schedule_service.entity.ExcepcionHorario;
import pe.albrugroup.schedule_service.entity.Horario;
import pe.albrugroup.schedule_service.entity.SesionEstado;
import pe.albrugroup.schedule_service.entity.enums.Dia;
import pe.albrugroup.schedule_service.entity.enums.EstadoAjusteJornada;
import pe.albrugroup.schedule_service.entity.enums.EstadoAsistencia;
import pe.albrugroup.schedule_service.entity.enums.OrigenAjusteJornada;
import pe.albrugroup.schedule_service.entity.enums.OrigenAlmuerzo;
import pe.albrugroup.schedule_service.entity.enums.OrigenTramo;
import pe.albrugroup.schedule_service.entity.enums.EstadoTramoDia;
import pe.albrugroup.schedule_service.entity.enums.TipoTramoDia;
import pe.albrugroup.schedule_service.entity.enums.RazonAjuste;
import pe.albrugroup.schedule_service.entity.enums.TipoSesionEstado;
import pe.albrugroup.schedule_service.entity.enums.TipoRegistroMarcacion;
import pe.albrugroup.schedule_service.entity.request.asistencia.IniciarAlmuerzoRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.CorregirMarcacionesRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.CrearMarcacionAdministrativaRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.MarcacionPatchRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.ReabrirSalidaMarcacionRequest;
import pe.albrugroup.schedule_service.entity.response.asistencia.DetalleDiaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.PoliticaMarcacionResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.ExcesoDiaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.PresenciaGapResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.ReporteDiaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.SesionEstadoResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.TramoDiaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.MarcacionEditableResponse;
import pe.albrugroup.schedule_service.entity.response.horario.JornadaEfectivaResponse;
import pe.albrugroup.schedule_service.entity.response.horario.TramoJornadaResponse;
import pe.albrugroup.schedule_service.exception.BadRequestException;
import pe.albrugroup.schedule_service.exception.ConflictException;
import pe.albrugroup.schedule_service.exception.ForbiddenException;
import pe.albrugroup.schedule_service.exception.NotFoundException;
import pe.albrugroup.schedule_service.repository.AjusteJornadaRepository;
import pe.albrugroup.schedule_service.repository.AsistenciaRepository;
import pe.albrugroup.schedule_service.repository.AsistenciaTramoRepository;
import pe.albrugroup.schedule_service.repository.ExcepcionHorarioRepository;
import pe.albrugroup.schedule_service.repository.HorarioRepository;
import pe.albrugroup.schedule_service.repository.SesionEstadoRepository;
import pe.albrugroup.schedule_service.service.ParametroAsistenciaResolver.EffectiveParams;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Marcacion nueva (rediseno). Usa SOLO el motor nuevo ({@link JornadaEfectivaResolver}); sin ramas
 * viejo/nuevo. Convive con {@code AsistenciaService} hasta el cutover.
 *
 * Fase 3.1.a: read model del dia. Fase 3.1.b: ingreso/salida. Estados cronometrados (3.1.c) y almuerzo
 * (3.1.d) se integran en una sola linea temporal para evitar descuentos dobles por solapamiento.
 */
@Service
@RequiredArgsConstructor
public class MarcacionService {

    private static final String OJT_ROLE = "OJT";
    private static final int MAX_MINUTOS_ALMUERZO = 60;
    private static final int MAX_MINUTOS_SERVICIOS_POR_DEFECTO = 15;
    private static final int MAX_COMENTARIO_MARCACION = 500;

    private final AsistenciaRepository asistenciaRepository;
    private final AsistenciaTramoRepository asistenciaTramoRepository;
    private final AjusteJornadaRepository ajusteJornadaRepository;
    private final SesionEstadoRepository sesionEstadoRepository;
    private final JornadaEfectivaResolver jornadaEfectivaResolver;
    private final ParametroAsistenciaResolver parametroAsistenciaResolver;
    private final HorarioRepository horarioRepository;
    private final ExcepcionHorarioRepository excepcionHorarioRepository;
    private final PresenciaTramoService presenciaTramoService;
    private final ResumenMensualService resumenMensualService;
    private final CurrentUser currentUser;
    private final AttendanceRealtimeNotifier attendanceRealtimeNotifier;

    public record TotalesDia(int minutosTrabajados, int minutosBalance) {}

    // ===================== Marcacion =====================

    @Transactional
    public DetalleDiaResponse registrarIngreso() {
        Long idEmpleado = currentUser.empleadoID();
        LocalDate hoy = OperationalDateTime.today();
        LocalDateTime ahora = OperationalDateTime.nowLocalDateTime();
        List<String> roles = currentUser.roles();
        boolean ojt = esOjt(roles);

        JornadaEfectivaResponse jornada = ojt
                ? jornadaEfectivaResolver.resolverSiExiste(idEmpleado, hoy).orElse(null)
                : jornadaEfectivaResolver.resolver(idEmpleado, hoy);
        TramoJornadaResponse tramo = tramoParaIngreso(jornada);
        if (tramo == null && !ojt) {
            throw new BadRequestException("No tienes un horario programado para ingresar en este momento");
        }
        EffectiveParams params = parametroAsistenciaResolver.resolve(roles);
        if (tramo != null && !ojt) {
            validarVentanaIngreso(ahora, tramo.getInicio(), tramo.getFin(), params, Boolean.TRUE.equals(tramo.getBase()), false);
        }

        Asistencia asistencia = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, hoy).orElse(null);
        // Tramo expirado sin salida: el auto-cierre del gateway (o el asesor que no marco salida)
        // dejo ingreso sin fecha_hora_salida. Forzar el cierre del tramo anterior para que el
        // mecanismo de re-ingreso funcione normalmente.
        if (asistencia != null) {
            forzarCierreTramoExpirado(asistencia, ahora);
        }
        if (asistencia == null) {
            asistencia = tramo != null
                    ? crearAsistencia(idEmpleado, hoy, tramo, jornada)
                    : crearAsistenciaOjtLibre(idEmpleado, hoy);
        } else if (asistencia.getFechaHoraSalida() != null) {
            if (ojt) {
                prepararReingresoOjtLibre(asistencia);
            } else {
                // Jornada cerrada: solo se re-ingresa si hay un tramo posterior (ampliacion) -> horas extra.
                if (tramo == null || !esTramoReingreso(asistencia, tramo)) {
                    throw new BadRequestException("Tu jornada de hoy ya está cerrada");
                }
                prepararReingreso(asistencia, tramo);
            }
        } else if (asistencia.getFechaHoraIngreso() != null) {
            throw new BadRequestException("El ingreso ya fue registrado para hoy");
        }

        EstadoAsistencia estadoAnterior = asistencia.getEstadoActual();
        asistencia.setFechaHoraIngreso(ahora);
        asistencia.setEstadoActual(EstadoAsistencia.ONLINE);
        asistenciaRepository.save(asistencia);

        publicar("ASISTENCIA_REGISTRO_CREADO", "INGRESO", idEmpleado, hoy, estadoAnterior);
        return getDia(idEmpleado, hoy);
    }

    @Transactional
    public DetalleDiaResponse registrarSalida() {
        Long idEmpleado = currentUser.empleadoID();
        LocalDate hoy = OperationalDateTime.today();
        LocalDateTime ahora = OperationalDateTime.nowLocalDateTime();

        Asistencia asistencia = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, hoy)
                .orElseThrow(() -> new NotFoundException("No hay asistencia registrada para hoy", hoy));
        if (asistencia.getFechaHoraIngreso() == null) {
            throw new BadRequestException("No existe un ingreso registrado para hoy");
        }
        if (asistencia.getFechaHoraSalida() != null) {
            throw new BadRequestException("La salida ya fue registrada para hoy");
        }
        if (asistencia.getEstadoActual() != EstadoAsistencia.ONLINE) {
            throw new BadRequestException("No puedes marcar salida con una pausa activa; retorna a ONLINE primero");
        }

        EstadoAsistencia estadoAnterior = asistencia.getEstadoActual();
        // La salida se permite despues del horario (gracia), pero el balance se topa en la salida programada.
        asistencia.setFechaHoraSalida(ahora);
        asistencia.setSalidaForzada(false); // marca OFFLINE real del empleado (cierre coherente)
        asistencia.setEstadoActual(EstadoAsistencia.OFFLINE);
        recalcularMinutos(asistencia);
        asistenciaRepository.save(asistencia);

        publicar("ASISTENCIA_ESTADO_CAMBIADO", "SALIDA", idEmpleado, hoy, estadoAnterior);
        return getDia(idEmpleado, hoy);
    }

    // ===================== Estados cronometrados (SERVICIOS / PAUSA_ACTIVA / CAPACITACION) =====================

    @Transactional
    public DetalleDiaResponse iniciarServicios() {
        Long idEmpleado = currentUser.empleadoID();
        Asistencia asistencia = getAsistenciaHoy(idEmpleado);
        aplicarVencimientoPausa(asistencia);
        validarPuedeIniciarPausa(asistencia);
        validarDentroHorario(idEmpleado, asistencia.getFecha());

        int usado = sumarSesionesCerradas(asistencia.getId(), TipoSesionEstado.SERVICIOS);
        int cap = asistencia.getMinutosServiciosPermitidos() != null ? asistencia.getMinutosServiciosPermitidos() : 0;
        if (usado >= cap) {
            throw new BadRequestException("Ya consumiste tus " + cap + " min de servicios de hoy; no puedes reactivarlo");
        }
        return abrirYResponder(asistencia, TipoSesionEstado.SERVICIOS, idEmpleado, "SERVICIOS_INICIO");
    }

    @Transactional
    public DetalleDiaResponse finalizarServicios() {
        Long idEmpleado = currentUser.empleadoID();
        Asistencia asistencia = getAsistenciaHoy(idEmpleado);
        if (asistencia.getEstadoActual() != EstadoAsistencia.SERVICIOS) {
            throw new BadRequestException("No tienes un tiempo de servicios en curso");
        }
        return cerrarYResponder(asistencia, TipoSesionEstado.SERVICIOS, idEmpleado, "SERVICIOS_FIN");
    }

    @Transactional
    public DetalleDiaResponse iniciarPausaActiva() {
        Long idEmpleado = currentUser.empleadoID();
        Asistencia asistencia = getAsistenciaHoy(idEmpleado);
        aplicarVencimientoPausa(asistencia);
        validarPuedeIniciarPausa(asistencia);
        validarDentroHorario(idEmpleado, asistencia.getFecha());

        int usos = sesionEstadoRepository
                .findByAsistenciaIdAndTipoOrderByInicioAsc(asistencia.getId(), TipoSesionEstado.PAUSA_ACTIVA).size();
        if (usos >= parametrosGlobales().maxUsosPausaActivaDia()) {
            throw new BadRequestException("Ya usaste tu pausa activa de hoy");
        }
        return abrirYResponder(asistencia, TipoSesionEstado.PAUSA_ACTIVA, idEmpleado, "PAUSA_ACTIVA_INICIO");
    }

    @Transactional
    public DetalleDiaResponse finalizarPausaActiva() {
        Long idEmpleado = currentUser.empleadoID();
        Asistencia asistencia = getAsistenciaHoy(idEmpleado);
        aplicarVencimientoPausa(asistencia);
        if (asistencia.getEstadoActual() != EstadoAsistencia.PAUSA_ACTIVA) {
            // Ya volvio a ONLINE (retorno anticipado o auto-vencimiento): idempotente.
            return getDia(idEmpleado, asistencia.getFecha());
        }
        return cerrarYResponder(asistencia, TipoSesionEstado.PAUSA_ACTIVA, idEmpleado, "PAUSA_ACTIVA_FIN");
    }

    /** Activa CAPACITACION para un empleado. La ejecuta un rol externo, no el propio asesor. */
    @Transactional
    public DetalleDiaResponse activarCapacitacion(Long idEmpleado) {
        Long actor = currentUser.empleadoID();
        Asistencia asistencia = getAsistenciaHoy(idEmpleado);
        aplicarVencimientoPausa(asistencia);
        validarPuedeIniciarPausa(asistencia);
        return abrirYResponder(asistencia, TipoSesionEstado.CAPACITACION, actor, "CAPACITACION_INICIO");
    }

    /** Finaliza CAPACITACION (el propio asesor puede salir, o el rol externo). Vuelve a ONLINE. */
    @Transactional
    public DetalleDiaResponse finalizarCapacitacion(Long idEmpleado) {
        Asistencia asistencia = getAsistenciaHoy(idEmpleado);
        if (asistencia.getEstadoActual() != EstadoAsistencia.CAPACITACION) {
            throw new BadRequestException("El empleado no está en CAPACITACION");
        }
        return cerrarYResponder(asistencia, TipoSesionEstado.CAPACITACION, idEmpleado, "CAPACITACION_FIN");
    }

    // --- helpers de estados cronometrados ---

    private DetalleDiaResponse abrirYResponder(Asistencia a, TipoSesionEstado tipo, Long creadoPor, String origenEvento) {
        EstadoAsistencia estadoAnterior = a.getEstadoActual();
        SesionEstado sesion = SesionEstado.builder()
                .asistencia(a)
                .tipo(tipo)
                .inicio(OperationalDateTime.nowLocalDateTime())
                .creadoPor(creadoPor)
                .build();
        sesionEstadoRepository.save(sesion);
        a.setEstadoActual(estadoDe(tipo));
        asistenciaRepository.save(a);
        publicar("ASISTENCIA_ESTADO_CAMBIADO", origenEvento, a.getIdEmpleado(), a.getFecha(), estadoAnterior);
        return getDia(a.getIdEmpleado(), a.getFecha());
    }

    private DetalleDiaResponse cerrarYResponder(Asistencia a, TipoSesionEstado tipo, Long idEmpleado, String origenEvento) {
        EstadoAsistencia estadoAnterior = a.getEstadoActual();
        cerrarSesionAbierta(a, tipo, OperationalDateTime.nowLocalDateTime());
        a.setEstadoActual(EstadoAsistencia.ONLINE);
        asistenciaRepository.save(a);
        publicar("ASISTENCIA_ESTADO_CAMBIADO", origenEvento, idEmpleado, a.getFecha(), estadoAnterior);
        return getDia(idEmpleado, a.getFecha());
    }

    private void cerrarSesionAbierta(Asistencia a, TipoSesionEstado tipo, LocalDateTime fin) {
        SesionEstado sesion = sesionEstadoRepository
                .findFirstByAsistenciaIdAndTipoAndFinIsNull(a.getId(), tipo)
                .orElseThrow(() -> new BadRequestException("No hay una sesión de " + tipo + " en curso"));
        sesion.setFin(fin);
        sesionEstadoRepository.save(sesion);
    }

    /**
     * Vencimiento de PAUSA_ACTIVA: si la sesion abierta supero el maximo, se cierra topada en
     * inicio+max y el empleado vuelve a ONLINE (auto-retorno). Idempotente; safety net del servidor
     * (el frontend tambien dispara el fin a los N min). Usa el parametro global (pausa uniforme).
     */
    private void aplicarVencimientoPausa(Asistencia a) {
        if (a.getEstadoActual() != EstadoAsistencia.PAUSA_ACTIVA) {
            return;
        }
        SesionEstado abierta = sesionEstadoRepository
                .findFirstByAsistenciaIdAndTipoAndFinIsNull(a.getId(), TipoSesionEstado.PAUSA_ACTIVA)
                .orElse(null);
        if (abierta == null) {
            return;
        }
        LocalDateTime vence = abierta.getInicio().plusMinutes(parametrosGlobales().maxMinutosPausaActiva());
        if (!OperationalDateTime.nowLocalDateTime().isBefore(vence)) {
            abierta.setFin(vence);
            sesionEstadoRepository.save(abierta);
            a.setEstadoActual(EstadoAsistencia.ONLINE);
            asistenciaRepository.save(a);
        }
    }

    private void validarPuedeIniciarPausa(Asistencia a) {
        if (a.getFechaHoraIngreso() == null) {
            throw new BadRequestException("No has registrado ingreso");
        }
        if (a.getFechaHoraSalida() != null) {
            throw new BadRequestException("Tu jornada de hoy ya está cerrada");
        }
        if (a.getEstadoActual() != EstadoAsistencia.ONLINE) {
            throw new BadRequestException("Debes estar ONLINE para cambiar de estado");
        }
    }

    private void validarDentroHorario(Long idEmpleado, LocalDate fecha) {
        boolean dentro = jornadaEfectivaResolver.resolverSiExiste(idEmpleado, fecha)
                .map(j -> j.getTramoActual() != null)
                .orElse(false);
        if (!dentro) {
            throw new BadRequestException("Estás fuera de tu horario programado");
        }
    }

    private Asistencia getAsistenciaHoy(Long idEmpleado) {
        LocalDate hoy = OperationalDateTime.today();
        return asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, hoy)
                .orElseThrow(() -> new NotFoundException("No hay asistencia registrada para hoy", hoy));
    }

    private EstadoAsistencia estadoDe(TipoSesionEstado tipo) {
        return switch (tipo) {
            case SERVICIOS -> EstadoAsistencia.SERVICIOS;
            case PAUSA_ACTIVA -> EstadoAsistencia.PAUSA_ACTIVA;
            case CAPACITACION -> EstadoAsistencia.CAPACITACION;
        };
    }

    private EffectiveParams parametrosGlobales() {
        return parametroAsistenciaResolver.resolve(List.of());
    }

    private int sumarSesionesCerradas(Long asistenciaId, TipoSesionEstado tipo) {
        return sesionEstadoRepository.findByAsistenciaIdAndTipoOrderByInicioAsc(asistenciaId, tipo).stream()
                .filter(s -> s.getFin() != null)
                .mapToInt(s -> (int) Math.max(Duration.between(s.getInicio(), s.getFin()).toMinutes(), 0))
                .sum();
    }

    // ===================== ALMUERZO (estado vs. marcacion real) =====================

    private static final int VENTANA_MARCA_ALMUERZO_MIN = 15;

    /**
     * Entra al estado ALMUERZO (corta asignacion de leads). El contador real arranca cuando la bandeja
     * queda vacia: si {@code bandejaVacia}, arranca ya; si no, espera notificarBandejaVacia. Marca
     * permitida desde {@value #VENTANA_MARCA_ALMUERZO_MIN} min antes de la hora programada de almuerzo.
     */
    @Transactional
    public DetalleDiaResponse iniciarAlmuerzo(IniciarAlmuerzoRequest request) {
        Long idEmpleado = currentUser.empleadoID();
        Asistencia asistencia = getAsistenciaHoy(idEmpleado);
        aplicarVencimientoPausa(asistencia);
        validarPuedeIniciarPausa(asistencia);
        validarDentroHorario(idEmpleado, asistencia.getFecha());
        if (asistencia.getAlmuerzoRealFin() != null) {
            throw new BadRequestException("Ya registraste tu almuerzo de hoy");
        }

        LocalDateTime ahora = OperationalDateTime.nowLocalDateTime();
        LocalTime lunchStart = asistencia.getInicioAlmuerzoProgramado();
        if (lunchStart != null) {
            LocalDateTime desde = LocalDateTime.of(asistencia.getFecha(), lunchStart).minusMinutes(VENTANA_MARCA_ALMUERZO_MIN);
            if (ahora.isBefore(desde)) {
                throw new BadRequestException(
                        "Puedes marcar almuerzo hasta " + VENTANA_MARCA_ALMUERZO_MIN + " min antes de tu hora programada");
            }
        }

        boolean forzado = request != null && request.isForzado();
        EstadoAsistencia estadoAnterior = asistencia.getEstadoActual();
        asistencia.setEstadoActual(EstadoAsistencia.ALMUERZO);
        asistencia.setAlmuerzoEstadoDesde(ahora);
        asistencia.setOrigenAlmuerzo(forzado ? OrigenAlmuerzo.FORZADO : OrigenAlmuerzo.MANUAL);
        if (request != null && request.isBandejaVacia()) {
            asistencia.setAlmuerzoRealInicio(ahora);
        }
        asistenciaRepository.save(asistencia);
        publicar("ASISTENCIA_ESTADO_CAMBIADO", "ALMUERZO_INICIO", idEmpleado, asistencia.getFecha(), estadoAnterior);
        return getDia(idEmpleado, asistencia.getFecha());
    }

    /**
     * Senal "bandeja vacia" (contrato agnostico al emisor: frontend ahora, evento lead-service despues).
     * Si esta en ALMUERZO y el contador real aun no arranco, lo inicia. Idempotente.
     */
    @Transactional
    public DetalleDiaResponse notificarBandejaVacia() {
        Long idEmpleado = currentUser.empleadoID();
        Asistencia asistencia = getAsistenciaHoy(idEmpleado);
        if (asistencia.getEstadoActual() == EstadoAsistencia.ALMUERZO && asistencia.getAlmuerzoRealInicio() == null) {
            asistencia.setAlmuerzoRealInicio(OperationalDateTime.nowLocalDateTime());
            asistenciaRepository.save(asistencia);
        }
        return getDia(idEmpleado, asistencia.getFecha());
    }

    /** Retorno manual de ALMUERZO a ONLINE. Cierra la marcacion real y calcula los minutos tomados. */
    @Transactional
    public DetalleDiaResponse finalizarAlmuerzo() {
        Long idEmpleado = currentUser.empleadoID();
        Asistencia asistencia = getAsistenciaHoy(idEmpleado);
        if (asistencia.getEstadoActual() != EstadoAsistencia.ALMUERZO) {
            throw new BadRequestException("No tienes un almuerzo en curso");
        }
        LocalDateTime ahora = OperationalDateTime.nowLocalDateTime();
        // Si el contador nunca arranco (bandeja no reportada), arranca y cierra ahora (0 min).
        if (asistencia.getAlmuerzoRealInicio() == null) {
            asistencia.setAlmuerzoRealInicio(ahora);
        }
        asistencia.setAlmuerzoRealFin(ahora);
        asistencia.setMinutosAlmuerzoTomados(
                (int) Math.max(Duration.between(asistencia.getAlmuerzoRealInicio(), ahora).toMinutes(), 0));
        EstadoAsistencia estadoAnterior = asistencia.getEstadoActual();
        asistencia.setEstadoActual(EstadoAsistencia.ONLINE);
        asistenciaRepository.save(asistencia);
        publicar("ASISTENCIA_ESTADO_CAMBIADO", "ALMUERZO_FIN", idEmpleado, asistencia.getFecha(), estadoAnterior);
        return getDia(idEmpleado, asistencia.getFecha());
    }

    private VentanaAlmuerzo resolverAlmuerzoProgramado(Horario horario, LocalDate fecha) {
        Dia dia = mapearDia(fecha.getDayOfWeek());
        return horario.getDetalles().stream()
                .filter(d -> d.getDia() == dia)
                .findFirst()
                .filter(d -> d.getInicioAlmuerzo() != null && d.getFinAlmuerzo() != null)
                .map(d -> new VentanaAlmuerzo(d.getInicioAlmuerzo(), d.getFinAlmuerzo()))
                .orElse(null);
    }

    private Dia mapearDia(DayOfWeek dayOfWeek) {
        return switch (dayOfWeek) {
            case MONDAY -> Dia.LUNES;
            case TUESDAY -> Dia.MARTES;
            case WEDNESDAY -> Dia.MIERCOLES;
            case THURSDAY -> Dia.JUEVES;
            case FRIDAY -> Dia.VIERNES;
            case SATURDAY -> Dia.SABADO;
            case SUNDAY -> Dia.DOMINGO;
        };
    }

    private record VentanaAlmuerzo(LocalTime inicio, LocalTime fin) {}

    // ===================== Validaciones de ingreso =====================

    /**
     * Ventana de ingreso: se permite marcar desde {@code margenAdelanto} min antes de la entrada, y
     * hasta {@code bloqueoTardanza} min despues (a partir de ahi se exige corregir el horario). Nunca
     * despues del fin del turno. La tolerancia (PRESENTE vs TARDANZA) y el descuento se derivan/aplican
     * fuera (reporte / ms de calculo); aqui solo se decide si la marca se permite.
     */
    private void validarVentanaIngreso(LocalDateTime ahora, LocalDateTime inicio, LocalDateTime fin,
                                       EffectiveParams params, boolean esBase, boolean permiteIngresoDuranteTurno) {
        if (ahora.isAfter(fin)) {
            throw new BadRequestException("El turno de hoy ya terminó; no puedes marcar ingreso");
        }
        long desfaseMin = Duration.between(inicio, ahora).toMinutes(); // negativo = adelantado
        if (desfaseMin < 0) {
            if (-desfaseMin > params.margenAdelantoMin()) {
                throw new BadRequestException(
                        "Aún no puedes marcar ingreso; puedes hacerlo hasta " + params.margenAdelantoMin() + " min antes de tu horario");
            }
            return;
        }
        // El bloqueo por tardanza es un concepto del BASE: llegar tarde exige corregir el horario. En un
        // tramo EXTRA (horas extra) no hay tardanza: entrar mas tarde solo reduce el extra ganado, se permite
        // marcar en cualquier momento de la ventana.
        if (esBase && !permiteIngresoDuranteTurno && desfaseMin >= params.bloqueoTardanzaMin()) {
            throw new BadRequestException(
                    "Superaste la tolerancia de " + params.bloqueoTardanzaMin()
                            + " min; tu supervisor o RRHH deben corregir tu horario para permitir la marca");
        }
        // 0..bloqueo-1: permitido (puede resultar en tardanza, que se deriva en el reporte).
    }

    private TramoJornadaResponse tramoParaIngreso(JornadaEfectivaResponse jornada) {
        if (jornada == null) {
            return null;
        }
        // Dentro del tramo -> ese; si aun no empieza (marca adelantada) -> el proximo.
        return jornada.getTramoActual() != null ? jornada.getTramoActual() : jornada.getProximoTramo();
    }

    // ===================== Creacion / calculo =====================

    /**
     * Reancla la asistencia actual al horario base después de cancelar los ajustes propios del día.
     * Las horas reales no se tocan; solo se corrige la referencia programada y sus acumuladores derivados.
     */
    @Transactional
    public void reanclarAsistenciaAlHorarioBase(Long idEmpleado, LocalDate fecha) {
        sincronizarAsistenciaConJornadaEfectiva(idEmpleado, fecha);
    }

    /**
     * Sincroniza la fila materializada de asistencia con la jornada efectiva vigente.
     *
     * Las excepciones se persisten en {@code excepcion_horario}, pero los reportes historicos y el
     * resumen mensual tambien leen {@code asistencia.entrada_programada}/{@code salida_programada}.
     * Sin esta reconciliacion una correccion retroactiva queda guardada en el horario, pero la tardanza
     * del dia y la del mes siguen calculandose contra el horario anterior.
     */
    @Transactional
    public void sincronizarAsistenciaConJornadaEfectiva(Long idEmpleado, LocalDate fecha) {
        Asistencia asistencia = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, fecha).orElse(null);
        if (asistencia != null) {
            JornadaEfectivaResponse jornada = jornadaEfectivaResolver.resolverSiExiste(idEmpleado, fecha).orElse(null);
            sincronizarReferenciaProgramada(asistencia, jornada);
            asistenciaRepository.save(asistencia);
        }

        // El resumen de meses cerrados es un snapshot materializado. Debe reconstruirse incluso si
        // todavía no existe una fila de asistencia: una excepcion puede cambiar la laborabilidad del dia.
        resumenMensualService.recalcularSiCorresponde(idEmpleado, fecha);
    }

    /**
     * Reconcilia las asistencias materializadas de un rango después de una corrección de horario base.
     * Las marcaciones reales se conservan; solo se actualizan la jornada aplicada, la referencia
     * programada y los acumuladores que dependen de ella. El resumen de cada mes cerrado se recalcula
     * una sola vez, incluso cuando el rango contiene varios días.
     */
    @Transactional
    public void sincronizarAsistenciasConJornadaEfectiva(Long idEmpleado, LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || desde.isAfter(hasta)) {
            return;
        }

        List<Asistencia> asistencias = asistenciaRepository
                .findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(idEmpleado, desde, hasta);
        asistencias.forEach(asistencia -> {
            JornadaEfectivaResponse jornada = jornadaEfectivaResolver
                    .resolverSiExiste(idEmpleado, asistencia.getFecha())
                    .orElse(null);
            sincronizarReferenciaProgramada(asistencia, jornada);
        });

        for (YearMonth periodo = YearMonth.from(desde);
             !periodo.isAfter(YearMonth.from(hasta));
             periodo = periodo.plusMonths(1)) {
            if (periodo.isBefore(OperationalDateTime.currentMonth())) {
                resumenMensualService.recalcular(idEmpleado, periodo.getYear(), periodo.getMonthValue());
            }
        }
    }

    private void sincronizarReferenciaProgramada(Asistencia asistencia, JornadaEfectivaResponse jornada) {
        if (jornada == null) {
            return;
        }

        TramoJornadaResponse base = jornada == null
                ? null
                : jornada.getTramos().stream()
                .filter(tramo -> Boolean.TRUE.equals(tramo.getBase())
                        || tramo.getOrigen() == OrigenAjusteJornada.REEMPLAZO_BASE)
                .filter(tramo -> tramo.getInicio() != null && tramo.getFin() != null)
                .findFirst()
                .orElse(null);
        Horario horario = jornada.getIdHorario() == null
                ? null
                : horarioRepository.findById(jornada.getIdHorario()).orElse(null);
        VentanaAlmuerzo almuerzoBase = horario == null
                ? null
                : resolverAlmuerzoEfectivo(horario, asistencia.getFecha());

        asistencia.setIdHorario(jornada.getIdHorario());
        asistencia.setAjusteJornadaActual(base == null || base.getIdAjuste() == null
                ? null
                : ajusteJornadaRepository.findById(base.getIdAjuste()).orElse(null));
        asistencia.setOrigenTramoActual(base == null ? null : mapOrigenTramo(base));
        asistencia.setEntradaProgramada(base == null ? null : base.getInicio().toLocalTime());
        asistencia.setSalidaProgramada(base == null ? null : base.getFin().toLocalTime());
        asistencia.setInicioAlmuerzoProgramado(almuerzoBase == null ? null : almuerzoBase.inicio());
        asistencia.setFinAlmuerzoProgramado(almuerzoBase == null ? null : almuerzoBase.fin());

        if (base == null) {
            asistencia.setMinutosObjetivoDia(0);
            asistencia.setMinutosExtra(0);
            asistencia.setMinutosCompensados(0);
            asistencia.setMinutosBalance(0);
        } else {
            asistencia.setMinutosObjetivoDia(
                    jornadaEfectivaResolver.minutosObjetivoContractual(
                            asistencia.getIdEmpleado(), asistencia.getFecha()));
            if (asistencia.getFechaHoraSalida() != null) {
                recalcularMinutos(asistencia);
            } else {
                // La jornada sigue abierta: todavía no hay minutos base cerrados que recalcular.
                asistencia.setMinutosExtra(0);
                asistencia.setMinutosCompensados(0);
            }
        }

        asistenciaRepository.save(asistencia);
    }

    private VentanaAlmuerzo resolverAlmuerzoEfectivo(Horario horario, LocalDate fecha) {
        ExcepcionHorario excepcion = excepcionHorarioRepository
                .findByHorarioIdAndFecha(horario.getId(), fecha)
                .orElse(null);
        if (excepcion != null) {
            if (excepcion.getInicioAlmuerzo() == null || excepcion.getFinAlmuerzo() == null) {
                return null;
            }
            return new VentanaAlmuerzo(excepcion.getInicioAlmuerzo(), excepcion.getFinAlmuerzo());
        }
        return resolverAlmuerzoProgramado(horario, fecha);
    }

    private Asistencia crearAsistencia(Long idEmpleado, LocalDate fecha,
                                       TramoJornadaResponse tramo, JornadaEfectivaResponse jornada) {
        Horario horario = horarioRepository.findById(jornada.getIdHorario())
                .orElseThrow(() -> new NotFoundException("Horario no encontrado", jornada.getIdHorario()));
        // Si la marca cae en un tramo extra CONTIGUO al borde del base, se ancla al base (sesion continua):
        // tardanza/salida/objetivo se miden contra el base; el tiempo en la ventana extra va a minutosExtra
        // (lo atribuye recalcularMinutos). Un extra CON HUECO no se ancla: sigue el flujo de dia partido.
        TramoJornadaResponse anchor = anclarABase(jornada, tramo);
        OrigenTramo origen = mapOrigenTramo(anchor);
        VentanaAlmuerzo almuerzo = resolverAlmuerzoProgramado(horario, fecha);
        // El objetivo pertenece al dia contractual de la jornada base; un cambio puntual de horario
        // no lo reduce. Un tramo extra no tiene objetivo y no perjudica el balance del horario base.
        int objetivo = esBaseOrigen(origen)
                && Boolean.TRUE.equals(jornada.getLaborableBase())
                ? jornadaEfectivaResolver.minutosObjetivoContractual(horario, fecha)
                : 0;
        // Nota: minutos_servicios_* / excedio_servicios son columnas viejas (NOT NULL) que se conservan
        // durante la transicion; el nuevo flujo usa sesion_estado. Se dropean en Fase 7.
        return asistenciaRepository.save(Asistencia.builder()
                .idEmpleado(idEmpleado)
                .idHorario(horario.getId())
                .fecha(fecha)
                .estadoActual(EstadoAsistencia.OFFLINE)
                .entradaProgramada(anchor.getInicio().toLocalTime())
                .salidaProgramada(anchor.getFin().toLocalTime())
                .inicioAlmuerzoProgramado(almuerzo == null ? null : almuerzo.inicio())
                .finAlmuerzoProgramado(almuerzo == null ? null : almuerzo.fin())
                .minutosObjetivoDia(objetivo)
                .minutosTrabajados(0)
                .minutosBalance(0)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(horario.getMinutosServicios())
                .minutosServiciosAcumulados(0)
                .excedioServicios(Boolean.FALSE)
                .minutosExtra(0)
                .minutosCompensados(0)
                .origenTramoActual(origen)
                .ajusteJornadaActual(anchor.getIdAjuste() == null ? null
                        : ajusteJornadaRepository.findById(anchor.getIdAjuste()).orElse(null))
                .build());
    }

    private Asistencia crearAsistenciaOjtLibre(Long idEmpleado, LocalDate fecha) {
        return asistenciaRepository.save(Asistencia.builder()
                .idEmpleado(idEmpleado)
                .fecha(fecha)
                .estadoActual(EstadoAsistencia.OFFLINE)
                .minutosObjetivoDia(0)
                .minutosTrabajados(0)
                .minutosBalance(0)
                .minutosExtra(0)
                .minutosCompensados(0)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(0)
                .minutosServiciosAcumulados(0)
                .excedioServicios(Boolean.FALSE)
                .build());
    }

    /**
     * Ancla la asistencia al tramo BASE del dia si existe (contiguo o con hueco): entrada/salida/objetivo/
     * origen se toman del base, y el credito de cada tramo se redistribuye por ventana en recalcularMinutos.
     * Si la primera marca cae en un extra pero hay base, se ancla al base (una sola jornada, sin re-ingreso
     * obligatorio para el caso continuo). Si NO hay base (dia extra-only, p. ej. jornada extraordinaria en
     * dia de descanso), se ancla al propio {@code tramo}.
     */
    private TramoJornadaResponse anclarABase(JornadaEfectivaResponse jornada, TramoJornadaResponse tramo) {
        if (jornada == null || tramo == null || Boolean.TRUE.equals(tramo.getBase())) {
            return tramo;
        }
        return jornada.getTramos().stream()
                .filter(t -> Boolean.TRUE.equals(t.getBase()))
                .findFirst()
                .orElse(tramo);
    }

    /**
     * Recalcula los totales del dia por REDISTRIBUCION por tramo (Opcion B): cada tramo esperado de la
     * jornada (base + extras/compensables) recibe el credito de la interseccion de los segmentos de marca
     * del dia con su ventana, topado por la cobertura de presencia. El ancla ya NO capa el calculo.
     *  - BASE / REEMPLAZO_BASE: suma a minutosTrabajados; el balance es min(base - objetivo, 0).
     *  - COMPENSACION: suma a minutosCompensados; el resto de aditivos, a minutosExtra.
     *  - Extras/compensables se ANULAN a 0 si el tramo no tuvo cierre coherente (salida real o handoff de
     *    presencia que cubre su fin): abandono. El base nunca se anula (los gaps quedan como deficit).
     * El BASE parte de la ventana bruta y solo descuenta almuerzo real, huecos no cubiertos por un estado
     * permitido y excesos de servicios/pausa activa. Un hueco solapado con un estado permitido no se vuelve
     * a descontar; CAPACITACION no genera penalizacion.
     */
    private void recalcularMinutos(Asistencia asistencia) {
        JornadaEfectivaResponse jornada = jornadaEfectivaResolver
                .resolverSiExiste(asistencia.getIdEmpleado(), asistencia.getFecha()).orElse(null);
        List<Segmento> segmentos = segmentosTrabajados(asistencia);
        boolean hayPresencia = presenciaTramoService.tienePresencia(asistencia.getIdEmpleado(), asistencia.getFecha());
        Map<Long, RazonAjuste> razonPorAjuste = ajusteJornadaRepository
                .findByIdEmpleadoAndFechaOperativaAndEstadoOrderByInicioAsc(
                        asistencia.getIdEmpleado(), asistencia.getFecha(), EstadoAjusteJornada.ACTIVO)
                .stream()
                .filter(aj -> aj.getId() != null)
                .collect(Collectors.toMap(AjusteJornada::getId,
                        aj -> aj.getRazon() == null ? RazonAjuste.AMPLIACION_OPERATIVA : aj.getRazon(),
                        (a, b) -> a));

        int base = calcularMinutosBaseAcreditados(asistencia, jornada, segmentos);
        int extra = 0, compensado = 0;
        if (jornada != null) {
            for (TramoJornadaResponse t : jornada.getTramos()) {
                if (t.getInicio() == null || t.getFin() == null) {
                    continue;
                }
                boolean esBase = Boolean.TRUE.equals(t.getBase())
                        || t.getOrigen() == OrigenAjusteJornada.REEMPLAZO_BASE;
                if (esBase) {
                    continue;
                }
                int credito = creditoTramo(asistencia, t, segmentos, hayPresencia, false);
                if (credito <= 0) {
                    continue;
                }
                if (razonPorAjuste.get(t.getIdAjuste()) == RazonAjuste.COMPENSACION) {
                    compensado += credito;
                } else {
                    extra += credito;
                }
            }
        }

        asistencia.setMinutosTrabajados(base);
        asistencia.setMinutosExtra(extra);
        asistencia.setMinutosCompensados(compensado);
        // Invariante: balance <= 0. El extra/compensacion viven en sus propios acumuladores.
        int objetivo = jornadaEfectivaResolver.minutosObjetivoContractual(
                asistencia.getIdEmpleado(),
                asistencia.getFecha());
        asistencia.setMinutosObjetivoDia(objetivo);
        asistencia.setMinutosBalance(Math.min(base - objetivo, 0));
    }

    /**
     * Credito de un tramo adicional = suma, sobre los segmentos de marca del dia, de la interseccion
     * [ingreso,salida] ∩ [tramo.inicio,tramo.fin], topada por la cobertura de presencia (si hay datos;
     * fail-open si no). Para tramos NO base aplica la regla de nulidad: si ningun segmento cerro
     * coherentemente el tramo (salida real o presencia que cubre el fin), el credito es 0 (abandono).
     */
    private int creditoTramo(Asistencia a, TramoJornadaResponse t, List<Segmento> segmentos,
                             boolean hayPresencia, boolean esBase) {
        int marcado = 0;
        boolean cerroReal = false;
        for (Segmento s : segmentos) {
            if (s.ingreso() == null || s.salida() == null) {
                continue;
            }
            int ov = overlapMinutos(s.ingreso(), s.salida(), t.getInicio(), t.getFin());
            if (ov <= 0) {
                continue;
            }
            if (hayPresencia) {
                LocalDateTime wi = s.ingreso().isAfter(t.getInicio()) ? s.ingreso() : t.getInicio();
                LocalDateTime wf = s.salida().isBefore(t.getFin()) ? s.salida() : t.getFin();
                ov = Math.min(ov, presenciaTramoService.minutosCubiertos(a.getIdEmpleado(), a.getFecha(), wi, wf));
            }
            marcado += Math.max(ov, 0);
            if (!Boolean.TRUE.equals(s.forzada())) {
                cerroReal = true;
            }
        }
        if (marcado <= 0) {
            return 0;
        }
        if (!esBase) {
            boolean coherente = cerroReal
                    || presenciaTramoService.estuvoConectadoEn(a.getIdEmpleado(), a.getFecha(), t.getFin());
            if (!coherente) {
                return 0; // extra/compensable abandonado -> se anula
            }
        }
        return marcado;
    }

    /** Segmentos de marca del dia: los archivados (re-ingreso) + el segmento actual, como pares crudos. */
    private List<Segmento> segmentosTrabajados(Asistencia a) {
        List<Segmento> segmentos = new ArrayList<>();
        for (AsistenciaTramo t : asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(a.getId())) {
            segmentos.add(new Segmento(t.getFechaHoraIngreso(), t.getFechaHoraSalida(), t.getSalidaForzada()));
        }
        if (a.getFechaHoraIngreso() != null) {
            segmentos.add(new Segmento(a.getFechaHoraIngreso(), a.getFechaHoraSalida(), a.getSalidaForzada()));
        }
        return segmentos;
    }

    private record Segmento(LocalDateTime ingreso, LocalDateTime salida, Boolean forzada) {}

    private record Intervalo(LocalDateTime inicio, LocalDateTime fin) {}

    /**
     * Calcula el trabajo de BASE sin contar dos veces un mismo intervalo.
     *
     * La ventana programada es el envelope bruto. Los huecos que quedan fuera de las marcaciones o de la
     * presencia solo penalizan si no estan cubiertos por un estado reconocido. Los estados permitidos se
     * descuentan de la jornada neta solo cuando exceden su tope: almuerzo (60 min), servicios (tope del
     * horario, normalmente 15 min) y pausa activa (tope de politica, normalmente 5 min). CAPACITACION no
     * genera exceso.
     */
    private int calcularMinutosBaseAcreditados(Asistencia asistencia, JornadaEfectivaResponse jornada,
                                               List<Segmento> segmentos) {
        if (jornada == null) {
            return 0;
        }

        List<Intervalo> ventanasBase = jornada.getTramos().stream()
                .filter(t -> t.getInicio() != null && t.getFin() != null)
                .filter(t -> Boolean.TRUE.equals(t.getBase())
                        || t.getOrigen() == OrigenAjusteJornada.REEMPLAZO_BASE)
                .map(t -> new Intervalo(t.getInicio(), t.getFin()))
                .toList();
        if (ventanasBase.isEmpty()) {
            return 0;
        }

        List<Intervalo> marcaciones = intervalosMarcacion(segmentos);
        List<Intervalo> presencia = presenciaTramos(asistencia);
        List<Intervalo> cobertura = presencia.isEmpty()
                ? marcaciones
                : intersectar(marcaciones, presencia);
        List<Intervalo> noCubierto = restar(ventanasBase, cobertura);
        List<Intervalo> estadosPermitidos = estadosPermitidos(asistencia);
        int huecosPenalizables = minutos(restar(noCubierto, estadosPermitidos));

        int almuerzo = safe(asistencia.getMinutosAlmuerzoTomados());
        int excesoServicios = excesoServicios(asistencia, ventanasBase);
        int excesoPausaActiva = excesoPausaActiva(asistencia, ventanasBase);
        int bruto = minutos(ventanasBase);

        return Math.max(bruto - almuerzo - huecosPenalizables - excesoServicios - excesoPausaActiva, 0);
    }

    private List<Intervalo> intervalosMarcacion(List<Segmento> segmentos) {
        return segmentos.stream()
                .filter(s -> s.ingreso() != null && s.salida() != null && s.ingreso().isBefore(s.salida()))
                .map(s -> new Intervalo(s.ingreso(), s.salida()))
                .toList();
    }

    private List<Intervalo> presenciaTramos(Asistencia asistencia) {
        return presenciaTramoService.intervalosDelDia(asistencia.getIdEmpleado(), asistencia.getFecha()).stream()
                .filter(p -> p.getInicio() != null && p.getFin() != null && p.getInicio().isBefore(p.getFin()))
                .map(p -> new Intervalo(p.getInicio(), p.getFin()))
                .toList();
    }

    private List<Intervalo> estadosPermitidos(Asistencia asistencia) {
        List<Intervalo> out = new ArrayList<>();
        agregarIntervalo(out, asistencia.getFecha(), asistencia.getInicioAlmuerzoProgramado(),
                asistencia.getFinAlmuerzoProgramado());
        agregarIntervalo(out, asistencia.getAlmuerzoRealInicio(), asistencia.getAlmuerzoRealFin());

        sesionEstadoRepository.findByAsistenciaIdOrderByInicioAsc(asistencia.getId()).stream()
                .filter(s -> s.getInicio() != null && s.getFin() != null)
                .forEach(s -> out.add(new Intervalo(s.getInicio(), s.getFin())));

        for (PresenciaGapResponse gap : presenciaTramoService.gapsDelDia(asistencia.getIdEmpleado(), asistencia.getFecha())) {
            if (estadoPermitido(gap.getEstadoAlDesconectar())
                    && gap.getInicio() != null && gap.getFin() != null) {
                out.add(new Intervalo(gap.getInicio(), gap.getFin()));
            }
        }
        return out;
    }

    private void agregarIntervalo(List<Intervalo> out, LocalDate fecha, LocalTime inicio, LocalTime fin) {
        if (inicio != null && fin != null && inicio.isBefore(fin)) {
            out.add(new Intervalo(LocalDateTime.of(fecha, inicio), LocalDateTime.of(fecha, fin)));
        }
    }

    private void agregarIntervalo(List<Intervalo> out, LocalDateTime inicio, LocalDateTime fin) {
        if (inicio != null && fin != null && inicio.isBefore(fin)) {
            out.add(new Intervalo(inicio, fin));
        }
    }

    private boolean estadoPermitido(String estado) {
        if (estado == null) {
            return false;
        }
        return switch (estado.toUpperCase()) {
            case "ALMUERZO", "SERVICIOS", "PAUSA_ACTIVA", "CAPACITACION" -> true;
            default -> false;
        };
    }

    private int excesoServicios(Asistencia asistencia, List<Intervalo> ventanasBase) {
        List<Intervalo> sesiones = sesionEstadoRepository
                .findByAsistenciaIdAndTipoOrderByInicioAsc(asistencia.getId(), TipoSesionEstado.SERVICIOS).stream()
                .filter(s -> s.getInicio() != null && s.getFin() != null)
                .map(s -> new Intervalo(s.getInicio(), s.getFin()))
                .toList();
        int usado = minutos(intersectar(sesiones, ventanasBase));
        int permitido = asistencia.getMinutosServiciosPermitidos() == null
                ? MAX_MINUTOS_SERVICIOS_POR_DEFECTO : Math.max(asistencia.getMinutosServiciosPermitidos(), 0);
        return Math.max(usado - permitido, 0);
    }

    private int excesoPausaActiva(Asistencia asistencia, List<Intervalo> ventanasBase) {
        int maximo = Math.max(parametrosGlobales().maxMinutosPausaActiva(), 0);
        if (maximo == 0) {
            return 0;
        }
        return sesionEstadoRepository
                .findByAsistenciaIdAndTipoOrderByInicioAsc(asistencia.getId(), TipoSesionEstado.PAUSA_ACTIVA).stream()
                .filter(s -> s.getInicio() != null && s.getFin() != null)
                .mapToInt(s -> Math.max(minutos(intersectar(
                        List.of(new Intervalo(s.getInicio(), s.getFin())), ventanasBase)) - maximo, 0))
                .sum();
    }

    private int minutos(List<Intervalo> intervalos) {
        return unir(intervalos).stream()
                .mapToInt(i -> (int) Math.max(Duration.between(i.inicio(), i.fin()).toMinutes(), 0))
                .sum();
    }

    private List<Intervalo> intersectar(List<Intervalo> left, List<Intervalo> right) {
        List<Intervalo> out = new ArrayList<>();
        for (Intervalo a : left) {
            for (Intervalo b : right) {
                LocalDateTime inicio = a.inicio().isAfter(b.inicio()) ? a.inicio() : b.inicio();
                LocalDateTime fin = a.fin().isBefore(b.fin()) ? a.fin() : b.fin();
                if (inicio.isBefore(fin)) {
                    out.add(new Intervalo(inicio, fin));
                }
            }
        }
        return unir(out);
    }

    private List<Intervalo> restar(List<Intervalo> source, List<Intervalo> blockers) {
        List<Intervalo> out = new ArrayList<>();
        List<Intervalo> bloqueos = unir(blockers);
        for (Intervalo original : unir(source)) {
            LocalDateTime cursor = original.inicio();
            for (Intervalo bloqueo : bloqueos) {
                if (!bloqueo.fin().isAfter(cursor)) {
                    continue;
                }
                if (!bloqueo.inicio().isBefore(original.fin())) {
                    break;
                }
                LocalDateTime inicioBloqueo = bloqueo.inicio().isAfter(cursor) ? bloqueo.inicio() : cursor;
                if (cursor.isBefore(inicioBloqueo)) {
                    out.add(new Intervalo(cursor, inicioBloqueo));
                }
                if (bloqueo.fin().isAfter(cursor)) {
                    cursor = bloqueo.fin();
                }
                if (!cursor.isBefore(original.fin())) {
                    break;
                }
            }
            if (cursor.isBefore(original.fin())) {
                out.add(new Intervalo(cursor, original.fin()));
            }
        }
        return unir(out);
    }

    private List<Intervalo> unir(List<Intervalo> intervalos) {
        List<Intervalo> ordenados = intervalos.stream()
                .filter(i -> i != null && i.inicio() != null && i.fin() != null && i.inicio().isBefore(i.fin()))
                .sorted(Comparator.comparing(Intervalo::inicio))
                .toList();
        if (ordenados.isEmpty()) {
            return List.of();
        }
        List<Intervalo> out = new ArrayList<>();
        Intervalo actual = ordenados.get(0);
        for (int index = 1; index < ordenados.size(); index++) {
            Intervalo siguiente = ordenados.get(index);
            if (!siguiente.inicio().isAfter(actual.fin())) {
                LocalDateTime fin = siguiente.fin().isAfter(actual.fin()) ? siguiente.fin() : actual.fin();
                actual = new Intervalo(actual.inicio(), fin);
            } else {
                out.add(actual);
                actual = siguiente;
            }
        }
        out.add(actual);
        return out;
    }

    /** Minutos de interseccion entre [aInicio, aFin] y [bInicio, bFin] (0 si no se solapan). */
    private int overlapMinutos(LocalDateTime aInicio, LocalDateTime aFin, LocalDateTime bInicio, LocalDateTime bFin) {
        LocalDateTime inicio = aInicio.isAfter(bInicio) ? aInicio : bInicio;
        LocalDateTime fin = aFin.isBefore(bFin) ? aFin : bFin;
        return (int) Math.max(Duration.between(inicio, fin).toMinutes(), 0);
    }

    // --- Cierre forzado de tramo expirado ---

    /**
     * Segmento colgado: el empleado tiene un ingreso abierto pero el TRAMO donde cayo ese ingreso ya
     * termino (dia partido con hueco, o extra abandonado antes del base). Se fuerza el cierre en el fin
     * de ESE tramo (no en la salidaProgramada del ancla, que con anclaje-al-base puede ser el fin del
     * base aunque el ingreso haya sido en un extra previo ya expirado). Tras esto, el re-ingreso al
     * tramo actual funciona. La salida forzada NO da cierre coherente (regla de nulidad de extras).
     * En la sesion continua (una sola marca que cruza el hueco sin re-marcar) esto NO se dispara: solo
     * se invoca al inicio de un registrarIngreso explicito.
     */
    private void forzarCierreTramoExpirado(Asistencia a, LocalDateTime ahora) {
        if (a.getFechaHoraIngreso() == null || a.getFechaHoraSalida() != null) {
            return;
        }
        JornadaEfectivaResponse jornada = jornadaEfectivaResolver
                .resolverSiExiste(a.getIdEmpleado(), a.getFecha()).orElse(null);
        LocalDateTime finTramoIngreso = finDelTramoQueContiene(jornada, a.getFechaHoraIngreso());
        if (finTramoIngreso == null || !ahora.isAfter(finTramoIngreso)) {
            return;
        }
        a.setFechaHoraSalida(finTramoIngreso);
        a.setSalidaForzada(true); // cierre forzado (no marca real): no cuenta como cierre coherente
        a.setEstadoActual(EstadoAsistencia.OFFLINE);
        recalcularMinutos(a);
        asistenciaRepository.save(a);
    }

    /** Fin del tramo de la jornada que contiene {@code instante}, o null si ninguno lo contiene. */
    private LocalDateTime finDelTramoQueContiene(JornadaEfectivaResponse jornada, LocalDateTime instante) {
        if (jornada == null || instante == null) {
            return null;
        }
        return jornada.getTramos().stream()
                .filter(t -> t.getInicio() != null && t.getFin() != null
                        && !instante.isBefore(t.getInicio()) && instante.isBefore(t.getFin()))
                .map(TramoJornadaResponse::getFin)
                .findFirst()
                .orElse(null);
    }

    // --- Re-ingreso (dia partido): archivar el segmento base y reabrir para el tramo extra ---

    private boolean esTramoReingreso(Asistencia a, TramoJornadaResponse tramo) {
        // Bajo redistribucion por tramo, reabrir es seguro: el credito se reparte por ventana desde todos
        // los segmentos. Se permite mientras exista un tramo marcable cuya ventana aun no termino (queda
        // trabajo del dia). La ventana concreta ya la valido validarVentanaIngreso.
        return tramo != null && tramo.getFin() != null
                && tramo.getFin().isAfter(OperationalDateTime.nowLocalDateTime());
    }

    private void prepararReingreso(Asistencia a, TramoJornadaResponse tramo) {
        // Archivar el segmento cerrado como par crudo y reabrir. El OBJETIVO del dia NO cambia (ya es la
        // neta base) y el credito lo redistribuye recalcularMinutos por tramo. Solo movemos el ancla de
        // DISPLAY (entrada/salida programada + origen) al tramo que se reingresa, para el desglose visual.
        archivarSegmentoActual(a);
        a.setEntradaProgramada(tramo.getInicio().toLocalTime());
        a.setSalidaProgramada(tramo.getFin().toLocalTime());
        a.setOrigenTramoActual(mapOrigenTramo(tramo));
        a.setAjusteJornadaActual(tramo.getIdAjuste() == null ? null
                : ajusteJornadaRepository.findById(tramo.getIdAjuste()).orElse(null));
        a.setFechaHoraIngreso(null);
        a.setFechaHoraSalida(null);
        a.setSalidaForzada(null);
        a.setEstadoActual(EstadoAsistencia.OFFLINE);
    }

    private void prepararReingresoOjtLibre(Asistencia a) {
        archivarSegmentoActual(a);
        a.setEntradaProgramada(null);
        a.setSalidaProgramada(null);
        a.setInicioAlmuerzoProgramado(null);
        a.setFinAlmuerzoProgramado(null);
        a.setFechaHoraIngreso(null);
        a.setFechaHoraSalida(null);
        a.setAlmuerzoEstadoDesde(null);
        a.setAlmuerzoRealInicio(null);
        a.setAlmuerzoRealFin(null);
        a.setOrigenAlmuerzo(null);
        a.setMinutosAlmuerzoTomados(0);
        a.setEstadoActual(EstadoAsistencia.OFFLINE);
        a.setOrigenTramoActual(null);
        a.setAjusteJornadaActual(null);
        a.setMinutosObjetivoDia(0);
        a.setMinutosTrabajados(0);
        a.setMinutosBalance(0);
        a.setMinutosExtra(0);
        a.setMinutosCompensados(0);
    }

    private void archivarSegmentoActual(Asistencia a) {
        List<AsistenciaTramo> previos = asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(a.getId());
        int previosObjetivo = previos.stream().mapToInt(AsistenciaTramo::getMinutosObjetivo).sum();
        int previosTrabajados = previos.stream().mapToInt(AsistenciaTramo::getMinutosTrabajados).sum();
        int totalDia = safe(a.getMinutosTrabajados()) + safe(a.getMinutosExtra()) + safe(a.getMinutosCompensados());
        asistenciaTramoRepository.save(AsistenciaTramo.builder()
                .asistencia(a)
                .origen(a.getOrigenTramoActual() == null ? OrigenTramo.BASE : a.getOrigenTramoActual())
                .ajusteJornada(a.getAjusteJornadaActual())
                .entradaProgramada(a.getEntradaProgramada())
                .salidaProgramada(a.getSalidaProgramada())
                .inicioAlmuerzoProgramado(a.getInicioAlmuerzoProgramado())
                .finAlmuerzoProgramado(a.getFinAlmuerzoProgramado())
                .fechaHoraIngreso(a.getFechaHoraIngreso())
                .fechaHoraSalida(a.getFechaHoraSalida())
                .salidaForzada(a.getSalidaForzada())
                .fechaHoraInicioAlmuerzo(a.getAlmuerzoRealInicio())
                .fechaHoraFinAlmuerzo(a.getAlmuerzoRealFin())
                .minutosObjetivo(Math.max(safe(a.getMinutosObjetivoDia()) - previosObjetivo, 0))
                .minutosTrabajados(Math.max(totalDia - previosTrabajados, 0))
                .minutosAlmuerzoTomados(safe(a.getMinutosAlmuerzoTomados()))
                .minutosServiciosAcumulados(0)
                .build());
    }

    private OrigenTramo mapOrigenTramo(TramoJornadaResponse tramo) {
        if (tramo.getOrigen() == null) {
            return OrigenTramo.BASE;
        }
        return switch (tramo.getOrigen()) {
            case REEMPLAZO_BASE -> OrigenTramo.REEMPLAZO_BASE;
            case JORNADA_EXTRAORDINARIA -> OrigenTramo.JORNADA_EXTRAORDINARIA;
            case TRAMO_ADICIONAL -> OrigenTramo.TRAMO_ADICIONAL;
        };
    }

    private boolean esBaseOrigen(OrigenTramo origen) {
        return origen == null || origen == OrigenTramo.BASE || origen == OrigenTramo.REEMPLAZO_BASE;
    }

    private int safe(Integer valor) {
        return valor == null ? 0 : valor;
    }

    private int sumarSesionesCerradasDesde(Long asistenciaId, TipoSesionEstado tipo, LocalDateTime desde) {
        return sesionEstadoRepository.findByAsistenciaIdAndTipoOrderByInicioAsc(asistenciaId, tipo).stream()
                .filter(s -> s.getFin() != null)
                .filter(s -> desde == null || !s.getInicio().isBefore(desde))
                .mapToInt(s -> (int) Math.max(Duration.between(s.getInicio(), s.getFin()).toMinutes(), 0))
                .sum();
    }

    private int sumarPausaCapadaDesde(Long asistenciaId, LocalDateTime desde) {
        int max = parametrosGlobales().maxMinutosPausaActiva();
        return sesionEstadoRepository
                .findByAsistenciaIdAndTipoOrderByInicioAsc(asistenciaId, TipoSesionEstado.PAUSA_ACTIVA).stream()
                .filter(s -> s.getFin() != null)
                .filter(s -> desde == null || !s.getInicio().isBefore(desde))
                .mapToInt(s -> Math.min((int) Math.max(Duration.between(s.getInicio(), s.getFin()).toMinutes(), 0), max))
                .sum();
    }

    private LocalDateTime topeSalida(Asistencia asistencia) {
        if (asistencia.getEntradaProgramada() == null || asistencia.getSalidaProgramada() == null) {
            return null;
        }
        LocalDateTime tope = LocalDateTime.of(asistencia.getFecha(), asistencia.getSalidaProgramada());
        // Turno que cruza medianoche (salida <= entrada): la salida cae al dia siguiente.
        if (!asistencia.getSalidaProgramada().isAfter(asistencia.getEntradaProgramada())) {
            tope = tope.plusDays(1);
        }
        return tope;
    }

    private void publicar(String tipo, String origen, Long idEmpleado, LocalDate fecha, EstadoAsistencia estadoAnterior) {
        attendanceRealtimeNotifier.publishAfterCommit(tipo, origen, idEmpleado, fecha, estadoAnterior);
    }

    /**
     * Corrige marcaciones reales existentes desde administracion. Primero valida todos los intervalos
     * y sus referencias; solo despues aplica los cambios y recalcula los totales del dia.
     */
    @Transactional
    public ReporteDiaResponse corregirMarcaciones(Long idEmpleado, LocalDate fecha,
                                                  CorregirMarcacionesRequest request) {
        if (idEmpleado == null || idEmpleado <= 0) {
            throw new BadRequestException("El empleado indicado no es válido");
        }
        if (fecha == null) {
            throw new BadRequestException("Debes indicar la fecha de las marcaciones");
        }
        if (fecha.isAfter(OperationalDateTime.today())) {
            throw new BadRequestException("No se pueden corregir marcaciones de una fecha futura");
        }
        if (request == null || request.marcaciones() == null || request.marcaciones().isEmpty()) {
            throw new BadRequestException("Debes indicar al menos una marcación para corregir");
        }
        String comentarioMarcacion = normalizarComentarioMarcacion(request.comentario());

        Asistencia asistencia = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, fecha)
                .orElseThrow(() -> new NotFoundException("No existe una asistencia registrada para esa fecha"));
        List<AsistenciaTramo> archivados = asistenciaTramoRepository
                .findByAsistenciaIdOrderByIdAsc(asistencia.getId());

        Map<String, MarcacionObjetivo> objetivos = new HashMap<>();
        objetivos.put(clave(TipoRegistroMarcacion.PRINCIPAL, asistencia.getId()),
                new MarcacionObjetivo(TipoRegistroMarcacion.PRINCIPAL, asistencia.getId(), asistencia, null));
        for (AsistenciaTramo tramo : archivados) {
            objetivos.put(clave(TipoRegistroMarcacion.TRAMO_ARCHIVADO, tramo.getId()),
                    new MarcacionObjetivo(TipoRegistroMarcacion.TRAMO_ARCHIVADO, tramo.getId(), asistencia, tramo));
        }

        Map<String, MarcacionValores> cambios = new HashMap<>();
        Set<String> recibidos = new HashSet<>();
        for (MarcacionPatchRequest item : request.marcaciones()) {
            if (item == null || item.tipoRegistro() == null || item.idRegistro() == null || item.idRegistro() <= 0) {
                throw new BadRequestException("Cada marcación debe indicar un tipo y un identificador válido");
            }
            if (item.entrada() == null && item.salida() == null) {
                throw new BadRequestException("Indica una entrada o una salida para cada marcación que quieras corregir");
            }
            String clave = clave(item.tipoRegistro(), item.idRegistro());
            MarcacionObjetivo objetivo = objetivos.get(clave);
            if (objetivo == null) {
                throw new NotFoundException("La marcación indicada no pertenece al empleado o a la fecha solicitada");
            }
            if (!recibidos.add(clave)) {
                throw new BadRequestException("No se puede enviar dos veces la misma marcación en una corrección");
            }
            if (item.entrada() != null && !item.entrada().toLocalDate().equals(fecha)) {
                throw new BadRequestException("La entrada debe corresponder a la fecha de la asistencia");
            }
            if (item.salida() != null
                    && (item.salida().toLocalDate().isBefore(fecha)
                    || item.salida().toLocalDate().isAfter(fecha.plusDays(1)))) {
                throw new BadRequestException("La salida debe corresponder al día de la asistencia");
            }
            if (item.salida() != null
                    && fecha.equals(OperationalDateTime.today())
                    && item.salida().isAfter(OperationalDateTime.nowLocalDateTime())) {
                throw new BadRequestException("La hora de salida no puede estar en el futuro");
            }

            LocalDateTime ingresoActual = objetivo.ingreso();
            LocalDateTime salidaActual = objetivo.salida();
            LocalDateTime ingreso = item.entrada() != null ? item.entrada() : ingresoActual;
            LocalDateTime salida = item.salida() != null ? item.salida() : salidaActual;
            validarIntervalo(ingreso, salida);
            cambios.put(clave, new MarcacionValores(ingreso, salida));
        }

        validarNoSolapamiento(objetivos, cambios);
        for (Map.Entry<String, MarcacionValores> cambio : cambios.entrySet()) {
            validarDatosRelacionados(objetivos.get(cambio.getKey()), cambio.getValue());
        }

        EstadoAsistencia estadoAnterior = asistencia.getEstadoActual();
        LocalDateTime salidaPrincipalAnterior = asistencia.getFechaHoraSalida();
        boolean salidaPrincipalForzada = Boolean.TRUE.equals(asistencia.getSalidaForzada());
        boolean cierreManual = false;
        for (MarcacionPatchRequest item : request.marcaciones()) {
            MarcacionObjetivo objetivo = objetivos.get(clave(item.tipoRegistro(), item.idRegistro()));
            MarcacionValores valores = cambios.get(clave(item.tipoRegistro(), item.idRegistro()));
            if (objetivo.tramo() != null) {
                objetivo.tramo().setFechaHoraIngreso(valores.ingreso());
                objetivo.tramo().setFechaHoraSalida(valores.salida());
                if (item.salida() != null) objetivo.tramo().setSalidaForzada(false);
            } else {
                asistencia.setFechaHoraIngreso(valores.ingreso());
                asistencia.setFechaHoraSalida(valores.salida());
                if (item.salida() != null) {
                    cierreManual = salidaPrincipalAnterior == null || salidaPrincipalForzada;
                    asistencia.setSalidaForzada(false);
                    if (cierreManual) {
                        asistencia.setEstadoActual(EstadoAsistencia.OFFLINE);
                    }
                }
            }
        }

        if (cierreManual) {
            presenciaTramoService.registrarCierreManual(idEmpleado, fecha,
                    salidaPrincipalAnterior, asistencia.getFechaHoraSalida());
        }
        aplicarComentarioMarcacion(asistencia, comentarioMarcacion);
        registrarEdicionAdministrativa(asistencia);
        recalcularMinutos(asistencia);
        asistenciaTramoRepository.saveAll(archivados);
        asistenciaRepository.save(asistencia);
        // Mantiene sincronizado el snapshot que consumen los dashboards para meses ya cerrados.
        // En el mes actual el resumen se calcula en vivo y este método no persiste nada.
        resumenMensualService.recalcularSiCorresponde(idEmpleado, fecha);
        publicar("ASISTENCIA_MARCACION_CORREGIDA",
                cierreManual ? "CORRECCION_SALIDA_MANUAL" : "CORRECCION_ADMINISTRATIVA",
                idEmpleado, fecha, estadoAnterior);
        return getReporteDia(idEmpleado, fecha);
    }

    /**
     * Quita una salida OFFLINE de la marcación principal y devuelve la asistencia a ONLINE.
     * Acepta tanto una salida manual como un cierre automático. Si no existe un tramo de presencia
     * compatible, solo se corrige la marcación principal: no se inventa ni se modifica otro tramo.
     */
    @Transactional
    public ReporteDiaResponse reabrirSalidaAdministrativa(
            Long idEmpleado,
            LocalDate fecha,
            ReabrirSalidaMarcacionRequest request
    ) {
        validarAdministradorParaCorreccion();
        validarEmpleadoYFecha(idEmpleado, fecha);
        if (fecha.isAfter(OperationalDateTime.today())) {
            throw new BadRequestException("No se pueden reabrir marcaciones de una fecha futura");
        }

        Asistencia asistencia = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, fecha)
                .orElseThrow(() -> new NotFoundException("No existe una asistencia registrada para esa fecha"));
        LocalDateTime salida = asistencia.getFechaHoraSalida();
        if (asistencia.getFechaHoraIngreso() == null || salida == null) {
            throw new ConflictException("La asistencia no tiene una salida real que reabrir", fecha);
        }
        if (asistencia.getEstadoActual() != EstadoAsistencia.OFFLINE
                || asistencia.getSalidaForzada() == null) {
            throw new ConflictException(
                    "La asistencia no coincide con una salida manual o automática OFFLINE que pueda reabrirse", fecha);
        }
        if (!asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(asistencia.getId()).isEmpty()) {
            throw new ConflictException("La asistencia tiene segmentos archivados y no puede reabrirse", fecha);
        }
        if (!sesionEstadoRepository.findByAsistenciaIdOrderByInicioAsc(asistencia.getId()).isEmpty()) {
            throw new ConflictException("La asistencia tiene sesiones de estado y no puede reabrirse", fecha);
        }

        EstadoAsistencia estadoAnterior = asistencia.getEstadoActual();
        presenciaTramoService.reabrirCierreManual(idEmpleado, fecha, salida);
        asistencia.setFechaHoraSalida(null);
        asistencia.setSalidaForzada(null);
        asistencia.setEstadoActual(EstadoAsistencia.ONLINE);
        asistencia.setMinutosTrabajados(0);
        asistencia.setMinutosBalance(-safe(asistencia.getMinutosObjetivoDia()));
        aplicarComentarioMarcacion(asistencia,
                normalizarComentarioMarcacion(request == null ? null : request.comentario()));
        registrarEdicionAdministrativa(asistencia);
        asistenciaRepository.save(asistencia);
        resumenMensualService.recalcularSiCorresponde(idEmpleado, fecha);
        publicar("ASISTENCIA_MARCACION_REABIERTA", "CORRECCION_SALIDA_MANUAL", idEmpleado, fecha, estadoAnterior);
        return getReporteDia(idEmpleado, fecha);
    }

    /**
     * Crea una marcacion principal historica desde administracion cuando no existe ninguna marca real.
     * La fila resultante es una {@link Asistencia} normal y, por tanto, participa en asistencia y planilla.
     */
    @Transactional
    public ReporteDiaResponse crearMarcacionAdministrativa(
            Long idEmpleado,
            LocalDate fecha,
            CrearMarcacionAdministrativaRequest request
    ) {
        validarAdministradorParaCorreccion();
        validarEmpleadoYFecha(idEmpleado, fecha);
        if (fecha.isAfter(OperationalDateTime.today())) {
            throw new BadRequestException("No se pueden crear marcaciones para una fecha futura");
        }
        if (request == null || request.entrada() == null || request.salida() == null) {
            throw new BadRequestException("La marcacion administrativa requiere entrada y salida");
        }
        String comentarioMarcacion = normalizarComentarioMarcacion(request.comentario());
        validarFechaYIntervalo(fecha, request.entrada(), request.salida());

        JornadaEfectivaResponse jornada = jornadaEfectivaResolver.resolverSiExiste(idEmpleado, fecha)
                .orElseThrow(() -> new BadRequestException("La fecha no tiene un horario efectivo"));
        TramoJornadaResponse tramo = tramoParaMarcacionAdministrativa(jornada);
        if (tramo == null) {
            throw new BadRequestException("La fecha no tiene un tramo horario para registrar asistencia");
        }

        Asistencia asistencia = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, fecha).orElse(null);
        List<AsistenciaTramo> archivados = asistencia == null
                ? List.of()
                : asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(asistencia.getId());
        if (asistencia != null && (asistencia.getFechaHoraIngreso() != null
                || asistencia.getFechaHoraSalida() != null
                || archivados.stream().anyMatch(t -> t.getFechaHoraIngreso() != null || t.getFechaHoraSalida() != null))) {
            throw new ConflictException(
                    "Ya existe una marcacion real para esa fecha; utiliza la correccion de marcaciones",
                    fecha);
        }

        if (asistencia == null) {
            asistencia = crearAsistencia(idEmpleado, fecha, tramo, jornada);
        }

        validarAlmuerzoAdministrativo(asistencia, request, fecha);
        EstadoAsistencia estadoAnterior = asistencia.getEstadoActual();
        asistencia.setFechaHoraIngreso(request.entrada());
        asistencia.setFechaHoraSalida(request.salida());
        asistencia.setSalidaForzada(false);
        asistencia.setEstadoActual(EstadoAsistencia.OFFLINE);
        if (request.almuerzoInicio() != null) {
            asistencia.setAlmuerzoRealInicio(request.almuerzoInicio());
            asistencia.setAlmuerzoRealFin(request.almuerzoFin());
            asistencia.setMinutosAlmuerzoTomados((int) Duration.between(
                    request.almuerzoInicio(), request.almuerzoFin()).toMinutes());
        }

        aplicarComentarioMarcacion(asistencia, comentarioMarcacion);
        registrarEdicionAdministrativa(asistencia);
        recalcularMinutos(asistencia);
        asistenciaRepository.save(asistencia);
        resumenMensualService.recalcularSiCorresponde(idEmpleado, fecha);
        publicar("ASISTENCIA_MARCACION_CREADA", "CORRECCION_ADMINISTRATIVA", idEmpleado, fecha, estadoAnterior);
        return getReporteDia(idEmpleado, fecha);
    }

    private void validarAdministradorParaCorreccion() {
        if (!currentUser.roles().contains("ADMINISTRADOR")) {
            throw new ForbiddenException("Solo ADMINISTRADOR puede ejecutar correcciones administrativas");
        }
    }

    private void validarEmpleadoYFecha(Long idEmpleado, LocalDate fecha) {
        if (idEmpleado == null || idEmpleado <= 0) {
            throw new BadRequestException("El empleado indicado no es válido");
        }
        if (fecha == null) {
            throw new BadRequestException("Debes indicar la fecha de la marcación");
        }
    }

    private void validarFechaYIntervalo(LocalDate fecha, LocalDateTime entrada, LocalDateTime salida) {
        if (!entrada.toLocalDate().equals(fecha)) {
            throw new BadRequestException("La entrada debe corresponder a la fecha de la asistencia");
        }
        if (salida.toLocalDate().isBefore(fecha) || salida.toLocalDate().isAfter(fecha.plusDays(1))) {
            throw new BadRequestException("La salida debe corresponder al día de la asistencia");
        }
        validarIntervalo(entrada, salida);
        if (fecha.equals(OperationalDateTime.today())
                && salida.isAfter(OperationalDateTime.nowLocalDateTime())) {
            throw new BadRequestException("La hora de salida no puede estar en el futuro");
        }
    }

    private TramoJornadaResponse tramoParaMarcacionAdministrativa(JornadaEfectivaResponse jornada) {
        if (jornada.getTramos() == null) {
            return null;
        }
        return jornada.getTramos().stream()
                .filter(t -> t.getInicio() != null && t.getFin() != null)
                .filter(t -> Boolean.TRUE.equals(t.getBase())
                        || t.getOrigen() == OrigenAjusteJornada.REEMPLAZO_BASE)
                .findFirst()
                .orElseGet(() -> jornada.getTramos().stream()
                        .filter(t -> t.getInicio() != null && t.getFin() != null)
                        .findFirst()
                        .orElse(null));
    }

    private void validarAlmuerzoAdministrativo(
            Asistencia asistencia,
            CrearMarcacionAdministrativaRequest request,
            LocalDate fecha
    ) {
        boolean inicioInformado = request.almuerzoInicio() != null;
        boolean finInformado = request.almuerzoFin() != null;
        if (inicioInformado != finInformado) {
            throw new BadRequestException("El almuerzo debe tener inicio y fin");
        }
        if (!inicioInformado) {
            return;
        }
        if (asistencia.getInicioAlmuerzoProgramado() == null
                || asistencia.getFinAlmuerzoProgramado() == null) {
            throw new BadRequestException("La fecha no tiene un almuerzo programado");
        }
        if (request.almuerzoInicio().toLocalDate().isBefore(fecha)
                || request.almuerzoInicio().toLocalDate().isAfter(fecha.plusDays(1))
                || request.almuerzoFin().toLocalDate().isBefore(fecha)
                || request.almuerzoFin().toLocalDate().isAfter(fecha.plusDays(1))) {
            throw new BadRequestException("El almuerzo debe corresponder al día de la asistencia");
        }
        validarIntervalo(request.almuerzoInicio(), request.almuerzoFin());
        if (request.almuerzoInicio().isBefore(request.entrada())
                || request.almuerzoFin().isAfter(request.salida())) {
            throw new BadRequestException("El almuerzo debe quedar dentro de la marcación");
        }
    }

    private void validarIntervalo(LocalDateTime ingreso, LocalDateTime salida) {
        if (ingreso == null) {
            throw new BadRequestException("La marcación debe tener una hora de entrada");
        }
        if (salida != null && !salida.isAfter(ingreso)) {
            throw new BadRequestException("La salida debe ser posterior a la entrada");
        }
    }

    private String normalizarComentarioMarcacion(String comentario) {
        if (comentario == null || comentario.isBlank()) {
            return null;
        }
        String normalizado = comentario.trim();
        if (normalizado.length() > MAX_COMENTARIO_MARCACION) {
            throw new BadRequestException(
                    "El comentario de la marcación no puede superar " + MAX_COMENTARIO_MARCACION + " caracteres");
        }
        return normalizado;
    }

    private void aplicarComentarioMarcacion(Asistencia asistencia, String comentario) {
        // Un texto vacío no borra el comentario existente; solo un nuevo texto no vacío lo reemplaza.
        if (comentario != null) {
            asistencia.setComentarioMarcacion(comentario);
        }
    }

    private void registrarEdicionAdministrativa(Asistencia asistencia) {
        asistencia.setMarcacionEditadaAdministrativamente(true);
        asistencia.setMarcacionEditadaPor(currentUser.empleadoID());
        asistencia.setMarcacionEditadaAt(Instant.now());
    }

    private void validarNoSolapamiento(Map<String, MarcacionObjetivo> objetivos,
                                       Map<String, MarcacionValores> cambios) {
        List<MarcacionVentana> ventanas = new ArrayList<>();
        for (Map.Entry<String, MarcacionObjetivo> entry : objetivos.entrySet()) {
            MarcacionObjetivo objetivo = entry.getValue();
            MarcacionValores valores = cambios.getOrDefault(entry.getKey(),
                    new MarcacionValores(objetivo.ingreso(), objetivo.salida()));
            if (valores.ingreso() != null) {
                ventanas.add(new MarcacionVentana(entry.getKey(), valores.ingreso(), valores.salida()));
            }
        }
        ventanas.sort(Comparator.comparing(MarcacionVentana::ingreso));
        for (int i = 0; i < ventanas.size(); i++) {
            MarcacionVentana actual = ventanas.get(i);
            if (actual.salida() == null && i < ventanas.size() - 1) {
                throw new BadRequestException("Una jornada abierta no puede preceder a otro intervalo");
            }
            if (i > 0) {
                MarcacionVentana anterior = ventanas.get(i - 1);
                if (anterior.salida() != null && actual.ingreso().isBefore(anterior.salida())) {
                    throw new BadRequestException("Las marcaciones no pueden solaparse");
                }
            }
        }
    }

    private void validarDatosRelacionados(MarcacionObjetivo objetivo, MarcacionValores valores) {
        Asistencia asistencia = objetivo.asistencia();
        if (objetivo.tramo() != null) {
            AsistenciaTramo tramo = objetivo.tramo();
            validarDentroDelIntervalo(tramo.getFechaHoraInicioAlmuerzo(), tramo.getFechaHoraFinAlmuerzo(), valores,
                    "El almuerzo real quedaría fuera de la marcación");
            return;
        }
        validarDentroDelIntervalo(asistencia.getAlmuerzoRealInicio(), asistencia.getAlmuerzoRealFin(), valores,
                "El almuerzo real quedaría fuera de la marcación");
        for (SesionEstado sesion : sesionEstadoRepository.findByAsistenciaIdOrderByInicioAsc(asistencia.getId())) {
            validarDentroDelIntervalo(sesion.getInicio(), sesion.getFin(), valores,
                    "Una actividad registrada quedaría fuera de la marcación");
        }
    }

    private void validarDentroDelIntervalo(LocalDateTime inicioRelacionado, LocalDateTime finRelacionado,
                                           MarcacionValores valores, String mensaje) {
        if (inicioRelacionado == null || valores.ingreso() == null) return;
        boolean fueraPorInicio = inicioRelacionado.isBefore(valores.ingreso());
        boolean fueraPorFin = valores.salida() != null && finRelacionado != null
                && finRelacionado.isAfter(valores.salida());
        if (fueraPorInicio || fueraPorFin) throw new BadRequestException(mensaje);
    }

    private String clave(TipoRegistroMarcacion tipo, Long id) {
        return tipo.name() + ":" + id;
    }

    private LocalDateTime programado(LocalDate fecha, LocalTime hora, LocalTime inicio, boolean salida) {
        if (hora == null) return null;
        LocalDateTime value = LocalDateTime.of(fecha, hora);
        if (salida && inicio != null && !hora.isAfter(inicio)) value = value.plusDays(1);
        return value;
    }

    private List<MarcacionEditableResponse> marcacionesEditables(Asistencia asistencia) {
        if (asistencia == null) return List.of();
        List<MarcacionEditableResponse> result = new ArrayList<>();
        for (AsistenciaTramo tramo : asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(asistencia.getId())) {
            OrigenTramo origen = tramo.getOrigen();
            TipoTramoDia tipo = tramo.getTipoTramo() != null ? tramo.getTipoTramo() : tipoDesde(origen, tramo.getAjusteJornada());
            boolean base = esBase(origen);
            result.add(MarcacionEditableResponse.builder()
                    .tipoRegistro(TipoRegistroMarcacion.TRAMO_ARCHIVADO)
                    .idRegistro(tramo.getId())
                    .origen(origen)
                    .tipoTramo(tipo)
                    .esBase(base)
                    .motivo(tramo.getMotivo())
                    .entradaProgramada(tramo.getInicioProgramadoAt() != null ? tramo.getInicioProgramadoAt()
                            : programado(asistencia.getFecha(), tramo.getEntradaProgramada(), tramo.getEntradaProgramada(), false))
                    .salidaProgramada(tramo.getFinProgramadoAt() != null ? tramo.getFinProgramadoAt()
                            : programado(asistencia.getFecha(), tramo.getSalidaProgramada(), tramo.getEntradaProgramada(), true))
                    .entradaReal(tramo.getFechaHoraIngreso())
                    .salidaReal(tramo.getFechaHoraSalida())
                    .abierta(tramo.getFechaHoraIngreso() != null && tramo.getFechaHoraSalida() == null)
                    .salidaForzada(Boolean.TRUE.equals(tramo.getSalidaForzada()))
                    .build());
        }
        OrigenTramo origenActual = asistencia.getOrigenTramoActual() == null
                ? OrigenTramo.BASE : asistencia.getOrigenTramoActual();
        result.add(MarcacionEditableResponse.builder()
                .tipoRegistro(TipoRegistroMarcacion.PRINCIPAL)
                .idRegistro(asistencia.getId())
                .origen(origenActual)
                .tipoTramo(tipoDesde(origenActual, asistencia.getAjusteJornadaActual()))
                .esBase(esBase(origenActual))
                .entradaProgramada(programado(asistencia.getFecha(), asistencia.getEntradaProgramada(),
                        asistencia.getEntradaProgramada(), false))
                .salidaProgramada(programado(asistencia.getFecha(), asistencia.getSalidaProgramada(),
                        asistencia.getEntradaProgramada(), true))
                .entradaReal(asistencia.getFechaHoraIngreso())
                .salidaReal(asistencia.getFechaHoraSalida())
                .abierta(asistencia.getFechaHoraIngreso() != null && asistencia.getFechaHoraSalida() == null)
                .salidaForzada(Boolean.TRUE.equals(asistencia.getSalidaForzada()))
                .build());
        return result.stream()
                .sorted(Comparator.comparing((MarcacionEditableResponse item) -> !Boolean.TRUE.equals(item.getEsBase()))
                        .thenComparing(item -> item.getEntradaReal() != null ? item.getEntradaReal()
                                : item.getEntradaProgramada()))
                .toList();
    }

    private TipoTramoDia tipoDesde(OrigenTramo origen, AjusteJornada ajuste) {
        if (esBase(origen)) return TipoTramoDia.BASE;
        if (ajuste != null && ajuste.getRazon() == RazonAjuste.COMPENSACION) return TipoTramoDia.COMPENSABLE;
        return TipoTramoDia.EXTRA;
    }

    private boolean esBase(OrigenTramo origen) {
        return origen == OrigenTramo.BASE || origen == OrigenTramo.REEMPLAZO_BASE;
    }

    private record MarcacionObjetivo(TipoRegistroMarcacion tipo, Long id, Asistencia asistencia,
                                    AsistenciaTramo tramo) {
        LocalDateTime ingreso() {
            return tramo == null ? asistencia.getFechaHoraIngreso() : tramo.getFechaHoraIngreso();
        }

        LocalDateTime salida() {
            return tramo == null ? asistencia.getFechaHoraSalida() : tramo.getFechaHoraSalida();
        }
    }

    private record MarcacionValores(LocalDateTime ingreso, LocalDateTime salida) {}

    private record MarcacionVentana(String clave, LocalDateTime ingreso, LocalDateTime salida) {}

    // ===================== Read model del dia =====================

    @Transactional(readOnly = true)
    public DetalleDiaResponse getDia(Long idEmpleado, LocalDate fecha) {
        JornadaEfectivaResponse jornada = jornadaEfectivaResolver.resolverSiExiste(idEmpleado, fecha).orElse(null);
        Asistencia asistencia = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, fecha).orElse(null);
        List<String> roles = currentUser.roles();
        boolean ojt = esOjt(roles);
        EffectiveParams params = parametroAsistenciaResolver.resolve(roles);

        // El backend entrega los INSUMOS (tramos resueltos + politica + estado); el frontend deriva las
        // compuertas con su reloj vivo y el backend re-valida en el write. Sin booleanos puede* vencidos.
        PoliticaMarcacionResponse politica = PoliticaMarcacionResponse.builder()
                .margenAdelantoMin(params.margenAdelantoMin())
                .bloqueoTardanzaMin(params.bloqueoTardanzaMin())
                .maxMinutosPausaActiva(params.maxMinutosPausaActiva())
                .maxUsosPausaActivaDia(params.maxUsosPausaActivaDia())
                .ventanaMarcaAlmuerzoMin(VENTANA_MARCA_ALMUERZO_MIN)
                .permiteIngresoDuranteTurno(ojt)
                .build();

        DetalleDiaResponse.DetalleDiaResponseBuilder b = DetalleDiaResponse.builder()
                .idEmpleado(idEmpleado)
                .fecha(fecha)
                .tieneHorario(jornada != null)
                .politica(politica)
                .tramos(construirTramosDia(asistencia, jornada))
                .version(calcularVersion(jornada, asistencia))
                .maxMinutosPausaActiva(params.maxMinutosPausaActiva());

        if (asistencia != null) {
            SesionTotales tot = totales(asistencia.getId());
            int usosPausa = sesionEstadoRepository
                    .findByAsistenciaIdAndTipoOrderByInicioAsc(asistencia.getId(), TipoSesionEstado.PAUSA_ACTIVA).size();
            boolean jornadaCerrada = asistencia.getFechaHoraSalida() != null
                    && !tieneTramoReingresoDisponible(asistencia, jornada);
            return b
                    .idHorario(asistencia.getIdHorario())
                    .estadoActual(asistencia.getEstadoActual())
                    .fechaHoraIngreso(asistencia.getFechaHoraIngreso())
                    .fechaHoraSalida(asistencia.getFechaHoraSalida())
                    .jornadaCerrada(jornadaCerrada)
                    .minutosObjetivoDia(jornadaEfectivaResolver.minutosObjetivoContractual(asistencia.getIdEmpleado(), fecha))
                    .minutosTrabajados(asistencia.getMinutosTrabajados())
                    .minutosBalance(asistencia.getMinutosBalance())
                    .minutosExtra(asistencia.getMinutosExtra())
                    .minutosCompensados(asistencia.getMinutosCompensados())
                    .inicioAlmuerzoProgramado(asistencia.getInicioAlmuerzoProgramado())
                    .minutosAlmuerzoProgramado(minutosEntre(asistencia.getInicioAlmuerzoProgramado(), asistencia.getFinAlmuerzoProgramado()))
                    .almuerzoEstadoDesde(asistencia.getAlmuerzoEstadoDesde())
                    .almuerzoRealInicio(asistencia.getAlmuerzoRealInicio())
                    .almuerzoRealFin(asistencia.getAlmuerzoRealFin())
                    .origenAlmuerzo(asistencia.getOrigenAlmuerzo())
                    .minutosAlmuerzoTomados(asistencia.getMinutosAlmuerzoTomados())
                    .minutosServiciosHoy(tot.servicios())
                    .minutosPausaActivaHoy(tot.pausa())
                    .minutosCapacitacionHoy(tot.capacitacion())
                    .pausaActivaUsosHoy(usosPausa)
                    .sesionEnCurso(tot.enCurso())
                    .minutosServiciosTope(asistencia.getMinutosServiciosPermitidos())
                    .sesionActualTipo(tot.sesionActualTipo())
                    .sesionActualInicio(tot.sesionActualInicio())
                    .build();
        }

        Horario horario = jornada != null ? horarioRepository.findById(jornada.getIdHorario()).orElse(null) : null;
        VentanaAlmuerzo almuerzo = horario != null ? resolverAlmuerzoProgramado(horario, fecha) : null;
        return b
                .idHorario(jornada != null ? jornada.getIdHorario() : null)
                .estadoActual(EstadoAsistencia.OFFLINE)
                .jornadaCerrada(false)
                .minutosObjetivoDia(objetivoJornada(jornada))
                .minutosTrabajados(0)
                .minutosBalance(0)
                .minutosExtra(0)
                .minutosCompensados(0)
                .inicioAlmuerzoProgramado(almuerzo != null ? almuerzo.inicio() : null)
                .minutosAlmuerzoProgramado(almuerzo != null ? (int) Duration.between(almuerzo.inicio(), almuerzo.fin()).toMinutes() : null)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosHoy(0)
                .minutosPausaActivaHoy(0)
                .minutosCapacitacionHoy(0)
                .pausaActivaUsosHoy(0)
                .sesionEnCurso(false)
                .minutosServiciosTope(horario != null ? horario.getMinutosServicios() : null)
                .build();
    }

    private boolean tieneTramoReingresoDisponible(Asistencia asistencia, JornadaEfectivaResponse jornada) {
        if (jornada == null || jornada.getTramos() == null || asistencia.getFechaHoraSalida() == null) {
            return false;
        }
        LocalDateTime ahora = OperationalDateTime.nowLocalDateTime();
        return jornada.getTramos().stream()
                .filter(tramo -> tramo.getFin() != null)
                .anyMatch(tramo -> tramo.getFin().isAfter(ahora)
                        && tramo.getFin().isAfter(asistencia.getFechaHoraSalida()));
    }

    /**
     * Reporte por empleado/dia (admin/RRHH): re-deriva el desglose por tramo (misma proyeccion que el
     * read model, para cualquier fecha) + sesiones de sub-estado + tiempos muertos de presencia + totales.
     * No persiste snapshot: los insumos de un dia pasado son estables (guard de versionado de horario).
     */
    @Transactional(readOnly = true)
    public ReporteDiaResponse getReporteDia(Long idEmpleado, LocalDate fecha) {
        JornadaEfectivaResponse jornada = jornadaEfectivaResolver.resolverSiExiste(idEmpleado, fecha).orElse(null);
        Asistencia asistencia = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, fecha).orElse(null);

        List<SesionEstadoResponse> sesiones = asistencia == null ? List.of()
                : sesionEstadoRepository.findByAsistenciaIdOrderByInicioAsc(asistencia.getId()).stream()
                .map(s -> SesionEstadoResponse.builder()
                        .tipo(s.getTipo())
                        .inicio(s.getInicio())
                        .fin(s.getFin())
                        .minutos(s.getFin() == null ? null
                                : (int) Math.max(Duration.between(s.getInicio(), s.getFin()).toMinutes(), 0))
                        .creadoPor(s.getCreadoPor())
                        .build())
                .toList();

        // Almuerzo programado: de la asistencia si existe, si no del horario (dia pasado sin marca).
        Horario horarioReporte = jornada != null ? horarioRepository.findById(jornada.getIdHorario()).orElse(null) : null;
        LocalTime lunchIni = null;
        LocalTime lunchFin = null;
        if (asistencia != null && asistencia.getInicioAlmuerzoProgramado() != null) {
            lunchIni = asistencia.getInicioAlmuerzoProgramado();
            lunchFin = asistencia.getFinAlmuerzoProgramado();
        } else if (horarioReporte != null) {
            VentanaAlmuerzo va = resolverAlmuerzoProgramado(horarioReporte, fecha);
            if (va != null) { lunchIni = va.inicio(); lunchFin = va.fin(); }
        }
        List<ExcesoDiaResponse> excesos = asistencia == null ? List.of()
                : calcularExcesos(asistencia, lunchIni, lunchFin);
        List<PresenciaGapResponse> tiemposMuertos = gapsParaReporte(idEmpleado, fecha, jornada);
        TotalesDia totales = calcularTotalesDia(asistencia, jornada);

        return ReporteDiaResponse.builder()
                .idEmpleado(idEmpleado)
                .fecha(fecha)
                .tieneHorario(jornada != null)
                .jornadaCerrada(asistencia != null && asistencia.getFechaHoraSalida() != null)
                .comentarioMarcacion(asistencia != null ? asistencia.getComentarioMarcacion() : null)
                .marcacionEditadaAdministrativamente(asistencia != null
                        && Boolean.TRUE.equals(asistencia.getMarcacionEditadaAdministrativamente()))
                .marcacionEditadaPor(asistencia != null ? asistencia.getMarcacionEditadaPor() : null)
                .marcacionEditadaAt(asistencia != null ? asistencia.getMarcacionEditadaAt() : null)
                .marcaciones(marcacionesEditables(asistencia))
                .tramos(construirTramosDia(asistencia, jornada))
                .sesiones(sesiones)
                .tiemposMuertos(tiemposMuertos)
                .presencia(presenciaTramoService.intervalosDelDia(idEmpleado, fecha))
                .excesos(excesos)
                .inicioAlmuerzoProgramado(lunchIni != null ? LocalDateTime.of(fecha, lunchIni) : null)
                .finAlmuerzoProgramado(lunchFin != null ? LocalDateTime.of(fecha, lunchFin) : null)
                .almuerzoRealInicio(asistencia != null ? asistencia.getAlmuerzoRealInicio() : null)
                .almuerzoRealFin(asistencia != null ? asistencia.getAlmuerzoRealFin() : null)
                .minutosAlmuerzoTomados(asistencia != null ? asistencia.getMinutosAlmuerzoTomados() : 0)
                .minutosObjetivoDia(asistencia != null
                        ? jornadaEfectivaResolver.minutosObjetivoContractual(idEmpleado, fecha)
                        : objetivoJornada(jornada))
                .minutosTrabajados(totales.minutosTrabajados())
                .minutosBalance(totales.minutosBalance())
                .minutosExtra(asistencia != null ? asistencia.getMinutosExtra() : 0)
                .minutosCompensados(asistencia != null ? asistencia.getMinutosCompensados() : 0)
                .build();
    }

    /**
     * Recalcula los totales derivados del dia para consumidores de resumen que aun pueden tener un
     * snapshot historico generado con la regla anterior.
     */
    @Transactional(readOnly = true)
    public TotalesDia calcularTotalesDia(Long idEmpleado, LocalDate fecha) {
        JornadaEfectivaResponse jornada = jornadaEfectivaResolver.resolverSiExiste(idEmpleado, fecha).orElse(null);
        Asistencia asistencia = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, fecha).orElse(null);
        return calcularTotalesDia(asistencia, jornada);
    }

    private TotalesDia calcularTotalesDia(Asistencia asistencia, JornadaEfectivaResponse jornada) {
        if (asistencia == null) {
            return new TotalesDia(0, 0);
        }
        if (jornada == null) {
            int minutosTrabajados = safe(asistencia.getMinutosTrabajados());
            int minutosObjetivo = jornadaEfectivaResolver.minutosObjetivoContractual(
                    asistencia.getIdEmpleado(),
                    asistencia.getFecha());
            return new TotalesDia(minutosTrabajados, Math.min(minutosTrabajados - minutosObjetivo, 0));
        }
        int minutosTrabajados = calcularMinutosBaseAcreditados(asistencia, jornada, segmentosTrabajados(asistencia));
        int minutosObjetivo = jornadaEfectivaResolver.minutosObjetivoContractual(
                asistencia.getIdEmpleado(),
                asistencia.getFecha());
        int minutosBalance = Math.min(minutosTrabajados - minutosObjetivo, 0);
        return new TotalesDia(minutosTrabajados, minutosBalance);
    }

    private List<PresenciaGapResponse> gapsParaReporte(Long idEmpleado, LocalDate fecha,
                                                       JornadaEfectivaResponse jornada) {
        if (jornada == null) {
            return presenciaTramoService.gapsDelDia(idEmpleado, fecha);
        }
        TramoJornadaResponse base = jornada.getTramos().stream()
                .filter(t -> t.getInicio() != null && t.getFin() != null)
                .filter(t -> Boolean.TRUE.equals(t.getBase())
                        || t.getOrigen() == OrigenAjusteJornada.REEMPLAZO_BASE)
                .findFirst()
                .orElse(null);
        if (base == null) {
            return presenciaTramoService.gapsDelDia(idEmpleado, fecha);
        }
        return presenciaTramoService.gapsDentroDeVentana(idEmpleado, fecha, base.getInicio(), base.getFin());
    }

    /**
     * Ajuste PUNTUAL del almuerzo PROGRAMADO de un dia (admin/RRHH), desacoplado del horario base: mueve o
     * habilita/quita la ventana de almuerzo de ese dia. Se puede repetir mientras el almuerzo AUN NO se haya
     * marcado ({@code almuerzoRealInicio == null}) y la jornada no haya cerrado. El almuerzo debe caer DENTRO
     * del horario base. Recalcula el objetivo (jornada neta) por el delta de almuerzo y publica el cambio
     * para que el asesor vea la nueva ventana en vivo. {@code inicio}/{@code fin} nulos = quitar el almuerzo.
     */
    @Transactional
    public ReporteDiaResponse ajustarAlmuerzoProgramado(Long idEmpleado, LocalDate fecha, LocalTime inicio, LocalTime fin) {
        if (fecha.isBefore(OperationalDateTime.today())) {
            throw new BadRequestException("No se puede programar ni modificar el almuerzo de una fecha pasada");
        }

        Asistencia a = asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, fecha)
                .orElseGet(() -> crearAsistenciaProgramadaParaAjuste(idEmpleado, fecha, inicio, fin));
        if (a.getFechaHoraSalida() != null) {
            throw new BadRequestException("La jornada ya cerro; no se puede cambiar el almuerzo");
        }
        if (a.getAlmuerzoRealInicio() != null) {
            throw new BadRequestException("El almuerzo ya se marco ese dia; no se puede cambiar");
        }

        boolean quitar = inicio == null && fin == null;
        if (quitar) {
            a.setInicioAlmuerzoProgramado(null);
            a.setFinAlmuerzoProgramado(null);
        } else {
            validarAlmuerzoDentroDeJornada(inicio, fin, a.getEntradaProgramada(), a.getSalidaProgramada());
            a.setInicioAlmuerzoProgramado(inicio);
            a.setFinAlmuerzoProgramado(fin);
        }

        // El almuerzo es un estado informativo y sus limites se aplican al tiempo acreditado;
        // no modifica el objetivo contractual del dia.
        a.setMinutosObjetivoDia(jornadaEfectivaResolver.minutosObjetivoContractual(idEmpleado, fecha));
        recalcularMinutos(a);
        asistenciaRepository.save(a);
        publicar("EXCEPCION_HORARIO_AFECTADA", "AJUSTE_ALMUERZO", idEmpleado, fecha, a.getEstadoActual());
        return getReporteDia(idEmpleado, fecha);
    }

    private Asistencia crearAsistenciaProgramadaParaAjuste(
            Long idEmpleado,
            LocalDate fecha,
            LocalTime inicio,
            LocalTime fin
    ) {
        JornadaEfectivaResponse jornada = jornadaEfectivaResolver.resolverSiExiste(idEmpleado, fecha)
                .orElseThrow(() -> new BadRequestException(
                        "La fecha no tiene un horario laborable para programar el almuerzo"));

        TramoJornadaResponse tramoBase = jornada.getTramos().stream()
                .filter(tramo -> Boolean.TRUE.equals(tramo.getBase()))
                .findFirst()
                .orElse(null);
        if (tramoBase == null || tramoBase.getInicio() == null || tramoBase.getFin() == null) {
            throw new BadRequestException(
                    "La fecha no tiene un horario laborable para programar el almuerzo");
        }

        validarAlmuerzoDentroDeJornada(
                inicio,
                fin,
                tramoBase.getInicio().toLocalTime(),
                tramoBase.getFin().toLocalTime());
        return crearAsistencia(idEmpleado, fecha, tramoBase, jornada);
    }

    private void validarAlmuerzoDentroDeJornada(
            LocalTime inicio,
            LocalTime fin,
            LocalTime entrada,
            LocalTime salida
    ) {
        if (inicio == null && fin == null) {
            return;
        }
        if (inicio == null || fin == null) {
            throw new BadRequestException("El almuerzo debe tener inicio y fin, o quitarse por completo");
        }
        if (entrada == null || salida == null) {
            throw new BadRequestException("El dia no tiene horario base sobre el cual ubicar el almuerzo");
        }
        if (!inicio.isAfter(entrada) || !fin.isAfter(inicio) || !salida.isAfter(fin)) {
            throw new BadRequestException("El almuerzo debe caer dentro del horario base");
        }
    }

    /**
     * Excesos del dia que pesan en el balance, con su rango temporal (la "cola" sobre el tope), para la
     * linea de Incidencias: almuerzo, servicios y pausa activa. CAPACITACION no tiene tope ni exceso.
     */
    private List<ExcesoDiaResponse> calcularExcesos(Asistencia a, LocalTime lunchIni, LocalTime lunchFin) {
        List<ExcesoDiaResponse> out = new ArrayList<>();

        int tomado = safe(a.getMinutosAlmuerzoTomados());
        if (tomado > MAX_MINUTOS_ALMUERZO
                && a.getAlmuerzoRealInicio() != null && a.getAlmuerzoRealFin() != null) {
            LocalDateTime desde = a.getAlmuerzoRealInicio().plusMinutes(MAX_MINUTOS_ALMUERZO);
            if (desde.isBefore(a.getAlmuerzoRealFin())) {
                out.add(ExcesoDiaResponse.builder().tipo("ALMUERZO")
                        .inicio(desde).fin(a.getAlmuerzoRealFin())
                        .minutos((int) Duration.between(desde, a.getAlmuerzoRealFin()).toMinutes()).build());
            }
        }

        int maxPausa = parametrosGlobales().maxMinutosPausaActiva();
        if (maxPausa > 0) {
            sesionEstadoRepository
                    .findByAsistenciaIdAndTipoOrderByInicioAsc(a.getId(), TipoSesionEstado.PAUSA_ACTIVA).stream()
                    .filter(s -> s.getFin() != null)
                    .forEach(s -> {
                        int dur = (int) Math.max(Duration.between(s.getInicio(), s.getFin()).toMinutes(), 0);
                        if (dur > maxPausa) {
                            out.add(ExcesoDiaResponse.builder().tipo("PAUSA_ACTIVA")
                                    .inicio(s.getInicio().plusMinutes(maxPausa)).fin(s.getFin())
                                    .minutos(dur - maxPausa).build());
                        }
                    });
        }

        int maxServicios = a.getMinutosServiciosPermitidos() == null
                ? MAX_MINUTOS_SERVICIOS_POR_DEFECTO : Math.max(a.getMinutosServiciosPermitidos(), 0);
        int serviciosAcumulados = 0;
        for (SesionEstado sesion : sesionEstadoRepository
                .findByAsistenciaIdAndTipoOrderByInicioAsc(a.getId(), TipoSesionEstado.SERVICIOS)) {
            if (sesion.getInicio() == null || sesion.getFin() == null) {
                continue;
            }
            int duracion = (int) Math.max(Duration.between(sesion.getInicio(), sesion.getFin()).toMinutes(), 0);
            int inicioExceso = Math.max(maxServicios - serviciosAcumulados, 0);
            if (duracion > inicioExceso) {
                LocalDateTime desde = sesion.getInicio().plusMinutes(inicioExceso);
                out.add(ExcesoDiaResponse.builder().tipo("SERVICIOS")
                        .inicio(desde).fin(sesion.getFin())
                        .minutos(duracion - inicioExceso).build());
            }
            serviciosAcumulados += duracion;
        }
        return out;
    }

    /**
     * Proyeccion pura de la jornada del dia: todos los tramos (base + extras/compensables) con su tipo,
     * subestado derivado y credito. NO muta nada. El frontend deriva de aqui el tramo vigente/proximo/hueco
     * y las compuertas con su reloj. Sin jornada -> lista vacia.
     */
    private List<TramoDiaResponse> construirTramosDia(Asistencia a, JornadaEfectivaResponse jornada) {
        if (jornada == null) {
            return List.of();
        }
        LocalDateTime ahora = OperationalDateTime.nowLocalDateTime();
        List<Segmento> segmentos = a != null ? segmentosTrabajados(a) : List.of();
        boolean hayPresencia = a != null && presenciaTramoService.tienePresencia(a.getIdEmpleado(), a.getFecha());
        Map<Long, RazonAjuste> razonPorAjuste = a == null ? Map.of() : ajusteJornadaRepository
                .findByIdEmpleadoAndFechaOperativaAndEstadoOrderByInicioAsc(
                        a.getIdEmpleado(), a.getFecha(), EstadoAjusteJornada.ACTIVO)
                .stream()
                .filter(aj -> aj.getId() != null)
                .collect(Collectors.toMap(AjusteJornada::getId,
                        aj -> aj.getRazon() == null ? RazonAjuste.AMPLIACION_OPERATIVA : aj.getRazon(),
                        (x, y) -> x));

        List<TramoDiaResponse> out = new ArrayList<>();
        int minutosBaseAcreditados = a != null
                ? calcularMinutosBaseAcreditados(a, jornada, segmentos) : 0;
        boolean baseCreditoPublicado = false;
        for (TramoJornadaResponse t : jornada.getTramos()) {
            if (t.getInicio() == null || t.getFin() == null) {
                continue;
            }
            boolean esBase = Boolean.TRUE.equals(t.getBase())
                    || t.getOrigen() == OrigenAjusteJornada.REEMPLAZO_BASE;
            TipoTramoDia tipo = esBase ? TipoTramoDia.BASE
                    : (razonPorAjuste.get(t.getIdAjuste()) == RazonAjuste.COMPENSACION
                            ? TipoTramoDia.COMPENSABLE : TipoTramoDia.EXTRA);
            int credito;
            if (esBase) {
                credito = baseCreditoPublicado ? 0 : minutosBaseAcreditados;
                baseCreditoPublicado = true;
            } else {
                credito = a != null ? creditoTramo(a, t, segmentos, hayPresencia, false) : 0;
            }

            LocalDateTime ingresoReal = null, salidaReal = null;
            boolean huboMarca = false;
            for (Segmento s : segmentos) {
                if (s.ingreso() == null) {
                    continue;
                }
                LocalDateTime segFin = s.salida() != null ? s.salida() : ahora; // segmento abierto -> hasta ahora
                if (overlapMinutos(s.ingreso(), segFin, t.getInicio(), t.getFin()) <= 0) {
                    continue;
                }
                huboMarca = true;
                LocalDateTime i = s.ingreso().isAfter(t.getInicio()) ? s.ingreso() : t.getInicio();
                if (ingresoReal == null || i.isBefore(ingresoReal)) ingresoReal = i;
                if (s.salida() != null) { // salida real cerrada (un segmento abierto no aporta salidaReal)
                    LocalDateTime f = s.salida().isBefore(t.getFin()) ? s.salida() : t.getFin();
                    if (salidaReal == null || f.isAfter(salidaReal)) salidaReal = f;
                }
            }

            EstadoTramoDia estado;
            if (ahora.isBefore(t.getInicio())) {
                estado = EstadoTramoDia.PENDIENTE;
            } else if (ahora.isBefore(t.getFin())) {
                estado = EstadoTramoDia.EN_CURSO;
            } else if (credito > 0) {
                estado = EstadoTramoDia.CUMPLIDO;
            } else if (huboMarca && !esBase) {
                estado = EstadoTramoDia.ANULADO;
            } else {
                estado = EstadoTramoDia.EXPIRADO;
            }

            out.add(TramoDiaResponse.builder()
                    .idAjuste(t.getIdAjuste())
                    .tipo(tipo)
                    .inicio(t.getInicio())
                    .fin(t.getFin())
                    .estado(estado)
                    .ingresoReal(ingresoReal)
                    .salidaReal(salidaReal)
                    .minutosAcreditados(credito)
                    .build());
        }
        return out;
    }

    /** Version del read model: cambia cuando cambian los tramos o el estado de la asistencia. */
    private String calcularVersion(JornadaEfectivaResponse jornada, Asistencia asistencia) {
        List<String> firma = jornada == null ? List.of()
                : jornada.getTramos().stream()
                        .map(t -> t.getIdAjuste() + "|" + t.getInicio() + "|" + t.getFin())
                        .toList();
        return Integer.toHexString(java.util.Objects.hash(
                jornada != null ? jornada.getIdHorario() : null,
                firma,
                asistencia != null ? asistencia.getEstadoActual() : null,
                asistencia != null ? asistencia.getUpdatedAt() : null,
                asistencia != null ? asistencia.getFechaHoraIngreso() : null,
                asistencia != null ? asistencia.getFechaHoraSalida() : null));
    }

    private boolean esOjt(List<String> roles) {
        return roles != null && roles.stream().anyMatch(role -> OJT_ROLE.equalsIgnoreCase(role));
    }

    private Integer minutosEntre(LocalTime inicio, LocalTime fin) {
        if (inicio == null || fin == null) {
            return null;
        }
        return (int) Math.max(Duration.between(inicio, fin).toMinutes(), 0);
    }

    private int objetivoJornada(JornadaEfectivaResponse jornada) {
        if (jornada == null) {
            return 0;
        }
        return jornada.getTramos().stream()
                .mapToInt(t -> (int) Duration.between(t.getInicio(), t.getFin()).toMinutes())
                .sum();
    }

    /** Totales del dia por tipo de sesion; una sesion en curso (fin=null) se cuenta hasta ahora. */
    private SesionTotales totales(Long asistenciaId) {
        LocalDateTime ahora = OperationalDateTime.nowLocalDateTime();
        List<SesionEstado> sesiones = sesionEstadoRepository.findByAsistenciaIdOrderByInicioAsc(asistenciaId);
        int servicios = 0;
        int pausa = 0;
        int capacitacion = 0;
        boolean enCurso = false;
        TipoSesionEstado abiertaTipo = null;
        LocalDateTime abiertaInicio = null;
        for (SesionEstado sesion : sesiones) {
            LocalDateTime fin = sesion.getFin() != null ? sesion.getFin() : ahora;
            int minutos = (int) Math.max(Duration.between(sesion.getInicio(), fin).toMinutes(), 0);
            switch (sesion.getTipo()) {
                case SERVICIOS -> servicios += minutos;
                case PAUSA_ACTIVA -> pausa += minutos;
                case CAPACITACION -> capacitacion += minutos;
            }
            if (sesion.getFin() == null) {
                enCurso = true;
                abiertaTipo = sesion.getTipo();
                abiertaInicio = sesion.getInicio();
            }
        }
        return new SesionTotales(servicios, pausa, capacitacion, enCurso, abiertaTipo, abiertaInicio);
    }

    private record SesionTotales(int servicios, int pausa, int capacitacion, boolean enCurso,
                                 TipoSesionEstado sesionActualTipo, LocalDateTime sesionActualInicio) {}
}
