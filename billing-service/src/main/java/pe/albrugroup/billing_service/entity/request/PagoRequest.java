package pe.albrugroup.billing_service.entity.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Registro de pago de un empleado. {@code montoReal} es opcional: si viene null, se paga el monto
 * calculado por el sistema (la remuneracion neta).
 */
public record PagoRequest(
        @NotNull Long idEmpleado,
        @NotNull @Min(2000) Integer anio,
        @NotNull @Min(1) @Max(12) Integer mes,
        @DecimalMin(value = "0.00") BigDecimal montoReal,
        @Size(max = 255) String comentario
) {
}
