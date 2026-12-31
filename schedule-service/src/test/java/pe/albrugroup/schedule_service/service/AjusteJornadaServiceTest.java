package pe.albrugroup.schedule_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.albrugroup.schedule_service.configuration.CurrentUser;
import pe.albrugroup.schedule_service.configuration.OperationalDateTime;
import pe.albrugroup.schedule_service.configuration.ScheduleEngineProperties;
import pe.albrugroup.schedule_service.entity.AjusteJornada;
import pe.albrugroup.schedule_service.entity.Asistencia;
import pe.albrugroup.schedule_service.entity.DiaNoLaborable;
import pe.albrugroup.schedule_service.entity.ExcepcionHorario;
import pe.albrugroup.schedule_service.entity.Horario;
import pe.albrugroup.schedule_service.entity.HorarioDetalle;
import pe.albrugroup.schedule_service.entity.enums.*;
import pe.albrugroup.schedule_service.entity.request.horario.AjusteJornadaRequest;
import pe.albrugroup.schedule_service.entity.request.horario.RegistrarAjusteRequest;
import pe.albrugroup.schedule_service.entity.response.horario.AjusteJornadaResponse;
import pe.albrugroup.schedule_service.entity.response.horario.JornadaEfectivaPeriodoResponse;
import pe.albrugroup.schedule_service.entity.response.horario.JornadaEfectivaResponse;
import pe.albrugroup.schedule_service.repository.*;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AjusteJornadaServiceTest {

    @Mock AjusteJornadaRepository ajusteRepository;
    @Mock HorarioRepository horarioRepository;
    @Mock ExcepcionHorarioRepository excepcionRepository;
    @Mock AsistenciaRepository asistenciaRepository;
    @Mock DiaNoLaborableRepository diaNoLaborableRepository;
    @Mock AttendanceRealtimeNotifier notifier;
    @Mock CurrentUser currentUser;
    @Mock MarcacionService marcacionService;

    private final Clock clock = Clock.fixed(
            ZonedDateTime.of(2026, 6, 15, 8, 10, 0, 0, OperationalDateTime.ZONE).toInstant(),
            OperationalDateTime.ZONE
    );
    private ScheduleEngineProperties properties;
    private AjusteJornadaService service;

    @BeforeEach
    void setUp() {
        properties = new ScheduleEngineProperties();
        properties.setMode(ScheduleEngineProperties.Mode.ADMIN);
        properties.setEffectiveFrom(LocalDate.of(2026, 6, 15));
        lenient().when(diaNoLaborableRepository.findByFecha(any())).thenReturn(List.of());
        JornadaEfectivaResolver resolver = new JornadaEfectivaResolver(
                horarioRepository, excepcionRepository, ajusteRepository, diaNoLaborableRepository, clock);
        service = new AjusteJornadaService(
                ajusteRepository,
                horarioRepository,
                asistenciaRepository,
                excepcionRepository,
                diaNoLaborableRepository,
                resolver,
                marcacionService,
                notifier,
                currentUser,
                properties,
                clock,
                mock(CruceEmpleosValidator.class)
        );
        lenient().when(currentUser.empleadoID()).thenReturn(99L);
        lenient().when(ajusteRepository.save(any(AjusteJornada.class))).thenAnswer(invocation -> {
            AjusteJornada ajuste = invocation.getArgument(0);
            if (ajuste.getId() == null) ajuste.setId(100L);
            return ajuste;
        });
    }

    @Test
    void habilitaDiaDeDescansoComoJornadaExtraordinaria() {
        Horario horario = horario(false, LocalTime.of(9, 0), LocalTime.of(15, 0));
        prepararHorario(horario);

        AjusteJornadaResponse response = service.registrar(
                21L,
                request("2026-06-15T08:15:00", "2026-06-15T15:00:00")
        );

        assertThat(response.getOrigen()).isEqualTo(OrigenAjusteJornada.JORNADA_EXTRAORDINARIA);
        assertThat(response.getInicio()).isEqualTo(LocalDateTime.of(2026, 6, 15, 8, 15));
    }

    @Test
    void administradorPuedeCorrerHorarioPasadoConAutorizacionExplicita() {
        LocalDate fecha = LocalDate.of(2026, 6, 14);
        Horario horario = horarioSemanal(fecha.minusDays(7));
        properties.setEffectiveFrom(fecha);
        when(horarioRepository.findHorarioVigente(21L, fecha)).thenReturn(Optional.of(horario));
        when(horarioRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(horario));
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));
        when(currentUser.tienePermiso("AJUSTAR_JORNADA_JUSTIFICADA")).thenReturn(true);
        RegistrarAjusteRequest request = requestV2("2026-06-14T09:00:00", "2026-06-14T18:00:00",
                RazonAjuste.CORRIMIENTO_JUSTIFICADA);
        request.setCorreccionRetroactiva(true);

        AjusteJornadaResponse response = service.registrarV2(21L, request);

        assertThat(response.getOrigen()).isEqualTo(OrigenAjusteJornada.REEMPLAZO_BASE);
        verify(marcacionService).sincronizarAsistenciaConJornadaEfectiva(21L, fecha);
    }

    @Test
    void rrhhNoPuedeCorrerHorarioPasadoAunqueSoliciteCorreccion() {
        LocalDate fecha = LocalDate.of(2026, 6, 14);
        properties.setEffectiveFrom(fecha);
        when(horarioRepository.findHorarioVigente(21L, fecha)).thenReturn(Optional.of(horarioSemanal(fecha)));
        when(currentUser.roles()).thenReturn(List.of("RRHH"));
        RegistrarAjusteRequest request = requestV2("2026-06-14T09:00:00", "2026-06-14T18:00:00",
                RazonAjuste.CORRIMIENTO_JUSTIFICADA);
        request.setCorreccionRetroactiva(true);

        assertThatThrownBy(() -> service.registrarV2(21L, request))
                .isInstanceOf(pe.albrugroup.schedule_service.exception.BadRequestException.class)
                .hasMessageContaining("Solo ADMINISTRADOR");
        verify(ajusteRepository, never()).save(any());
    }

    @Test
    void administradorNecesitaAutorizacionExplicitaParaFechaPasada() {
        LocalDate fecha = LocalDate.of(2026, 6, 14);
        properties.setEffectiveFrom(fecha);
        when(horarioRepository.findHorarioVigente(21L, fecha)).thenReturn(Optional.of(horarioSemanal(fecha)));

        assertThatThrownBy(() -> service.registrarV2(21L,
                requestV2("2026-06-14T09:00:00", "2026-06-14T18:00:00", RazonAjuste.CORRIMIENTO_JUSTIFICADA)))
                .isInstanceOf(pe.albrugroup.schedule_service.exception.BadRequestException.class)
                .hasMessageContaining("Solo ADMINISTRADOR");
        verify(ajusteRepository, never()).save(any());
    }

    @Test
    void reemplazaCompletamenteElAjusteAnteriorSolapado() {
        Horario horario = horario(false, LocalTime.of(9, 0), LocalTime.of(15, 0));
        prepararHorario(horario);
        AjusteJornada anterior = AjusteJornada.builder()
                .id(7L)
                .idEmpleado(21L)
                .horario(horario)
                .fechaOperativa(LocalDate.of(2026, 6, 15))
                .inicio(LocalDateTime.of(2026, 6, 15, 8, 15))
                .fin(LocalDateTime.of(2026, 6, 15, 15, 0))
                .estado(EstadoAjusteJornada.ACTIVO)
                .origen(OrigenAjusteJornada.JORNADA_EXTRAORDINARIA)
                .motivo("Primera solicitud")
                .creadoPor(99L)
                .build();
        when(ajusteRepository.findForUpdateByIdEmpleadoAndFechaOperativaAndEstado(
                21L, LocalDate.of(2026, 6, 15), EstadoAjusteJornada.ACTIVO))
                .thenReturn(List.of(anterior));

        AjusteJornadaResponse response = service.registrar(
                21L,
                request("2026-06-15T08:00:00", "2026-06-15T15:15:00")
        );

        assertThat(anterior.getEstado()).isEqualTo(EstadoAjusteJornada.REEMPLAZADO);
        assertThat(anterior.getReemplazadoPor().getId()).isEqualTo(response.getId());
        verify(ajusteRepository).saveAll(List.of(anterior));
    }

    @Test
    void conservaInicioProgramadoCuandoLaJornadaYaEmpezo() {
        Horario horario = horario(true, LocalTime.of(9, 0), LocalTime.of(15, 0));
        prepararHorario(horario);
        Asistencia asistencia = Asistencia.builder()
                .id(1L)
                .idEmpleado(21L)
                .idHorario(7L)
                .fecha(LocalDate.of(2026, 6, 15))
                .estadoActual(EstadoAsistencia.ONLINE)
                .entradaProgramada(LocalTime.of(9, 0))
                .salidaProgramada(LocalTime.of(15, 0))
                .fechaHoraIngreso(LocalDateTime.of(2026, 6, 15, 9, 2))
                .minutosObjetivoDia(360)
                .minutosTrabajados(0)
                .minutosBalance(-360)
                .minutosAlmuerzoTomados(0)
                .minutosServiciosPermitidos(20)
                .minutosServiciosAcumulados(0)
                .excedioServicios(false)
                .build();
        when(asistenciaRepository.findByIdEmpleadoAndFecha(21L, LocalDate.of(2026, 6, 15)))
                .thenReturn(Optional.of(asistencia));

        AjusteJornadaResponse response = service.registrar(
                21L,
                request("2026-06-15T08:00:00", "2026-06-15T18:00:00")
        );

        assertThat(response.getInicio()).isEqualTo(LocalDateTime.of(2026, 6, 15, 9, 0));
        assertThat(asistencia.getSalidaProgramada()).isEqualTo(LocalTime.of(18, 0));
    }

    @Test
    void reemplazaAjusteAnteriorAunqueElSolapamientoSeaParcial() {
        Horario horario = horario(true, LocalTime.of(8, 0), LocalTime.of(12, 0));
        prepararHorario(horario);
        AjusteJornada anterior = AjusteJornada.builder()
                .id(8L)
                .idEmpleado(21L)
                .horario(horario)
                .fechaOperativa(LocalDate.of(2026, 6, 15))
                .inicio(LocalDateTime.of(2026, 6, 15, 8, 0))
                .fin(LocalDateTime.of(2026, 6, 15, 12, 0))
                .estado(EstadoAjusteJornada.ACTIVO)
                .origen(OrigenAjusteJornada.REEMPLAZO_BASE)
                .motivo("Primer ajuste")
                .creadoPor(99L)
                .build();
        when(ajusteRepository.findForUpdateByIdEmpleadoAndFechaOperativaAndEstado(
                21L, LocalDate.of(2026, 6, 15), EstadoAjusteJornada.ACTIVO))
                .thenReturn(List.of(anterior));

        service.registrar(21L, request("2026-06-15T11:00:00", "2026-06-15T15:00:00"));

        assertThat(anterior.getEstado()).isEqualTo(EstadoAjusteJornada.REEMPLAZADO);
        verify(ajusteRepository).saveAll(List.of(anterior));
    }

    @Test
    void conservaHorarioBaseYAgregaUnTramoPosteriorNoSolapado() {
        Horario horario = horario(true, LocalTime.of(9, 0), LocalTime.of(15, 0));
        AjusteJornada adicional = AjusteJornada.builder()
                .id(9L)
                .idEmpleado(21L)
                .horario(horario)
                .fechaOperativa(LocalDate.of(2026, 6, 15))
                .inicio(LocalDateTime.of(2026, 6, 15, 17, 0))
                .fin(LocalDateTime.of(2026, 6, 15, 19, 0))
                .estado(EstadoAjusteJornada.ACTIVO)
                .origen(OrigenAjusteJornada.TRAMO_ADICIONAL)
                .motivo("Segundo periodo")
                .creadoPor(99L)
                .build();
        when(excepcionRepository.findByHorarioIdAndFecha(7L, LocalDate.of(2026, 6, 15)))
                .thenReturn(Optional.empty());

        JornadaEfectivaResponse jornada = new JornadaEfectivaResolver(
                horarioRepository, excepcionRepository, ajusteRepository, diaNoLaborableRepository, clock)
                .resolver(horario, LocalDate.of(2026, 6, 15), List.of(adicional));

        assertThat(jornada.getTramos()).hasSize(2);
        assertThat(jornada.getTramos().get(0).getBase()).isTrue();
        assertThat(jornada.getTramos().get(1).getOrigen())
                .isEqualTo(OrigenAjusteJornada.TRAMO_ADICIONAL);
    }

    @Test
    void corrimientoQueReemplazaBaseSeExponeComoBaseEfectiva() {
        Horario horario = horario(true, LocalTime.of(8, 0), LocalTime.of(17, 0));
        AjusteJornada corrimiento = AjusteJornada.builder()
                .id(10L)
                .idEmpleado(21L)
                .horario(horario)
                .fechaOperativa(LocalDate.of(2026, 6, 15))
                .inicio(LocalDateTime.of(2026, 6, 15, 9, 0))
                .fin(LocalDateTime.of(2026, 6, 15, 18, 0))
                .estado(EstadoAjusteJornada.ACTIVO)
                .origen(OrigenAjusteJornada.REEMPLAZO_BASE)
                .razon(RazonAjuste.CORRIMIENTO_COMPENSABLE)
                .motivo("Corrimiento por tardanza")
                .creadoPor(99L)
                .build();
        when(excepcionRepository.findByHorarioIdAndFecha(7L, LocalDate.of(2026, 6, 15)))
                .thenReturn(Optional.empty());

        JornadaEfectivaResponse jornada = new JornadaEfectivaResolver(
                horarioRepository, excepcionRepository, ajusteRepository, diaNoLaborableRepository, clock)
                .resolver(horario, LocalDate.of(2026, 6, 15), List.of(corrimiento));

        assertThat(jornada.getTramos()).hasSize(1);
        assertThat(jornada.getTramos().get(0).getBase()).isTrue();
        assertThat(jornada.getTramos().get(0).getOrigen())
                .isEqualTo(OrigenAjusteJornada.REEMPLAZO_BASE);
    }

    @Test
    void horasExtraQueSeSolapanConElBaseSeRechaza() {
        // Defensa en profundidad: un ajuste ADITIVO (horas extra) que se solapa con el base NO debe
        // reclasificarse como corrimiento ni pisar el base; se rechaza.
        prepararHorario(horario(true, LocalTime.of(8, 0), LocalTime.of(17, 0)));
        lenient().when(currentUser.rolActivo()).thenReturn("RRHH");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.registrarV2(
                        21L, requestV2("2026-06-15T16:00:00", "2026-06-15T18:00:00", RazonAjuste.AMPLIACION_OPERATIVA)))
                .isInstanceOf(pe.albrugroup.schedule_service.exception.BadRequestException.class)
                .hasMessageContaining("horario base");
    }

    // ===================== Compensacion (razon COMPENSACION, precondicion de deficit) =====================

    @Test
    void compensacionSeRegistraCuandoHayDeficitYCabe() {
        prepararHorario(horario(true, LocalTime.of(8, 0), LocalTime.of(17, 0)));
        lenient().when(currentUser.rolActivo()).thenReturn("RRHH");
        when(currentUser.tienePermiso("PROGRAMAR_COMPENSACION")).thenReturn(true);
        when(asistenciaRepository.findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(
                21L, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30)))
                .thenReturn(List.of(asistenciaConBalance(-30)));

        AjusteJornadaResponse response = service.registrarV2(
                21L, requestV2("2026-06-15T19:00:00", "2026-06-15T19:30:00", RazonAjuste.COMPENSACION));

        assertThat(response.getOrigen()).isEqualTo(OrigenAjusteJornada.TRAMO_ADICIONAL);
    }

    @Test
    void compensacionSinDeficitDelMesSeRechaza() {
        prepararHorarioVigente(horario(true, LocalTime.of(8, 0), LocalTime.of(17, 0)));
        lenient().when(currentUser.rolActivo()).thenReturn("RRHH");
        when(currentUser.tienePermiso("PROGRAMAR_COMPENSACION")).thenReturn(true);
        when(asistenciaRepository.findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(
                21L, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30)))
                .thenReturn(List.of(asistenciaConBalance(0)));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.registrarV2(
                        21L, requestV2("2026-06-15T19:00:00", "2026-06-15T19:30:00", RazonAjuste.COMPENSACION)))
                .isInstanceOf(pe.albrugroup.schedule_service.exception.BadRequestException.class)
                .hasMessageContaining("no debe horas");
    }

    @Test
    void compensacionQueExcedeElDeficitSeRechaza() {
        prepararHorarioVigente(horario(true, LocalTime.of(8, 0), LocalTime.of(17, 0)));
        lenient().when(currentUser.rolActivo()).thenReturn("RRHH");
        when(currentUser.tienePermiso("PROGRAMAR_COMPENSACION")).thenReturn(true);
        when(asistenciaRepository.findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(
                21L, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30)))
                .thenReturn(List.of(asistenciaConBalance(-30)));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.registrarV2(
                        21L, requestV2("2026-06-15T19:00:00", "2026-06-15T20:00:00", RazonAjuste.COMPENSACION)))
                .isInstanceOf(pe.albrugroup.schedule_service.exception.BadRequestException.class)
                .hasMessageContaining("excede el deficit");
    }

    @Test
    void compensacionQueReemplazaLaBaseSeRechaza() {
        prepararHorarioVigente(horario(true, LocalTime.of(8, 0), LocalTime.of(17, 0)));
        lenient().when(currentUser.rolActivo()).thenReturn("RRHH");
        when(currentUser.tienePermiso("PROGRAMAR_COMPENSACION")).thenReturn(true);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.registrarV2(
                        21L, requestV2("2026-06-15T08:00:00", "2026-06-15T09:00:00", RazonAjuste.COMPENSACION)))
                .isInstanceOf(pe.albrugroup.schedule_service.exception.BadRequestException.class)
                .hasMessageContaining("no reemplaza el base");
    }

    @Test
    void jornadaPeriodoDevuelveUnaFilaPorCadaDiaYMarcaElDiaOperativo() {
        LocalDate desde = LocalDate.of(2026, 6, 15);
        LocalDate hasta = desde.plusDays(6);
        Horario horario = horarioSemanal(desde.minusDays(14));
        prepararPeriodo(desde, hasta, horario);

        JornadaEfectivaPeriodoResponse response = service.getJornadaPeriodo(21L, desde, hasta);

        assertThat(response.getDias()).hasSize(7);
        assertThat(response.getDias()).filteredOn(dia -> Boolean.TRUE.equals(dia.getEsHoy())).hasSize(1);
        assertThat(response.getDias().getFirst().getFecha()).isEqualTo(desde);
        assertThat(response.getDias().getFirst().getEstado()).isEqualTo("CON_HORARIO");
        assertThat(response.getDias().getFirst().getHorarioBase().getInicio()).isEqualTo(LocalTime.of(8, 0));
    }

    @Test
    void jornadaPeriodoExponeCorrimientoYAlmuerzoModificado() {
        LocalDate fecha = LocalDate.of(2026, 6, 15);
        Horario horario = horarioSemanal(fecha.minusDays(14));
        AjusteJornada ajuste = AjusteJornada.builder()
                .id(88L)
                .idEmpleado(21L)
                .horario(horario)
                .fechaOperativa(fecha)
                .inicio(LocalDateTime.of(fecha, LocalTime.of(9, 0)))
                .fin(LocalDateTime.of(fecha, LocalTime.of(18, 0)))
                .estado(EstadoAjusteJornada.ACTIVO)
                .origen(OrigenAjusteJornada.REEMPLAZO_BASE)
                .razon(RazonAjuste.CORRIMIENTO_COMPENSABLE)
                .motivo("Ingreso posterior compensable")
                .build();
        prepararPeriodo(fecha, fecha, horario);
        when(ajusteRepository.findByIdEmpleadoAndFechaOperativaBetweenAndEstado(
                21L, fecha, fecha, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of(ajuste));
        when(asistenciaRepository.findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(21L, fecha, fecha))
                .thenReturn(List.of(Asistencia.builder()
                        .id(90L)
                        .idEmpleado(21L)
                        .idHorario(7L)
                        .fecha(fecha)
                        .inicioAlmuerzoProgramado(LocalTime.of(13, 0))
                        .finAlmuerzoProgramado(LocalTime.of(14, 0))
                        .build()));

        JornadaEfectivaPeriodoResponse response = service.getJornadaPeriodo(21L, fecha, fecha);

        var dia = response.getDias().getFirst();
        assertThat(dia.getJornadaEfectiva().getTramos()).hasSize(1);
        assertThat(dia.getJornadaEfectiva().getTramos().getFirst().getRazon())
                .isEqualTo(RazonAjuste.CORRIMIENTO_COMPENSABLE);
        assertThat(dia.getAlmuerzo().getModificado()).isTrue();
        assertThat(dia.getAlmuerzo().getFuente()).isEqualTo("ASISTENCIA");
        assertThat(dia.getCambios()).extracting("tipo")
                .containsExactly("AJUSTE_JORNADA", "CAMBIO_ALMUERZO");
    }

    @Test
    void jornadaPeriodoPriorizaDiaNoLaborableDelEmpleadoSobreElGlobal() {
        LocalDate fecha = LocalDate.of(2026, 6, 15);
        Horario horario = horarioSemanal(fecha.minusDays(14));
        prepararPeriodo(fecha, fecha, horario);
        DiaNoLaborable global = DiaNoLaborable.builder()
                .id(1L)
                .alcance(AlcanceDiaNoLaborable.GLOBAL)
                .fecha(fecha)
                .laborable(false)
                .tipo(TipoDiaNoLaborable.FERIADO)
                .motivo("Feriado nacional")
                .build();
        DiaNoLaborable empleado = DiaNoLaborable.builder()
                .id(2L)
                .alcance(AlcanceDiaNoLaborable.EMPLEADO)
                .refId(21L)
                .fecha(fecha)
                .laborable(false)
                .tipo(TipoDiaNoLaborable.PERMISO)
                .motivo("Permiso aprobado")
                .build();
        when(diaNoLaborableRepository.findByFechaBetween(fecha, fecha))
                .thenReturn(List.of(global, empleado));

        JornadaEfectivaPeriodoResponse response = service.getJornadaPeriodo(21L, fecha, fecha);

        var dia = response.getDias().getFirst();
        assertThat(dia.getEstado()).isEqualTo("DIA_LIBRE");
        assertThat(dia.getJornadaEfectiva().getLaborable()).isFalse();
        assertThat(dia.getCambios().getFirst().getCodigo()).isEqualTo("PERMISO");
        assertThat(dia.getCambios().getFirst().getMotivo()).isEqualTo("Permiso aprobado");
    }

    @Test
    void jornadaPeriodoRechazaUnRangoMayorAUnaSemana() {
        assertThatThrownBy(() -> service.getJornadaPeriodo(
                21L,
                LocalDate.of(2026, 6, 15),
                LocalDate.of(2026, 6, 22)))
                .isInstanceOf(pe.albrugroup.schedule_service.exception.BadRequestException.class)
                .hasMessageContaining("siete días");
    }

    @Test
    void jornadaPeriodoRechazaFechasInvertidas() {
        assertThatThrownBy(() -> service.getJornadaPeriodo(
                21L,
                LocalDate.of(2026, 6, 16),
                LocalDate.of(2026, 6, 15)))
                .isInstanceOf(pe.albrugroup.schedule_service.exception.BadRequestException.class)
                .hasMessageContaining("posterior");
    }

    @Test
    void restablecerDiaCancelaCambiosPropiosYConservaLaAsistenciaReal() {
        LocalDate fecha = LocalDate.of(2026, 6, 15);
        Horario horario = horarioSemanal(fecha.minusDays(14));
        AjusteJornada ajuste = AjusteJornada.builder()
                .id(88L)
                .idEmpleado(21L)
                .horario(horario)
                .fechaOperativa(fecha)
                .inicio(LocalDateTime.of(fecha, LocalTime.of(18, 0)))
                .fin(LocalDateTime.of(fecha, LocalTime.of(19, 0)))
                .estado(EstadoAjusteJornada.ACTIVO)
                .origen(OrigenAjusteJornada.TRAMO_ADICIONAL)
                .razon(RazonAjuste.AMPLIACION_OPERATIVA)
                .motivo("Horas extra")
                .build();
        Asistencia asistencia = Asistencia.builder()
                .id(90L)
                .idEmpleado(21L)
                .fecha(fecha)
                .inicioAlmuerzoProgramado(LocalTime.of(13, 0))
                .finAlmuerzoProgramado(LocalTime.of(14, 0))
                .fechaHoraInicioAlmuerzo(LocalDateTime.of(fecha, LocalTime.of(13, 5)))
                .fechaHoraFinAlmuerzo(LocalDateTime.of(fecha, LocalTime.of(13, 45)))
                .build();
        DiaNoLaborable empleado = DiaNoLaborable.builder()
                .id(12L)
                .alcance(AlcanceDiaNoLaborable.EMPLEADO)
                .refId(21L)
                .fecha(fecha)
                .laborable(false)
                .tipo(TipoDiaNoLaborable.PERMISO)
                .build();
        ExcepcionHorario excepcion = ExcepcionHorario.builder()
                .id(33L)
                .horario(horario)
                .fecha(fecha)
                .tipo(TipoExcepcionHorario.CAMBIO_COMPLETO)
                .horaEntrada(LocalTime.of(9, 0))
                .horaSalida(LocalTime.of(17, 0))
                .motivo("Cambio puntual")
                .build();

        when(ajusteRepository.findForUpdateByIdEmpleadoAndFechaOperativaAndEstado(
                21L, fecha, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of(ajuste));
        when(horarioRepository.findHorarioVigente(21L, fecha)).thenReturn(Optional.of(horario));
        when(excepcionRepository.findByHorarioIdAndFecha(7L, fecha)).thenReturn(Optional.of(excepcion));
        when(diaNoLaborableRepository.findFirstByAlcanceAndRefIdAndFecha(
                AlcanceDiaNoLaborable.EMPLEADO, 21L, fecha)).thenReturn(Optional.of(empleado));

        service.restablecerDia(21L, fecha);

        assertThat(ajuste.getEstado()).isEqualTo(EstadoAjusteJornada.CANCELADO);
        assertThat(asistencia.getFechaHoraInicioAlmuerzo()).isNotNull();
        assertThat(asistencia.getFechaHoraFinAlmuerzo()).isNotNull();
        verify(ajusteRepository).saveAll(List.of(ajuste));
        verify(excepcionRepository).delete(excepcion);
        verify(diaNoLaborableRepository).delete(empleado);
        verify(marcacionService).reanclarAsistenciaAlHorarioBase(21L, fecha);
        verify(notifier).publishAfterCommit("HORARIO_RESTABLECIDO", "HORARIO", 21L, fecha, null);
    }

    @Test
    void restablecerDiaConservaElDiaNoLaborableGlobal() {
        LocalDate fecha = LocalDate.of(2026, 6, 15);
        when(ajusteRepository.findForUpdateByIdEmpleadoAndFechaOperativaAndEstado(
                21L, fecha, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of());
        when(horarioRepository.findHorarioVigente(21L, fecha)).thenReturn(Optional.empty());
        when(diaNoLaborableRepository.findFirstByAlcanceAndRefIdAndFecha(
                AlcanceDiaNoLaborable.EMPLEADO, 21L, fecha)).thenReturn(Optional.empty());

        service.restablecerDia(21L, fecha);

        verify(diaNoLaborableRepository, never()).delete(any(DiaNoLaborable.class));
        verify(notifier).publishAfterCommit("HORARIO_RESTABLECIDO", "HORARIO", 21L, fecha, null);
    }

    @Test
    void restablecerDiaRechazaUnaFechaPasadaParaNoAdministrador() {
        LocalDate fecha = LocalDate.of(2026, 6, 14);
        when(currentUser.roles()).thenReturn(List.of("RRHH"));

        assertThatThrownBy(() -> service.restablecerDia(21L, fecha))
                .isInstanceOf(pe.albrugroup.schedule_service.exception.BadRequestException.class)
                .hasMessageContaining("Solo ADMINISTRADOR");

        verifyNoInteractions(ajusteRepository, asistenciaRepository, excepcionRepository, diaNoLaborableRepository);
        verify(notifier, never()).publishAfterCommit(any(), any(), any(), any(), any());
    }

    @Test
    void restablecerDiaPermiteUnaFechaPasadaParaAdministrador() {
        LocalDate fecha = LocalDate.of(2026, 6, 14);
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));
        when(ajusteRepository.findForUpdateByIdEmpleadoAndFechaOperativaAndEstado(
                21L, fecha, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of());
        when(horarioRepository.findHorarioVigente(21L, fecha)).thenReturn(Optional.empty());
        when(diaNoLaborableRepository.findFirstByAlcanceAndRefIdAndFecha(
                AlcanceDiaNoLaborable.EMPLEADO, 21L, fecha)).thenReturn(Optional.empty());

        service.restablecerDia(21L, fecha);

        verify(notifier).publishAfterCommit("HORARIO_RESTABLECIDO", "HORARIO", 21L, fecha, null);
    }

    @Test
    void restablecerDiaPermiteReanclarElTramoQueSeEstaTrabajando() {
        LocalDate fecha = LocalDate.of(2026, 6, 15);
        Horario horario = horarioSemanal(fecha.minusDays(14));
        AjusteJornada ajuste = AjusteJornada.builder()
                .id(88L)
                .idEmpleado(21L)
                .horario(horario)
                .fechaOperativa(fecha)
                .inicio(LocalDateTime.of(fecha, LocalTime.of(8, 0)))
                .fin(LocalDateTime.of(fecha, LocalTime.of(10, 0)))
                .estado(EstadoAjusteJornada.ACTIVO)
                .origen(OrigenAjusteJornada.REEMPLAZO_BASE)
                .motivo("Corrimiento")
                .build();
        Asistencia asistencia = Asistencia.builder()
                .idEmpleado(21L)
                .fecha(fecha)
                .entradaProgramada(LocalTime.of(8, 0))
                .salidaProgramada(LocalTime.of(17, 0))
                .fechaHoraIngreso(LocalDateTime.of(fecha, LocalTime.of(8, 5)))
                .build();
        when(ajusteRepository.findForUpdateByIdEmpleadoAndFechaOperativaAndEstado(
                21L, fecha, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of(ajuste));
        service.restablecerDia(21L, fecha);

        assertThat(ajuste.getEstado()).isEqualTo(EstadoAjusteJornada.CANCELADO);
        verify(ajusteRepository).saveAll(List.of(ajuste));
        verify(marcacionService).reanclarAsistenciaAlHorarioBase(21L, fecha);
        verify(notifier).publishAfterCommit("HORARIO_RESTABLECIDO", "HORARIO", 21L, fecha, null);
    }

    private Asistencia asistenciaConBalance(int balance) {
        return Asistencia.builder()
                .id(1L).idEmpleado(21L).idHorario(7L).fecha(LocalDate.of(2026, 6, 10))
                .estadoActual(EstadoAsistencia.OFFLINE)
                .entradaProgramada(LocalTime.of(8, 0)).salidaProgramada(LocalTime.of(17, 0))
                .minutosObjetivoDia(480).minutosTrabajados(480 + balance).minutosBalance(balance)
                .minutosAlmuerzoTomados(0).minutosServiciosPermitidos(15).minutosServiciosAcumulados(0)
                .excedioServicios(false).build();
    }

    private RegistrarAjusteRequest requestV2(String inicio, String fin, RazonAjuste razon) {
        return RegistrarAjusteRequest.builder()
                .inicio(LocalDateTime.parse(inicio))
                .fin(LocalDateTime.parse(fin))
                .motivo("Compensa deficit")
                .razon(razon)
                .build();
    }

    /** Solo lo que necesita validarYNormalizar/resolverBase (sin los locks del camino feliz). */
    private void prepararHorarioVigente(Horario horario) {
        when(horarioRepository.findHorarioVigente(21L, LocalDate.of(2026, 6, 15)))
                .thenReturn(Optional.of(horario));
        when(excepcionRepository.findByHorarioIdAndFecha(7L, LocalDate.of(2026, 6, 15)))
                .thenReturn(Optional.empty());
    }

    private void prepararPeriodo(LocalDate desde, LocalDate hasta, Horario horario) {
        when(horarioRepository.findHorariosEnRango(21L, desde, hasta)).thenReturn(List.of(horario));
        when(ajusteRepository.findByIdEmpleadoAndFechaOperativaBetweenAndEstado(
                21L, desde, hasta, EstadoAjusteJornada.ACTIVO)).thenReturn(List.of());
        when(excepcionRepository.findByHorarioIdInAndFechaBetween(
                List.of(horario.getId()), desde, hasta)).thenReturn(List.of());
        when(diaNoLaborableRepository.findByFechaBetween(desde, hasta)).thenReturn(List.of());
        when(asistenciaRepository.findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(21L, desde, hasta))
                .thenReturn(List.of());
    }

    private void prepararHorario(Horario horario) {
        when(horarioRepository.findHorarioVigente(21L, LocalDate.of(2026, 6, 15)))
                .thenReturn(Optional.of(horario));
        when(horarioRepository.findByIdForUpdate(horario.getId()))
                .thenReturn(Optional.of(horario));
        when(excepcionRepository.findByHorarioIdAndFecha(7L, LocalDate.of(2026, 6, 15)))
                .thenReturn(Optional.empty());
        when(ajusteRepository.findForUpdateByIdEmpleadoAndFechaOperativaAndEstado(
                21L, LocalDate.of(2026, 6, 15), EstadoAjusteJornada.ACTIVO))
                .thenReturn(List.of());
    }

    private Horario horario(boolean laborable, LocalTime entrada, LocalTime salida) {
        return Horario.builder()
                .id(7L)
                .idEmpleado(21L)
                .detalles(List.of(HorarioDetalle.builder()
                        .dia(Dia.LUNES)
                        .laborable(laborable)
                        .horaEntrada(entrada)
                        .horaSalida(salida)
                        .build()))
                .build();
    }

    private Horario horarioSemanal(LocalDate fechaInicio) {
        return Horario.builder()
                .id(7L)
                .idEmpleado(21L)
                .fechaInicio(fechaInicio)
                .detalles(List.of(
                        detalle(Dia.LUNES),
                        detalle(Dia.MARTES),
                        detalle(Dia.MIERCOLES),
                        detalle(Dia.JUEVES),
                        detalle(Dia.VIERNES),
                        detalle(Dia.SABADO),
                        detalle(Dia.DOMINGO)
                ))
                .build();
    }

    private HorarioDetalle detalle(Dia dia) {
        return HorarioDetalle.builder()
                .dia(dia)
                .laborable(true)
                .horaEntrada(LocalTime.of(8, 0))
                .horaSalida(LocalTime.of(17, 0))
                .inicioAlmuerzo(LocalTime.of(12, 0))
                .finAlmuerzo(LocalTime.of(13, 0))
                .build();
    }

    private AjusteJornadaRequest request(String inicio, String fin) {
        return AjusteJornadaRequest.builder()
                .inicio(LocalDateTime.parse(inicio))
                .fin(LocalDateTime.parse(fin))
                .motivo("Necesidad operativa")
                .build();
    }
}
