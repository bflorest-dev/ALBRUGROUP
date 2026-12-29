package pe.albrugroup.lead_service.entity.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;

import java.math.BigDecimal;

@Builder @Getter @Setter
@AllArgsConstructor @NoArgsConstructor
public class PlanPrecioPromocionalRequest {
    /** Opción existente a conservar; null = nueva. */
    private Long id;
    @NotNull @DecimalMin(value = "0.01", message = "El precio promocional debe ser mayor a 0")
    private BigDecimal precio;
    @NotNull @Positive(message = "Los meses de la promoción deben ser mayores a 0")
    private Integer meses;
}
