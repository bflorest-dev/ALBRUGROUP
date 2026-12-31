package pe.albrugroup.billing_service.entity.enums;

/**
 * Interruptor de cada concepto de liquidacion de horas en la matriz (rework 70).
 * DESACTIVADO: no se calcula (0). INFORMATIVO: se calcula y se muestra, no entra al neto.
 * APLICADO: entra a bonificaciones / descuentos y al neto.
 */
public enum ModoLiquidacionHoras {
    DESACTIVADO,
    INFORMATIVO,
    APLICADO
}
