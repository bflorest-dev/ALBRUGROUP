package pe.albrugroup.lead_service.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Entity @Getter @Setter @Builder
@AllArgsConstructor @NoArgsConstructor
public class Plan {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_proveedor")
    private Proveedor proveedor;

    /** NULL = plan "Regular". */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_plan_campana")
    private PlanCampana campana;

    /**
     * Etiqueta calculada (campaña + cantidad de servicios). No se escribe a mano: la genera
     * {@link pe.albrugroup.lead_service.service.PlanEtiqueta}. Se elimina en la Fase 5 del rework 69.
     */
    private String nombre;
    private BigDecimal precio;
    /** @deprecated espejo de la primera opción activa de {@link #preciosPromocionales}; se elimina en la Fase 5 del rework 69. */
    @Deprecated
    private BigDecimal precioPromocional;
    /** @deprecated espejo de la primera opción activa de {@link #preciosPromocionales}; se elimina en la Fase 5 del rework 69. */
    @Deprecated
    private Integer mesesPromocionPrecio;

    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL)
    @OrderBy("orden asc, meses asc, id asc")
    @Builder.Default
    private List<PlanPrecioPromocional> preciosPromocionales = new ArrayList<>();

    private LocalDate vigenciaDesde;
    private LocalDate vigenciaHasta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_internet")
    private Internet internet;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_television")
    private Television television;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_telefono")
    private Telefono telefono;
    private Integer velocidadPromocional;
    private Integer mesesPromocionVelocidad;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_zona")
    private Zona zona;

    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private Set<PlanAdicional> adicionales = new HashSet<>();

    private Boolean activo;

    /** 1/2/3 PLAY: cuántos de internet, televisión y telefonía incluye. */
    public int cantidadServicios() {
        return (internet == null ? 0 : 1) + (television == null ? 0 : 1) + (telefono == null ? 0 : 1);
    }

    public List<PlanPrecioPromocional> preciosPromocionalesActivos() {
        return preciosPromocionales.stream()
                .filter(o -> Boolean.TRUE.equals(o.getActivo()))
                .sorted(Comparator.comparing(PlanPrecioPromocional::getOrden)
                        .thenComparing(PlanPrecioPromocional::getMeses)
                        .thenComparing(o -> o.getId() == null ? Long.MAX_VALUE : o.getId()))
                .toList();
    }

    public Optional<PlanPrecioPromocional> precioPromocionalActivo(Long idOpcion) {
        if (idOpcion == null) {
            return Optional.empty();
        }
        return preciosPromocionalesActivos().stream().filter(o -> idOpcion.equals(o.getId())).findFirst();
    }
}
