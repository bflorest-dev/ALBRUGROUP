package pe.albrugroup.schedule_service.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * Mapa empleo (empleadoId) -> persona, mantenido por rrhh-service. Permite validar que los
 * horarios de los empleos de una misma persona (en distintas empresas) no se crucen.
 */
@Entity @Getter @Setter @Builder
@NoArgsConstructor @AllArgsConstructor
@Table(name = "empleado_persona")
public class EmpleadoPersona {

    @Id
    @Column(name = "id_empleado")
    private Long idEmpleado;

    @Column(name = "id_persona", nullable = false)
    private Long idPersona;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
