package pe.albrugroup.schedule_service.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.albrugroup.schedule_service.configuration.CurrentUser;
import pe.albrugroup.schedule_service.configuration.OperationalDateTime;
import pe.albrugroup.schedule_service.entity.AjusteJornada;
import pe.albrugroup.schedule_service.entity.Asistencia;
import pe.albrugroup.schedule_service.entity.AsistenciaTramo;
import pe.albrugroup.schedule_service.entity.DiaNoLaborable;
import pe.albrugroup.schedule_service.entity.ExcepcionHorario;
import pe.albrugroup.schedule_service.entity.enums.AlcanceDiaNoLaborable;
import pe.albrugroup.schedule_service.entity.enums.TipoDiaNoLaborable;
import pe.albrugroup.schedule_service.entity.Horario;
import pe.albrugroup.schedule_service.entity.HorarioDetalle;
import pe.albrugroup.schedule_service.entity.SesionEstado;
import pe.albrugroup.schedule_service.entity.enums.Dia;
import pe.albrugroup.schedule_service.entity.enums.EstadoAjusteJornada;
import pe.albrugroup.schedule_service.entity.enums.EstadoAsistencia;
import pe.albrugroup.schedule_service.entity.enums.OrigenAjusteJornada;
import pe.albrugroup.schedule_service.entity.enums.OrigenTramo;
import pe.albrugroup.schedule_service.entity.enums.RazonAjuste;
import pe.albrugroup.schedule_service.entity.enums.TipoExcepcionHorario;
import pe.albrugroup.schedule_service.entity.enums.TipoTramoDia;
import pe.albrugroup.schedule_service.entity.enums.TipoSesionEstado;
import pe.albrugroup.schedule_service.entity.enums.TipoRegistroMarcacion;
import pe.albrugroup.schedule_service.entity.request.asistencia.CorregirMarcacionesRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.CrearMarcacionAdministrativaRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.MarcacionPatchRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.ReabrirSalidaMarcacionRequest;
import pe.albrugroup.schedule_service.entity.response.asistencia.DetalleDiaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.IntervaloPresenciaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.PresenciaGapResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.ReporteDiaResponse;
import pe.albrugroup.schedule_service.exception.BadRequestException;
import pe.albrugroup.schedule_service.exception.ConflictException;
import pe.albrugroup.schedule_service.exception.ForbiddenException;
import pe.albrugroup.schedule_service.repository.AjusteJornadaRepository;
import pe.albrugroup.schedule_service.repository.AsistenciaRepository;
import pe.albrugroup.schedule_service.repository.AsistenciaTramoRepository;
import pe.albrugroup.schedule_service.repository.ExcepcionHorarioRepository;
import pe.albrugroup.schedule_service.repository.HorarioRepository;
import pe.albrugroup.schedule_service.repository.SesionEstadoRepository;
import pe.albrugroup.schedule_service.service.ParametroAsistenciaResolver.EffectiveParams;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MarcacionServiceTest {

    @Mock AsistenciaRepository asistenciaRepository;
    @Mock AsistenciaTramoRepository asistenciaTramoRepository;
    @Mock SesionEstadoRepository sesionEstadoRepository;
    @Mock HorarioRepository horarioRepository;
    @Mock ExcepcionHorarioRepository excepcionRepository;
    @Mock AjusteJornadaRepository ajusteRepository;
    @Mock pe.albrugroup.schedule_service.repository.DiaNoLaborableRepository diaNoLaborableRepository;
    @Mock ParametroAsistenciaResolver parametroAsistenciaResolver;
    @Mock ResumenMensualService resumenMensualService;
    @Mock CurrentUser currentUser;
    @Mock PresenciaTramoService presenciaTramoService;
    @Mock AttendanceRealtimeNotifier notifier;

    private static final long EMP = 21L;
    private static final LocalDate DIA = LocalDate.of(2026, 8, 10); // lunes

    private final AtomicReference<Asistencia> almacen = new AtomicReference<>();
    private Horario horario;
    private MarcacionService service;

    @BeforeEach
    void setUp() {
        horario = horarioTodosLosDias(LocalTime.of(8, 0), LocalTime.of(17, 0), LocalTime.of(13, 0), LocalTime.of(14, 0));
        lenient().when(currentUser.empleadoID()).thenReturn(EMP);
        lenient().when(currentUser.roles()).thenReturn(List.of("ASESOR_VENTAS"));
        lenient().when(parametroAsistenciaResolver.resolve(any())).thenReturn(EffectiveParams.builder()
                .margenAdelantoMin(5).toleranciaTardanzaMin(5).bloqueoTardanzaMin(20)
                .maxMinutosPausaActiva(5).maxUsosPausaActivaDia(1).build());
        lenient().when(horarioRepository.findHorarioVigente(EMP, DIA)).thenReturn(Optional.of(horario));
        lenient().when(horarioRepository.findById(7L)).thenReturn(Optional.of(horario));
        lenient().when(excepcionRepository.findByHorarioIdAndFecha(7L, DIA)).thenReturn(Optional.empty());
        lenient().when(ajusteRepository.findByIdEmpleadoAndFechaOperativaAndEstadoOrderByInicioAsc(
                EMP, DIA, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of());
        lenient().when(sesionEstadoRepository.findByAsistenciaIdOrderByInicioAsc(anyLong())).thenReturn(List.of());
        lenient().when(sesionEstadoRepository.findByAsistenciaIdAndTipoOrderByInicioAsc(anyLong(), any()))
                .thenReturn(List.of());
        lenient().when(asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(anyLong())).thenReturn(List.of());
        lenient().when(diaNoLaborableRepository.findByFecha(any())).thenReturn(List.of());
        // El almacen simula la fila: save la guarda, findByIdEmpleadoAndFecha la devuelve (create-then-read).
        lenient().when(asistenciaRepository.save(any(Asistencia.class))).thenAnswer(i -> {
            Asistencia a = i.getArgument(0);
            if (a.getId() == null) a.setId(1L);
            almacen.set(a);
            return a;
        });
        lenient().when(asistenciaRepository.findByIdEmpleadoAndFecha(EMP, DIA))
                .thenAnswer(i -> Optional.ofNullable(almacen.get()));
    }

    @AfterEach
    void tearDown() {
        OperationalDateTime.useClock(Clock.systemDefaultZone());
    }

    // ===================== Ingreso: ventana (margen / tolerancia / bloqueo) =====================

    @Test
    void ingresoPuntualCreaOnlineConObjetivoNeto() {
        reloj(8, 0);
        service.registrarIngreso();

        Asistencia a = almacen.get();
        assertThat(a.getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(a.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(2026, 8, 10, 8, 0));
        // Objetivo = jornada neta: (17:00-8:00) 540 - almuerzo 60 = 480.
        assertThat(a.getMinutosObjetivoDia()).isEqualTo(480);
    }

    @Test
    void ingresoAdelantadoDentroDelMargenSePermite() {
        reloj(7, 56); // 4 min antes, margen 5
        service.registrarIngreso();
        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
    }

    @Test
    void ingresoDemasiadoAdelantadoSeBloquea() {
        reloj(7, 50); // 10 min antes, margen 5
        assertThatThrownBy(() -> service.registrarIngreso())
                .isInstanceOf(BadRequestException.class);
        assertThat(almacen.get()).isNull();
    }

    @Test
    void ingresoConTardanzaMayorAlBloqueoSeRechaza() {
        reloj(8, 25); // 25 min tarde, bloqueo 20
        assertThatThrownBy(() -> service.registrarIngreso())
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void ingresoOjtDentroDelHorarioSaltaBloqueoDeTardanza() {
        when(currentUser.roles()).thenReturn(List.of("OJT"));
        reloj(8, 25); // OJT puede marcar dentro de su horario aunque supere el bloqueo regular
        service.registrarIngreso();

        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(almacen.get().getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(2026, 8, 10, 8, 25));
    }

    @Test
    void ingresoOjtFueraDelHorarioSePermite() {
        when(currentUser.roles()).thenReturn(List.of("OJT"));
        reloj(7, 50); // antes del margen de 5 min

        service.registrarIngreso();

        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(almacen.get().getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(2026, 8, 10, 7, 50));
    }

    @Test
    void programaAlmuerzoHoySinAsistenciaPreviaSinCrearMarcacionReal() {
        horarioBase(LocalTime.of(8, 0), LocalTime.of(17, 0));
        reloj(8, 0);

        service.ajustarAlmuerzoProgramado(EMP, DIA, LocalTime.of(12, 0), LocalTime.of(13, 0));

        Asistencia asistencia = almacen.get();
        assertThat(asistencia).isNotNull();
        assertThat(asistencia.getEstadoActual()).isEqualTo(EstadoAsistencia.OFFLINE);
        assertThat(asistencia.getFechaHoraIngreso()).isNull();
        assertThat(asistencia.getFechaHoraSalida()).isNull();
        assertThat(asistencia.getAlmuerzoRealInicio()).isNull();
        assertThat(asistencia.getInicioAlmuerzoProgramado()).isEqualTo(LocalTime.of(12, 0));
        assertThat(asistencia.getFinAlmuerzoProgramado()).isEqualTo(LocalTime.of(13, 0));
    }

    @Test
    void programaAlmuerzoFuturoSinAsistenciaPrevia() {
        LocalDate futuro = DIA.plusDays(1);
        horarioBase(LocalTime.of(8, 0), LocalTime.of(17, 0));
        when(horarioRepository.findHorarioVigente(EMP, futuro)).thenReturn(Optional.of(horario));
        when(excepcionRepository.findByHorarioIdAndFecha(7L, futuro)).thenReturn(Optional.empty());
        when(ajusteRepository.findByIdEmpleadoAndFechaOperativaAndEstadoOrderByInicioAsc(
                EMP, futuro, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of());
        lenient().when(asistenciaRepository.findByIdEmpleadoAndFecha(EMP, futuro))
                .thenAnswer(i -> Optional.ofNullable(almacen.get()));
        reloj(8, 0);

        service.ajustarAlmuerzoProgramado(EMP, futuro, LocalTime.of(12, 0), LocalTime.of(13, 0));

        assertThat(almacen.get().getFecha()).isEqualTo(futuro);
        assertThat(almacen.get().getFechaHoraIngreso()).isNull();
        assertThat(almacen.get().getInicioAlmuerzoProgramado()).isEqualTo(LocalTime.of(12, 0));
        assertThat(almacen.get().getFinAlmuerzoProgramado()).isEqualTo(LocalTime.of(13, 0));
    }

    @Test
    void reanclaLaAsistenciaAlHorarioBaseSinCambiarLasMarcacionesReales() {
        reloj(12, 0);
        AjusteJornada ajuste = ampliacion(707L, LocalTime.of(7, 0), LocalTime.of(18, 0));
        Asistencia asistencia = Asistencia.builder()
                .id(3900L)
                .idEmpleado(EMP)
                .idHorario(7L)
                .fecha(DIA)
                .estadoActual(EstadoAsistencia.ONLINE)
                .entradaProgramada(LocalTime.of(7, 0))
                .salidaProgramada(LocalTime.of(18, 0))
                .fechaHoraIngreso(LocalDateTime.of(DIA, LocalTime.of(6, 49)))
                .ajusteJornadaActual(ajuste)
                .origenTramoActual(OrigenTramo.JORNADA_EXTRAORDINARIA)
                .minutosObjetivoDia(0)
                .minutosTrabajados(0)
                .minutosBalance(0)
                .minutosExtra(120)
                .minutosCompensados(0)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(15)
                .minutosServiciosAcumulados(0)
                .excedioServicios(false)
                .build();
        almacen.set(asistencia);

        service.reanclarAsistenciaAlHorarioBase(EMP, DIA);

        assertThat(asistencia.getAjusteJornadaActual()).isNull();
        assertThat(asistencia.getOrigenTramoActual()).isEqualTo(OrigenTramo.BASE);
        assertThat(asistencia.getEntradaProgramada()).isEqualTo(LocalTime.of(8, 0));
        assertThat(asistencia.getSalidaProgramada()).isEqualTo(LocalTime.of(17, 0));
        assertThat(asistencia.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(6, 49)));
        assertThat(asistencia.getMinutosObjetivoDia()).isEqualTo(480);
        assertThat(asistencia.getMinutosExtra()).isZero();
        assertThat(asistencia.getMinutosCompensados()).isZero();
        verify(asistenciaRepository).save(asistencia);
    }

    @Test
    void sincronizaLaAsistenciaConUnaExcepcionDeHorarioRetroactiva() {
        reloj(12, 0);
        ExcepcionHorario excepcion = ExcepcionHorario.builder()
                .id(901L)
                .horario(horario)
                .fecha(DIA)
                .tipo(TipoExcepcionHorario.CAMBIO_COMPLETO)
                .horaEntrada(LocalTime.of(18, 0))
                .horaSalida(LocalTime.of(21, 0))
                .laborable(true)
                .motivo("Correccion retroactiva")
                .build();
        when(excepcionRepository.findByHorarioIdAndFecha(7L, DIA)).thenReturn(Optional.of(excepcion));

        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(17, 59)), 0);
        almacen.set(asistencia);

        service.sincronizarAsistenciaConJornadaEfectiva(EMP, DIA);

        assertThat(asistencia.getEntradaProgramada()).isEqualTo(LocalTime.of(18, 0));
        assertThat(asistencia.getSalidaProgramada()).isEqualTo(LocalTime.of(21, 0));
        assertThat(asistencia.getInicioAlmuerzoProgramado()).isNull();
        assertThat(asistencia.getFinAlmuerzoProgramado()).isNull();
        assertThat(asistencia.getMinutosObjetivoDia()).isEqualTo(480);
        verify(resumenMensualService).recalcularSiCorresponde(EMP, DIA);
    }

    @Test
    void sincronizaLasAsistenciasDelRangoSinCambiarLasMarcacionesReales() {
        reloj(12, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 5)), 0);
        when(asistenciaRepository.findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(
                EMP, DIA, DIA.plusDays(2))).thenReturn(List.of(asistencia));

        service.sincronizarAsistenciasConJornadaEfectiva(EMP, DIA, DIA.plusDays(2));

        assertThat(asistencia.getEntradaProgramada()).isEqualTo(LocalTime.of(8, 0));
        assertThat(asistencia.getSalidaProgramada()).isEqualTo(LocalTime.of(17, 0));
        assertThat(asistencia.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(8, 5)));
        verify(asistenciaRepository).save(asistencia);
        verify(resumenMensualService, org.mockito.Mockito.never()).recalcular(anyLong(), any(Integer.class), any(Integer.class));
    }

    @Test
    void rechazaProgramarAlmuerzoParaFechaPasadaSinCrearAsistencia() {
        reloj(8, 0);

        assertThatThrownBy(() -> service.ajustarAlmuerzoProgramado(
                EMP, DIA.minusDays(1), LocalTime.of(12, 0), LocalTime.of(13, 0)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("No se puede programar ni modificar el almuerzo de una fecha pasada");
        assertThat(almacen.get()).isNull();
    }

    @Test
    void rechazaAlmuerzoFueraDeJornadaSinCrearAsistencia() {
        horarioBase(LocalTime.of(8, 0), LocalTime.of(17, 0));
        reloj(8, 0);

        assertThatThrownBy(() -> service.ajustarAlmuerzoProgramado(
                EMP, DIA, LocalTime.of(7, 0), LocalTime.of(8, 0)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("El almuerzo debe caer dentro del horario base");
        assertThat(almacen.get()).isNull();
    }

    @Test
    void ingresoPosteriorReutilizaAsistenciaCreadaAlProgramarAlmuerzo() {
        horarioBase(LocalTime.of(8, 0), LocalTime.of(17, 0));
        reloj(8, 0);

        service.ajustarAlmuerzoProgramado(EMP, DIA, LocalTime.of(12, 0), LocalTime.of(13, 0));
        Long idAsistencia = almacen.get().getId();

        service.registrarIngreso();

        assertThat(almacen.get().getId()).isEqualTo(idAsistencia);
        assertThat(almacen.get().getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(2026, 8, 10, 8, 0));
        assertThat(almacen.get().getInicioAlmuerzoProgramado()).isEqualTo(LocalTime.of(12, 0));
        assertThat(almacen.get().getFinAlmuerzoProgramado()).isEqualTo(LocalTime.of(13, 0));
    }

    @Test
    void detalleMarcaIngresoDisponibleParaOjtDentroDelHorario() {
        when(currentUser.roles()).thenReturn(List.of("OJT"));
        reloj(8, 25);

        DetalleDiaResponse dia = service.getDia(EMP, DIA);

        // v3: el backend entrega los insumos; el gate lo deriva el frontend. OJT dentro de horario ->
        // hay tramo y la politica permite ingreso durante el turno.
        assertThat(dia.getTieneHorario()).isTrue();
        assertThat(dia.getTramos()).isNotEmpty();
        assertThat(dia.getPolitica().getPermiteIngresoDuranteTurno()).isTrue();
    }

    @Test
    void ojtPuedeMarcarIngresoSinHorarioYQuedaOperativo() {
        when(currentUser.roles()).thenReturn(List.of("OJT"));
        when(horarioRepository.findHorarioVigente(EMP, DIA)).thenReturn(Optional.empty());
        reloj(18, 30);

        DetalleDiaResponse previo = service.getDia(EMP, DIA);
        assertThat(previo.getTieneHorario()).isFalse();
        assertThat(previo.getPolitica().getPermiteIngresoDuranteTurno()).isTrue(); // OJT puede marcar sin horario

        DetalleDiaResponse dia = service.registrarIngreso();

        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(dia.getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE); // operativo se deriva de esto
    }

    @Test
    void ojtPuedeVolverAOnlineDespuesDeMarcarOffline() {
        when(currentUser.roles()).thenReturn(List.of("OJT"));
        when(horarioRepository.findHorarioVigente(EMP, DIA)).thenReturn(Optional.empty());

        reloj(18, 30);
        service.registrarIngreso();

        reloj(18, 40);
        service.registrarSalida();
        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.OFFLINE);

        reloj(18, 50);
        DetalleDiaResponse dia = service.registrarIngreso();

        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(almacen.get().getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(2026, 8, 10, 18, 50));
        assertThat(dia.getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE); // operativo se deriva de esto
    }

    @Test
    void ingresoConTardanzaDentroDelBloqueoSePermite() {
        reloj(8, 14); // 14 min tarde (< 20): permitido, sera tardanza en el reporte
        service.registrarIngreso();
        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(almacen.get().getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(2026, 8, 10, 8, 14));
    }

    // ===================== Salida: topes de entrada/salida y balance =====================

    @Test
    void salidaConAlmuerzoCompletoDaBalanceCero() {
        reloj(17, 0);
        almacen.set(asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 60));
        service.registrarSalida();

        Asistencia a = almacen.get();
        assertThat(a.getEstadoActual()).isEqualTo(EstadoAsistencia.OFFLINE);
        assertThat(a.getMinutosTrabajados()).isEqualTo(480); // 540 - 60 almuerzo
        assertThat(a.getMinutosBalance()).isZero();
    }

    @Test
    void sobreconsumoDeAlmuerzoDaBalanceNegativo() {
        reloj(17, 0);
        almacen.set(asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 72)); // 12 min de mas
        service.registrarSalida();
        assertThat(almacen.get().getMinutosBalance()).isEqualTo(-12);
    }

    @Test
    void huecoDePresenciaDentroDelAlmuerzoNoSeDescuentaDosVeces() {
        reloj(17, 12);
        almacen.set(asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(7, 58)), 61));
        when(presenciaTramoService.tienePresencia(EMP, DIA)).thenReturn(true);
        when(presenciaTramoService.intervalosDelDia(EMP, DIA)).thenReturn(List.of(
                presencia(LocalTime.of(7, 58), LocalTime.of(13, 38)),
                presencia(LocalTime.of(14, 9), LocalTime.of(17, 12))));
        when(presenciaTramoService.gapsDelDia(EMP, DIA)).thenReturn(List.of(
                PresenciaGapResponse.builder()
                        .inicio(LocalDateTime.of(DIA, LocalTime.of(13, 38)))
                        .fin(LocalDateTime.of(DIA, LocalTime.of(14, 9)))
                        .minutos(31).motivo("CIERRE_MANUAL").estadoAlDesconectar("ALMUERZO").build()));

        service.registrarSalida();

        assertThat(almacen.get().getMinutosTrabajados()).isEqualTo(479); // 540 - 61; el hueco esta dentro del almuerzo
        assertThat(almacen.get().getMinutosBalance()).isEqualTo(-1);    // 479 - 480
    }

    @Test
    void huecoOfflineDentroDelHorarioPenaliza() {
        reloj(17, 0);
        almacen.set(asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 60));
        when(presenciaTramoService.tienePresencia(EMP, DIA)).thenReturn(true);
        when(presenciaTramoService.intervalosDelDia(EMP, DIA)).thenReturn(List.of(
                presencia(LocalTime.of(8, 0), LocalTime.of(12, 0)),
                presencia(LocalTime.of(12, 10), LocalTime.of(17, 0))));
        when(presenciaTramoService.gapsDelDia(EMP, DIA)).thenReturn(List.of(
                PresenciaGapResponse.builder()
                        .inicio(LocalDateTime.of(DIA, LocalTime.of(12, 0)))
                        .fin(LocalDateTime.of(DIA, LocalTime.of(12, 10)))
                        .minutos(10).motivo("CIERRE_MANUAL").estadoAlDesconectar("OFFLINE").build()));

        service.registrarSalida();

        assertThat(almacen.get().getMinutosTrabajados()).isEqualTo(470); // 540 - 60 - 10
        assertThat(almacen.get().getMinutosBalance()).isEqualTo(-10);
    }

    @Test
    void serviciosDentroDelTopeNoDescuentanYElExcesoSi() {
        reloj(17, 0);
        almacen.set(asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 60));
        when(sesionEstadoRepository.findByAsistenciaIdOrderByInicioAsc(1L)).thenReturn(List.of(
                sesionCerrada(TipoSesionEstado.SERVICIOS, LocalTime.of(10, 0), LocalTime.of(10, 20))));
        when(sesionEstadoRepository.findByAsistenciaIdAndTipoOrderByInicioAsc(1L, TipoSesionEstado.SERVICIOS))
                .thenReturn(List.of(sesionCerrada(TipoSesionEstado.SERVICIOS, LocalTime.of(10, 0), LocalTime.of(10, 20))));

        service.registrarSalida();

        assertThat(almacen.get().getMinutosTrabajados()).isEqualTo(475); // 540 - 60 - 5 de exceso
        assertThat(almacen.get().getMinutosBalance()).isEqualTo(-5);
    }

    @Test
    void capacitacionNoGeneraDescuentoNiExceso() {
        reloj(17, 0);
        almacen.set(asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 60));
        when(sesionEstadoRepository.findByAsistenciaIdOrderByInicioAsc(1L)).thenReturn(List.of(
                sesionCerrada(TipoSesionEstado.CAPACITACION, LocalTime.of(10, 0), LocalTime.of(12, 0))));

        service.registrarSalida();

        assertThat(almacen.get().getMinutosTrabajados()).isEqualTo(480);
        assertThat(almacen.get().getMinutosBalance()).isZero();
    }

    @Test
    void trabajarDespuesDeLaSalidaSeTopaYNoDaPositivo() {
        reloj(17, 30); // marca salida 30 min despues del horario
        almacen.set(asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 60));
        service.registrarSalida();
        // Tope de salida en 17:00: trabajados = 480, balance = 0 (nunca positivo).
        assertThat(almacen.get().getMinutosTrabajados()).isEqualTo(480);
        assertThat(almacen.get().getMinutosBalance()).isZero();
    }

    @Test
    void noSePuedeMarcarSalidaConPausaActiva() {
        reloj(15, 0);
        Asistencia a = asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 0);
        a.setEstadoActual(EstadoAsistencia.SERVICIOS);
        almacen.set(a);
        assertThatThrownBy(() -> service.registrarSalida())
                .isInstanceOf(BadRequestException.class);
    }

    // ===================== Estados cronometrados: topes =====================

    @Test
    void serviciosSeBloqueaTrasSuperarElTope() {
        reloj(10, 0);
        almacen.set(asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 0));
        // Ya consumio 15 min (una sesion cerrada); cap = 15.
        when(sesionEstadoRepository.findByAsistenciaIdAndTipoOrderByInicioAsc(1L, TipoSesionEstado.SERVICIOS))
                .thenReturn(List.of(sesionCerrada(TipoSesionEstado.SERVICIOS, LocalTime.of(9, 0), LocalTime.of(9, 15))));

        assertThatThrownBy(() -> service.iniciarServicios())
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void pausaActivaSegundaVezSeBloquea() {
        reloj(10, 0);
        almacen.set(asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 0));
        // Ya uso su pausa (1 sesion); max = 1.
        when(sesionEstadoRepository.findByAsistenciaIdAndTipoOrderByInicioAsc(1L, TipoSesionEstado.PAUSA_ACTIVA))
                .thenReturn(List.of(sesionCerrada(TipoSesionEstado.PAUSA_ACTIVA, LocalTime.of(9, 0), LocalTime.of(9, 5))));

        assertThatThrownBy(() -> service.iniciarPausaActiva())
                .isInstanceOf(BadRequestException.class);
    }

    // ===================== Almuerzo: ventana y contador =====================

    @Test
    void almuerzoAntesDeLaVentanaSeBloquea() {
        reloj(12, 30); // almuerzo 13:00; ventana desde 12:45
        almacen.set(asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 0));
        assertThatThrownBy(() -> service.iniciarAlmuerzo(null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void almuerzoConBandejaVaciaArrancaContadorYFinCalculaMinutos() {
        reloj(13, 0);
        almacen.set(asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 0));
        service.iniciarAlmuerzo(pe.albrugroup.schedule_service.entity.request.asistencia.IniciarAlmuerzoRequest.builder()
                .bandejaVacia(true).build());
        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ALMUERZO);
        assertThat(almacen.get().getAlmuerzoRealInicio()).isEqualTo(LocalDateTime.of(2026, 8, 10, 13, 0));

        reloj(14, 12); // vuelve 72 min despues
        service.finalizarAlmuerzo();
        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(almacen.get().getMinutosAlmuerzoTomados()).isEqualTo(72);
    }

    // ===================== Horas extra (dia partido) =====================

    @Test
    void periodoAdicionalCuentaComoHorasExtraSinTocarLaBase() {
        // Base 8-17 ya cerrada (480 trabajados). GTR abre ampliacion 19-21.
        Asistencia base = asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 60);
        base.setFechaHoraSalida(LocalDateTime.of(2026, 8, 10, 17, 0));
        base.setEstadoActual(EstadoAsistencia.OFFLINE);
        base.setMinutosTrabajados(480);
        base.setMinutosBalance(0);
        base.setOrigenTramoActual(OrigenTramo.BASE);
        almacen.set(base);

        AjusteJornada ampliacion = AjusteJornada.builder()
                .id(50L).idEmpleado(EMP).horario(horario).fechaOperativa(DIA)
                .inicio(LocalDateTime.of(2026, 8, 10, 19, 0)).fin(LocalDateTime.of(2026, 8, 10, 21, 0))
                .estado(EstadoAjusteJornada.ACTIVO).origen(OrigenAjusteJornada.TRAMO_ADICIONAL)
                .razon(RazonAjuste.AMPLIACION_OPERATIVA).motivo("Período extra").creadoPor(99L)
                .build();
        lenient().when(ajusteRepository.findByIdEmpleadoAndFechaOperativaAndEstadoOrderByInicioAsc(
                EMP, DIA, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of(ampliacion));
        lenient().when(ajusteRepository.findById(50L)).thenReturn(Optional.of(ampliacion));

        // Los tramos archivados se acumulan en una lista viva.
        List<AsistenciaTramo> tramos = new java.util.ArrayList<>();
        when(asistenciaTramoRepository.save(any(AsistenciaTramo.class))).thenAnswer(i -> {
            AsistenciaTramo t = i.getArgument(0);
            tramos.add(t);
            return t;
        });
        when(asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(anyLong())).thenReturn(tramos);

        reloj(19, 0);
        service.registrarIngreso(); // re-ingreso al tramo extra
        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(almacen.get().getOrigenTramoActual()).isEqualTo(OrigenTramo.TRAMO_ADICIONAL);

        reloj(21, 0);
        DetalleDiaResponse dia = service.registrarSalida();

        Asistencia a = almacen.get();
        assertThat(a.getMinutosTrabajados()).isEqualTo(480); // base intacta
        assertThat(a.getMinutosExtra()).isEqualTo(120);      // 19-21 -> horas extra
        assertThat(a.getMinutosBalance()).isZero();
        // v3: el dia expone la jornada resuelta (base + extra) con su tipo.
        assertThat(dia.getTramos()).hasSize(2);
        assertThat(dia.getTramos().get(0).getTipo()).isEqualTo(TipoTramoDia.BASE);
        assertThat(dia.getTramos().get(1).getTipo()).isEqualTo(TipoTramoDia.EXTRA);
    }

    @Test
    void tramoDeCompensacionCuentaComoCompensadoNoComoExtra() {
        // Base 8-17 cerrada pero corta (450 trabajados, debe 30 -> balance -30). Se abre COMPENSACION 19-19:30.
        Asistencia base = asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 90);
        base.setFechaHoraSalida(LocalDateTime.of(2026, 8, 10, 17, 0));
        base.setEstadoActual(EstadoAsistencia.OFFLINE);
        base.setMinutosTrabajados(450);
        base.setMinutosBalance(-30);
        base.setOrigenTramoActual(OrigenTramo.BASE);
        almacen.set(base);

        AjusteJornada compensacion = AjusteJornada.builder()
                .id(60L).idEmpleado(EMP).horario(horario).fechaOperativa(DIA)
                .inicio(LocalDateTime.of(2026, 8, 10, 19, 0)).fin(LocalDateTime.of(2026, 8, 10, 19, 30))
                .estado(EstadoAjusteJornada.ACTIVO).origen(OrigenAjusteJornada.TRAMO_ADICIONAL)
                .razon(RazonAjuste.COMPENSACION).motivo("Recupera 30 min").creadoPor(99L)
                .build();
        lenient().when(ajusteRepository.findByIdEmpleadoAndFechaOperativaAndEstadoOrderByInicioAsc(
                EMP, DIA, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of(compensacion));
        lenient().when(ajusteRepository.findById(60L)).thenReturn(Optional.of(compensacion));

        List<AsistenciaTramo> tramos = new java.util.ArrayList<>();
        when(asistenciaTramoRepository.save(any(AsistenciaTramo.class))).thenAnswer(i -> {
            AsistenciaTramo t = i.getArgument(0);
            tramos.add(t);
            return t;
        });
        when(asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(anyLong())).thenReturn(tramos);

        reloj(19, 0);
        service.registrarIngreso();
        reloj(19, 30);
        DetalleDiaResponse dia = service.registrarSalida();

        Asistencia a = almacen.get();
        assertThat(a.getMinutosTrabajados()).isEqualTo(450);   // base intacta
        assertThat(a.getMinutosExtra()).isZero();              // NO es hora extra
        assertThat(a.getMinutosCompensados()).isEqualTo(30);   // va a su propia cubeta
        assertThat(a.getMinutosBalance()).isEqualTo(-30);      // el balance diario no cambia (neutraliza en el mes)
        assertThat(dia.getMinutosCompensados()).isEqualTo(30);
    }

    // ===================== Horas extra (tramo contiguo = sesion continua) =====================

    @Test
    void extraAntesContiguoSeAnclaAlBaseYCuentaComoExtra() {
        // Base 13:00-18:00 (sin almuerzo). Extra 12:00-13:00 pegado a la entrada base. Marca 12:22 y sigue
        // trabajando hasta 18:05 SIN OFFLINE -> una sola sesion. Tardanza/objetivo contra el base 13:00.
        horarioBase(LocalTime.of(13, 0), LocalTime.of(18, 0));
        stubAjustes(ampliacion(70L, LocalTime.of(12, 0), LocalTime.of(13, 0)));

        reloj(12, 22);
        service.registrarIngreso();
        Asistencia a = almacen.get();
        assertThat(a.getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(a.getEntradaProgramada()).isEqualTo(LocalTime.of(13, 0)); // anclado al base, no al extra
        assertThat(a.getSalidaProgramada()).isEqualTo(LocalTime.of(18, 0));
        assertThat(a.getOrigenTramoActual()).isEqualTo(OrigenTramo.BASE);
        assertThat(a.getMinutosObjetivoDia()).isEqualTo(300);

        reloj(18, 5);
        service.registrarSalida();
        a = almacen.get();
        assertThat(a.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(2026, 8, 10, 12, 22)); // marca real
        assertThat(a.getFechaHoraSalida()).isEqualTo(LocalDateTime.of(2026, 8, 10, 18, 5));
        assertThat(a.getMinutosTrabajados()).isEqualTo(300); // base completa
        assertThat(a.getMinutosExtra()).isEqualTo(38);        // 12:22-13:00
        assertThat(a.getMinutosBalance()).isZero();
    }

    @Test
    void extraDespuesContiguoSeAnclaAlBaseYCuentaComoExtra() {
        // Base 13:00-18:00. Extra 18:00-20:00 pegado a la salida base. Marca 12:59, se queda hasta 20:01
        // SIN marcar OFFLINE al cruzar las 18:00 -> sesion continua.
        horarioBase(LocalTime.of(13, 0), LocalTime.of(18, 0));
        stubAjustes(ampliacion(71L, LocalTime.of(18, 0), LocalTime.of(20, 0)));

        reloj(12, 59);
        service.registrarIngreso();
        Asistencia a = almacen.get();
        assertThat(a.getEntradaProgramada()).isEqualTo(LocalTime.of(13, 0));
        assertThat(a.getSalidaProgramada()).isEqualTo(LocalTime.of(18, 0));
        assertThat(a.getOrigenTramoActual()).isEqualTo(OrigenTramo.BASE);
        assertThat(a.getMinutosObjetivoDia()).isEqualTo(300);

        reloj(20, 1);
        service.registrarSalida();
        a = almacen.get();
        assertThat(a.getMinutosTrabajados()).isEqualTo(300);
        assertThat(a.getMinutosExtra()).isEqualTo(120); // 18:00-20:00
        assertThat(a.getMinutosBalance()).isZero();
    }

    @Test
    void extraEnAmbosBordesContiguosEnUnaSolaSesion() {
        // Extra antes (12:00-13:00) Y despues (18:00-20:00) del base 13:00-18:00, sesion continua 12:22-20:01.
        horarioBase(LocalTime.of(13, 0), LocalTime.of(18, 0));
        stubAjustes(ampliacion(72L, LocalTime.of(12, 0), LocalTime.of(13, 0)),
                ampliacion(73L, LocalTime.of(18, 0), LocalTime.of(20, 0)));

        reloj(12, 22);
        service.registrarIngreso();
        assertThat(almacen.get().getOrigenTramoActual()).isEqualTo(OrigenTramo.BASE);

        reloj(20, 1);
        service.registrarSalida();
        Asistencia a = almacen.get();
        assertThat(a.getMinutosTrabajados()).isEqualTo(300);
        assertThat(a.getMinutosExtra()).isEqualTo(38 + 120);
        assertThat(a.getMinutosBalance()).isZero();
    }

    @Test
    void extraConHuecoAnclaAlBaseYRedistribuyeCredito() {
        // Extra 09:00-10:00 DISJUNTO del base 13:00-18:00 (hay hueco). Bajo redistribucion por tramo, la
        // primera marca (en el extra) ANCLA AL BASE; el credito se reparte por ventana. Marca 08:58->10:03
        // (extra, OFFLINE real), luego 13:03->17:58 (base). El extra cuenta (cierre real) y el base deja
        // su deficit. Mismos totales finales que el flujo viejo (295 / 60 / -5).
        horarioBase(LocalTime.of(13, 0), LocalTime.of(18, 0));
        stubAjustes(ampliacion(74L, LocalTime.of(9, 0), LocalTime.of(10, 0)));
        List<AsistenciaTramo> tramos = new java.util.ArrayList<>();
        when(asistenciaTramoRepository.save(any(AsistenciaTramo.class))).thenAnswer(i -> {
            AsistenciaTramo t = i.getArgument(0);
            tramos.add(t);
            return t;
        });
        when(asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(anyLong())).thenReturn(tramos);

        reloj(8, 58); // 2 min antes del extra (margen 5): permitido; ancla al base
        service.registrarIngreso();
        Asistencia a = almacen.get();
        assertThat(a.getOrigenTramoActual()).isEqualTo(OrigenTramo.BASE);       // ancla al base, no al extra
        assertThat(a.getEntradaProgramada()).isEqualTo(LocalTime.of(13, 0));
        assertThat(a.getMinutosObjetivoDia()).isEqualTo(300);                    // objetivo = neta base

        reloj(10, 3);
        service.registrarSalida(); // OFFLINE real dentro del extra: cierre coherente
        assertThat(almacen.get().getMinutosExtra()).isEqualTo(60);              // 09:00-10:00 acreditado
        assertThat(almacen.get().getMinutosBalance()).isEqualTo(-300);          // base aun sin trabajar -> deficit total

        reloj(13, 3); // re-ingreso al base (3 min tarde, dentro del bloqueo)
        service.registrarIngreso();
        a = almacen.get();
        assertThat(a.getOrigenTramoActual()).isEqualTo(OrigenTramo.BASE);
        assertThat(a.getEntradaProgramada()).isEqualTo(LocalTime.of(13, 0)); // tardanza contra el base
        assertThat(a.getMinutosObjetivoDia()).isEqualTo(300);

        reloj(17, 58);
        service.registrarSalida();
        a = almacen.get();
        assertThat(a.getMinutosTrabajados()).isEqualTo(295); // 13:03-17:58
        assertThat(a.getMinutosExtra()).isEqualTo(60);         // 09:00-10:00, intacto
        assertThat(a.getMinutosBalance()).isEqualTo(-5);       // 3 tarde, solo contra el base
    }

    // ===================== Multi-tramo con hueco (redistribucion por tramo) =====================

    @Test
    void extraAntesConHuecoDeCorridoAcreditaBaseYExtraEnUnaMarca() {
        // Extra 08:00-13:00 + base 14:00-18:00 (hueco 13-14). Trabaja de corrido: UNA marca de ingreso
        // (08:00) y UNA de salida (18:00). El hueco se excluye; base y extra se acreditan por separado.
        horarioBase(LocalTime.of(14, 0), LocalTime.of(18, 0));
        stubAjustes(ampliacion(80L, LocalTime.of(8, 0), LocalTime.of(13, 0)));

        reloj(8, 0);
        service.registrarIngreso();
        Asistencia a = almacen.get();
        assertThat(a.getOrigenTramoActual()).isEqualTo(OrigenTramo.BASE); // ancla al base, no al extra
        assertThat(a.getMinutosObjetivoDia()).isEqualTo(240);             // neta base 14-18

        reloj(18, 0);
        service.registrarSalida();
        a = almacen.get();
        assertThat(a.getMinutosTrabajados()).isEqualTo(240); // base 14-18 completo
        assertThat(a.getMinutosExtra()).isEqualTo(300);       // extra 08-13
        assertThat(a.getMinutosBalance()).isZero();           // hueco 13-14 no cuenta ni penaliza
    }

    @Test
    void extraAntesAbandonadoSeAnulaYNoAfectaAlBase() {
        // Marca el extra 08:00 y lo abandona (nunca marca salida); vuelve 14:05 para el base. El cierre
        // forzado del extra colgado (sin salida real) lo ANULA a 0; el base se marca normal y cuenta.
        horarioBase(LocalTime.of(14, 0), LocalTime.of(18, 0));
        stubAjustes(ampliacion(81L, LocalTime.of(8, 0), LocalTime.of(13, 0)));
        List<AsistenciaTramo> tramos = new java.util.ArrayList<>();
        when(asistenciaTramoRepository.save(any(AsistenciaTramo.class))).thenAnswer(i -> {
            AsistenciaTramo t = i.getArgument(0);
            tramos.add(t);
            return t;
        });
        when(asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(anyLong())).thenReturn(tramos);

        reloj(8, 0);
        service.registrarIngreso(); // ingreso al extra (anclado al base)

        reloj(14, 5); // vuelve para el base sin haber marcado salida del extra
        service.registrarIngreso(); // fuerza cierre del extra colgado + re-ingreso al base
        assertThat(almacen.get().getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(almacen.get().getMinutosExtra()).isZero(); // extra abandonado -> anulado

        reloj(18, 0);
        service.registrarSalida();
        Asistencia a = almacen.get();
        assertThat(a.getMinutosTrabajados()).isEqualTo(235); // base 14:05-18:00
        assertThat(a.getMinutosExtra()).isZero();              // extra sigue anulado
        assertThat(a.getMinutosBalance()).isEqualTo(-5);       // 5 min tarde al base
    }

    // ===================== Reporte por dia (tramos + sesiones + tiempos muertos) =====================

    @Test
    void reporteDiaConsolidaTramosSesionesYTiemposMuertos() {
        // Base 8-17 cerrado; una sesion de SERVICIOS 10:00-10:10 y un tiempo muerto de presencia 12:00-12:30.
        Asistencia base = asistenciaOnline(LocalDateTime.of(2026, 8, 10, 8, 0), 60);
        base.setFechaHoraSalida(LocalDateTime.of(2026, 8, 10, 17, 0));
        base.setEstadoActual(EstadoAsistencia.OFFLINE);
        base.setMinutosTrabajados(480);
        base.setMinutosBalance(0);
        base.setOrigenTramoActual(OrigenTramo.BASE);
        almacen.set(base);
        when(sesionEstadoRepository.findByAsistenciaIdOrderByInicioAsc(1L)).thenReturn(List.of(
                sesionCerrada(TipoSesionEstado.SERVICIOS, LocalTime.of(10, 0), LocalTime.of(10, 10))));
        when(presenciaTramoService.gapsDelDia(EMP, DIA)).thenReturn(List.of(
                PresenciaGapResponse.builder()
                        .inicio(LocalDateTime.of(2026, 8, 10, 12, 0))
                        .fin(LocalDateTime.of(2026, 8, 10, 12, 30))
                        .minutos(30).motivo("INACTIVIDAD").estadoAlDesconectar("ONLINE").build()));
        when(presenciaTramoService.gapsDentroDeVentana(anyLong(), any(), any(), any())).thenReturn(List.of(
                PresenciaGapResponse.builder()
                        .inicio(LocalDateTime.of(2026, 8, 10, 12, 0))
                        .fin(LocalDateTime.of(2026, 8, 10, 12, 30))
                        .minutos(30).motivo("INACTIVIDAD").estadoAlDesconectar("ONLINE").build()));
        reloj(17, 30); // despues del cierre

        ReporteDiaResponse r = service.getReporteDia(EMP, DIA);

        assertThat(r.getTramos()).hasSize(1);
        assertThat(r.getTramos().get(0).getTipo()).isEqualTo(TipoTramoDia.BASE);
        assertThat(r.getSesiones()).hasSize(1);
        assertThat(r.getSesiones().get(0).getMinutos()).isEqualTo(10);
        assertThat(r.getTiemposMuertos()).hasSize(1);
        assertThat(r.getTiemposMuertos().get(0).getMinutos()).isEqualTo(30);
        assertThat(r.getTiemposMuertos().get(0).getMotivo()).isEqualTo("INACTIVIDAD");
        assertThat(r.getMinutosTrabajados()).isEqualTo(480);
        assertThat(r.getJornadaCerrada()).isTrue();
    }

    // ===================== Corrimiento por tardanza (REEMPLAZO_BASE) =====================

    @Test
    void corrimientoParcialMantieneObjetivoBaseYDejaDeficit() {
        // Base 08:00-17:00 (neta 480). Corrimiento COMPENSABLE que mueve SOLO el ingreso a 09:00 (misma
        // salida 17:00): la ventana se acorta pero el objetivo del dia sigue siendo la neta base (480),
        // NO la ventana corrida (que daria 420). Asi la hora perdida queda como deficit por compensar.
        stubAjustes(corrimiento(50L, LocalTime.of(9, 0), LocalTime.of(17, 0)));
        reloj(9, 0);
        service.registrarIngreso();

        Asistencia a = almacen.get();
        assertThat(a.getOrigenTramoActual()).isEqualTo(OrigenTramo.REEMPLAZO_BASE);
        assertThat(a.getEntradaProgramada()).isEqualTo(LocalTime.of(9, 0)); // la ventana si se corrio
        assertThat(a.getMinutosObjetivoDia()).isEqualTo(480);               // pero el objetivo es la neta base
    }

    // ===================== Dia no laborable =====================

    @Test
    void diaLibreGlobalImpideMarcarIngreso() {
        reloj(8, 0);
        DiaNoLaborable feriado = DiaNoLaborable.builder()
                .alcance(AlcanceDiaNoLaborable.GLOBAL).refId(null).fecha(DIA)
                .laborable(false).tipo(TipoDiaNoLaborable.FERIADO).build();
        when(diaNoLaborableRepository.findByFecha(DIA)).thenReturn(List.of(feriado));

        assertThatThrownBy(() -> service.registrarIngreso())
                .isInstanceOf(BadRequestException.class);
        assertThat(almacen.get()).isNull();
    }

    // ===================== Correccion administrativa de marcaciones =====================

    @Test
    void corrigeEntradaYSalidaDeJornadaCerrada() {
        reloj(18, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        asistencia.setFechaHoraSalida(LocalDateTime.of(DIA, LocalTime.of(17, 0)));
        almacen.set(asistencia);

        service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        LocalDateTime.of(DIA, LocalTime.of(8, 15)), LocalDateTime.of(DIA, LocalTime.of(17, 30)))
        )));

        assertThat(asistencia.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(8, 15)));
        assertThat(asistencia.getFechaHoraSalida()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(17, 30)));
        verify(resumenMensualService).recalcularSiCorresponde(EMP, DIA);
    }

    @Test
    void guardaYReemplazaElComentarioDiarioDeLaCorreccion() {
        reloj(18, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        asistencia.setFechaHoraSalida(LocalDateTime.of(DIA, LocalTime.of(17, 0)));
        almacen.set(asistencia);

        ReporteDiaResponse reporteInicial = service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        LocalDateTime.of(DIA, LocalTime.of(8, 15)), LocalDateTime.of(DIA, LocalTime.of(17, 15)))
        ), "  Primer comentario  "));

        assertThat(asistencia.getComentarioMarcacion()).isEqualTo("Primer comentario");
        assertThat(asistencia.getMarcacionEditadaAdministrativamente()).isTrue();
        assertThat(asistencia.getMarcacionEditadaPor()).isEqualTo(EMP);
        assertThat(asistencia.getMarcacionEditadaAt()).isNotNull();
        assertThat(reporteInicial.getComentarioMarcacion()).isEqualTo("Primer comentario");
        assertThat(reporteInicial.getMarcacionEditadaPor()).isEqualTo(EMP);

        service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        LocalDateTime.of(DIA, LocalTime.of(8, 20)), LocalDateTime.of(DIA, LocalTime.of(17, 20)))
        ), "Comentario final"));

        assertThat(asistencia.getComentarioMarcacion()).isEqualTo("Comentario final");
    }

    @Test
    void comentarioVacioConservaElComentarioDiarioAnterior() {
        reloj(18, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        asistencia.setFechaHoraSalida(LocalDateTime.of(DIA, LocalTime.of(17, 0)));
        almacen.set(asistencia);

        service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        LocalDateTime.of(DIA, LocalTime.of(8, 15)), LocalDateTime.of(DIA, LocalTime.of(17, 15)))
        ), "Comentario vigente"));
        service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        LocalDateTime.of(DIA, LocalTime.of(8, 20)), LocalDateTime.of(DIA, LocalTime.of(17, 20)))
        ), "   "));

        assertThat(asistencia.getComentarioMarcacion()).isEqualTo("Comentario vigente");
    }

    @Test
    void rechazaComentarioDeMarcacionMayorAlLimite() {
        reloj(18, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        asistencia.setFechaHoraSalida(LocalDateTime.of(DIA, LocalTime.of(17, 0)));
        almacen.set(asistencia);

        assertThatThrownBy(() -> service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        LocalDateTime.of(DIA, LocalTime.of(8, 15)), LocalDateTime.of(DIA, LocalTime.of(17, 15)))
        ), "x".repeat(501))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("500");
    }

    @Test
    void jornadaAbiertaPermiteCorregirEntradaYSalidaManual() {
        reloj(18, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        almacen.set(asistencia);

        service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        LocalDateTime.of(DIA, LocalTime.of(8, 20)), null)
        )));

        assertThat(asistencia.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(8, 20)));
        assertThat(asistencia.getFechaHoraSalida()).isNull();
        service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        null, LocalDateTime.of(DIA, LocalTime.of(17, 0)))
        )));

        assertThat(asistencia.getFechaHoraSalida()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(17, 0)));
        assertThat(asistencia.getSalidaForzada()).isFalse();
        assertThat(asistencia.getEstadoActual()).isEqualTo(EstadoAsistencia.OFFLINE);
        verify(presenciaTramoService).registrarCierreManual(EMP, DIA, null,
                LocalDateTime.of(DIA, LocalTime.of(17, 0)));
    }

    @Test
    void reemplazaSalidaAutomaticaPorSalidaManual() {
        reloj(18, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        asistencia.setFechaHoraSalida(LocalDateTime.of(DIA, LocalTime.of(16, 30)));
        asistencia.setSalidaForzada(true);
        asistencia.setEstadoActual(EstadoAsistencia.OFFLINE);
        almacen.set(asistencia);

        service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        null, LocalDateTime.of(DIA, LocalTime.of(17, 0)))
        )));

        assertThat(asistencia.getFechaHoraSalida()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(17, 0)));
        assertThat(asistencia.getSalidaForzada()).isFalse();
        verify(presenciaTramoService).registrarCierreManual(EMP, DIA,
                LocalDateTime.of(DIA, LocalTime.of(16, 30)),
                LocalDateTime.of(DIA, LocalTime.of(17, 0)));
    }

    @Test
    void reabreUnaSalidaManualOfflineYReabreLaPresencia() {
        reloj(18, 0);
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));
        LocalDateTime salida = LocalDateTime.of(DIA, LocalTime.of(17, 0));
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        asistencia.setFechaHoraSalida(salida);
        asistencia.setSalidaForzada(false);
        asistencia.setEstadoActual(EstadoAsistencia.OFFLINE);
        asistencia.setMinutosTrabajados(480);
        almacen.set(asistencia);

        service.reabrirSalidaAdministrativa(EMP, DIA,
                new ReabrirSalidaMarcacionRequest("Salida registrada por error"));

        assertThat(asistencia.getFechaHoraSalida()).isNull();
        assertThat(asistencia.getSalidaForzada()).isNull();
        assertThat(asistencia.getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
        assertThat(asistencia.getMinutosTrabajados()).isZero();
        assertThat(asistencia.getMinutosBalance()).isEqualTo(-480);
        assertThat(asistencia.getComentarioMarcacion()).isEqualTo("Salida registrada por error");
        verify(presenciaTramoService).reabrirCierreManual(EMP, DIA, salida);
        verify(resumenMensualService).recalcularSiCorresponde(EMP, DIA);
    }

    @Test
    void rrhhNoPuedeReabrirUnaSalidaAdministrativa() {
        when(currentUser.roles()).thenReturn(List.of("RRHH"));

        assertThatThrownBy(() -> service.reabrirSalidaAdministrativa(EMP, DIA, null))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("ADMINISTRADOR");
    }

    @Test
    void corrigeTramoArchivadoSinModificarLaMarcacionPrincipal() {
        reloj(18, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(13, 0)), 0);
        asistencia.setFechaHoraSalida(LocalDateTime.of(DIA, LocalTime.of(17, 0)));
        almacen.set(asistencia);
        AsistenciaTramo archivado = AsistenciaTramo.builder()
                .id(44L).asistencia(asistencia).origen(OrigenTramo.BASE).tipoTramo(TipoTramoDia.BASE)
                .fechaHoraIngreso(LocalDateTime.of(DIA, LocalTime.of(8, 0)))
                .fechaHoraSalida(LocalDateTime.of(DIA, LocalTime.of(12, 0)))
                .build();
        when(asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(1L)).thenReturn(List.of(archivado));

        service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.TRAMO_ARCHIVADO, 44L,
                        LocalDateTime.of(DIA, LocalTime.of(8, 15)), LocalDateTime.of(DIA, LocalTime.of(12, 15)))
        )));

        assertThat(archivado.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(8, 15)));
        assertThat(archivado.getFechaHoraSalida()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(12, 15)));
        assertThat(asistencia.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(13, 0)));
    }

    @Test
    void rechazaSalidaManualEnElFuturoDuranteElDiaActual() {
        reloj(16, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        almacen.set(asistencia);

        assertThatThrownBy(() -> service.corregirMarcaciones(EMP, DIA, new CorregirMarcacionesRequest(List.of(
                new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                        null, LocalDateTime.of(DIA, LocalTime.of(17, 0)))
        )))).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("futuro");
    }

    @Test
    void rechazaSolapamientosFechasFuturasYCorreccionesSinValores() {
        reloj(8, 0);
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        asistencia.setFechaHoraSalida(LocalDateTime.of(DIA, LocalTime.of(12, 0)));
        almacen.set(asistencia);

        assertThatThrownBy(() -> service.corregirMarcaciones(EMP, DIA.plusDays(1),
                new CorregirMarcacionesRequest(List.of(
                        new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L,
                                LocalDateTime.of(DIA.plusDays(1), LocalTime.of(8, 0)), null)
                )))).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("fecha futura");

        assertThatThrownBy(() -> service.corregirMarcaciones(EMP, DIA,
                new CorregirMarcacionesRequest(List.of(
                        new MarcacionPatchRequest(TipoRegistroMarcacion.PRINCIPAL, 1L, null, null)
                )))).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("entrada o una salida");
    }

    @Test
    void administradorCreaMarcacionRealEnDiaSinAsistencia() {
        reloj(18, 0);
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));

        service.crearMarcacionAdministrativa(EMP, DIA, new CrearMarcacionAdministrativaRequest(
                LocalDateTime.of(DIA, LocalTime.of(8, 0)),
                LocalDateTime.of(DIA, LocalTime.of(17, 0)),
                null,
                null,
                "Marcación ingresada por RRHH"
        ));

        Asistencia creada = almacen.get();
        assertThat(creada).isNotNull();
        assertThat(creada.getIdEmpleado()).isEqualTo(EMP);
        assertThat(creada.getFecha()).isEqualTo(DIA);
        assertThat(creada.getIdHorario()).isEqualTo(7L);
        assertThat(creada.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(8, 0)));
        assertThat(creada.getFechaHoraSalida()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(17, 0)));
        assertThat(creada.getComentarioMarcacion()).isEqualTo("Marcación ingresada por RRHH");
        assertThat(creada.getMarcacionEditadaAdministrativamente()).isTrue();
        assertThat(creada.getMarcacionEditadaPor()).isEqualTo(EMP);
        assertThat(creada.getMarcacionEditadaAt()).isNotNull();
        assertThat(creada.getSalidaForzada()).isFalse();
        assertThat(creada.getEstadoActual()).isEqualTo(EstadoAsistencia.OFFLINE);
        verify(resumenMensualService).recalcularSiCorresponde(EMP, DIA);
    }

    @Test
    void administradorReutilizaFilaSinMarcacionReal() {
        reloj(18, 0);
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));
        Asistencia existente = Asistencia.builder()
                .id(77L).idEmpleado(EMP).idHorario(7L).fecha(DIA)
                .estadoActual(EstadoAsistencia.OFFLINE)
                .entradaProgramada(LocalTime.of(8, 0)).salidaProgramada(LocalTime.of(17, 0))
                .minutosObjetivoDia(480).minutosTrabajados(0).minutosBalance(-480)
                .salidaForzada(false).build();
        almacen.set(existente);

        service.crearMarcacionAdministrativa(EMP, DIA, new CrearMarcacionAdministrativaRequest(
                LocalDateTime.of(DIA, LocalTime.of(8, 0)),
                LocalDateTime.of(DIA, LocalTime.of(17, 0)),
                null,
                null
        ));

        assertThat(almacen.get().getId()).isEqualTo(77L);
        assertThat(almacen.get().getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(8, 0)));
        assertThat(almacen.get().getFechaHoraSalida()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(17, 0)));
    }

    @Test
    void administradorCreaMarcacionRealConAlmuerzoProgramado() {
        reloj(18, 0);
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));

        service.crearMarcacionAdministrativa(EMP, DIA, new CrearMarcacionAdministrativaRequest(
                LocalDateTime.of(DIA, LocalTime.of(8, 0)),
                LocalDateTime.of(DIA, LocalTime.of(17, 0)),
                LocalDateTime.of(DIA, LocalTime.of(13, 10)),
                LocalDateTime.of(DIA, LocalTime.of(14, 0))
        ));

        assertThat(almacen.get().getAlmuerzoRealInicio()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(13, 10)));
        assertThat(almacen.get().getAlmuerzoRealFin()).isEqualTo(LocalDateTime.of(DIA, LocalTime.of(14, 0)));
        assertThat(almacen.get().getMinutosAlmuerzoTomados()).isEqualTo(50);
    }

    @Test
    void rechazaMarcacionAdministrativaSinRolAdministrador() {
        reloj(18, 0);
        when(currentUser.roles()).thenReturn(List.of("RRHH"));

        assertThatThrownBy(() -> service.crearMarcacionAdministrativa(EMP, DIA,
                new CrearMarcacionAdministrativaRequest(
                        LocalDateTime.of(DIA, LocalTime.of(8, 0)), LocalDateTime.of(DIA, LocalTime.of(17, 0)), null, null)))
                .isInstanceOf(ForbiddenException.class);
        assertThat(almacen.get()).isNull();
    }

    @Test
    void rechazaFechaFuturaYDiaSinHorario() {
        reloj(18, 0);
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));
        CrearMarcacionAdministrativaRequest request = new CrearMarcacionAdministrativaRequest(
                LocalDateTime.of(DIA.plusDays(1), LocalTime.of(8, 0)),
                LocalDateTime.of(DIA.plusDays(1), LocalTime.of(17, 0)), null, null);

        assertThatThrownBy(() -> service.crearMarcacionAdministrativa(EMP, DIA.plusDays(1), request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("futura");

        when(horarioRepository.findHorarioVigente(EMP, DIA)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.crearMarcacionAdministrativa(EMP, DIA,
                new CrearMarcacionAdministrativaRequest(
                        LocalDateTime.of(DIA, LocalTime.of(8, 0)), LocalDateTime.of(DIA, LocalTime.of(17, 0)), null, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("horario efectivo");
    }

    @Test
    void rechazaCrearSobreAsistenciaConMarcacionReal() {
        reloj(18, 0);
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));
        Asistencia asistencia = asistenciaOnline(LocalDateTime.of(DIA, LocalTime.of(8, 0)), 0);
        almacen.set(asistencia);

        assertThatThrownBy(() -> service.crearMarcacionAdministrativa(EMP, DIA,
                new CrearMarcacionAdministrativaRequest(
                        LocalDateTime.of(DIA, LocalTime.of(8, 0)), LocalDateTime.of(DIA, LocalTime.of(17, 0)), null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rechazaAlmuerzoParcialYSinHorarioProgramado() {
        reloj(18, 0);
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));

        assertThatThrownBy(() -> service.crearMarcacionAdministrativa(EMP, DIA,
                new CrearMarcacionAdministrativaRequest(
                        LocalDateTime.of(DIA, LocalTime.of(8, 0)), LocalDateTime.of(DIA, LocalTime.of(17, 0)),
                        LocalDateTime.of(DIA, LocalTime.of(13, 0)), null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("inicio y fin");

        horarioBase(LocalTime.of(8, 0), LocalTime.of(17, 0));
        reloj(18, 0);
        assertThatThrownBy(() -> service.crearMarcacionAdministrativa(EMP, DIA,
                new CrearMarcacionAdministrativaRequest(
                        LocalDateTime.of(DIA, LocalTime.of(8, 0)), LocalDateTime.of(DIA, LocalTime.of(17, 0)),
                        LocalDateTime.of(DIA, LocalTime.of(13, 0)), LocalDateTime.of(DIA, LocalTime.of(14, 0)))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("almuerzo programado");
    }

    @Test
    void rechazaAlmuerzoFueraDeLaJornadaReal() {
        reloj(18, 0);
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));

        assertThatThrownBy(() -> service.crearMarcacionAdministrativa(EMP, DIA,
                new CrearMarcacionAdministrativaRequest(
                        LocalDateTime.of(DIA, LocalTime.of(8, 0)), LocalDateTime.of(DIA, LocalTime.of(17, 0)),
                        LocalDateTime.of(DIA, LocalTime.of(7, 0)), LocalDateTime.of(DIA, LocalTime.of(7, 30)))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("dentro");
    }

    // ===================== helpers =====================

    private void reloj(int hh, int mm) {
        Clock clock = Clock.fixed(
                ZonedDateTime.of(2026, 8, 10, hh, mm, 0, 0, OperationalDateTime.ZONE).toInstant(),
                OperationalDateTime.ZONE);
        OperationalDateTime.useClock(clock);
        JornadaEfectivaResolver resolver = new JornadaEfectivaResolver(
                horarioRepository, excepcionRepository, ajusteRepository, diaNoLaborableRepository, clock);
        service = new MarcacionService(asistenciaRepository, asistenciaTramoRepository, ajusteRepository,
                sesionEstadoRepository, resolver, parametroAsistenciaResolver, horarioRepository,
                excepcionRepository, presenciaTramoService, resumenMensualService, currentUser, notifier);
    }

    /** Reconfigura el horario base (sin almuerzo) y re-stubea los repos de horario para esa jornada. */
    private void horarioBase(LocalTime entrada, LocalTime salida) {
        List<HorarioDetalle> detalles = Arrays.stream(Dia.values())
                .map(d -> HorarioDetalle.builder()
                        .dia(d).laborable(true).horaEntrada(entrada).horaSalida(salida)
                        .build())
                .toList();
        horario = Horario.builder().id(7L).idEmpleado(EMP).minutosServicios(15).detalles(detalles).build();
        lenient().when(horarioRepository.findHorarioVigente(EMP, DIA)).thenReturn(Optional.of(horario));
        lenient().when(horarioRepository.findById(7L)).thenReturn(Optional.of(horario));
    }

    private AjusteJornada ampliacion(long id, LocalTime inicio, LocalTime fin) {
        return AjusteJornada.builder()
                .id(id).idEmpleado(EMP).horario(horario).fechaOperativa(DIA)
                .inicio(LocalDateTime.of(DIA, inicio)).fin(LocalDateTime.of(DIA, fin))
                .estado(EstadoAjusteJornada.ACTIVO).origen(OrigenAjusteJornada.TRAMO_ADICIONAL)
                .razon(RazonAjuste.AMPLIACION_OPERATIVA).motivo("Horas extra").creadoPor(99L)
                .build();
    }

    private AjusteJornada corrimiento(long id, LocalTime inicio, LocalTime fin) {
        return AjusteJornada.builder()
                .id(id).idEmpleado(EMP).horario(horario).fechaOperativa(DIA)
                .inicio(LocalDateTime.of(DIA, inicio)).fin(LocalDateTime.of(DIA, fin))
                .estado(EstadoAjusteJornada.ACTIVO).origen(OrigenAjusteJornada.REEMPLAZO_BASE)
                .razon(RazonAjuste.CORRIMIENTO_COMPENSABLE).motivo("Corrimiento por tardanza").creadoPor(99L)
                .build();
    }

    private void stubAjustes(AjusteJornada... ajustes) {
        List<AjusteJornada> lista = List.of(ajustes);
        lenient().when(ajusteRepository.findByIdEmpleadoAndFechaOperativaAndEstadoOrderByInicioAsc(
                EMP, DIA, EstadoAjusteJornada.ACTIVO)).thenReturn(lista);
        for (AjusteJornada aj : ajustes) {
            lenient().when(ajusteRepository.findById(aj.getId())).thenReturn(Optional.of(aj));
        }
    }

    private Horario horarioTodosLosDias(LocalTime entrada, LocalTime salida, LocalTime almIn, LocalTime almOut) {
        List<HorarioDetalle> detalles = Arrays.stream(Dia.values())
                .map(d -> HorarioDetalle.builder()
                        .dia(d).laborable(true)
                        .horaEntrada(entrada).horaSalida(salida)
                        .inicioAlmuerzo(almIn).finAlmuerzo(almOut)
                        .build())
                .toList();
        return Horario.builder().id(7L).idEmpleado(EMP).minutosServicios(15).detalles(detalles).build();
    }

    private Asistencia asistenciaOnline(LocalDateTime ingreso, int minutosAlmuerzo) {
        return Asistencia.builder()
                .id(1L).idEmpleado(EMP).idHorario(7L).fecha(DIA)
                .estadoActual(EstadoAsistencia.ONLINE)
                .entradaProgramada(LocalTime.of(8, 0)).salidaProgramada(LocalTime.of(17, 0))
                .inicioAlmuerzoProgramado(LocalTime.of(13, 0)).finAlmuerzoProgramado(LocalTime.of(14, 0))
                .fechaHoraIngreso(ingreso)
                .minutosObjetivoDia(480).minutosTrabajados(0).minutosBalance(0)
                .minutosAlmuerzoTomados(minutosAlmuerzo)
                .minutosServiciosPermitidos(15).minutosServiciosAcumulados(0).excedioServicios(false)
                .minutosExtra(0)
                .build();
    }

    private SesionEstado sesionCerrada(TipoSesionEstado tipo, LocalTime inicio, LocalTime fin) {
        return SesionEstado.builder()
                .tipo(tipo)
                .inicio(LocalDateTime.of(DIA, inicio))
                .fin(LocalDateTime.of(DIA, fin))
                .build();
    }

    private IntervaloPresenciaResponse presencia(LocalTime inicio, LocalTime fin) {
        return IntervaloPresenciaResponse.builder()
                .inicio(LocalDateTime.of(DIA, inicio))
                .fin(LocalDateTime.of(DIA, fin))
                .build();
    }
}
