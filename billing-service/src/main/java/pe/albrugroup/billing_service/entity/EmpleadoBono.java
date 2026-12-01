package pe.albrugroup.billing_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * Asignacion empleado <-> bono. SIN vigencia (D2): mientras este activa, cada mes se calcula; al
 * retirarla (activo=false), desde ese momento deja de calcularse. Las planillas anteriores conservan
 * el bono que ya se pago porque este se persiste como snapshot en bono_empleado_planilla.
 */
@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "empleado_bono",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_empleado_bono",
                columnNames = {"id_empleado", "id_bono"}
        )
)
public class EmpleadoBono {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_empleado", nullable = false)
    private Long idEmpleado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_bono", nullable = false)
    private Bono bono;

    @Column(nullable = false)
    private boolean activo;

    @Column(updatable = false)
    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}
