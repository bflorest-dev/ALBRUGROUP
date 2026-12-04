package pe.albrugroup.recruitment_service.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import pe.albrugroup.recruitment_service.entity.enums.Accion;
import pe.albrugroup.recruitment_service.entity.enums.EstadoBandejaPostulacion;
import pe.albrugroup.recruitment_service.entity.enums.Etapa;
import pe.albrugroup.recruitment_service.entity.enums.ModalidadContacto;

import java.time.Instant;
import java.time.LocalDateTime;

@Entity @Getter @Setter @Builder
@AllArgsConstructor @NoArgsConstructor
public class Evento {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "postulacion_id")
    private Postulacion postulacion;

    private Long idEmpleadoResponsable;

    @Enumerated(EnumType.STRING)
    private Etapa etapa;
    @Enumerated(EnumType.STRING)
    private Accion accion;

    @Column(name = "motivo_baja", length = 120)
    private String motivoBaja;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_bandeja_anterior", length = 50)
    private EstadoBandejaPostulacion estadoBandejaAnterior;

    @Enumerated(EnumType.STRING)
    private ModalidadContacto modalidadContacto;

    private Long idTipificacion;
    private Long idSubtipificacion;
    private String tipificacion;
    private String subtipificacion;
    @Column(columnDefinition = "TEXT")
    private String observacion;
    private LocalDateTime fechaHoraGestion;

    @CreationTimestamp @Column(updatable = false)
    private Instant createdAt;
}
