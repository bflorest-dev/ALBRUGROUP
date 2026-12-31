package pe.albrugroup.billing_service.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import pe.albrugroup.billing_service.entity.LiquidacionHorasEmpleado;
import pe.albrugroup.billing_service.entity.MatrizCalculoPlanilla;
import pe.albrugroup.billing_service.entity.MatrizModalidadPlanilla;
import pe.albrugroup.billing_service.entity.MatrizTardanzaPlanilla;
import pe.albrugroup.billing_service.entity.PlanillaGeneral;
import pe.albrugroup.billing_service.entity.enums.BaseHoras;
import pe.albrugroup.billing_service.entity.enums.Concepto;
import pe.albrugroup.billing_service.entity.enums.Estado;
import pe.albrugroup.billing_service.entity.enums.ModalidadTrabajo;
import pe.albrugroup.billing_service.entity.enums.ModoLiquidacionHoras;
import pe.albrugroup.billing_service.entity.enums.TipoPlanilla;
import pe.albrugroup.billing_service.entity.request.LiquidacionHorasRequest;
import pe.albrugroup.billing_service.entity.response.PlanillaEmpleadoResponse;
import pe.albrugroup.billing_service.exception.BillingException;
import pe.albrugroup.billing_service.integration.LeadPlanillaClient;
import pe.albrugroup.billing_service.integration.RrhhPlanillaClient;
import pe.albrugroup.billing_service.integration.SchedulePlanillaClient;
import pe.albrugroup.billing_service.repository.AdelantoSueldoRepository;
import pe.albrugroup.billing_service.repository.BonoAdicionalEmpleadoRepository;
import pe.albrugroup.billing_service.repository.BonoManualEmpleadoRepository;
import pe.albrugroup.billing_service.repository.LiquidacionHorasEmpleadoRepository;
import pe.albrugroup.billing_service.repository.PlanillaGeneralRepository;
import pe.albrugroup.billing_service.service.bono.BonoCalculoService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Rework 70: liquidacion de horas del mes (bonificacion HORAS_ADICIONALES / descuento DESCUENTO_DEFICIT_HORAS).
 * Escenario base: FULLTIME, sueldo 3100 en dic-2026 (31 dias) => valor diario 100.00, valor hora 12.50.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LiquidacionHorasPlanillaTest {

    private static final long EMPRESA = 2L;
    private static final long EMPLEADO = 10L;
    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate D2 = LocalDate.of(2026, 12, 2);
    private static final LocalDate FERIADO = LocalDate.of(2026, 12, 8);
    private static final LocalDate PERMISO = LocalDate.of(2026, 12, 24);

    @Mock private PlanillaGeneralRepository planillaGeneralRepository;
    @Mock private AdelantoSueldoRepository adelantoSueldoRepository;
    @Mock private BonoAdicionalEmpleadoRepository bonoAdicionalEmpleadoRepository;
    @Mock private RrhhPlanillaClient rrhhClient;
    @Mock private SchedulePlanillaClient scheduleClient;
    @Mock private LeadPlanillaClient leadClient;
    @Mock private MatrizPlanillaService matrizPlanillaService;
    @Mock private BonoCalculoService bonoCalculoService;
    @Mock private BonoManualEmpleadoRepository bonoManualEmpleadoRepository;
    @Mock private LiquidacionHorasEmpleadoRepository liquidacionHorasRepository;

    private PlanillaService planillaService;
    private MatrizCalculoPlanilla matriz;

    @BeforeEach
    void setUp() {
        planillaService = new PlanillaService(planillaGeneralRepository, adelantoSueldoRepository,
                bonoAdicionalEmpleadoRepository, rrhhClient, scheduleClient, leadClient, new PlanillaPolicyService(),
                matrizPlanillaService, bonoCalculoService, bonoManualEmpleadoRepository, liquidacionHorasRepository);
        matriz = matriz(ModoLiquidacionHoras.APLICADO, ModoLiquidacionHoras.APLICADO);
        when(matrizPlanillaService.obtenerActiva()).thenAnswer(i -> matriz);
        when(planillaGeneralRepository.findByAnioAndMesAndTipoPlanillaAndIdEmpresaContratista(
                2026, 12, TipoPlanilla.REGULAR, EMPRESA)).thenReturn(Optional.empty());
        when(planillaGeneralRepository.save(any(PlanillaGeneral.class))).thenAnswer(i -> i.getArgument(0));
        when(bonoCalculoService.calcular(any(), any())).thenReturn(List.of());
        empleado("OPERATIVO");
    }

    // ---------------------------------------------------------------- reglas

    @Test
    void feriadoTrabajadoSinCompensarPagaUnValorDiario() {
        incidencias(dia(D1, false, 480, 480, 480), dia(FERIADO, false, 0, 480, 480));

        PlanillaEmpleadoResponse fila = calcular();

        assertThat(fila.minutosBalanceHoras()).isEqualTo(480);
        assertThat(fila.valorHora()).isEqualByComparingTo("12.50");
        assertThat(fila.pagoHorasAdicionales()).isEqualByComparingTo("100.00");
        assertThat(fila.descuentoDeficitHoras()).isEqualByComparingTo("0.00");
        assertThat(fila.remuneracionNeta()).isEqualByComparingTo("3200.00");
        assertThat(conceptos(fila)).contains(Concepto.HORAS_ADICIONALES).doesNotContain(Concepto.DESCUENTO_DEFICIT_HORAS);
    }

    @Test
    void feriadoCompensadoConPermisoDaBalanceCero() {
        incidencias(dia(FERIADO, false, 0, 480, 480), dia(PERMISO, false, 480, 0, 0));

        PlanillaEmpleadoResponse fila = calcular();

        assertThat(fila.minutosBalanceHoras()).isZero();
        assertThat(fila.pagoHorasAdicionales()).isEqualByComparingTo("0.00");
        assertThat(fila.descuentoDeficitHoras()).isEqualByComparingTo("0.00");
        assertThat(fila.remuneracionNeta()).isEqualByComparingTo("3100.00");
    }

    @Test
    void turnoParcialEnFeriadoPagaProporcional() {
        incidencias(dia(D1, false, 480, 480, 480), dia(FERIADO, false, 0, 240, 240));

        assertThat(calcular().pagoHorasAdicionales()).isEqualByComparingTo("50.00");
    }

    @Test
    void laFaltaNoEntraAlDeficit() {
        incidencias(dia(D1, false, 480, 480, 480), dia(D2, true, 480, 0, 0));

        PlanillaEmpleadoResponse fila = calcular();

        assertThat(fila.faltasInjustificadas()).isEqualTo(1);
        assertThat(fila.descuentoFaltas()).isEqualByComparingTo("100.00");
        assertThat(fila.minutosBalanceHoras()).isZero();
        assertThat(fila.descuentoDeficitHoras()).isEqualByComparingTo("0.00");
        // El objetivo guardado ya viene neto de los dias de falta.
        assertThat(fila.minutosObjetivoMes()).isEqualTo(480);
    }

    @Test
    void retrasoYSalidaTempranaCuentanParaElDeficit() {
        incidencias(dia(D1, false, 480, 470, 450));

        PlanillaEmpleadoResponse fila = calcular();

        // OPERATIVO -> base OPERACIONAL: 450 - 480 = -30 min = 0.5 h x 12.50.
        assertThat(fila.baseHoras()).isEqualTo(BaseHoras.OPERACIONAL);
        assertThat(fila.minutosBalanceHoras()).isEqualTo(-30);
        assertThat(fila.descuentoDeficitHoras()).isEqualByComparingTo("6.25");
        assertThat(fila.remuneracionNeta()).isEqualByComparingTo("3093.75");
        assertThat(conceptos(fila)).contains(Concepto.DESCUENTO_DEFICIT_HORAS);
    }

    // ---------------------------------------------------------------- base de horas

    @Test
    void eleccionEstructuralSobreUnOperativoUsaMarcacionales() {
        incidencias(dia(D1, false, 480, 470, 450));
        eleccion(BaseHoras.ESTRUCTURAL);

        PlanillaEmpleadoResponse fila = calcular();

        assertThat(fila.baseHoras()).isEqualTo(BaseHoras.ESTRUCTURAL);
        assertThat(fila.baseHorasManual()).isTrue();
        assertThat(fila.minutosBalanceHoras()).isEqualTo(-10);
        assertThat(fila.minutosCumplidosMarcacional()).isEqualTo(470);
        assertThat(fila.minutosCumplidosOperativo()).isEqualTo(450);
    }

    @Test
    void eleccionNingunoNoLiquida() {
        incidencias(dia(D1, false, 480, 470, 450));
        eleccion(BaseHoras.NINGUNO);

        PlanillaEmpleadoResponse fila = calcular();

        assertThat(fila.minutosBalanceHoras()).isZero();
        assertThat(fila.descuentoDeficitHoras()).isEqualByComparingTo("0.00");
        assertThat(fila.remuneracionNeta()).isEqualByComparingTo("3100.00");
    }

    @Test
    void sinEleccionSeUsaElDefaultDeLaCategoria() {
        incidencias(dia(D1, false, 480, 470, 450));

        empleado("ESTRUCTURAL");
        assertThat(calcular().baseHoras()).isEqualTo(BaseHoras.ESTRUCTURAL);

        empleado("MANTENIMIENTO");
        PlanillaEmpleadoResponse mantenimiento = calcular();
        assertThat(mantenimiento.baseHoras()).isEqualTo(BaseHoras.NINGUNO);
        assertThat(mantenimiento.baseHorasManual()).isFalse();
        assertThat(mantenimiento.descuentoDeficitHoras()).isEqualByComparingTo("0.00");
    }

    // ---------------------------------------------------------------- interruptores

    @Test
    void desactivadoDejaLaPlanillaIgualQueAntes() {
        matriz = matriz(ModoLiquidacionHoras.DESACTIVADO, ModoLiquidacionHoras.DESACTIVADO);
        incidencias(dia(D1, false, 480, 480, 480), dia(FERIADO, false, 0, 480, 480));

        PlanillaEmpleadoResponse fila = calcular();

        assertThat(fila.pagoHorasAdicionales()).isEqualByComparingTo("0.00");
        assertThat(fila.totalBonificaciones()).isEqualByComparingTo("0.00");
        assertThat(fila.remuneracionNeta()).isEqualByComparingTo("3100.00");
        assertThat(conceptos(fila)).doesNotContain(Concepto.HORAS_ADICIONALES, Concepto.DESCUENTO_DEFICIT_HORAS);
    }

    @Test
    void informativoMuestraLaLineaPeroNoAlteraElNeto() {
        matriz = matriz(ModoLiquidacionHoras.INFORMATIVO, ModoLiquidacionHoras.INFORMATIVO);
        incidencias(dia(D1, false, 480, 480, 480), dia(FERIADO, false, 0, 480, 480));

        PlanillaEmpleadoResponse fila = calcular();

        assertThat(fila.pagoHorasAdicionales()).isEqualByComparingTo("100.00");
        assertThat(fila.totalBonificaciones()).isEqualByComparingTo("0.00");
        assertThat(fila.remuneracionNeta()).isEqualByComparingTo("3100.00");
        assertThat(conceptos(fila)).contains(Concepto.HORAS_ADICIONALES);
    }

    @Test
    void elegirBaseEnPlanillaAprobadaSeRechaza() {
        PlanillaGeneral aprobada = PlanillaGeneral.builder().id(1L).anio(2026).mes(12)
                .tipoPlanilla(TipoPlanilla.REGULAR).estado(Estado.APROBADO).empleados(new ArrayList<>()).build();
        when(planillaGeneralRepository.findPlanillaDelEmpleado(2026, 12, TipoPlanilla.REGULAR, EMPLEADO))
                .thenReturn(Optional.of(aprobada));

        assertThatThrownBy(() -> planillaService.elegirBaseHoras(
                new LiquidacionHorasRequest(EMPLEADO, 2026, 12, BaseHoras.ESTRUCTURAL)))
                .isInstanceOf(BillingException.class)
                .extracting(e -> ((BillingException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    // ---------------------------------------------------------------- helpers

    private PlanillaEmpleadoResponse calcular() {
        return planillaService.calcular(2026, 12, EMPRESA, true).empleados().get(0);
    }

    private List<Concepto> conceptos(PlanillaEmpleadoResponse fila) {
        return fila.detalles().stream().map(d -> d.concepto()).toList();
    }

    private void empleado(String categoria) {
        var contrato = new RrhhPlanillaClient.ContratoPlanillaDto(
                1L, "FULLTIME", categoria, new BigDecimal("3100.00"), LocalDate.of(2026, 1, 1), null);
        when(rrhhClient.obtenerEmpleadosConContratos(2026, 12, EMPRESA)).thenReturn(List.of(
                new RrhhPlanillaClient.EmpleadoPlanillaDto(EMPLEADO, "N", "A", "DNI", "1",
                        LocalDate.of(2026, 1, 1), EMPRESA, "RUNA", List.of(contrato))));
    }

    private void incidencias(SchedulePlanillaClient.IncidenciaDiaDto... dias) {
        when(scheduleClient.obtenerIncidencias(eq(2026), eq(12), anyList())).thenReturn(List.of(
                new SchedulePlanillaClient.EmpleadoIncidenciasDto(EMPLEADO, List.of(dias), List.of())));
    }

    private void eleccion(BaseHoras base) {
        when(liquidacionHorasRepository.findByAnioAndMes(anyInt(), anyInt())).thenReturn(List.of(
                LiquidacionHorasEmpleado.builder().idEmpleado(EMPLEADO).anio(2026).mes(12).baseHoras(base).build()));
    }

    private static SchedulePlanillaClient.IncidenciaDiaDto dia(LocalDate fecha, boolean falta, int objetivo,
                                                              int marcacionales, int operativos) {
        return new SchedulePlanillaClient.IncidenciaDiaDto(fecha, falta, false, false, 0, 0, 0, 0,
                objetivo, marcacionales, operativos, objetivo > 0);
    }

    private static MatrizCalculoPlanilla matriz(ModoLiquidacionHoras adicional, ModoLiquidacionHoras deficit) {
        MatrizCalculoPlanilla matriz = MatrizCalculoPlanilla.builder()
                .bonoCapacitacion(PlanillaPolicyService.money("0.00"))
                .modoHorasAdicionales(adicional)
                .modoDeficitHoras(deficit)
                .build();
        for (ModalidadTrabajo modalidad : ModalidadTrabajo.values()) {
            int horas = switch (modalidad) {
                case PARTTIME -> 4;
                case SEMIFULLTIME -> 6;
                case FULLTIME -> 8;
                case SUPERFULLTIME -> 10;
            };
            matriz.getModalidades().add(MatrizModalidadPlanilla.builder()
                    .matrizCalculo(matriz).modalidad(modalidad).horasDia(horas)
                    .bonoPuntualidad(PlanillaPolicyService.money("0.00"))
                    .ventasMinimasProductividad(0)
                    .bonoProductividad(PlanillaPolicyService.money("0.00"))
                    .build());
        }
        matriz.getTardanzas().add(MatrizTardanzaPlanilla.builder().matrizCalculo(matriz)
                .minutosDesde(5).minutosHasta(9).montoDescuento(PlanillaPolicyService.money("5.00")).build());
        return matriz;
    }
}
