package pe.albrugroup.lead_service.entity.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

@Builder @Getter @Setter
@AllArgsConstructor @NoArgsConstructor
public class PlanCampanaRequest {
    @NotNull private Long idProveedor;
    @NotBlank @Size(max = 120) private String nombre;
    private Boolean activo;
}
