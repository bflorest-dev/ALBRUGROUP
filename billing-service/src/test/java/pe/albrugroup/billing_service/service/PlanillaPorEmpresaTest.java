package pe.albrugroup.billing_service.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import pe.albrugroup.billing_service.entity.MatrizCalculoPlanilla;
import pe.albrugroup.billing_service.entity.PlanillaEmpleado;
import pe.albrugroup.billing_service.entity.PlanillaGeneral;
import pe.albrugroup.billing_service.entity.enums.Estado;
import pe.albrugroup.billing_service.entity.enums.TipoPlanilla;
import pe.albrugroup.billing_service.entity.request.AdelantoSueldoRequest;
import pe.albrugroup.billing_service.entity.request.PagoRequest;
import pe.albrugroup.billing_service.exception.BillingException;
import pe.albrugroup.billing_service.integration.LeadPlanillaClient;
import pe.albrugroup.billing_service.integration.RrhhPlanillaClient;
import pe.albrugroup.billing_service.integration.SchedulePlanillaClient;
import pe.albrugroup.billing_service.repository.AdelantoSueldoRepository;
import pe.albrugroup.billing_service.repository.BonoAdicionalEmpleadoRepository;
import pe.albrugroup.billing_service.repository.BonoManualEmpleadoRepository;
import pe.albrugroup.billing_service.repository.PagoEmpleadoRepository;
import pe.albrugroup.billing_service.repository.PlanillaGeneralRepository;
import pe.albrugroup.billing_service.service.bono.BonoCalculoService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Una planilla por empresa contratista (reworks/62). */
@ExtendWith(MockitoExtension.class)
class PlanillaPorEmpresaTest {

    private static final long RUNA = 2L;
    private static final long LYBTEL = 3L;

    @Mock private PlanillaGeneralRepository planillaGeneralRepository;
    @Mock private AdelantoSueldoRepository adelantoSueldoRepository;
    @Mock private BonoAdicionalEmpleadoRepository bonoAdicionalEmpleadoRepository;
    @Mock private RrhhPlanillaClient rrhhClient;
    @Mock private SchedulePlanillaClient scheduleClient;
    @Mock private LeadPlanillaClient leadClient;
    @Mock private PlanillaPolicyService policy;
    @Mock private MatrizPlanillaService matrizPlanillaService;
    @Mock private BonoCalculoService bonoCalculoService;
    @Mock private BonoManualEmpleadoRepository bonoManualEmpleadoRepository;
    @Mock private PagoEmpleadoRepository pagoRepository;
    @Mock private pe.albrugroup.billing_service.repository.LiquidacionHorasEmpleadoRepository liquidacionHorasRepository;

    @InjectMocks private PlanillaService planillaService;

    private static RrhhPlanillaClient.EmpleadoPlanillaDto empleo(long id, long idEmpresa, String empresa) {
        return new RrhhPlanillaClient.EmpleadoPlanillaDto(
                id, "N", "A", "DNI", "1", null, idEmpresa, empresa, List.of());
    }

    private static PlanillaGeneral planilla(long id, long idEmpresa, Estado estado, long... empleos) {
        PlanillaGeneral planilla = PlanillaGeneral.builder()
                .id(id).anio(2026).mes(11).tipoPlanilla(TipoPlanilla.REGULAR)
                .idEmpresaContratista(idEmpresa).estado(estado)
                .empleados(new ArrayList<>()).build();
        for (long empleo : empleos) {
            planilla.getEmpleados().add(PlanillaEmpleado.builder()
                    .idEmpleado(empleo).planillaGeneral(planilla)
                    .remuneracionNeta(new BigDecimal("100.00")).build());
        }
        return planilla;
    }

    @Test
    void calcularExigeLaEmpresa() {
        assertThatThrownBy(() -> planillaService.calcular(2026, 11, null, true))
                .isInstanceOf(BillingException.class)
                .extracting(e -> ((BillingException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(rrhhClient, never()).obtenerEmpleadosConContratos(any(), any(), any());
    }

    @Test
    void calcularPideARrhhSoloLaEmpresaYDescartaEmpleosDeOtra() {
        when(matrizPlanillaService.obtenerActiva()).thenReturn(new MatrizCalculoPlanilla());
        when(planillaGeneralRepository.findByAnioAndMesAndTipoPlanillaAndIdEmpresaContratista(
                2026, 11, TipoPlanilla.REGULAR, LYBTEL)).thenReturn(Optional.empty());
        // rrhh devolvio por error un empleo de RUNA: no debe entrar a la planilla de LYBTEL.
        when(rrhhClient.obtenerEmpleadosConContratos(2026, 11, LYBTEL))
                .thenReturn(List.of(empleo(10L, RUNA, "RUNA")));
        when(planillaGeneralRepository.save(any(PlanillaGeneral.class))).thenAnswer(i -> i.getArgument(0));

        var response = planillaService.calcular(2026, 11, LYBTEL, true);

        assertThat(response.idEmpresaContratista()).isEqualTo(LYBTEL);
        assertThat(response.cantidadEmpleados()).isZero();
        assertThat(response.empleados()).isEmpty();
    }

    @Test
    void recalcularSoloBorraLaPlanillaDeEsaEmpresa() {
        PlanillaGeneral aprobadaRuna = planilla(1L, RUNA, Estado.APROBADO, 10L);
        when(matrizPlanillaService.obtenerActiva()).thenReturn(new MatrizCalculoPlanilla());
        when(planillaGeneralRepository.findByAnioAndMesAndTipoPlanillaAndIdEmpresaContratista(
                2026, 11, TipoPlanilla.REGULAR, RUNA)).thenReturn(Optional.of(aprobadaRuna));

        assertThatThrownBy(() -> planillaService.calcular(2026, 11, RUNA, true))
                .isInstanceOf(BillingException.class)
                .extracting(e -> ((BillingException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        verify(planillaGeneralRepository, never()).delete(any());
    }

    @Test
    void elAjusteUsaLaPlanillaDeLaEmpresaDelEmpleado() {
        // El empleo 20 esta en la planilla aprobada de LYBTEL; que la de RUNA siga en revision no importa.
        when(planillaGeneralRepository.findPlanillaDelEmpleado(2026, 11, TipoPlanilla.REGULAR, 20L))
                .thenReturn(Optional.of(planilla(2L, LYBTEL, Estado.APROBADO, 20L)));

        assertThatThrownBy(() -> planillaService.registrarAdelanto(
                new AdelantoSueldoRequest(20L, 2026, 11, new BigDecimal("50.00"), "adelanto")))
                .isInstanceOf(BillingException.class)
                .extracting(e -> ((BillingException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void elPagoSeRegistraEnLaPlanillaDeLaEmpresaDelEmpleado() {
        PagoService pagoService = new PagoService(pagoRepository, planillaGeneralRepository);
        PlanillaGeneral lybtel = planilla(2L, LYBTEL, Estado.APROBADO, 20L);
        when(planillaGeneralRepository.findPlanillaDelEmpleado(2026, 11, TipoPlanilla.REGULAR, 20L))
                .thenReturn(Optional.of(lybtel));
        when(pagoRepository.findByIdEmpleadoAndAnioAndMes(20L, 2026, 11)).thenReturn(Optional.empty());
        when(pagoRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(pagoRepository.findByAnioAndMes(2026, 11)).thenAnswer(i -> List.of(
                pe.albrugroup.billing_service.entity.PagoEmpleado.builder().idEmpleado(20L).anio(2026).mes(11).build()));

        var pago = pagoService.registrarPago(new PagoRequest(20L, 2026, 11, null, null));

        assertThat(pago.montoCalculado()).isEqualByComparingTo("100.00");
        // Unico empleo de la planilla de LYBTEL pagado -> esa planilla queda PAGADO.
        assertThat(lybtel.getEstado()).isEqualTo(Estado.PAGADO);
    }
}
