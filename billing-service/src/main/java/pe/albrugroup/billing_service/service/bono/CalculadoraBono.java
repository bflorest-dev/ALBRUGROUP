package pe.albrugroup.billing_service.service.bono;

import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;

/**
 * Logica de un bono, desacoplada. Cada bono implementa su propia calculadora: declara su tipo y, dado
 * el contexto del empleado y su config resuelta, devuelve el monto (0 si no lo gana). Agregar un bono
 * = un @Component que implemente esto + alta en el catalogo.
 */
public interface CalculadoraBono {

    TipoBono tipo();

    /** @param config config del bono para la modalidad del empleado; puede ser null si el bono no usa config. */
    BigDecimal calcular(ContextoBonoEmpleado ctx, ConfigBonoValor config);
}
