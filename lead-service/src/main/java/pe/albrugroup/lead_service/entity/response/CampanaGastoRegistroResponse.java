package pe.albrugroup.lead_service.entity.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Un registro de gasto tal como lo cargó el personal (drawer "Ver gastos" de Finanzas): solo datos reportados
 * de Meta, sin métricas calculadas. {@code cierreDelDia} marca el último registro de la campaña en ese día,
 * que es el que Finanzas toma como cierre.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CampanaGastoRegistroResponse {

    private Long id;
    private Long idCampana;
    private String nombreCampana;
    private LocalDateTime reportedAt;
    private Integer leadsReportados;
    private BigDecimal costoTotal;
    private boolean cierreDelDia;
}
