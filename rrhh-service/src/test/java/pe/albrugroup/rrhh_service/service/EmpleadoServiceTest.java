package pe.albrugroup.rrhh_service.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import pe.albrugroup.rrhh_service.entity.Contrato;
import pe.albrugroup.rrhh_service.entity.Empleado;
import pe.albrugroup.rrhh_service.entity.enums.EstadoOperativo;
import pe.albrugroup.rrhh_service.entity.request.contrato.CerrarContratoRequest;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoResponse;
import pe.albrugroup.rrhh_service.integration.auth.AuthServiceClient;
import pe.albrugroup.rrhh_service.integration.schedule.ScheduleServiceClient;
import pe.albrugroup.rrhh_service.repository.ContratoRepository;
import pe.albrugroup.rrhh_service.repository.EmpleadoRepository;
import pe.albrugroup.rrhh_service.repository.EmpresaContratistaRepository;
import pe.albrugroup.rrhh_service.service.mapper.EmpleadoMapper;
import pe.albrugroup.rrhh_service.service.mapper.EmpleadoRolMapper;
import pe.albrugroup.rrhh_service.service.mapper.PersonaMapper;
import pe.albrugroup.rrhh_service.repository.PersonaRepository;
import pe.albrugroup.rrhh_service.security.EmpresaContratistaContext;
import pe.albrugroup.rrhh_service.entity.EmpresaContratista;
import pe.albrugroup.rrhh_service.entity.Persona;
import pe.albrugroup.rrhh_service.entity.request.empleado.DatosFinancierosRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.RegistrarEmpleadoRequest;
import pe.albrugroup.rrhh_service.exception.ConflictException;
import pe.albrugroup.rrhh_service.exception.UnprocessableEntityException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmpleadoServiceTest {

    private static final Long EMPLEADO_ID = 17L;

    @Mock private EmpleadoRepository repository;
    @Mock private ContratoRepository contratoRepository;
    @Mock private EmpresaContratistaRepository empresaContratistaRepository;
    @Mock private EmpleadoMapper mapper;
    @Mock private EmpleadoRolMapper empleadoRolMapper;
    @Mock private EventoService eventoService;
    @Mock private PaginationService paginationService;
    @Mock private AuthServiceClient authServiceClient;
    @Mock private ScheduleServiceClient scheduleServiceClient;
    @Mock private EmpresaContratistaContext empresaContratistaContext;
    @Mock private PersonaRepository personaRepository;
    @Mock private PersonaMapper personaMapper;

    @InjectMocks
    private EmpleadoService empleadoService;

    @BeforeEach
    void iniciarSincronizacionTransaccional() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void limpiarSincronizacionTransaccional() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void daDeBajaUsandoLaFechaSolicitadaYConservaNotificacionesPostCommit() {
        Empleado empleado = Empleado.builder()
                .id(EMPLEADO_ID)
                .estadoOperativo(EstadoOperativo.ACTIVO)
                .build();
        Contrato contrato = Contrato.builder()
                .fechaInicio(LocalDate.now().minusDays(30))
                .empleado(empleado)
                .build();
        LocalDate fechaFin = LocalDate.now().minusDays(2);
        CerrarContratoRequest request = CerrarContratoRequest.builder().fechaFin(fechaFin).build();
        EmpleadoResponse response = new EmpleadoResponse();
        when(repository.findById(EMPLEADO_ID)).thenReturn(Optional.of(empleado));
        when(contratoRepository.findContratoVigenteByEmpleadoId(eq(EMPLEADO_ID), any(LocalDate.class)))
                .thenReturn(Optional.of(contrato));
        when(mapper.toResponse(empleado)).thenReturn(response);

        EmpleadoResponse resultado = empleadoService.darDeBajaEmpleado(EMPLEADO_ID, request, "Bearer token");

        assertThat(resultado).isSameAs(response);
        assertThat(contrato.getFechaFin()).isEqualTo(fechaFin);
        assertThat(empleado.getEstadoOperativo()).isEqualTo(EstadoOperativo.INACTIVO);
        verify(authServiceClient, never()).deshabilitarUsuario(any(), any());
        verify(scheduleServiceClient, never()).notificarBajaEmpleado(any(), any(), any());

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
        verify(authServiceClient).deshabilitarUsuario("Bearer token", EMPLEADO_ID);
        verify(scheduleServiceClient).notificarBajaEmpleado("Bearer token", EMPLEADO_ID, fechaFin);
    }

    @Test
    void rechazaUnaFechaAnteriorAlInicioSinInactivarAlEmpleado() {
        Empleado empleado = Empleado.builder()
                .id(EMPLEADO_ID)
                .estadoOperativo(EstadoOperativo.ACTIVO)
                .build();
        Contrato contrato = Contrato.builder()
                .fechaInicio(LocalDate.now().minusDays(5))
                .empleado(empleado)
                .build();
        CerrarContratoRequest request = CerrarContratoRequest.builder()
                .fechaFin(contrato.getFechaInicio().minusDays(1))
                .build();
        when(repository.findById(EMPLEADO_ID)).thenReturn(Optional.of(empleado));
        when(contratoRepository.findContratoVigenteByEmpleadoId(eq(EMPLEADO_ID), any(LocalDate.class)))
                .thenReturn(Optional.of(contrato));

        assertThatThrownBy(() -> empleadoService.darDeBajaEmpleado(EMPLEADO_ID, request, "Bearer token"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("fecha de fin");

        assertThat(contrato.getFechaFin()).isNull();
        assertThat(empleado.getEstadoOperativo()).isEqualTo(EstadoOperativo.ACTIVO);
        verify(mapper, never()).toResponse(any());
        verify(authServiceClient, never()).deshabilitarUsuario(any(), any());
        verify(scheduleServiceClient, never()).notificarBajaEmpleado(any(), any(), any());
    }

    @Test
    void puedeInactivarAunqueNoExistaContratoVigente() {
        Empleado empleado = Empleado.builder()
                .id(EMPLEADO_ID)
                .estadoOperativo(EstadoOperativo.ACTIVO)
                .build();
        CerrarContratoRequest request = CerrarContratoRequest.builder().fechaFin(LocalDate.now()).build();
        EmpleadoResponse response = new EmpleadoResponse();
        when(repository.findById(EMPLEADO_ID)).thenReturn(Optional.of(empleado));
        when(contratoRepository.findContratoVigenteByEmpleadoId(eq(EMPLEADO_ID), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        when(mapper.toResponse(empleado)).thenReturn(response);

        empleadoService.darDeBajaEmpleado(EMPLEADO_ID, request, "Bearer token");

        assertThat(empleado.getEstadoOperativo()).isEqualTo(EstadoOperativo.INACTIVO);
        verify(mapper).toResponse(empleado);
    }

    // ------------------------------------------------------------
    // Persona + empleo multiempresa (reworks/62)
    // ------------------------------------------------------------

    private static EmpresaContratista empresa(long id, String nombre) {
        return EmpresaContratista.builder().id(id).nombre(nombre).dominioUsuario(nombre.toLowerCase() + ".pe").build();
    }

    @Test
    void registrarConDocumentoExistenteReutilizaLaPersonaYCreaElEmpleoEnLaOtraEmpresa() {
        Persona persona = Persona.builder().id(5L).numeroDocumento("71083767").listaNegra(false).build();
        EmpresaContratista lybtel = empresa(3L, "LYBTEL");
        RegistrarEmpleadoRequest request = RegistrarEmpleadoRequest.builder()
                .numeroDocumento(" 71083767 ").idEmpresaContratista(3L).build();
        when(empresaContratistaRepository.findById(3L)).thenReturn(Optional.of(lybtel));
        when(personaRepository.findByNumeroDocumento("71083767")).thenReturn(Optional.of(persona));
        when(repository.findByPersonaIdAndEmpresaContratistaId(5L, 3L)).thenReturn(Optional.empty());
        when(mapper.toEntity(request)).thenReturn(new Empleado());
        when(repository.save(any(Empleado.class))).thenAnswer(inv -> {
            Empleado e = inv.getArgument(0);
            e.setId(99L);
            return e;
        });
        when(mapper.toResponse(any(Empleado.class))).thenReturn(new EmpleadoResponse());

        empleadoService.registrarEmpleado(request, 1L);

        verify(personaRepository, never()).save(any());
        verify(personaMapper).updateDesdeRegistro(request, persona);
        verify(repository).save(org.mockito.ArgumentMatchers.argThat(e ->
                e.getPersona() == persona
                        && e.getEmpresaContratista() == lybtel
                        && e.getEstadoOperativo() == EstadoOperativo.INACTIVO));
    }

    @Test
    void rechazaUnSegundoEmpleoEnLaMismaEmpresa() {
        Persona persona = Persona.builder().id(5L).numeroDocumento("71083767").listaNegra(false).build();
        when(empresaContratistaRepository.findById(2L)).thenReturn(Optional.of(empresa(2L, "RUNA")));
        when(personaRepository.findByNumeroDocumento("71083767")).thenReturn(Optional.of(persona));
        when(repository.findByPersonaIdAndEmpresaContratistaId(5L, 2L))
                .thenReturn(Optional.of(Empleado.builder().id(2L).build()));

        RegistrarEmpleadoRequest request = RegistrarEmpleadoRequest.builder()
                .numeroDocumento("71083767").idEmpresaContratista(2L).build();

        assertThatThrownBy(() -> empleadoService.registrarEmpleado(request, 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ya tiene un empleo en RUNA");
        verify(repository, never()).save(any());
    }

    @Test
    void rechazaContratarAUnaPersonaEnListaNegra() {
        Persona persona = Persona.builder().id(5L).numeroDocumento("71083767").listaNegra(true).build();
        when(empresaContratistaRepository.findById(2L)).thenReturn(Optional.of(empresa(2L, "RUNA")));
        when(personaRepository.findByNumeroDocumento("71083767")).thenReturn(Optional.of(persona));

        RegistrarEmpleadoRequest request = RegistrarEmpleadoRequest.builder()
                .numeroDocumento("71083767").idEmpresaContratista(2L).build();

        assertThatThrownBy(() -> empleadoService.registrarEmpleado(request, 1L))
                .isInstanceOf(UnprocessableEntityException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void listaNegraMarcaLaPersonaYDaDeBajaTodosSusEmpleosActivos() {
        Persona persona = Persona.builder().id(5L).listaNegra(false).build();
        Empleado runa = Empleado.builder().id(2L).persona(persona)
                .empresaContratista(empresa(2L, "RUNA")).estadoOperativo(EstadoOperativo.ACTIVO).build();
        Empleado lybtel = Empleado.builder().id(99L).persona(persona)
                .empresaContratista(empresa(3L, "LYBTEL")).estadoOperativo(EstadoOperativo.ACTIVO).build();
        Empleado albruInactivo = Empleado.builder().id(50L).persona(persona)
                .empresaContratista(empresa(1L, "ALBRU")).estadoOperativo(EstadoOperativo.INACTIVO).build();
        when(repository.findById(2L)).thenReturn(Optional.of(runa));
        when(repository.findByPersonaIdOrderByIdAsc(5L)).thenReturn(List.of(runa, albruInactivo, lybtel));
        when(contratoRepository.findContratoVigenteByEmpleadoId(any(), any(LocalDate.class))).thenReturn(Optional.empty());
        when(mapper.toResponse(runa)).thenReturn(new EmpleadoResponse());

        empleadoService.listaNegraEmpleado(2L, 1L, "Bearer token");

        assertThat(persona.getListaNegra()).isTrue();
        assertThat(runa.getEstadoOperativo()).isEqualTo(EstadoOperativo.INACTIVO);
        assertThat(lybtel.getEstadoOperativo()).isEqualTo(EstadoOperativo.INACTIVO);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(authServiceClient).deshabilitarUsuario("Bearer token", 2L);
        verify(authServiceClient).deshabilitarUsuario("Bearer token", 99L);
        verify(authServiceClient, never()).deshabilitarUsuario("Bearer token", 50L);
    }

    @Test
    void noPermiteCambiarLaEmpresaDeUnEmpleoConContratos() {
        Persona persona = Persona.builder().id(5L).build();
        Empleado empleo = Empleado.builder().id(2L).persona(persona).empresaContratista(empresa(2L, "RUNA")).build();
        when(repository.findById(2L)).thenReturn(Optional.of(empleo));
        when(contratoRepository.existsByEmpleadoId(2L)).thenReturn(true);

        DatosFinancierosRequest request = DatosFinancierosRequest.builder().idEmpresaContratista(3L).build();

        assertThatThrownBy(() -> empleadoService.actualizarDatosFinancieros(2L, request))
                .isInstanceOf(ConflictException.class);
        assertThat(empleo.getEmpresaContratista().getId()).isEqualTo(2L);
    }

    @Test
    void permiteCorregirLaEmpresaDeUnEmpleoSinContratos() {
        Persona persona = Persona.builder().id(5L).build();
        Empleado empleo = Empleado.builder().id(2L).persona(persona).empresaContratista(empresa(2L, "RUNA")).build();
        EmpresaContratista lybtel = empresa(3L, "LYBTEL");
        when(repository.findById(2L)).thenReturn(Optional.of(empleo));
        when(contratoRepository.existsByEmpleadoId(2L)).thenReturn(false);
        when(empresaContratistaRepository.findById(3L)).thenReturn(Optional.of(lybtel));
        when(repository.findByPersonaIdAndEmpresaContratistaId(5L, 3L)).thenReturn(Optional.empty());
        when(mapper.toResponse(empleo)).thenReturn(new EmpleadoResponse());

        empleadoService.actualizarDatosFinancieros(2L, DatosFinancierosRequest.builder().idEmpresaContratista(3L).build());

        assertThat(empleo.getEmpresaContratista()).isSameAs(lybtel);
    }
}
