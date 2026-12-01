package pe.albrugroup.billing_service.service.bono;

import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;

/** Resultado del calculo de un bono para un empleado en un periodo. */
public record BonoCalculado(TipoBono tipo, BigDecimal monto) {
}
