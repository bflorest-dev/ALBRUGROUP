package pe.albrugroup.rrhh_service.entity.enums;

public enum CategoriaPersonal {
    ESTRUCTURAL,
    OPERATIVO,
    MANTENIMIENTO;

    public static CategoriaPersonal desdePuestoTrabajo(PuestoTrabajo puestoTrabajo) {
        if (puestoTrabajo == null) {
            return null;
        }

        return switch (puestoTrabajo) {
            case ADMINISTRADOR, RRHH, RECLUTADOR, CAPACITADOR, DESARROLLADOR, CONTADOR -> ESTRUCTURAL;
            case COMMUNITY, COMMUNITY_JUNIOR, MONITOR, SUPERVISOR_VENTAS, ASESOR_VENTAS, OJT,
                 SUPERVISOR_BACKOFFICE, ASESOR_BACKOFFICE, SUPERVISOR_GTR, ASESOR_GTR,
                 FREELANCE, SUPERVISOR_POSTVENTA, ASESOR_POSTVENTA, ASESOR_COBRANZA -> OPERATIVO;
        };
    }
}
