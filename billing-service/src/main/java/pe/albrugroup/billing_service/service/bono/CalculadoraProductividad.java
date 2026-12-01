package pe.albrugroup.billing_service.service.bono;

import org.springframework.stereotype.Component;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;

/**
 * Bono de productividad: se paga si las ventas validas del mes alcanzan el minimo de la modalidad.
 * Monto y minimo salen de la config por modalidad.
 */
@Component
public class CalculadoraProductividad implements CalculadoraBono {

    @Override
    public TipoBono tipo() {
        return TipoBono.PRODUCTIVIDAD;
    }

    @Override
    public BigDecimal calcular(ContextoBonoEmpleado ctx, ConfigBonoValor config) {
        if (config == null || config.ventasMinimas() == null) {
            return BigDecimal.ZERO;
        }
        if (ctx.ventasValidas() < config.ventasMinimas()) {
            return BigDecimal.ZERO;
        }
        return config.monto();
    }
}
