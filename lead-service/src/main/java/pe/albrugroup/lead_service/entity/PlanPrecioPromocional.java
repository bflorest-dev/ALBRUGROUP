package pe.albrugroup.lead_service.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/** Opción de precio promocional de un plan (precio + meses). Un plan puede ofrecer varias. */
@Entity @Table(name = "plan_precio_promocional")
@Getter @Setter @Builder
@AllArgsConstructor @NoArgsConstructor
public class PlanPrecioPromocional {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_plan", nullable = false)
    private Plan plan;

    @Column(nullable = false)
    private BigDecimal precio;

    @Column(nullable = false)
    private Integer meses;

    @Column(nullable = false)
    @Builder.Default
    private Integer orden = 0;

    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = Boolean.TRUE;
}
