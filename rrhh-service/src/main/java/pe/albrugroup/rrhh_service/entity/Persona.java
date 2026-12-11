package pe.albrugroup.rrhh_service.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import pe.albrugroup.rrhh_service.entity.enums.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Identidad de una persona fisica. Una persona puede tener varios empleos
 * ({@link Empleado}), uno por empresa contratista.
 */
@Entity @Getter @Setter @Builder
@AllArgsConstructor @NoArgsConstructor
@Table(
        name = "persona",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_persona_numero_documento", columnNames = "numero_documento"),
                @UniqueConstraint(name = "uk_persona_celular_personal", columnNames = "celular_personal"),
                @UniqueConstraint(name = "uk_persona_correo_personal", columnNames = "correo_personal")
        }
)
public class Persona {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToMany(mappedBy = "persona", fetch = FetchType.LAZY)
    @Builder.Default
    private List<Empleado> empleos = new ArrayList<>();

    // DATOS PERSONALES
    private String nombres;
    private String apellidos;
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento")
    private Documento tipoDocumento;
    @Column(name = "numero_documento", nullable = false)
    private String numeroDocumento;
    @Enumerated(EnumType.STRING)
    private Nacionalidad nacionalidad;
    @Column(name = "fecha_nacimiento")
    private LocalDate fechaNacimiento;
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_civil")
    private EstadoCivil estadoCivil;
    private Boolean tieneHijos;
    // CONTACTO PERSONAL
    @Column(name = "celular_personal")
    private String celularPersonal;
    @Column(name = "correo_personal")
    private String correoPersonal;
    // UBICACION
    @Enumerated(EnumType.STRING)
    private Distrito distrito;
    private String direccion;
    // LISTA NEGRA (aplica a todos sus empleos)
    @Column(name = "lista_negra", nullable = false)
    @Builder.Default
    private Boolean listaNegra = false;

    @CreationTimestamp @Column(updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    private Instant updatedAt;
}
