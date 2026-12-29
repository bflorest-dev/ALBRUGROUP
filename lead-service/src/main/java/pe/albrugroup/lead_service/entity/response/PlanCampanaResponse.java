package pe.albrugroup.lead_service.entity.response;

import lombok.*;

@Getter @Setter @Builder
@NoArgsConstructor @AllArgsConstructor
public class PlanCampanaResponse {
    private Long id;
    private Long idProveedor;
    private String nombreProveedor;
    private String nombre;
    private Boolean activo;
    private long planesActivos;
}
