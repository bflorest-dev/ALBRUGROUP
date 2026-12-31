package pe.albrugroup.billing_service.entity;

import pe.albrugroup.billing_service.entity.enums.BaseHoras;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import pe.albrugroup.billing_service.entity.enums.ModalidadTrabajo;
import pe.albrugroup.billing_service.entity.enums.TipoDocumento;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "planilla_empleado",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_planilla_empleado",
                columnNames = {"id_planilla_general", "id_empleado"}
        )
)
public class PlanillaEmpleado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_empleado", nullable = false)
    private Long idEmpleado;

    @Column(nullable = false)
    private String nombres;

    @Column(nullable = false)
    private String apellidos;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoDocumento tipoDocumento;

    @Column(nullable = false)
    private String numeroDocumento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ModalidadTrabajo modalidadDominante;

    @Column(nullable = false)
    private boolean multipleTramos;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal sueldoBasico;

    @Column(nullable = false)
    private Integer diasMes;

    @Column(nullable = false)
    private Integer diasHabiles;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal pagoDiaHabil;

    @Column(nullable = false)
    private LocalDate fechaIngreso;

    private LocalDate fechaBaja;

    @Column(nullable = false)
    private Integer diasValidos;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal sueldoAfecto;

    @Column(nullable = false)
    private Integer tardanzas;

    @Column(nullable = false)
    private Integer faltasInjustificadas;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal descuentoTardanzas;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal descuentoFaltas;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal adelantoSueldo;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal totalDescuento;

    @Column(nullable = false)
    private Integer ventasValidas;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal bonoProductividad;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal bonoPuntualidad;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal bonoCapacitacion;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal bonoAdicional;

    @Column(nullable = false)
    private Integer minutosExtras;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal pagoExtras;

    // Rework 70: liquidacion de horas del mes (snapshot del calculo).
    // Base efectivamente usada y si vino de una eleccion guardada (manual) o del default de la categoria.
    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BaseHoras baseHoras = BaseHoras.NINGUNO;

    @Builder.Default
    @Column(nullable = false)
    private boolean baseHorasManual = false;

    @Builder.Default
    @Column(nullable = false)
    private Integer minutosObjetivoMes = 0;

    @Builder.Default
    @Column(nullable = false)
    private Integer minutosCumplidosMes = 0;

    @Builder.Default
    @Column(nullable = false)
    private Integer minutosCumplidosMarcacional = 0;

    @Builder.Default
    @Column(nullable = false)
    private Integer minutosCumplidosOperativo = 0;

    @Builder.Default
    @Column(nullable = false)
    private Integer minutosBalanceHoras = 0;

    @Builder.Default
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valorHora = BigDecimal.ZERO;

    @Builder.Default
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal pagoHorasAdicionales = BigDecimal.ZERO;

    @Builder.Default
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal descuentoDeficitHoras = BigDecimal.ZERO;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal totalBonificaciones;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal remuneracionNeta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_planilla_general", nullable = false)
    private PlanillaGeneral planillaGeneral;

    @Builder.Default
    @OneToMany(mappedBy = "planillaEmpleado", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<TramoPlanillaEmpleado> tramos = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "planillaEmpleado", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DetallePlanilla> detalles = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "planillaEmpleado", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BonoEmpleadoPlanilla> bonos = new ArrayList<>();

    @Column(updatable = false)
    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}
