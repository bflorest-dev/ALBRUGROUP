package pe.albrugroup.lead_service.entity.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class FreelanceVentaReenvioRequest {

    @NotNull
    private UUID requestId;

    @NotNull
    @Positive
    private Long idPlan;
    /** Opción de precio promocional elegida (debe ser del plan). */
    private Long idPlanPrecioPromocional;
    /** true = se eligió "Precio regular" explícitamente. */
    private Boolean sinPrecioPromocional;

    @Valid
    @NotNull
    private LeadDatosPreventaRequest datosPreventa;

    @Valid
    @NotNull
    private LeadDireccionRequest direccion;
}
