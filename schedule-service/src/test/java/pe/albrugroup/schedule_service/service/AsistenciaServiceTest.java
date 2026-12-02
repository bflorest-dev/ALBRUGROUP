package pe.albrugroup.schedule_service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.albrugroup.schedule_service.configuration.CurrentUser;
import pe.albrugroup.schedule_service.configuration.OperationalDateTime;
import pe.albrugroup.schedule_service.configuration.ScheduleEngineProperties;
import pe.albrugroup.schedule_service.entity.AjusteJornada;
import pe.albrugroup.schedule_service.entity.Asistencia;
import pe.albrugroup.schedule_service.entity.AsistenciaTramo;
import pe.albrugroup.schedule_service.entity.ExcepcionHorario;
import pe.albrugroup.schedule_service.entity.Horario;
import pe.albrugroup.schedule_service.entity.HorarioDetalle;
import pe.albrugroup.schedule_service.entity.enums.Dia;
import pe.albrugroup.schedule_service.entity.enums.EstadoAsistencia;
import pe.albrugroup.schedule_service.entity.enums.OrigenAjusteJornada;
import pe.albrugroup.schedule_service.entity.enums.OrigenTramo;
import pe.albrugroup.schedule_service.entity.enums.TipoDiaNoLaborable;
import pe.albrugroup.schedule_service.entity.enums.TipoExcepcionHorario;
import pe.albrugroup.schedule_service.entity.request.asistencia.ConsultaCumplimientoRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.MovimientoAsistenciaRequest;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleDiaResponse;
import pe.albrugroup.schedule_service.entity.request.horario.RegistrarAmpliacionRequest;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoResumenResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.DetalleAsistenciaResponse;
import pe.albrugroup.schedule_service.entity.response.horario.AmpliacionHorarioResponse;
import pe.albrugroup.schedule_service.entity.response.horario.ExcepcionHorarioResponse;
import pe.albrugroup.schedule_service.entity.response.horario.HorarioResponse;
import pe.albrugroup.schedule_service.entity.response.horario.JornadaEfectivaResponse;
import pe.albrugroup.schedule_service.entity.response.horario.TramoJornadaResponse;
import pe.albrugroup.schedule_service.repository.AsistenciaRepository;
import pe.albrugroup.schedule_service.repository.AsistenciaTramoRepository;
import pe.albrugroup.schedule_service.repository.AjusteJornadaRepository;
import pe.albrugroup.schedule_service.repository.ExcepcionHorarioRepository;
import pe.albrugroup.schedule_service.repository.HorarioRepository;
import pe.albrugroup.schedule_service.service.mapper.AsistenciaMapper;
import pe.albrugroup.schedule_service.service.mapper.HorarioMapper;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AsistenciaServiceTest {

    @Mock
    private AsistenciaRepository asistenciaRepository;
    @Mock
    private AsistenciaTramoRepository asistenciaTramoRepository;
    @Mock
    private AjusteJornadaRepository ajusteJornadaRepository;
    @Mock
    private ExcepcionHorarioRepository excepcionHorarioRepository;
    @Mock
    private HorarioRepository horarioRepository;
    @Mock
    private HorarioService horarioService;
    @Mock
    private AttendanceMonitorResolver attendanceMonitorResolver;
    @Mock
    private AttendanceRealtimeNotifier attendanceRealtimeNotifier;
    @Mock
    private AsistenciaMapper mapper;
    @Mock
    private HorarioMapper horarioMapper;
    @Mock
    private CurrentUser currentUser;
    @Mock
    private AjusteJornadaService ajusteJornadaService;
    @Mock
    private JornadaEfectivaResolver jornadaEfectivaResolver;
    @Mock
    private ScheduleEngineProperties scheduleEngineProperties;
    @Mock
    private JornadaShadowComparator jornadaShadowComparator;
    @Mock
    private MarcacionService marcacionService;

    @InjectMocks
    private AsistenciaService service;

    @Test
    void marcaTardanzaDesdeCincoMinutosEnElReporte() {
        LocalDate fechaDentroTolerancia = LocalDate.of(2026, 6, 11);
        LocalDate fechaEnElLimite = LocalDate.of(2026, 6, 12);
        LocalDate fechaFueraTolerancia = LocalDate.of(2026, 6, 13);
        Asistencia dentroTolerancia = asistenciaReporte(
                1L,
                fechaDentroTolerancia,
                LocalDateTime.of(2026, 6, 11, 13, 4, 58)
        );
        Asistencia enElLimite = asistenciaReporte(
                2L,
                fechaEnElLimite,
                LocalDateTime.of(2026, 6, 12, 13, 5, 0)
        );
        Asistencia fueraTolerancia = asistenciaReporte(
                3L,
                fechaFueraTolerancia,
                LocalDateTime.of(2026, 6, 13, 13, 6, 0)
        );
        fueraTolerancia.setSalidaForzada(true);
        ConsultaCumplimientoRequest request = ConsultaCumplimientoRequest.builder()
                .empleadoIds(List.of(32L))
                .desde(fechaDentroTolerancia)
                .hasta(fechaFueraTolerancia)
                .build();

        when(asistenciaRepository.findByIdEmpleadoInAndFechaBetweenOrderByIdEmpleadoAscFechaAsc(
                List.of(32L),
                fechaDentroTolerancia,
                fechaFueraTolerancia
        )).thenReturn(List.of(dentroTolerancia, enElLimite, fueraTolerancia));
        when(asistenciaTramoRepository.findByAsistenciaIdInOrderByAsistenciaIdAscIdAsc(List.of(1L, 2L, 3L)))
                .thenReturn(List.of());

        CumplimientoResumenResponse resumen = service.getCumplimientoResumen(request);
        CumplimientoDetalleResponse detalle = service.getCumplimientoDetalle(request);

        assertThat(resumen.getEmpleados().getFirst().getCantidadTardanzas()).isEqualTo(2);
        assertThat(detalle.getEmpleados().getFirst().getDias().get(0).getTardanza()).isFalse();
        assertThat(detalle.getEmpleados().getFirst().getDias().get(1).getTardanza()).isTrue();
        assertThat(detalle.getEmpleados().getFirst().getDias().get(2).getTardanza()).isTrue();
        assertThat(detalle.getEmpleados().getFirst().getDias().get(0).getMinutosBalance()).isEqualTo(-6);
        assertThat(detalle.getEmpleados().getFirst().getDias().get(0).getSalidaForzada()).isFalse();
        assertThat(detalle.getEmpleados().getFirst().getDias().get(2).getSalidaForzada()).isTrue();
    }

    @Test
    void mantieneElTramoActualEnUnaJornadaNormalSinTramosArchivados() {
        LocalDate fecha = LocalDate.of(2026, 9, 15);
        Asistencia asistencia = asistenciaActual(
                fecha,
                LocalTime.of(7, 0),
                LocalTime.of(11, 0),
                fecha.atTime(7, 0),
                fecha.atTime(11, 0),
                OrigenTramo.BASE
        );

        CumplimientoDetalleDiaResponse dia = consultarDia(asistencia, List.of());

        assertThat(dia.getHoraEntradaEstablecida()).isEqualTo(LocalTime.of(7, 0));
        assertThat(dia.getHoraSalidaEstablecida()).isEqualTo(LocalTime.of(11, 0));
        assertThat(dia.getHoraEntradaAsistencia()).isEqualTo(LocalTime.of(7, 0));
        assertThat(dia.getHoraSalidaAsistencia()).isEqualTo(LocalTime.of(11, 0));
        assertThat(dia.getTramos()).isEmpty();
    }

    @Test
    void exponeElMotivoDeUnPermisoEnElDetalleMensual() {
        LocalDate fecha = LocalDate.of(2026, 11, 11);
        Asistencia asistencia = asistenciaReporte(1L, fecha, fecha.atTime(9, 0));

        when(jornadaEfectivaResolver.tipoDiaLibre(32L, fecha)).thenReturn(TipoDiaNoLaborable.PERMISO);
        when(jornadaEfectivaResolver.motivoDiaLibre(32L, fecha)).thenReturn("Cita médica autorizada");
        when(marcacionService.calcularTotalesDia(32L, fecha))
                .thenReturn(new MarcacionService.TotalesDia(0, 0));

        CumplimientoDetalleDiaResponse dia = consultarDia(asistencia, List.of());

        assertThat(dia.getTipoDiaNoLaborable()).isEqualTo("PERMISO");
        assertThat(dia.getMotivoDiaNoLaborable()).isEqualTo("Cita médica autorizada");
    }

    @Test
    void priorizaElTramoBaseCuandoElExtraPosteriorEsElTramoActual() {
        LocalDate fecha = LocalDate.of(2026, 9, 15);
        Asistencia asistencia = asistenciaActual(
                fecha,
                LocalTime.of(18, 0),
                LocalTime.of(21, 0),
                fecha.atTime(18, 1),
                fecha.atTime(20, 5),
                OrigenTramo.AMPLIACION
        );
        AsistenciaTramo base = tramoArchivado(
                OrigenTramo.BASE,
                LocalTime.of(7, 0),
                LocalTime.of(11, 0),
                fecha.atTime(7, 0),
                fecha.atTime(11, 0)
        );

        CumplimientoDetalleDiaResponse dia = consultarDia(asistencia, List.of(base));

        assertThat(dia.getHoraEntradaEstablecida()).isEqualTo(LocalTime.of(7, 0));
        assertThat(dia.getHoraSalidaEstablecida()).isEqualTo(LocalTime.of(11, 0));
        assertThat(dia.getHoraEntradaAsistencia()).isEqualTo(LocalTime.of(7, 0));
        assertThat(dia.getHoraSalidaAsistencia()).isEqualTo(LocalTime.of(11, 0));
        assertThat(dia.getTardanza()).isFalse();
        assertThat(dia.getMinutosExtra()).isEqualTo(120);
        assertThat(dia.getTramos()).hasSize(2);
    }

    @Test
    void priorizaElTramoBasePorOrigenAunqueEsteDespuesDeUnExtraAnterior() {
        LocalDate fecha = LocalDate.of(2026, 9, 15);
        Asistencia asistencia = asistenciaActual(
                fecha,
                LocalTime.of(18, 0),
                LocalTime.of(21, 0),
                fecha.atTime(18, 1),
                null,
                OrigenTramo.AMPLIACION
        );
        AsistenciaTramo extraAnterior = tramoArchivado(
                OrigenTramo.TRAMO_ADICIONAL,
                LocalTime.of(5, 0),
                LocalTime.of(6, 0),
                fecha.atTime(5, 0),
                fecha.atTime(6, 0)
        );
        AsistenciaTramo baseReemplazada = tramoArchivado(
                OrigenTramo.REEMPLAZO_BASE,
                LocalTime.of(7, 0),
                LocalTime.of(11, 0),
                fecha.atTime(7, 0),
                fecha.atTime(11, 0)
        );

        CumplimientoDetalleDiaResponse dia = consultarDia(asistencia, List.of(extraAnterior, baseReemplazada));

        assertThat(dia.getHoraEntradaEstablecida()).isEqualTo(LocalTime.of(7, 0));
        assertThat(dia.getHoraSalidaEstablecida()).isEqualTo(LocalTime.of(11, 0));
        assertThat(dia.getHoraEntradaAsistencia()).isEqualTo(LocalTime.of(7, 0));
        assertThat(dia.getHoraSalidaAsistencia()).isEqualTo(LocalTime.of(11, 0));
        assertThat(dia.getJornadaCerrada()).isFalse();
        assertThat(dia.getTramos()).hasSize(3);
    }

    @Test
    void usaElTramoActualComoBaseCuandoElBaseEstaActivoYHayUnExtraArchivado() {
        LocalDate fecha = LocalDate.of(2026, 9, 15);
        Asistencia asistencia = asistenciaActual(
                fecha,
                LocalTime.of(7, 0),
                LocalTime.of(11, 0),
                fecha.atTime(7, 0),
                fecha.atTime(11, 0),
                OrigenTramo.BASE
        );
        AsistenciaTramo extraAnterior = tramoArchivado(
                OrigenTramo.TRAMO_ADICIONAL,
                LocalTime.of(5, 0),
                LocalTime.of(6, 0),
                fecha.atTime(5, 0),
                fecha.atTime(6, 0)
        );

        CumplimientoDetalleDiaResponse dia = consultarDia(asistencia, List.of(extraAnterior));

        assertThat(dia.getHoraEntradaEstablecida()).isEqualTo(LocalTime.of(7, 0));
        assertThat(dia.getHoraSalidaEstablecida()).isEqualTo(LocalTime.of(11, 0));
        assertThat(dia.getHoraEntradaAsistencia()).isEqualTo(LocalTime.of(7, 0));
        assertThat(dia.getHoraSalidaAsistencia()).isEqualTo(LocalTime.of(11, 0));
        assertThat(dia.getTramos()).hasSize(2);
    }

    @Test
    void autoCierrePersisteSalidaForzadaParaPermitirReingresoPosterior() {
        LocalDate fecha = LocalDate.of(2026, 6, 15);
        Clock fixedClock = Clock.fixed(
                ZonedDateTime.of(2026, 6, 15, 17, 10, 0, 0, OperationalDateTime.ZONE).toInstant(),
                OperationalDateTime.ZONE);
        Asistencia asistencia = Asistencia.builder()
                .id(1L)
                .idEmpleado(21L)
                .idHorario(7L)
                .fecha(fecha)
                .estadoActual(EstadoAsistencia.ONLINE)
                .entradaProgramada(LocalTime.of(9, 0))
                .salidaProgramada(LocalTime.of(17, 0))
                .fechaHoraIngreso(LocalDateTime.of(2026, 6, 15, 9, 0))
                .minutosObjetivoDia(480)
                .minutosTrabajados(480)
                .minutosBalance(0)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(20)
                .minutosServiciosAcumulados(0)
                .excedioServicios(false)
                .origenTramoActual(OrigenTramo.BASE)
                .build();
        TramoJornadaResponse tramoBase = TramoJornadaResponse.builder()
                .inicio(LocalDateTime.of(2026, 6, 15, 9, 0))
                .fin(LocalDateTime.of(2026, 6, 15, 17, 0))
                .base(true)
                .build();
        JornadaEfectivaResponse jornada = JornadaEfectivaResponse.builder()
                .idEmpleado(21L)
                .idHorario(7L)
                .fecha(fecha)
                .tramos(List.of(tramoBase))
                .build();

        try {
            OperationalDateTime.useClock(fixedClock);
            when(asistenciaRepository.findByIdEmpleadoAndFecha(21L, fecha)).thenReturn(Optional.of(asistencia));
            when(jornadaEfectivaResolver.resolverSiExiste(21L, fecha)).thenReturn(Optional.of(jornada));
            when(asistenciaRepository.save(any(Asistencia.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(mapper.toDetalleResponse(any(Asistencia.class)))
                    .thenReturn(DetalleAsistenciaResponse.builder().build());

            service.autoCerrarJornada(21L);

            assertThat(asistencia.getEstadoActual()).isEqualTo(EstadoAsistencia.OFFLINE);
            assertThat(asistencia.getFechaHoraSalida()).isEqualTo(LocalDateTime.of(2026, 6, 15, 17, 10));
            assertThat(asistencia.getSalidaForzada()).isTrue();
            verify(asistenciaRepository).save(asistencia);
        } finally {
            OperationalDateTime.useClock(Clock.system(OperationalDateTime.ZONE));
        }
    }

    @Test
    void permiteNuevoIngresoCuandoUnAjusteExtiendeUnaJornadaCerrada() {
        LocalDate fecha = LocalDate.of(2026, 6, 15);
        LocalDateTime ahora = LocalDateTime.of(2026, 6, 15, 17, 10);
        Clock fixedClock = Clock.fixed(
                ZonedDateTime.of(2026, 6, 15, 17, 10, 0, 0, OperationalDateTime.ZONE).toInstant(),
                OperationalDateTime.ZONE);
        OperationalDateTime.useClock(fixedClock);

        Asistencia asistencia = Asistencia.builder()
                .id(1L)
                .idEmpleado(21L)
                .idHorario(7L)
                .fecha(fecha)
                .estadoActual(EstadoAsistencia.OFFLINE)
                .entradaProgramada(LocalTime.of(9, 0))
                .salidaProgramada(LocalTime.of(15, 0))
                .fechaHoraIngreso(LocalDateTime.of(2026, 6, 15, 9, 2))
                .fechaHoraSalida(LocalDateTime.of(2026, 6, 15, 15, 3))
                .minutosObjetivoDia(360)
                .minutosTrabajados(350)
                .minutosBalance(-10)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(20)
                .minutosServiciosAcumulados(0)
                .excedioServicios(false)
                .origenTramoActual(OrigenTramo.BASE)
                .build();
        TramoJornadaResponse tramoExtendido = TramoJornadaResponse.builder()
                .idAjuste(77L)
                .inicio(LocalDateTime.of(2026, 6, 15, 9, 0))
                .fin(LocalDateTime.of(2026, 6, 15, 18, 0))
                .origen(OrigenAjusteJornada.REEMPLAZO_BASE)
                .base(false)
                .motivo("Extension operativa")
                .build();
        JornadaEfectivaResponse jornada = JornadaEfectivaResponse.builder()
                .idEmpleado(21L)
                .idHorario(7L)
                .fecha(fecha)
                .tramos(List.of(tramoExtendido))
                .tramoActual(tramoExtendido)
                .build();
        AjusteJornada ajuste = AjusteJornada.builder().id(77L).build();

        try {
            when(currentUser.empleadoID()).thenReturn(21L);
            when(scheduleEngineProperties.enabledForOperationalReads(fecha)).thenReturn(true);
            when(jornadaEfectivaResolver.resolver(21L, fecha)).thenReturn(jornada);
            when(asistenciaRepository.findByIdEmpleadoAndFecha(21L, fecha)).thenReturn(Optional.of(asistencia));
            when(asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(1L)).thenReturn(List.of());
            when(ajusteJornadaRepository.findById(77L)).thenReturn(Optional.of(ajuste));
            when(asistenciaTramoRepository.save(any(AsistenciaTramo.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(asistenciaRepository.save(any(Asistencia.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(mapper.toDetalleResponse(any(Asistencia.class))).thenReturn(DetalleAsistenciaResponse.builder().build());

            service.registrarIngreso(MovimientoAsistenciaRequest.builder().build());

            ArgumentCaptor<AsistenciaTramo> tramoArchivado = ArgumentCaptor.forClass(AsistenciaTramo.class);
            verify(asistenciaTramoRepository).save(tramoArchivado.capture());
            assertThat(tramoArchivado.getValue().getEntradaProgramada()).isEqualTo(LocalTime.of(9, 0));
            assertThat(tramoArchivado.getValue().getSalidaProgramada()).isEqualTo(LocalTime.of(15, 0));
            assertThat(asistencia.getEntradaProgramada()).isEqualTo(LocalTime.of(15, 0));
            assertThat(asistencia.getSalidaProgramada()).isEqualTo(LocalTime.of(18, 0));
            assertThat(asistencia.getFechaHoraIngreso()).isEqualTo(ahora);
            assertThat(asistencia.getFechaHoraSalida()).isNull();
            assertThat(asistencia.getEstadoActual()).isEqualTo(EstadoAsistencia.ONLINE);
            assertThat(asistencia.getOrigenTramoActual()).isEqualTo(OrigenTramo.REEMPLAZO_BASE);
        } finally {
            OperationalDateTime.useClock(Clock.system(OperationalDateTime.ZONE));
        }
    }

    @Test
    void calculaMinutosTrabajadosRedondeandoMarcasAFavorDelEmpleado() {
        LocalDate fecha = LocalDate.of(2026, 8, 1);
        Clock fixedClock = Clock.fixed(
                ZonedDateTime.of(2026, 8, 1, 18, 0, 10, 0, OperationalDateTime.ZONE).toInstant(),
                OperationalDateTime.ZONE);
        OperationalDateTime.useClock(fixedClock);

        Asistencia asistencia = Asistencia.builder()
                .id(1L)
                .idEmpleado(16L)
                .idHorario(7L)
                .fecha(fecha)
                .estadoActual(EstadoAsistencia.ONLINE)
                .entradaProgramada(LocalTime.of(9, 0))
                .salidaProgramada(LocalTime.of(18, 0))
                .fechaHoraIngreso(LocalDateTime.of(2026, 8, 1, 9, 0, 56, 170_856_000))
                .minutosObjetivoDia(540)
                .minutosTrabajados(0)
                .minutosBalance(0)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(20)
                .minutosServiciosAcumulados(0)
                .excedioServicios(false)
                .origenTramoActual(OrigenTramo.BASE)
                .build();
        Horario horario = Horario.builder()
                .id(7L)
                .idEmpleado(16L)
                .minutosServicios(20)
                .detalles(List.of(HorarioDetalle.builder()
                        .dia(Dia.SABADO)
                        .horaEntrada(LocalTime.of(9, 0))
                        .horaSalida(LocalTime.of(18, 0))
                        .laborable(true)
                        .build()))
                .build();

        try {
            when(currentUser.empleadoID()).thenReturn(16L);
            when(horarioRepository.findHorarioVigente(16L, fecha)).thenReturn(Optional.of(horario));
            when(asistenciaRepository.findByIdEmpleadoAndFecha(16L, fecha)).thenReturn(Optional.of(asistencia));
            when(asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(1L)).thenReturn(List.of());
            when(asistenciaRepository.save(any(Asistencia.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(mapper.toDetalleResponse(any(Asistencia.class))).thenReturn(DetalleAsistenciaResponse.builder().build());

            service.registrarSalida(MovimientoAsistenciaRequest.builder().build());

            ArgumentCaptor<Asistencia> captor = ArgumentCaptor.forClass(Asistencia.class);
            verify(asistenciaRepository).save(captor.capture());
            Asistencia saved = captor.getValue();
            assertThat(saved.getFechaHoraIngreso())
                    .isEqualTo(LocalDateTime.of(2026, 8, 1, 9, 0, 56, 170_856_000));
            assertThat(saved.getFechaHoraSalida()).isEqualTo(LocalDateTime.of(2026, 8, 1, 18, 0));
            assertThat(saved.getMinutosTrabajados()).isEqualTo(540);
            assertThat(saved.getMinutosBalance()).isZero();
        } finally {
            OperationalDateTime.useClock(Clock.system(OperationalDateTime.ZONE));
        }
    }

    @Test
    void calculaBalanceCeroCuandoLaConexionExcedeLaJornadaProgramada() {
        LocalDate fecha = LocalDate.of(2026, 8, 3);
        Asistencia saved = cerrarJornadaParaCalculo(
                fecha,
                LocalDateTime.of(2026, 8, 3, 8, 45),
                LocalDateTime.of(2026, 8, 3, 18, 30));

        assertThat(saved.getFechaHoraIngreso()).isEqualTo(LocalDateTime.of(2026, 8, 3, 8, 45));
        assertThat(saved.getFechaHoraSalida()).isEqualTo(LocalDateTime.of(2026, 8, 3, 18, 0));
        assertThat(saved.getMinutosTrabajados()).isEqualTo(540);
        assertThat(saved.getMinutosBalance()).isZero();
    }

    @Test
    void calculaBalanceNegativoCuandoEntraTardeYSaleAntes() {
        LocalDate fecha = LocalDate.of(2026, 8, 4);
        Asistencia saved = cerrarJornadaParaCalculo(
                fecha,
                LocalDateTime.of(2026, 8, 4, 9, 5),
                LocalDateTime.of(2026, 8, 4, 17, 54));

        assertThat(saved.getMinutosTrabajados()).isEqualTo(529);
        assertThat(saved.getMinutosBalance()).isEqualTo(-11);
    }

    @Test
    void habilitaJornadaExtraordinariaEnDiaDeDescanso() {
        LocalDate domingo = LocalDate.of(2026, 6, 14);
        LocalTime entrada = LocalTime.of(9, 0);
        LocalTime salida = LocalTime.of(15, 0);
        Horario horario = Horario.builder()
                .id(7L)
                .idEmpleado(21L)
                .minutosServicios(20)
                .detalles(List.of(HorarioDetalle.builder()
                        .dia(Dia.DOMINGO)
                        .horaEntrada(entrada)
                        .horaSalida(salida)
                        .laborable(false)
                        .build()))
                .build();

        when(horarioService.getHorarioVigente(21L, domingo))
                .thenReturn(HorarioResponse.builder().id(7L).build());
        when(scheduleEngineProperties.getMode()).thenReturn(ScheduleEngineProperties.Mode.LEGACY);
        when(horarioService.getHorarioById(7L)).thenReturn(horario);
        when(excepcionHorarioRepository.findByHorarioIdAndFecha(7L, domingo))
                .thenReturn(Optional.empty());
        when(currentUser.empleadoID()).thenReturn(99L);
        when(excepcionHorarioRepository.save(any(ExcepcionHorario.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(horarioMapper.toResponse(any(ExcepcionHorario.class)))
                .thenReturn(ExcepcionHorarioResponse.builder().build());

        AmpliacionHorarioResponse response = service.registrarAmpliacion(
                21L,
                RegistrarAmpliacionRequest.builder()
                        .fecha(domingo)
                        .horaEntrada(entrada)
                        .horaSalida(salida)
                        .motivo("Cobertura extraordinaria")
                        .build()
        );

        ArgumentCaptor<ExcepcionHorario> captor = ArgumentCaptor.forClass(ExcepcionHorario.class);
        verify(excepcionHorarioRepository).save(captor.capture());
        ExcepcionHorario saved = captor.getValue();

        assertThat(saved.getTipo()).isEqualTo(TipoExcepcionHorario.AMPLIACION);
        assertThat(saved.getLaborable()).isTrue();
        assertThat(saved.getHoraEntrada()).isEqualTo(entrada);
        assertThat(saved.getHoraSalida()).isEqualTo(salida);
        assertThat(saved.getCreadoPor()).isEqualTo(99L);
        assertThat(response.getResultado()).isEqualTo("HABILITADA");
        assertThat(response.getEntradaEfectiva()).isEqualTo(entrada);
        assertThat(response.getSalidaEfectiva()).isEqualTo(salida);
        verify(attendanceRealtimeNotifier).publishAfterCommit(
                "EXCEPCION_HORARIO_AFECTADA",
                "EXCEPCION",
                21L,
                domingo,
                null
        );
    }

    private CumplimientoDetalleDiaResponse consultarDia(Asistencia asistencia, List<AsistenciaTramo> tramos) {
        LocalDate fecha = asistencia.getFecha();
        List<Long> empleados = List.of(asistencia.getIdEmpleado());
        tramos.forEach(tramo -> tramo.setAsistencia(asistencia));
        when(asistenciaRepository.findByIdEmpleadoInAndFechaBetweenOrderByIdEmpleadoAscFechaAsc(
                empleados,
                fecha,
                fecha
        )).thenReturn(List.of(asistencia));
        when(asistenciaTramoRepository.findByAsistenciaIdInOrderByAsistenciaIdAscIdAsc(List.of(asistencia.getId())))
                .thenReturn(tramos);

        CumplimientoDetalleResponse detalle = service.getCumplimientoDetalle(
                ConsultaCumplimientoRequest.builder()
                        .empleadoIds(empleados)
                        .desde(fecha)
                        .hasta(fecha)
                        .build()
        );
        return detalle.getEmpleados().getFirst().getDias().getFirst();
    }

    private Asistencia asistenciaActual(
            LocalDate fecha,
            LocalTime entradaProgramada,
            LocalTime salidaProgramada,
            LocalDateTime ingreso,
            LocalDateTime salida,
            OrigenTramo origen
    ) {
        return Asistencia.builder()
                .id(1L)
                .idEmpleado(32L)
                .idHorario(7L)
                .fecha(fecha)
                .estadoActual(salida == null ? EstadoAsistencia.ONLINE : EstadoAsistencia.OFFLINE)
                .entradaProgramada(entradaProgramada)
                .salidaProgramada(salidaProgramada)
                .fechaHoraIngreso(ingreso)
                .fechaHoraSalida(salida)
                .minutosExtra(120)
                .minutosCompensados(0)
                .minutosObjetivoDia(420)
                .minutosTrabajados(420)
                .minutosBalance(0)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(20)
                .minutosServiciosAcumulados(0)
                .excedioServicios(false)
                .origenTramoActual(origen)
                .build();
    }

    private AsistenciaTramo tramoArchivado(
            OrigenTramo origen,
            LocalTime entradaProgramada,
            LocalTime salidaProgramada,
            LocalDateTime ingreso,
            LocalDateTime salida
    ) {
        return AsistenciaTramo.builder()
                .origen(origen)
                .entradaProgramada(entradaProgramada)
                .salidaProgramada(salidaProgramada)
                .fechaHoraIngreso(ingreso)
                .fechaHoraSalida(salida)
                .minutosObjetivo(60)
                .minutosTrabajados(60)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosAcumulados(0)
                .build();
    }

    private Asistencia cerrarJornadaParaCalculo(LocalDate fecha, LocalDateTime ingreso, LocalDateTime salidaReal) {
        Clock fixedClock = Clock.fixed(
                ZonedDateTime.of(
                        salidaReal.getYear(),
                        salidaReal.getMonthValue(),
                        salidaReal.getDayOfMonth(),
                        salidaReal.getHour(),
                        salidaReal.getMinute(),
                        salidaReal.getSecond(),
                        salidaReal.getNano(),
                        OperationalDateTime.ZONE).toInstant(),
                OperationalDateTime.ZONE);
        OperationalDateTime.useClock(fixedClock);

        Asistencia asistencia = Asistencia.builder()
                .id(1L)
                .idEmpleado(16L)
                .idHorario(7L)
                .fecha(fecha)
                .estadoActual(EstadoAsistencia.ONLINE)
                .entradaProgramada(LocalTime.of(9, 0))
                .salidaProgramada(LocalTime.of(18, 0))
                .fechaHoraIngreso(ingreso)
                .minutosObjetivoDia(540)
                .minutosTrabajados(0)
                .minutosBalance(0)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(20)
                .minutosServiciosAcumulados(0)
                .excedioServicios(false)
                .origenTramoActual(OrigenTramo.BASE)
                .build();
        Horario horario = Horario.builder()
                .id(7L)
                .idEmpleado(16L)
                .minutosServicios(20)
                .detalles(List.of(HorarioDetalle.builder()
                        .dia(mapDia(fecha))
                        .horaEntrada(LocalTime.of(9, 0))
                        .horaSalida(LocalTime.of(18, 0))
                        .laborable(true)
                        .build()))
                .build();

        try {
            when(currentUser.empleadoID()).thenReturn(16L);
            when(horarioRepository.findHorarioVigente(16L, fecha)).thenReturn(Optional.of(horario));
            when(asistenciaRepository.findByIdEmpleadoAndFecha(16L, fecha)).thenReturn(Optional.of(asistencia));
            when(asistenciaTramoRepository.findByAsistenciaIdOrderByIdAsc(1L)).thenReturn(List.of());
            when(asistenciaRepository.save(any(Asistencia.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(mapper.toDetalleResponse(any(Asistencia.class))).thenReturn(DetalleAsistenciaResponse.builder().build());

            service.registrarSalida(MovimientoAsistenciaRequest.builder().build());

            ArgumentCaptor<Asistencia> captor = ArgumentCaptor.forClass(Asistencia.class);
            verify(asistenciaRepository).save(captor.capture());
            return captor.getValue();
        } finally {
            OperationalDateTime.useClock(Clock.system(OperationalDateTime.ZONE));
        }
    }

    private Dia mapDia(LocalDate fecha) {
        return switch (fecha.getDayOfWeek()) {
            case MONDAY -> Dia.LUNES;
            case TUESDAY -> Dia.MARTES;
            case WEDNESDAY -> Dia.MIERCOLES;
            case THURSDAY -> Dia.JUEVES;
            case FRIDAY -> Dia.VIERNES;
            case SATURDAY -> Dia.SABADO;
            case SUNDAY -> Dia.DOMINGO;
        };
    }

    private Asistencia asistenciaReporte(Long id, LocalDate fecha, LocalDateTime ingreso) {
        return Asistencia.builder()
                .id(id)
                .idEmpleado(32L)
                .idHorario(7L)
                .fecha(fecha)
                .estadoActual(EstadoAsistencia.OFFLINE)
                .entradaProgramada(LocalTime.of(13, 0))
                .salidaProgramada(LocalTime.of(19, 0))
                .fechaHoraIngreso(ingreso)
                .fechaHoraSalida(LocalDateTime.of(fecha, LocalTime.of(19, 0)))
                .minutosObjetivoDia(360)
                .minutosTrabajados((int) java.time.Duration.between(ingreso, LocalDateTime.of(fecha, LocalTime.of(19, 0))).toMinutes())
                .minutosBalance((int) java.time.Duration.between(ingreso, LocalDateTime.of(fecha, LocalTime.of(19, 0))).toMinutes() - 360)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(20)
                .minutosServiciosAcumulados(0)
                .excedioServicios(false)
                .origenTramoActual(OrigenTramo.BASE)
                .build();
    }
}
