package pe.albrugroup.billing_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;

/**
 * Snapshot del bono calculado para un empleado en una planilla (D2). Guarda lo que efectivamente se
 * pago en ese periodo, independiente de que la asignacion (empleado_bono) cambie despues. Reemplaza las
 * columnas fijas bono_* de planilla_empleado.
 */
@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "bono_empleado_planilla",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_bono_empleado_planilla",
                columnNames = {"id_planilla_empleado", "tipo_bono"}
        )
)
public class BonoEmpleadoPlanilla {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_planilla_empleado", nullable = false)
    private PlanillaEmpleado planillaEmpleado;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_bono", nullable = false, length = 40)
    private TipoBono tipoBono;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal monto;

    /** true = el empleado tenia el bono asignado y aplicaba; el monto puede ser 0 si no lo gano. */
    @Column(nullable = false)
    private boolean calculado;
}
