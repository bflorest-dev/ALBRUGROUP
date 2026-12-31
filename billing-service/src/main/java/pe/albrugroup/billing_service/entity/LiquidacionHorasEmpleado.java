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
import pe.albrugroup.billing_service.entity.enums.BaseHoras;

import java.time.Instant;

/**
 * Eleccion por empleado y mes de la base de horas con que se liquida (rework 70). Vive aparte de la
 * planilla (como los adelantos) para sobrevivir a los recalculos. Sin fila: base por defecto de la categoria.
 */
@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "liquidacion_horas_empleado")
public class LiquidacionHorasEmpleado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long idEmpleado;

    @Column(nullable = false)
    private Integer anio;

    @Column(nullable = false)
    private Integer mes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BaseHoras baseHoras;

    private String registradoPor;

    @Column(nullable = false)
    private Instant registradoAt;
}
