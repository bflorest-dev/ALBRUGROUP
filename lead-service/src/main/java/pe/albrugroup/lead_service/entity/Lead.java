package pe.albrugroup.lead_service.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.hibernate.annotations.UpdateTimestamp;

import pe.albrugroup.lead_service.entity.enums.EstadoClientePostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoExpediente;
import pe.albrugroup.lead_service.entity.enums.EstadoSeguimiento;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.enums.Tecnologia;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Entity @Getter @Setter @Builder
@Table(indexes = {
        @Index(name = "idx_lead_etapa_last_entry_at", columnList = "etapa, lastEntryAt"),
        @Index(name = "idx_lead_prefijo_lead", columnList = "prefijo, lead"),
        @Index(name = "idx_lead_estado", columnList = "estado")
})
@AllArgsConstructor @NoArgsConstructor
// Partición por equipo: el filtro se habilita por request con los equipos del usuario
// (ver EquipoFilterInterceptor). Usuarios con visibilidad global NO lo habilitan (ven todo).
@FilterDef(name = "equipoFilter", parameters = @ParamDef(name = "equipos", type = Long.class))
@Filter(name = "equipoFilter", condition = "id_equipo in (:equipos)")
// Partición por proveedor: alternativa al filtro por equipo para roles acotados por proveedor
// (BACKOFFICE/POSTVENTA). Usa la columna directa id_proveedor en vez de subquery por plan.
@FilterDef(name = "proveedorFilter", parameters = @ParamDef(name = "proveedores", type = Long.class))
@Filter(name = "proveedorFilter", condition = "id_proveedor in (:proveedores)")
// En PREVENTA el proveedor es el de origen: los leads aún no tienen proveedor final
// (id_proveedor), pero sí deben quedar visibles para el proveedor que los originó.
@FilterDef(name = "proveedorOrigenFilter", parameters = @ParamDef(name = "proveedores", type = Long.class))
@Filter(name = "proveedorOrigenFilter", condition = "id_proveedor_origen in (:proveedores)")
public class Lead {


    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // GTR
    private String prefijo; // +51
    private String lead; // 987654321
    private String numeroParaLlamar;
    private String usermeta; // EfrainBay (sin @)

    // Identidad del contacto (teléfono). prefijo+lead se mantienen denormalizados aquí.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_contacto")
    private Contacto contacto;

    // Equipo (partición de datos). Referencia lógica al Equipo administrado en auth-service.
    private Long idEquipo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_proveedor_origen")
    private Proveedor proveedorOrigen;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_proveedor")
    private Proveedor proveedor;

    @Enumerated(EnumType.STRING)
    private Etapa etapa;
    @Enumerated(EnumType.STRING)
    private EstadoSeguimiento estado;

    private Long idAsesorAsignado;
    private String nombreAsesorAsignado;

    // Marca una asignacion prioritaria del GTR que el asesor debe cerrar antes de recibir otra.
    @Builder.Default
    private boolean esDerivado = false;

    // Atención GTR de un lead que ya NO está en PREVENTA: cuando el contacto vuelve a
    // comunicarse y su único lead está en otra etapa, el GTR lo registra y este flag lo
    // hace visible en la bandeja diaria solo para asignarlo a un asesor que atienda la
    // comunicación, sin alterar la gestión del lead en su etapa actual.
    @Builder.Default
    private boolean requiereAtencionGtr = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_campana")
    private Campana campana;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_origen", nullable = false)
    private Origen origen;

    // GENERAL
    private Long idTipificacion;
    private String codigoTipificacion;

    private Long idSubtipificacion;
    private String codigoSubtipificacion;

    @Column(columnDefinition = "TEXT")
    private String comentario;

    @Column(name = "comentario_preventa", columnDefinition = "TEXT")
    private String comentarioPreventa;

    @Column(name = "comentario_validaciones", columnDefinition = "TEXT")
    private String comentarioValidaciones;

    @Column(name = "comentario_seguimiento", columnDefinition = "TEXT")
    private String comentarioSeguimiento;

    private String numeroDocumentoTitularServicioSnapshot;
    private String direccionSnapshot;
    @Column(length = 9)
    private String sec;
    @Column(length = 8)
    private String sot;
    @Column(length = 8)
    private String customerId;

    // Datos específicos de la oferta CLARO, capturados al tipificar la preventa.
    @Builder.Default
    private boolean esFullClaro = false;

    @Enumerated(EnumType.STRING)
    private Tecnologia tecnologia;

    // Datos específicos de la oferta WIN, capturados desde la pestaña Dirección.
    @Builder.Default
    private boolean esJalaCobertura = false;

    @Builder.Default
    private boolean esZonaPintada = false;

    // ASESOR VENTAS

    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "id_datos_preventa")
    private DatosPreventa datosPreventa;
    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "id_direccion")
    private Direccion direccion;

    // Solo en caso de Preventa Valida

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_zona")
    private Zona zona;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_plan")
    private Plan plan;

    private String nombrePlanSnapshot;
    private String nombreProveedorSnapshot;
    /** Cargo fijo (precio regular) del plan al momento de asignarlo. */
    private BigDecimal precioPlanSnapshot;

    /** Opción de precio promocional elegida (null = precio regular). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_plan_precio_promocional")
    private PlanPrecioPromocional planPrecioPromocional;
    private BigDecimal precioPromocionalSnapshot;
    private Integer mesesPromocionPrecioSnapshot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_promocion_interna")
    private PromocionComercial promocionInterna;

    private String nombrePromocionInternaSnapshot;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "lead_promocion_comercial",
            joinColumns = @JoinColumn(name = "id_lead"),
            inverseJoinColumns = @JoinColumn(name = "id_promocion_comercial")
    )
    private Set<PromocionComercial> promocionesInternas = new HashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_plataforma_digital_ofrecida")
    private Plataforma plataformaDigitalOfrecida;

    @OneToMany(mappedBy = "lead", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<LeadAdicional> adicionales = new HashSet<>();

    private BigDecimal precioAdicionalesSnapshot;
    private BigDecimal precioFinal;

    private Integer diaCorteFacturacion;
    private Integer mesesPermanenciaSnapshot;
    @Enumerated(EnumType.STRING)
    private EstadoClientePostventa estadoClientePostventa;
    @Enumerated(EnumType.STRING)
    private EstadoExpediente estadoExpediente;

    // La atribución histórica por etapa (mérito/fechas) y la primera tipificación viven ahora en
    // LeadEtapaResumen (una fila por (idLead, etapa)); el Lead solo conserva su estado operativo vivo.

    @Column
    private Instant createdAt;
    private Instant lastEntryAt;
    @UpdateTimestamp
    private Instant updatedAt;

    @PrePersist
    void onPrePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
