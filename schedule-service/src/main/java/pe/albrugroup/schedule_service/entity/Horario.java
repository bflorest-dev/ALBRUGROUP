package pe.albrugroup.schedule_service.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.Hibernate;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import pe.albrugroup.schedule_service.entity.enums.ModalidadContrato;
import pe.albrugroup.schedule_service.exception.BadRequestException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity @Getter @Setter @Builder
@NoArgsConstructor @AllArgsConstructor
@Table(
        name = "horario",
        indexes = {
                @Index(name = "idx_horario_empleado", columnList = "idEmpleado"),
                @Index(name = "idx_horario_empleado_vigencia", columnList = "idEmpleado, fechaInicio, fechaFin")
        }
)
public class Horario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long idEmpleado;
    @Column(nullable = false)
    private Long idContrato;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ModalidadContrato modalidadContrato;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "politica_modalidad_id", nullable = false)
    private PoliticaModalidad politicaModalidad;
    @Column(nullable = false)
    private Integer horasObjetivoSemanal;
    @Column(nullable = false)
    private Integer horasObjetivoMensual;
    @Column(nullable = false)
    private Integer minutosAlmuerzo;
    @Column(nullable = false)
    private Integer minutosServicios;
    @Column(nullable = false)
    private LocalDate fechaInicio;
    private LocalDate fechaFin;

    @Builder.Default
    @Column(nullable = false)
    private Boolean compensable = Boolean.TRUE;
    @OneToMany(mappedBy = "horario", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<HorarioDetalle> detalles = new ArrayList<>();
    @OneToMany(mappedBy = "horario", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ExcepcionHorario> excepciones = new ArrayList<>();

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    private Instant updatedAt;

    /**
     * Defensa a nivel de persistencia (Bloque B): ningun Horario con dias de descanso puede guardarse
     * sin EXACTAMENTE un descanso principal. Complementa la validacion de {@code HorarioService}: cubre
     * cualquier camino, presente o futuro, que persista un Horario (no solo registrar/reemplazar/corregir).
     *
     * Solo valida cuando la coleccion de detalles esta cargada en esta operacion. Un cierre que unicamente
     * setea {@code fechaFin} deja los detalles LAZY sin tocar, asi que no dispara la regla: de ese modo no
     * bloquea cerrar o reemplazar un horario heredado que todavia no fue corregido.
     */
    @PrePersist
    @PreUpdate
    void validarInvarianteDescansoPrincipal() {
        if (detalles == null || !Hibernate.isInitialized(detalles)) {
            return;
        }
        List<HorarioDetalle> descansos = detalles.stream()
                .filter(detalle -> Boolean.FALSE.equals(detalle.getLaborable()))
                .toList();
        if (descansos.isEmpty()) {
            return;
        }
        long principales = descansos.stream()
                .filter(detalle -> Boolean.TRUE.equals(detalle.getDescansoPrincipal()))
                .count();
        if (principales != 1) {
            throw new BadRequestException(
                    "Un horario con descansos debe tener exactamente un descanso principal (empleado "
                            + idEmpleado + ": " + descansos.size() + " descanso(s), " + principales
                            + " principal(es))");
        }
    }
}
