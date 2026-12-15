package pe.albrugroup.lead_service.entity.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CampanaGastoResumenMensualResponse {

    private Long idCampana;
    private String nombreCampana;
    private Integer anio;
    private Integer mes;
    private Integer leadsReportados;
    private Integer leadsReales;
    /** Leads distintos entre los contactos reales (plan reworks/63). En totales globales no es suma por campaña. */
    private Integer leadsUnicos;
    private Integer cantidadPreventas;
    private Integer cantidadVentas;
    /** Gasto de campañas: suma de los cierres diarios de gasto cargados (Meta). */
    private BigDecimal costoTotal;
    /** Cashback de promociones de PREVENTA de los leads instalados en el rango. Solo en resúmenes globales. */
    private BigDecimal cashbackPreventa;
    /** Gasto total real = gasto de campañas + cashback de preventa. Solo en resúmenes globales. */
    private BigDecimal gastoTotal;
    private LocalDateTime ultimoReportedAt;
    private List<CampanaGastoCampanaResumenResponse> campanas;
}
