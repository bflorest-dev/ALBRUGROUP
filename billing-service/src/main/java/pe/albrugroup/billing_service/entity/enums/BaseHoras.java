package pe.albrugroup.billing_service.entity.enums;

/**
 * Con que horas se liquida el mes de un empleado (rework 70): marcacionales (ESTRUCTURAL),
 * operativas (OPERACIONAL) o no se liquida (NINGUNO).
 */
public enum BaseHoras {
    OPERACIONAL,
    ESTRUCTURAL,
    NINGUNO;

    /** Base por defecto segun la categoria del contrato (OPERATIVO / ESTRUCTURAL / MANTENIMIENTO). */
    public static BaseHoras porDefecto(String categoriaPersonal) {
        if (categoriaPersonal == null) {
            return NINGUNO;
        }
        return switch (categoriaPersonal.trim().toUpperCase()) {
            case "OPERATIVO" -> OPERACIONAL;
            case "ESTRUCTURAL" -> ESTRUCTURAL;
            default -> NINGUNO;
        };
    }
}
