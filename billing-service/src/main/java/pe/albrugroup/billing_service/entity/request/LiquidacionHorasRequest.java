package pe.albrugroup.billing_service.entity.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import pe.albrugroup.billing_service.entity.enums.BaseHoras;

public record LiquidacionHorasRequest(
        @NotNull Long idEmpleado,
        @NotNull @Min(2000) Integer anio,
        @NotNull @Min(1) @Max(12) Integer mes,
        @NotNull BaseHoras baseHoras
) {
}
