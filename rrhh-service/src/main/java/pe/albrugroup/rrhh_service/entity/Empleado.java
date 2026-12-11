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
import java.util.function.Function;

/**
 * EMPLEO de una {@link Persona} en una {@link EmpresaContratista}.
 * Su id ({@code empleadoId}) es la llave que usan todos los servicios (JWT, horario,
 * asistencia, planilla, leads...). Una persona tiene a lo sumo un empleo por empresa.
 *
 * Los datos personales viven en {@link Persona}; los getters de solo lectura
 * de este empleo los delegan para no romper a los consumidores existentes.
 */
@Entity @Getter @Setter @Builder
@AllArgsConstructor @NoArgsConstructor
@Table(
        name = "empleados",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_empleado_persona_empresa",
                        columnNames = {"persona_id", "empresa_contratista_id"})
        }
)
public class Empleado {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    // RELACIONES
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "persona_id", nullable = false)
    private Persona persona;
    @OneToMany(mappedBy = "empleado", fetch = FetchType.LAZY)
    @Builder.Default
    private List<Contrato> contratos = new ArrayList<>();
    // CONTACTO CORPORATIVO (propio del empleo)
    @Column(name = "celular_corporativo")
    private String celularCorporativo;
    @Column(name = "correo_corporativo")
    private String correoCorporativo;
    // ORIGEN DE LA CONTRATACION
    @Enumerated(EnumType.STRING)
    private Origen origen;
    // INFORMACION FINANCIERA (propia del empleo)
    @Enumerated(EnumType.STRING)
    private Banco banco;
    @Column(name = "cuenta_bancaria")
    private String cuentaBancaria;
    @Column(name = "cuenta_interbancaria")
    private String cuentaInterbancaria;
    @Column(name = "cuenta_propia")
    private Boolean cuentaPropia;
    @Enumerated(EnumType.STRING)
    private Parentesco parentesco;
    @Column(name = "celular_transferencia")
    private String celularTransferencia;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_contratista_id", nullable = false)
    private EmpresaContratista empresaContratista;
    // ESTADO OPERATIVO
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_operativo")
    private EstadoOperativo estadoOperativo;
    /** Legacy: se elimina en la Fase 5 de reworks/62. */
    @Enumerated(EnumType.STRING)
    private Compania compania;

    @CreationTimestamp @Column(updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    private Instant updatedAt;

    // ------------------------------------------------------------
    // Delegados de solo lectura hacia Persona
    // ------------------------------------------------------------

    private <T> T dePersona(Function<Persona, T> getter) {
        return persona == null ? null : getter.apply(persona);
    }

    public Long getIdPersona() { return dePersona(Persona::getId); }
    public String getNombres() { return dePersona(Persona::getNombres); }
    public String getApellidos() { return dePersona(Persona::getApellidos); }
    public Documento getTipoDocumento() { return dePersona(Persona::getTipoDocumento); }
    public String getNumeroDocumento() { return dePersona(Persona::getNumeroDocumento); }
    public Nacionalidad getNacionalidad() { return dePersona(Persona::getNacionalidad); }
    public LocalDate getFechaNacimiento() { return dePersona(Persona::getFechaNacimiento); }
    public EstadoCivil getEstadoCivil() { return dePersona(Persona::getEstadoCivil); }
    public Boolean getTieneHijos() { return dePersona(Persona::getTieneHijos); }
    public String getCelularPersonal() { return dePersona(Persona::getCelularPersonal); }
    public String getCorreoPersonal() { return dePersona(Persona::getCorreoPersonal); }
    public Distrito getDistrito() { return dePersona(Persona::getDistrito); }
    public String getDireccion() { return dePersona(Persona::getDireccion); }
    public Boolean getListaNegra() { return Boolean.TRUE.equals(dePersona(Persona::getListaNegra)); }
}
