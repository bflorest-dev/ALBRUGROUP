package pe.albrugroup.lead_service.service.facturacion;

import org.springframework.stereotype.Component;
import pe.albrugroup.lead_service.entity.CalendarioFacturacionPostventa;
import pe.albrugroup.lead_service.entity.Lead;
import pe.albrugroup.lead_service.entity.PeriodoFacturacionPostventa;
import pe.albrugroup.lead_service.entity.enums.BloqueFacturacion;
import pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa;
import pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion;

import static pe.albrugroup.lead_service.service.facturacion.CalculadoraFacturacionPostventaResolver.resolverNombreProveedor;

import java.time.LocalDate;

@Component
public class CalculadoraFacturacionClaro implements CalculadoraFacturacionPostventa {


    @Override
    public boolean soporta(TipoReglaFacturacion tipoRegla) {
        return tipoRegla == TipoReglaFacturacion.CLARO;
    }

    @Override
    public CalendarioFacturacionPostventa crearCalendario(Lead lead, LocalDate fechaInstalacion) {
        var regla = MatrizCiclosClaro.desdeInstalacion(fechaInstalacion);

        return CalendarioFacturacionPostventa.builder()
                .lead(lead)
                .fechaInstalacion(fechaInstalacion)
                .proveedorSnapshot(resolverNombreProveedor(lead))
                .planSnapshot(lead.getNombrePlanSnapshot())
                .mesesPermanenciaSnapshot(lead.getMesesPermanenciaSnapshot())
                .montoPlanSnapshot(lead.getPrecioFinal())
                .tipoReglaProveedor(TipoReglaFacturacion.CLARO)
                .diaCorte(regla.ciclo())
                .diaEmisionEstimado(regla.ciclo())
                .diaVencimiento(regla.diaPago())
                .mesCorteBase(fechaInstalacion.withDayOfMonth(1))
                .numeroCorteBase(fechaInstalacion.getDayOfMonth() >= 12 ? 2 : 1)
                .bloqueFacturacion(fechaInstalacion.getDayOfMonth() >= 12
                        ? BloqueFacturacion.MES_SIGUIENTE : BloqueFacturacion.MISMO_MES)
                .requiereProrrateoInicial(true)
                .activo(true)
                .build();
    }

    @Override
    public PeriodoFacturacionPostventa crearPeriodo(CalendarioFacturacionPostventa calendario, int numeroPeriodo) {
        LocalDate emision = MatrizCiclosClaro.emision(calendario.getFechaInstalacion(), numeroPeriodo);
        LocalDate vencimiento = MatrizCiclosClaro.vencimiento(calendario.getFechaInstalacion(), numeroPeriodo);

        return PeriodoFacturacionPostventa.builder()
                .calendarioFacturacionPostventa(calendario)
                .lead(calendario.getLead())
                .numeroPeriodo(numeroPeriodo)
                .fechaInicioPeriodo(calendario.getFechaInstalacion().plusMonths(numeroPeriodo - 1L))
                .fechaFinPeriodo(vencimiento)
                .fechaCorteEstimada(emision)
                .fechaEmisionEstimada(emision)
                .fechaVencimientoEstimado(vencimiento)
                .montoEsperado(calendario.getMontoPlanSnapshot())
                .estado(EstadoPeriodoFacturacionPostventa.ABIERTO)
                .build();
    }

}
