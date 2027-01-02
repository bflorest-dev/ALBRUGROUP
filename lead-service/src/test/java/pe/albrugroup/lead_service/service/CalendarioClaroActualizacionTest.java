package pe.albrugroup.lead_service.service;

import org.junit.jupiter.api.Test;
import pe.albrugroup.lead_service.entity.*;
import pe.albrugroup.lead_service.entity.enums.*;
import pe.albrugroup.lead_service.entity.request.CerrarPeriodoFacturacionRequest;
import pe.albrugroup.lead_service.entity.request.CorregirCorteFacturacionRequest;
import pe.albrugroup.lead_service.entity.request.PeriodoFacturacionFacturaRequest;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.repository.*;
import pe.albrugroup.lead_service.service.facturacion.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CalendarioClaroActualizacionTest {
    private final CalendarioFacturacionPostventaRepository calendarios=mock(CalendarioFacturacionPostventaRepository.class);
    private final PeriodoFacturacionPostventaRepository periodos=mock(PeriodoFacturacionPostventaRepository.class);
    private final PagoPostventaRepository pagos=mock(PagoPostventaRepository.class);
    private final CalculadoraFacturacionPostventaResolver resolver=new CalculadoraFacturacionPostventaResolver(List.of(new CalculadoraFacturacionClaro()));
    private final PostventaAsesorProveedorService scope=mock(PostventaAsesorProveedorService.class);
    private final Lead lead=Lead.builder().id(71L).etapa(Etapa.POSTVENTA).estadoClientePostventa(EstadoClientePostventa.ACTIVO)
            .proveedor(Proveedor.builder().tipoReglaFacturacion(TipoReglaFacturacion.CLARO).nombre("CLARO").build()).build();

    @Test
    void corregirInstalacionRecalculaEstimadosYConservaExcepcionManualMontosYCierre() {
        var calendario=new CalculadoraFacturacionClaro().crearCalendario(lead,LocalDate.of(2026,11,14));
        var periodo=new CalculadoraFacturacionClaro().crearPeriodo(calendario,1);
        periodo.setFechaVencimientoConfirmado(LocalDate.of(2026,12,10));
        periodo.setMontoFacturado(new BigDecimal("120.00"));
        periodo.setEstado(EstadoPeriodoFacturacionPostventa.CERRADO_PAGO_CLIENTE);
        when(calendarios.findByLeadId(71L)).thenReturn(Optional.of(calendario));
        when(periodos.findByLeadIdOrderByNumeroPeriodoAsc(71L)).thenReturn(List.of(periodo));
        var service=new CalendarioFacturacionPostventaService(calendarios,periodos,mock(EncuestaPostventaRepository.class),resolver);
        service.sincronizarFechaInstalacionExistente(lead,LocalDate.of(2026,11,16));
        assertThat(calendario.getDiaCorte()).isEqualTo(18);
        assertThat(lead.getDiaCorteFacturacion()).isEqualTo(18);
        assertThat(periodo.getFechaVencimientoEstimado()).isEqualTo(LocalDate.of(2026,12,5));
        assertThat(periodo.getFechaVencimientoConfirmado()).isEqualTo(LocalDate.of(2026,12,10));
        assertThat(periodo.getMontoFacturado()).isEqualByComparingTo("120.00");
        assertThat(periodo.getEstado()).isEqualTo(EstadoPeriodoFacturacionPostventa.CERRADO_PAGO_CLIENTE);
    }

    @Test
    void cerrarPagoGeneraElSiguienteReciboConMatrizYPermiteVencimientoManual() {
        var calendario=new CalculadoraFacturacionClaro().crearCalendario(lead,LocalDate.of(2026,11,14));
        calendario.setId(1L);
        calendario.setMesesPermanenciaSnapshot(6);
        var periodo=new CalculadoraFacturacionClaro().crearPeriodo(calendario,1);
        periodo.setId(1L);
        when(periodos.findById(1L)).thenReturn(Optional.of(periodo));
        when(periodos.save(any())).thenAnswer(i->i.getArgument(0));
        when(pagos.findTopByPeriodoFacturacionPostventaIdAndEstadoInOrderByFechaPagoDescCreatedAtDesc(eq(1L),anySet()))
                .thenReturn(Optional.of(PagoPostventa.builder().estado(EstadoPagoPostventa.PAGADO_CLIENTE).build()));
        when(periodos.findByCalendarioFacturacionPostventaIdAndNumeroPeriodo(1L,2)).thenReturn(Optional.empty());
        var service=facturacion();
        var manual=new PeriodoFacturacionFacturaRequest();
        manual.setFechaVencimientoConfirmado(LocalDate.of(2026,12,10));
        assertThat(service.confirmarFactura(1L,manual).getFechaVencimientoConfirmado()).isEqualTo(LocalDate.of(2026,12,10));
        var request=new CerrarPeriodoFacturacionRequest();
        request.setEstado(EstadoPeriodoFacturacionPostventa.CERRADO_PAGO_CLIENTE);
        service.cerrarPeriodo(1L,request);
        verify(periodos).save(argThat(p->p.getNumeroPeriodo()==2
                && p.getFechaEmisionEstimada().equals(LocalDate.of(2026,12,16))
                && p.getFechaVencimientoEstimado().equals(LocalDate.of(2027,1,4))
                && p.getFechaVencimientoConfirmado()==null));
    }

    @Test
    void corteHeredadoNoPermiteMutarCicloClaro() {
        var calendario=new CalculadoraFacturacionClaro().crearCalendario(lead,LocalDate.of(2026,11,14));
        when(calendarios.findWithLeadByLeadId(71L)).thenReturn(Optional.of(calendario));
        var request=new CorregirCorteFacturacionRequest();
        request.setMesCorteBase(LocalDate.of(2026,12,1));request.setNumeroCorteBase(2);
        assertThatThrownBy(()->facturacion().cambiarCorteLead(71L,request)).isInstanceOf(BadRequestException.class);
        verify(calendarios,never()).save(any());
    }

    private FacturacionPostventaService facturacion() {
        return new FacturacionPostventaService(calendarios,periodos,pagos,resolver,scope,
                mock(LeadSeguimientoService.class),mock(LeadEtapaResumenService.class));
    }
}
