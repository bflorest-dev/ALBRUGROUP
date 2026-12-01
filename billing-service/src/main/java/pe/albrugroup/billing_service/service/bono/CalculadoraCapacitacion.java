package pe.albrugroup.billing_service.service.bono;

import org.springframework.stereotype.Component;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;

/**
 * Bono de capacitacion: se paga una vez, cuando el primer contrato del empleado cae dentro del mes.
 * Monto unico (config con modalidad null).
 */
@Component
public class CalculadoraCapacitacion implements CalculadoraBono {

    @Override
    public TipoBono tipo() {
        return TipoBono.CAPACITACION;
    }

    @Override
    public BigDecimal calcular(ContextoBonoEmpleado ctx, ConfigBonoValor config) {
        if (config == null || !ctx.primerContratoEnMes()) {
            return BigDecimal.ZERO;
        }
        return config.monto();
    }
}
