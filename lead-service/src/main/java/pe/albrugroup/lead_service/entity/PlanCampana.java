package pe.albrugroup.lead_service.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/**
 * Campaña comercial de un plan (OFERTA ATAQUE, PROMO 1 SOL, ...), por proveedor.
 * No confundir con {@link Campana} (campañas publicitarias). Plan sin campaña = "Regular" (inferido, sin registro).
 */
@Entity @Table(name = "plan_campana")
@Getter @Setter @Builder
@AllArgsConstructor @NoArgsConstructor
public class PlanCampana {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_proveedor", nullable = false)
    private Proveedor proveedor;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = Boolean.TRUE;

    @CreationTimestamp @Column(updatable = false)
    private Instant createdAt;
}
