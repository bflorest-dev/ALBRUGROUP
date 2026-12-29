package pe.albrugroup.lead_service.entity.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Builder
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class PlanUpdateRequest {

    /** @deprecated ignorado: el nombre lo calcula el backend (campaña + cantidad de servicios). */
    @Deprecated
    private String nombre;

    /** Campaña existente del proveedor; null = Regular (salvo que venga nombreCampanaNueva). */
    private Long idPlanCampana;

    /** Crea (o reutiliza si ya existe) una campaña con este nombre para el proveedor del plan. */
    @Size(max = 120)
    private String nombreCampanaNueva;

    /** Opciones de precio promocional. Si es null se usa precioPromocional/mesesPromocionPrecio (compatibilidad). */
    @Valid
    private List<PlanPrecioPromocionalRequest> preciosPromocionales;

    @NotNull
    private BigDecimal precio;

    @DecimalMin(value = "0.01", message = "El precioPromocional debe ser mayor a 0")
    private BigDecimal precioPromocional;

    @Positive(message = "Los mesesPromocionPrecio deben ser mayores a 0")
    private Integer mesesPromocionPrecio;

    private LocalDate vigenciaDesde;
    private LocalDate vigenciaHasta;
    @Valid
    private InternetRequest internet;
    @Valid
    private TelevisionRequest television;
    @Valid
    private TelefonoRequest telefono;
    @Positive(message = "La velocidadPromocional debe ser mayor a 0")
    private Integer velocidadPromocional;
    @Positive(message = "Los mesesPromocionVelocidad deben ser mayores a 0")
    private Integer mesesPromocionVelocidad;
    private Long idZona;
    @Valid
    private List<PlanAdicionalRequest> adicionales;
}
