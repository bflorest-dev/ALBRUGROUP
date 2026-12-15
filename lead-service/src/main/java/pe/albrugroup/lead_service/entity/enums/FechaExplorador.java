package pe.albrugroup.lead_service.entity.enums;

import lombok.Getter;

import java.util.EnumSet;
import java.util.Set;

/** "Fecha de" del Explorador de Leads: que fecha se usa para el filtro de Periodo. */
@Getter
public enum FechaExplorador {
    /** PREVENTA la llama "Fecha de registro"; VENTA, "Fecha ingreso". */
    INGRESO_ETAPA("er.fechaIngresoEtapa", false, EnumSet.of(VistaExplorador.PREVENTA, VistaExplorador.VENTA)),
    ULTIMA_GESTION("er.fechaUltimaGestion", false, EnumSet.of(VistaExplorador.PREVENTA)),
    REGISTRO_CRM("seg.fechaRegistroCrm", false, EnumSet.of(VistaExplorador.VENTA)),
    GRABACION("seg.fechaGrabacion", false, EnumSet.of(VistaExplorador.VENTA)),
    PROGRAMACION("seg.fechaProgramacion", false, EnumSet.of(VistaExplorador.VENTA)),
    RECHAZO("seg.fechaRechazo", true, EnumSet.of(VistaExplorador.VENTA)),
    INSTALACION("seg.fechaInstalacion", true, EnumSet.of(VistaExplorador.INSTALADAS));

    private final String jpql;
    /** true = columna LocalDate (se compara por dia); false = Instant (se compara por rango horario Lima). */
    private final boolean soloFecha;
    private final Set<VistaExplorador> vistas;

    FechaExplorador(String jpql, boolean soloFecha, Set<VistaExplorador> vistas) {
        this.jpql = jpql;
        this.soloFecha = soloFecha;
        this.vistas = vistas;
    }

    public boolean usaSeguimiento() {
        return jpql.startsWith("seg.");
    }

    public static FechaExplorador porDefecto(VistaExplorador vista) {
        return vista == VistaExplorador.INSTALADAS ? INSTALACION : INGRESO_ETAPA;
    }
}
