package pe.albrugroup.billing_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Registro de pago real de un empleado en un periodo. Lleva la cuenta de a quien se le fue pagando
 * (uno por uno) y guarda el monto efectivamente pagado, que puede diferir del calculado.
 *
 * Clave estable (id_empleado, anio, mes), NO id_planilla_empleado: un recalculo borra y recrea la
 * planilla, pero el pago debe sobrevivir. Mismo patron que adelanto_sueldo / bono_adicional.
 */
@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "pago_empleado",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_pago_empleado",
                columnNames = {"id_empleado", "anio", "mes"}
        )
)
public class PagoEmpleado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_empleado", nullable = false)
    private Long idEmpleado;

    @Column(nullable = false)
    private Integer anio;

    @Column(nullable = false)
    private Integer mes;

    /** Remuneracion neta calculada por el sistema al momento de registrar el pago (snapshot). */
    @Column(name = "monto_calculado", nullable = false, precision = 14, scale = 2)
    private BigDecimal montoCalculado;

    /** Monto realmente pagado. Igual al calculado salvo que se haya ingresado un monto real distinto. */
    @Column(name = "monto_real", nullable = false, precision = 14, scale = 2)
    private BigDecimal montoReal;

    private String comentario;

    @Column(name = "fecha_pago", nullable = false)
    private Instant fechaPago;

    private String registradoPor;

    @Column(updatable = false)
    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}
