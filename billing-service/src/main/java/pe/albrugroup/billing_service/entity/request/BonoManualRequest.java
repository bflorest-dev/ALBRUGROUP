package pe.albrugroup.billing_service.entity.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;

/** Monto manual de un bono no calculable (p.ej. LIDERAZGO) para un empleado/periodo. Upsert por (empleado, periodo, tipo). */
public record BonoManualRequest(
        @NotNull Long idEmpleado,
        @NotNull @Min(2000) Integer anio,
        @NotNull @Min(1) @Max(12) Integer mes,
        @NotNull TipoBono tipoBono,
        @NotNull @DecimalMin(value = "0.00") BigDecimal monto
) {
}
