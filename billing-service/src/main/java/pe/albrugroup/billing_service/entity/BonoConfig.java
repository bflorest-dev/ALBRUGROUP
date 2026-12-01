package pe.albrugroup.billing_service.entity;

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
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.albrugroup.billing_service.entity.enums.ModalidadTrabajo;

import java.math.BigDecimal;

/**
 * Configuracion de monto de un bono. El monto varia por modalidad (D3). Para bonos con monto unico
 * (p.ej. CAPACITACION) se usa una sola fila con modalidad = null. Params propios del bono (p.ej.
 * ventasMinimas de productividad) viven aqui como columnas nullable.
 */
@Entity
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "bono_config")
public class BonoConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_bono", nullable = false)
    private Bono bono;

    /** Modalidad a la que aplica el monto; null = monto unico para todas las modalidades. */
    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private ModalidadTrabajo modalidad;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal monto;

    /** Param propio de PRODUCTIVIDAD: ventas minimas para ganar el bono. Null para los demas. */
    @Column(name = "ventas_minimas")
    private Integer ventasMinimas;
}
