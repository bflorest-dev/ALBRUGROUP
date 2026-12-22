package pe.albrugroup.rrhh_service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.albrugroup.rrhh_service.entity.Contrato;
import pe.albrugroup.rrhh_service.entity.Empleado;
import pe.albrugroup.rrhh_service.entity.enums.CategoriaPersonal;
import pe.albrugroup.rrhh_service.entity.enums.EstadoOperativo;
import pe.albrugroup.rrhh_service.entity.enums.Modalidad;
import pe.albrugroup.rrhh_service.entity.enums.Regimen;
import pe.albrugroup.rrhh_service.entity.request.contrato.ActualizarContratoVigenteRequest;
import pe.albrugroup.rrhh_service.entity.response.ContratoResponse;
import pe.albrugroup.rrhh_service.exception.BadRequestException;
import pe.albrugroup.rrhh_service.exception.ConflictException;
import pe.albrugroup.rrhh_service.repository.ContratoRepository;
import pe.albrugroup.rrhh_service.repository.EmpleadoRepository;
import pe.albrugroup.rrhh_service.service.mapper.ContratoMapper;
import pe.albrugroup.rrhh_service.integration.auth.AuthServiceClient;
import pe.albrugroup.rrhh_service.integration.recruitment.RecruitmentServiceClient;
import pe.albrugroup.rrhh_service.integration.schedule.ScheduleServiceClient;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import pe.albrugroup.rrhh_service.entity.EmpresaContratista;
import pe.albrugroup.rrhh_service.entity.Persona;
import pe.albrugroup.rrhh_service.integration.auth.dto.RegistrarUsuarioRequest;
import org.mockito.ArgumentCaptor;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContratoServiceTest {

    private static final Long EMPLEADO_ID = 10L;

    @Mock
    private ContratoRepository contratoRepository;
    @Mock
    private EmpleadoRepository empleadoRepository;
    @Mock
    private ContratoMapper mapper;
    @Mock
    private AuthServiceClient authServiceClient;
    @Mock
    private RecruitmentServiceClient recruitmentServiceClient;
    @Mock
    private ScheduleServiceClient scheduleServiceClient;
    @Mock
    private EventoService eventoService;
    @Mock
    private PaginationService paginationService;

    @InjectMocks
    private ContratoService contratoService;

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
    void actualizaElMismoContratoSinCrearVersionHistorica() {
        Contrato contrato = contratoVigente();
        ActualizarContratoVigenteRequest request = requestVigente();
        ContratoResponse response = new ContratoResponse();
        when(contratoRepository.findContratoVigenteByEmpleadoId(eq(EMPLEADO_ID), any(LocalDate.class)))
                .thenReturn(Optional.of(contrato));
        when(contratoRepository.findContratosSolapadosExceptoIdSinFechaFin(
                eq(EMPLEADO_ID), eq(contrato.getId()), any(LocalDate.class)))
                .thenReturn(List.of());
        when(contratoRepository.save(same(contrato))).thenReturn(contrato);
        when(mapper.toResponse(same(contrato))).thenReturn(response);

        ContratoResponse resultado = contratoService.actualizarContratoVigente(EMPLEADO_ID, request, null);

        assertThat(resultado).isSameAs(response);
        verify(mapper).updateContrato(same(request), same(contrato));
        verify(contratoRepository).save(same(contrato));
    }

    @Test
    void permiteProgramarFechaFinFuturaSinDeshabilitarUsuario() {
        Contrato contrato = contratoVigente();
        ActualizarContratoVigenteRequest request = requestVigente();
        request.setFechaFin(LocalDate.now().plusDays(15));
        ContratoResponse response = new ContratoResponse();
        when(contratoRepository.findContratoVigenteByEmpleadoId(eq(EMPLEADO_ID), any(LocalDate.class)))
                .thenReturn(Optional.of(contrato));
        when(contratoRepository.findContratosSolapadosExceptoId(
                eq(EMPLEADO_ID), eq(contrato.getId()), any(LocalDate.class), eq(request.getFechaFin())))
                .thenReturn(List.of());
        when(contratoRepository.save(same(contrato))).thenReturn(contrato);
        when(mapper.toResponse(same(contrato))).thenReturn(response);

        ContratoResponse resultado = contratoService.actualizarContratoVigente(EMPLEADO_ID, request, null);

        assertThat(resultado).isSameAs(response);
        verify(mapper).updateContrato(same(request), same(contrato));
        verify(contratoRepository).save(same(contrato));
        verify(authServiceClient, never()).deshabilitarUsuario(any(), any());
    }

    @Test
    void rechazaUnSolapamientoConOtroContrato() {
        Contrato contrato = contratoVigente();
        Contrato contratoPosterior = Contrato.builder()
                .id(21L)
                .fechaInicio(LocalDate.now().plusDays(1))
                .build();
        when(contratoRepository.findContratoVigenteByEmpleadoId(eq(EMPLEADO_ID), any(LocalDate.class)))
                .thenReturn(Optional.of(contrato));
        when(contratoRepository.findContratosSolapadosExceptoIdSinFechaFin(
                eq(EMPLEADO_ID), eq(contrato.getId()), any(LocalDate.class)))
                .thenReturn(List.of(contratoPosterior));

        assertThatThrownBy(() -> contratoService.actualizarContratoVigente(EMPLEADO_ID, requestVigente(), null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("se solapa");

        verify(mapper, never()).updateContrato(any(), any());
        verify(contratoRepository, never()).save(any());
    }

    @Test
    void ajustaElFinDelContratoAnteriorCuandoElInicioSeMueveHaciaAtras() {
        Contrato contrato = contratoVigente();
        Contrato contratoAnterior = Contrato.builder()
                .id(19L)
                .fechaInicio(LocalDate.now().minusDays(60))
                .fechaFin(LocalDate.now().minusDays(10))
                .build();
        ActualizarContratoVigenteRequest request = requestVigente();
        when(contratoRepository.findContratoVigenteByEmpleadoId(eq(EMPLEADO_ID), any(LocalDate.class)))
                .thenReturn(Optional.of(contrato));
        when(contratoRepository.findContratosSolapadosExceptoIdSinFechaFin(
                eq(EMPLEADO_ID), eq(contrato.getId()), eq(request.getFechaInicio())))
                .thenReturn(List.of(contratoAnterior));
        when(contratoRepository.save(same(contrato))).thenReturn(contrato);
        when(mapper.toResponse(same(contrato))).thenReturn(new ContratoResponse());

        contratoService.actualizarContratoVigente(EMPLEADO_ID, request, null);

        assertThat(contratoAnterior.getFechaFin()).isEqualTo(request.getFechaInicio().minusDays(1));
        verify(mapper).updateContrato(same(request), same(contrato));
        verify(contratoRepository).save(same(contrato));
    }

    @Test
    void rechazaUnaFechaDeFinAnteriorAlInicio() {
        Contrato contrato = contratoVigente();
        ActualizarContratoVigenteRequest request = requestVigente();
        request.setFechaInicio(LocalDate.now().minusDays(5));
        request.setFechaFin(LocalDate.now().minusDays(10));
        when(contratoRepository.findContratoVigenteByEmpleadoId(eq(EMPLEADO_ID), any(LocalDate.class)))
                .thenReturn(Optional.of(contrato));

        assertThatThrownBy(() -> contratoService.actualizarContratoVigente(EMPLEADO_ID, request, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("fecha de fin");

        verify(contratoRepository, never()).findContratosSolapadosExceptoId(any(), any(), any(), any());
        verify(contratoRepository, never()).findContratosSolapadosExceptoIdSinFechaFin(any(), any(), any());
    }

    @Test
    void actualizaUnContratoHistoricoPorSuIdSinCambiarElEstadoDelEmpleado() {
        Contrato contrato = Contrato.builder()
                .id(18L)
                .empleado(Empleado.builder().id(EMPLEADO_ID).build())
                .fechaInicio(LocalDate.now().minusDays(90))
                .fechaFin(LocalDate.now().minusDays(30))
                .build();
        ActualizarContratoVigenteRequest request = requestVigente();
        request.setFechaInicio(LocalDate.now().minusDays(90));
        request.setFechaFin(LocalDate.now().minusDays(20));
        ContratoResponse response = new ContratoResponse();
        when(contratoRepository.findById(contrato.getId())).thenReturn(Optional.of(contrato));
        when(contratoRepository.findContratosSolapadosExceptoId(
                eq(EMPLEADO_ID), eq(contrato.getId()), eq(request.getFechaInicio()), eq(request.getFechaFin())))
                .thenReturn(List.of());
        when(contratoRepository.save(same(contrato))).thenReturn(contrato);
        when(mapper.toResponse(same(contrato))).thenReturn(response);

        ContratoResponse resultado = contratoService.actualizarContrato(contrato.getId(), request, null);

        assertThat(resultado).isSameAs(response);
        verify(mapper).updateContrato(same(request), same(contrato));
        verify(contratoRepository).save(same(contrato));
        verify(contratoRepository, never()).findContratoVigenteByEmpleadoId(any(), any());
    }

    @Test
    void rechazaEditarUnContratoHistoricoSinFechaDeFin() {
        Contrato contrato = Contrato.builder()
                .id(18L)
                .empleado(Empleado.builder().id(EMPLEADO_ID).build())
                .fechaInicio(LocalDate.now().minusDays(90))
                .fechaFin(LocalDate.now().minusDays(30))
                .build();
        ActualizarContratoVigenteRequest request = requestVigente();
        when(contratoRepository.findById(contrato.getId())).thenReturn(Optional.of(contrato));

        assertThatThrownBy(() -> contratoService.actualizarContrato(contrato.getId(), request, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("histórico");

        verify(contratoRepository, never()).findContratosSolapadosExceptoId(any(), any(), any(), any());
        verify(contratoRepository, never()).findContratosSolapadosExceptoIdSinFechaFin(any(), any(), any());
        verify(contratoRepository, never()).save(any());
    }

    @Test
    void alEditarUnContratoDeEmpleoActivoReenviaAAuthElPrimerInicioComoFechaDeIngreso() {
        Empleado empleado = Empleado.builder()
                .id(EMPLEADO_ID)
                .persona(Persona.builder().id(7L).nombres("Ana").apellidos("Diaz Soto")
                        .numeroDocumento("12345678").correoPersonal("ana@example.com").build())
                .estadoOperativo(EstadoOperativo.ACTIVO)
                .empresaContratista(EmpresaContratista.builder().id(3L).dominioUsuario("lybtel.pe").build())
                .build();
        Contrato contrato = Contrato.builder()
                .id(18L)
                .empleado(empleado)
                .fechaInicio(LocalDate.now().minusDays(90))
                .fechaFin(LocalDate.now().minusDays(30))
                .build();
        ActualizarContratoVigenteRequest request = requestVigente();
        request.setFechaInicio(LocalDate.now().minusDays(120));
        request.setFechaFin(LocalDate.now().minusDays(20));
        LocalDate primerInicio = LocalDate.now().minusDays(120);
        when(contratoRepository.findById(contrato.getId())).thenReturn(Optional.of(contrato));
        when(contratoRepository.findContratosSolapadosExceptoId(any(), any(), any(), any())).thenReturn(List.of());
        when(contratoRepository.save(same(contrato))).thenReturn(contrato);
        when(contratoRepository.findPrimerInicioContratoByEmpleadoId(EMPLEADO_ID)).thenReturn(Optional.of(primerInicio));

        contratoService.actualizarContrato(contrato.getId(), request, "Bearer token");

        ArgumentCaptor<RegistrarUsuarioRequest> captor = ArgumentCaptor.forClass(RegistrarUsuarioRequest.class);
        verify(authServiceClient).upsertUsuario(eq("Bearer token"), captor.capture());
        assertThat(captor.getValue().getFechaIngresoEmpleado()).isEqualTo(primerInicio);
        assertThat(captor.getValue().getEmpleadoId()).isEqualTo(EMPLEADO_ID);
        assertThat(captor.getValue().getDominioUsuario()).isEqualTo("lybtel.pe");
    }

    @Test
    void alEditarUnContratoDeEmpleoInactivoNoTocaAuth() {
        Contrato contrato = Contrato.builder()
                .id(18L)
                .empleado(Empleado.builder().id(EMPLEADO_ID).estadoOperativo(EstadoOperativo.INACTIVO).build())
                .fechaInicio(LocalDate.now().minusDays(90))
                .fechaFin(LocalDate.now().minusDays(30))
                .build();
        ActualizarContratoVigenteRequest request = requestVigente();
        request.setFechaInicio(LocalDate.now().minusDays(90));
        request.setFechaFin(LocalDate.now().minusDays(20));
        when(contratoRepository.findById(contrato.getId())).thenReturn(Optional.of(contrato));
        when(contratoRepository.findContratosSolapadosExceptoId(any(), any(), any(), any())).thenReturn(List.of());
        when(contratoRepository.save(same(contrato))).thenReturn(contrato);

        contratoService.actualizarContrato(contrato.getId(), request, "Bearer token");

        verify(authServiceClient, never()).upsertUsuario(any(), any());
    }

    private Contrato contratoVigente() {
        return Contrato.builder()
                .id(20L)
                .fechaInicio(LocalDate.now().minusDays(30))
                .build();
    }

    private ActualizarContratoVigenteRequest requestVigente() {
        return ActualizarContratoVigenteRequest.builder()
                .categoriaPersonal(CategoriaPersonal.ESTRUCTURAL)
                .regimen(Regimen.RECIBO_POR_HONORARIOS)
                .modalidad(Modalidad.FULL_TIME)
                .sueldoBase(new BigDecimal("1500.00"))
                .fechaInicio(LocalDate.now().minusDays(30))
                .build();
    }
}
