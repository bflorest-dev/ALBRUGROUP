package pe.albrugroup.lead_service.entity.request;

import jakarta.validation.Valid;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class LeadOfertaComercialRequest {

    private Long idPlan;
    /** Opción de precio promocional elegida (debe ser del plan). */
    private Long idPlanPrecioPromocional;
    /** true = se eligió "Precio regular" explícitamente. */
    private Boolean sinPrecioPromocional;
    private Long idPromocionInterna;

    @Valid
    private List<LeadOfertaAdicionalRequest> adicionales;
}
