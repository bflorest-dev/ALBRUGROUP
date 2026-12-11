package pe.albrugroup.schedule_service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.albrugroup.schedule_service.configuration.CurrentUser;
import pe.albrugroup.schedule_service.configuration.OperationalDateTime;
import pe.albrugroup.schedule_service.entity.ExcepcionHorario;
import pe.albrugroup.schedule_service.entity.Horario;
import pe.albrugroup.schedule_service.entity.HorarioDetalle;
import pe.albrugroup.schedule_service.entity.PoliticaModalidad;
import pe.albrugroup.schedule_service.entity.enums.Dia;
import pe.albrugroup.schedule_service.entity.enums.ModalidadContrato;
import pe.albrugroup.schedule_service.entity.enums.TipoExcepcionHorario;
import pe.albrugroup.schedule_service.entity.request.horario.BloqueHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.CorregirHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.RegistrarHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.ReemplazarHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.SincronizarContratoHorarioRequest;
import pe.albrugroup.schedule_service.entity.response.horario.HorarioResponse;
import pe.albrugroup.schedule_service.exception.BadRequestException;
import pe.albrugroup.schedule_service.exception.ConflictException;
import pe.albrugroup.schedule_service.exception.ForbiddenException;
import pe.albrugroup.schedule_service.repository.AsistenciaRepository;
import pe.albrugroup.schedule_service.repository.AjusteJornadaRepository;
import pe.albrugroup.schedule_service.repository.ExcepcionHorarioRepository;
import pe.albrugroup.schedule_service.repository.HorarioRepository;
import pe.albrugroup.schedule_service.service.mapper.HorarioMapper;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HorarioServiceTest {

    @Mock
    private HorarioRepository horarioRepository;
    @Mock
    private ExcepcionHorarioRepository excepcionHorarioRepository;
    @Mock
    private AsistenciaRepository asistenciaRepository;
    @Mock
    private AjusteJornadaRepository ajusteJornadaRepository;
    @Mock
    private PoliticaModalidadService politicaModalidadService;
    @Mock
    private PaginationService paginationService;
    @Mock
    private HorarioMapper mapper;
    @Mock
    private CurrentUser currentUser;
    @Mock
    private AttendanceRealtimeNotifier attendanceRealtimeNotifier;
    @Mock
    private MarcacionService marcacionService;

    @Mock
    private CruceEmpleosValidator cruceEmpleosValidator;

    @Mock
    private pe.albrugroup.schedule_service.repository.EmpleadoPersonaRepository empleadoPersonaRepository;

    @InjectMocks
    private HorarioService service;

    @Test
    void rrhhPuedeRegistrarUnHorarioDesdeHoySiNoExisteUnaEntradaReal() {
        LocalDate hoy = OperationalDateTime.today();
        Horario actual = horarioActual();
        Horario nuevo = Horario.builder()
                .idEmpleado(10L)
                .idContrato(20L)
                .fechaInicio(hoy)
                .detalles(new ArrayList<>())
                .build();
        HorarioResponse response = org.mockito.Mockito.mock(HorarioResponse.class);

        when(asistenciaRepository.existsByIdEmpleadoAndFechaAndFechaHoraIngresoIsNotNull(10L, hoy))
                .thenReturn(false);
        when(horarioRepository.findSolapamientos(10L, hoy, null, null)).thenReturn(List.of(actual));
        when(horarioRepository.existsSolapamiento(10L, hoy, null, null)).thenReturn(false);
        when(mapper.toEntity(any(RegistrarHorarioRequest.class))).thenReturn(nuevo);
        when(mapper.toDetalle(any(BloqueHorarioRequest.class))).thenAnswer(invocation -> new HorarioDetalle());
        when(horarioRepository.save(any(Horario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toResponse(nuevo)).thenReturn(response);

        HorarioResponse result = service.registrarHorario(registrarRequest(hoy));

        assertThat(result).isSameAs(response);
        assertThat(actual.getFechaFin()).isEqualTo(hoy.minusDays(1));
        verify(horarioRepository).save(actual);
        verify(horarioRepository).save(nuevo);
    }

    @Test
    void rrhhNoPuedeRegistrarUnHorarioConFechaPasada() {
        LocalDate fechaPasada = OperationalDateTime.today().minusDays(1);
        when(currentUser.roles()).thenReturn(List.of("RRHH"));

        assertThatThrownBy(() -> service.registrarHorario(registrarRequest(fechaPasada)))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("desde hoy o una fecha futura");

        verifyNoInteractions(asistenciaRepository, horarioRepository, mapper);
    }

    @Test
    void rechazaRegistrarUnHorarioDesdeHoySiYaExisteUnaEntradaReal() {
        LocalDate hoy = OperationalDateTime.today();
        when(asistenciaRepository.existsByIdEmpleadoAndFechaAndFechaHoraIngresoIsNotNull(any(), any()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.registrarHorario(registrarRequest(hoy)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ya tiene una entrada registrada");

        verifyNoInteractions(horarioRepository, mapper);
    }

    @Test
    void rechazaLaCorreccionRetroactivaSiElRolNoEsAdministrador() {
        Horario actual = horarioActual();
        LocalDate fechaNueva = OperationalDateTime.today();
        when(horarioRepository.findById(1L)).thenReturn(Optional.of(actual));
        when(currentUser.roles()).thenReturn(List.of("RRHH"));

        ReemplazarHorarioRequest reemplazo = ReemplazarHorarioRequest.builder()
                .modalidad(ModalidadContrato.FULL_TIME)
                .fechaInicio(fechaNueva)
                .correccionRetroactiva(true)
                .compensable(true)
                .detalles(List.of())
                .build();

        assertThatThrownBy(() -> service.reemplazarHorario(1L, reemplazo))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Solo ADMINISTRADOR");

        CorregirHorarioRequest correccion = CorregirHorarioRequest.builder()
                .modalidad(ModalidadContrato.FULL_TIME)
                .correccionRetroactiva(true)
                .compensable(true)
                .detalles(List.of())
                .build();

        assertThatThrownBy(() -> service.corregirHorario(1L, correccion))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Solo ADMINISTRADOR");

        verify(asistenciaRepository, never()).existsByIdEmpleadoAndFechaGreaterThanEqual(any(), any());
    }

    @Test
    void administradorPuedeReemplazarUnaVigenciaRetroactivaSinMoverMarcaciones() {
        Horario actual = horarioActual();
        LocalDate fechaNueva = OperationalDateTime.today();
        HorarioDetalle detalle = new HorarioDetalle();
        HorarioResponse response = org.mockito.Mockito.mock(HorarioResponse.class);
        BloqueHorarioRequest bloque = BloqueHorarioRequest.builder()
                .dia(Dia.LUNES)
                .horaEntrada(LocalTime.of(9, 0))
                .horaSalida(LocalTime.of(18, 0))
                .laborable(true)
                .build();
        BloqueHorarioRequest descanso = BloqueHorarioRequest.builder()
                .dia(Dia.DOMINGO)
                .laborable(false)
                .build();

        when(horarioRepository.findById(1L)).thenReturn(Optional.of(actual));
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));
        when(horarioRepository.existsSolapamiento(10L, fechaNueva, null, 1L)).thenReturn(false);
        when(mapper.toDetalle(bloque)).thenReturn(detalle);
        when(mapper.toDetalle(descanso)).thenReturn(new HorarioDetalle());
        when(horarioRepository.save(any(Horario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toResponse(any(Horario.class))).thenReturn(response);

        ReemplazarHorarioRequest request = ReemplazarHorarioRequest.builder()
                .modalidad(ModalidadContrato.FULL_TIME)
                .fechaInicio(fechaNueva)
                .correccionRetroactiva(true)
                .compensable(true)
                .detalles(List.of(bloque, descanso))
                .build();

        HorarioResponse result = service.reemplazarHorario(1L, request);

        assertThat(result).isSameAs(response);
        assertThat(actual.getFechaFin()).isEqualTo(fechaNueva.minusDays(1));
        ArgumentCaptor<Horario> saved = ArgumentCaptor.forClass(Horario.class);
        verify(horarioRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(1).getFechaInicio()).isEqualTo(fechaNueva);
        verify(marcacionService).sincronizarAsistenciasConJornadaEfectiva(
                10L, fechaNueva, OperationalDateTime.today());
        verify(asistenciaRepository, never()).existsByIdEmpleadoAndFechaGreaterThanEqual(any(), any());
    }

    @Test
    void administradorPuedeMoverHaciaAtrasElInicioSinCrearOtroHorario() {
        Horario actual = horarioActual();
        Horario anterior = Horario.builder()
                .id(2L)
                .idEmpleado(10L)
                .idContrato(20L)
                .fechaInicio(OperationalDateTime.today().minusDays(30))
                .fechaFin(OperationalDateTime.today().minusDays(11))
                .build();
        LocalDate fechaNueva = OperationalDateTime.today().minusDays(12);
        HorarioDetalle detalle = new HorarioDetalle();
        HorarioResponse response = org.mockito.Mockito.mock(HorarioResponse.class);
        BloqueHorarioRequest bloque = BloqueHorarioRequest.builder()
                .dia(Dia.LUNES)
                .horaEntrada(LocalTime.of(8, 0))
                .horaSalida(LocalTime.of(17, 0))
                .laborable(true)
                .build();
        BloqueHorarioRequest descanso = BloqueHorarioRequest.builder()
                .dia(Dia.DOMINGO)
                .laborable(false)
                .build();

        when(horarioRepository.findById(1L)).thenReturn(Optional.of(actual));
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));
        when(horarioRepository.findSolapamientos(10L, fechaNueva, null, 1L)).thenReturn(List.of(anterior));
        when(mapper.toDetalle(bloque)).thenReturn(detalle);
        when(mapper.toDetalle(descanso)).thenReturn(new HorarioDetalle());
        when(horarioRepository.save(any(Horario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toResponse(actual)).thenReturn(response);

        CorregirHorarioRequest request = CorregirHorarioRequest.builder()
                .modalidad(ModalidadContrato.FULL_TIME)
                .fechaInicio(fechaNueva)
                .correccionRetroactiva(true)
                .compensable(true)
                .detalles(List.of(bloque, descanso))
                .build();

        HorarioResponse result = service.corregirHorario(1L, request);

        assertThat(result).isSameAs(response);
        assertThat(actual.getFechaInicio()).isEqualTo(fechaNueva);
        assertThat(actual.getFechaFin()).isNull();
        assertThat(anterior.getFechaFin()).isEqualTo(fechaNueva.minusDays(1));
        verify(horarioRepository).save(anterior);
        verify(horarioRepository).save(actual);
        verify(marcacionService).sincronizarAsistenciasConJornadaEfectiva(
                10L, fechaNueva, OperationalDateTime.today());
    }

    @Test
    void rechazaMoverHaciaAtrasSinAutorizacionDeAdministrador() {
        Horario actual = horarioActual();
        LocalDate fechaNueva = OperationalDateTime.today().minusDays(12);
        when(horarioRepository.findById(1L)).thenReturn(Optional.of(actual));
        when(currentUser.roles()).thenReturn(List.of("RRHH"));

        CorregirHorarioRequest request = CorregirHorarioRequest.builder()
                .modalidad(ModalidadContrato.FULL_TIME)
                .fechaInicio(fechaNueva)
                .correccionRetroactiva(false)
                .compensable(true)
                .detalles(List.of())
                .build();

        assertThatThrownBy(() -> service.corregirHorario(1L, request))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("Solo ADMINISTRADOR");

        verify(asistenciaRepository, never()).existsByIdHorarioAndFechaHoraIngresoIsNotNull(any());
        verify(horarioRepository, never()).save(any(Horario.class));
    }

    @Test
    void putSigueRechazandoUnaFechaAnteriorAunqueSeaAdministrador() {
        Horario actual = horarioActual();
        LocalDate fechaNueva = OperationalDateTime.today().minusDays(12);
        when(horarioRepository.findById(1L)).thenReturn(Optional.of(actual));
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));

        ReemplazarHorarioRequest request = ReemplazarHorarioRequest.builder()
                .modalidad(ModalidadContrato.FULL_TIME)
                .fechaInicio(fechaNueva)
                .correccionRetroactiva(true)
                .compensable(true)
                .detalles(List.of())
                .build();

        assertThatThrownBy(() -> service.reemplazarHorario(1L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("posterior al horario actual");

        verify(horarioRepository, never()).save(any(Horario.class));
    }

    @Test
    void rechazaMoverHaciaAtrasSiExisteUnHorarioFuturoEnElRango() {
        Horario actual = horarioActual();
        Horario futuro = Horario.builder()
                .id(2L)
                .idEmpleado(10L)
                .idContrato(20L)
                .fechaInicio(OperationalDateTime.today().minusDays(5))
                .build();
        LocalDate fechaNueva = OperationalDateTime.today().minusDays(12);
        when(horarioRepository.findById(1L)).thenReturn(Optional.of(actual));
        when(currentUser.roles()).thenReturn(List.of("ADMINISTRADOR"));
        when(horarioRepository.findSolapamientos(10L, fechaNueva, null, 1L)).thenReturn(List.of(futuro));

        BloqueHorarioRequest bloque = BloqueHorarioRequest.builder()
                .dia(Dia.LUNES)
                .horaEntrada(LocalTime.of(9, 0))
                .horaSalida(LocalTime.of(18, 0))
                .laborable(true)
                .build();
        BloqueHorarioRequest descanso = BloqueHorarioRequest.builder()
                .dia(Dia.DOMINGO)
                .laborable(false)
                .build();

        CorregirHorarioRequest request = CorregirHorarioRequest.builder()
                .modalidad(ModalidadContrato.FULL_TIME)
                .fechaInicio(fechaNueva)
                .correccionRetroactiva(true)
                .compensable(true)
                .detalles(List.of(bloque, descanso))
                .build();

        assertThatThrownBy(() -> service.corregirHorario(1L, request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("horario futuro");

        verify(horarioRepository, never()).save(any(Horario.class));
    }

    @Test
    void noPermiteEliminarElHorarioVigente() {
        Horario actual = horarioActual();
        when(horarioRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(actual));
        when(horarioRepository.findHorarioVigente(10L, OperationalDateTime.today())).thenReturn(Optional.of(actual));

        assertThatThrownBy(() -> service.eliminarHorario(1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("vigente");

        verify(horarioRepository, never()).delete(any(Horario.class));
    }

    @Test
    void eliminaUnaVersionAnteriorAunqueTengaExcepciones() {
        Horario anterior = Horario.builder()
                .id(2L)
                .idEmpleado(10L)
                .idContrato(20L)
                .fechaInicio(OperationalDateTime.today().minusDays(30))
                .fechaFin(OperationalDateTime.today().minusDays(11))
                .build();
        anterior.setExcepciones(List.of(ExcepcionHorario.builder()
                .horario(anterior)
                .fecha(OperationalDateTime.today().minusDays(20))
                .tipo(TipoExcepcionHorario.DIA_LIBRE)
                .motivo("Prueba")
                .build()));
        when(horarioRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(anterior));
        when(horarioRepository.findHorarioVigente(10L, OperationalDateTime.today())).thenReturn(Optional.of(horarioActual()));
        when(horarioRepository.countByIdEmpleado(10L)).thenReturn(2L);
        when(asistenciaRepository.existsByIdHorario(2L)).thenReturn(false);
        when(ajusteJornadaRepository.existsByHorarioId(2L)).thenReturn(false);

        service.eliminarHorario(2L);

        verify(horarioRepository).delete(anterior);
        verify(excepcionHorarioRepository, never()).existsByHorarioId(2L);
    }

    @Test
    void noPermiteEliminarUnaVersionConAsistencias() {
        Horario anterior = Horario.builder()
                .id(2L)
                .idEmpleado(10L)
                .idContrato(20L)
                .fechaInicio(OperationalDateTime.today().minusDays(30))
                .fechaFin(OperationalDateTime.today().minusDays(11))
                .build();
        when(horarioRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(anterior));
        when(horarioRepository.findHorarioVigente(10L, OperationalDateTime.today())).thenReturn(Optional.of(horarioActual()));
        when(horarioRepository.countByIdEmpleado(10L)).thenReturn(2L);
        when(asistenciaRepository.existsByIdHorario(2L)).thenReturn(true);

        assertThatThrownBy(() -> service.eliminarHorario(2L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("asistencias");

        verify(horarioRepository, never()).delete(any(Horario.class));
    }

    @Test
    void sincronizaModalidadDesdeLaFechaEfectivaSinPerderElTramoAnterior() {
        LocalDate fechaInicioContrato = OperationalDateTime.today().minusDays(5);
        Horario horarioAnterior = Horario.builder()
                .id(7L)
                .idEmpleado(10L)
                .idContrato(20L)
                .modalidadContrato(ModalidadContrato.PART_TIME)
                .fechaInicio(fechaInicioContrato.minusDays(10))
                .fechaFin(null)
                .build();
        PoliticaModalidad politicaFullTime = PoliticaModalidad.builder()
                .modalidad(ModalidadContrato.FULL_TIME)
                .horasObjetivoSemanal(48)
                .horasObjetivoMensual(192)
                .minutosAlmuerzo(60)
                .minutosServicios(60)
                .minutosOperativosDia(480)
                .build();

        when(horarioRepository.findHorariosDesde(10L, fechaInicioContrato)).thenReturn(List.of(horarioAnterior));
        when(politicaModalidadService.getPolitica(ModalidadContrato.FULL_TIME)).thenReturn(politicaFullTime);
        when(horarioRepository.save(any(Horario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doAnswer(invocation -> {
            Horario horario = invocation.getArgument(0);
            PoliticaModalidad politica = invocation.getArgument(1);
            horario.setPoliticaModalidad(politica);
            horario.setModalidadContrato(politica.getModalidad());
            horario.setHorasObjetivoSemanal(politica.getHorasObjetivoSemanal());
            horario.setHorasObjetivoMensual(politica.getHorasObjetivoMensual());
            horario.setMinutosAlmuerzo(politica.getMinutosAlmuerzo());
            horario.setMinutosServicios(politica.getMinutosServicios());
            return null;
        }).when(politicaModalidadService).aplicarPolitica(any(Horario.class), any(PoliticaModalidad.class));

        service.sincronizarContrato(10L, SincronizarContratoHorarioRequest.builder()
                .idContrato(30L)
                .modalidad(ModalidadContrato.FULL_TIME)
                .fechaInicio(fechaInicioContrato)
                .build());

        ArgumentCaptor<Horario> saved = ArgumentCaptor.forClass(Horario.class);
        verify(horarioRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        Horario horarioNuevo = saved.getAllValues().get(1);
        assertThat(horarioAnterior.getFechaFin()).isEqualTo(fechaInicioContrato.minusDays(1));
        assertThat(horarioNuevo.getFechaInicio()).isEqualTo(fechaInicioContrato);
        assertThat(horarioNuevo.getIdContrato()).isEqualTo(30L);
        assertThat(horarioNuevo.getModalidadContrato()).isEqualTo(ModalidadContrato.FULL_TIME);
        verify(marcacionService).sincronizarAsistenciasConJornadaEfectiva(
                10L, fechaInicioContrato, OperationalDateTime.today());
    }

    private Horario horarioActual() {
        return Horario.builder()
                .id(1L)
                .idEmpleado(10L)
                .idContrato(20L)
                .fechaInicio(OperationalDateTime.today().minusDays(10))
                .build();
    }

    private RegistrarHorarioRequest registrarRequest(LocalDate fechaInicio) {
        BloqueHorarioRequest laborable = BloqueHorarioRequest.builder()
                .dia(Dia.LUNES)
                .horaEntrada(LocalTime.of(9, 0))
                .horaSalida(LocalTime.of(18, 0))
                .laborable(true)
                .build();
        BloqueHorarioRequest descanso = BloqueHorarioRequest.builder()
                .dia(Dia.DOMINGO)
                .laborable(false)
                .build();
        return RegistrarHorarioRequest.builder()
                .idEmpleado(10L)
                .idContrato(20L)
                .modalidad(ModalidadContrato.FULL_TIME)
                .fechaInicio(fechaInicio)
                .compensable(true)
                .detalles(new ArrayList<>(List.of(laborable, descanso)))
                .build();
    }
}
