package pe.albrugroup.lead_service.service;

import pe.albrugroup.lead_service.entity.Plan;

/** Único lugar donde se arma el nombre visible de un plan: campaña + cantidad de servicios (1/2/3 PLAY). */
public final class PlanEtiqueta {

    public static final String REGULAR = "Regular";
    private static final String SEPARADOR = " · ";

    private PlanEtiqueta() {
    }

    public static String de(Plan plan) {
        if (plan == null) {
            return null;
        }
        String campana = plan.getCampana() == null ? null : plan.getCampana().getNombre();
        return de(campana, plan.cantidadServicios());
    }

    public static String de(String nombreCampana, int cantidadServicios) {
        String play = cantidadServicios > 0 ? cantidadServicios + " PLAY" : null;
        if (nombreCampana == null || nombreCampana.isBlank()) {
            return play == null ? REGULAR : play;
        }
        return play == null ? nombreCampana : nombreCampana + SEPARADOR + play;
    }

    /** Normaliza el nombre de una campaña: sin espacios de más y en MAYÚSCULAS. */
    public static String normalizarCampana(String nombre) {
        if (nombre == null) {
            return null;
        }
        String limpio = nombre.trim().replaceAll("\\s+", " ").toUpperCase(java.util.Locale.ROOT);
        return limpio.isEmpty() ? null : limpio;
    }
}
