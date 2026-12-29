package pe.albrugroup.lead_service.entity.response;

import lombok.*;

import java.math.BigDecimal;

@Getter @Setter @Builder
@NoArgsConstructor @AllArgsConstructor
public class PlanPrecioPromocionalResponse {
    private Long id;
    private BigDecimal precio;
    private Integer meses;
}
