package pe.albrugroup.billing_service.service.bono;

import org.springframework.stereotype.Component;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;

/**
 * Bono de movilidad: se paga solo si NO tuvo ninguna tardanza en el mes (tardanza = ingreso >= 5 min,
 * CON tolerancia; un retraso sub-5-min NO descalifica, a diferencia de puntualidad). No exige horas
 * objetivo. Monto por modalidad (PART/SEMI 50, FULL/SUPER 100).
 */
@Component
public class CalculadoraMovilidad implements CalculadoraBono {

    @Override
    public TipoBono tipo() {
        return TipoBono.MOVILIDAD;
    }

    @Override
    public BigDecimal calcular(ContextoBonoEmpleado ctx, ConfigBonoValor config) {
        if (config == null) {
            return BigDecimal.ZERO;
        }
        if (ctx.tardanzas() > 0) {
            return BigDecimal.ZERO;
        }
        return config.monto();
    }
}
