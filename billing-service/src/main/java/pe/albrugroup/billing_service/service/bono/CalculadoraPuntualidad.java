package pe.albrugroup.billing_service.service.bono;

import org.springframework.stereotype.Component;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;

/**
 * Bono de puntualidad: dos condiciones obligatorias.
 * 1) Cero ingresos tarde en el mes, SIN tolerancia (cualquier minuto > 0 descalifica).
 * 2) Cumplio sus horas objetivo del mes.
 * El monto sale de la config por modalidad.
 */
@Component
public class CalculadoraPuntualidad implements CalculadoraBono {

    @Override
    public TipoBono tipo() {
        return TipoBono.PUNTUALIDAD;
    }

    @Override
    public BigDecimal calcular(ContextoBonoEmpleado ctx, ConfigBonoValor config) {
        if (config == null) {
            return BigDecimal.ZERO;
        }
        if (ctx.ingresosTarde() > 0 || ctx.minutosJornada() < ctx.minutosObjetivo()) {
            return BigDecimal.ZERO;
        }
        return config.monto();
    }
}
