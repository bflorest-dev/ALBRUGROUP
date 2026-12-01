package pe.albrugroup.billing_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Monto manual de un bono que no es calculable por el sistema (p.ej. LIDERAZGO: depende de factores
 * externos). Se carga por empleado/periodo antes o al calcular la planilla; la calculadora del bono
 * lee este valor. Es monto por periodo, no una asignacion permanente.
 */
@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "bono_manual_empleado")
public class BonoManualEmpleado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_empleado", nullable = false)
    private Long idEmpleado;

    @Column(nullable = false)
    private Integer anio;

    @Column(nullable = false)
    private Integer mes;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_bono", nullable = false, length = 40)
    private TipoBono tipoBono;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal monto;

    private String registradoPor;

    @Column(updatable = false)
    @CreationTimestamp
    private Instant registradoAt;
}
