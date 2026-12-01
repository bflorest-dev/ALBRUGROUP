package pe.albrugroup.billing_service.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Catalogo de bonos. Un bono es un tipo (PUNTUALIDAD, MOVILIDAD, ...) con su configuracion de montos
 * por modalidad (bono_config). Agregar un bono nuevo es alta aqui + su CalculadoraBono; no toca el esquema
 * de planilla.
 */
@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "bono")
public class Bono {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_bono", nullable = false, unique = true, length = 40)
    private TipoBono tipoBono;

    @Column(nullable = false)
    private String nombre;

    @Column(nullable = false)
    private boolean activo;

    private String comentario;

    @Builder.Default
    @OneToMany(mappedBy = "bono", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BonoConfig> configs = new ArrayList<>();

    @Column(updatable = false)
    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}
