package pe.albrugroup.lead_service.entity.enums;

import lombok.Getter;

/**
 * "Etapa" que elige el usuario en el Explorador de Leads. Las cuatro primeras filtran por la etapa
 * actual del lead ({@code lead.etapa}); INSTALADAS no mira la etapa: lista todo lead con fecha de
 * instalacion (incluye los que se dieron de baja antes de pasar a COBRANZA).
 */
@Getter
public enum VistaExplorador {
    PREVENTA("Preventa", Etapa.PREVENTA, true),
    VENTA("Venta", Etapa.VENTA, false),
    POSTVENTA("Postventa", Etapa.POSTVENTA, false),
    COBRANZA("Cobranza", Etapa.COBRANZA, false),
    INSTALADAS("Instaladas (todas las etapas)", null, false);

    private final String label;
    /** Etapa del lead que se filtra; null en INSTALADAS. */
    private final Etapa etapa;
    /**
     * En PREVENTA el proveedor elegido se compara con {@code lead.proveedorOrigen} (el de la campaña
     * que trajo el lead); en el resto con {@code lead.proveedor} (el proveedor final de la venta).
     */
    private final boolean filtraPorProveedorOrigen;

    VistaExplorador(String label, Etapa etapa, boolean filtraPorProveedorOrigen) {
        this.label = label;
        this.etapa = etapa;
        this.filtraPorProveedorOrigen = filtraPorProveedorOrigen;
    }

    public boolean usaCorte() {
        return this == POSTVENTA || this == COBRANZA;
    }

    public boolean usaPeriodo() {
        return this == PREVENTA || this == VENTA || this == INSTALADAS;
    }

    public boolean usaTipificacion() {
        return this == PREVENTA || this == VENTA;
    }
}
