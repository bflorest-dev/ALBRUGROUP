package pe.albrugroup.billing_service.service.bono;

import org.springframework.stereotype.Component;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;

/**
 * Bono de liderazgo: NO es calculable por el sistema (depende de factores externos). El monto se indica
 * manualmente por empleado/periodo al calcular la planilla; esta calculadora solo refleja ese monto.
 */
@Component
public class CalculadoraLiderazgo implements CalculadoraBono {

    @Override
    public TipoBono tipo() {
        return TipoBono.LIDERAZGO;
    }

    @Override
    public BigDecimal calcular(ContextoBonoEmpleado ctx, ConfigBonoValor config) {
        return ctx.montoManualLiderazgo() == null ? BigDecimal.ZERO : ctx.montoManualLiderazgo();
    }
}
