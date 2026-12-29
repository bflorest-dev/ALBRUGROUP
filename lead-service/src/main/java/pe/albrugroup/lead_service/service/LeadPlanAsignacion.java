package pe.albrugroup.lead_service.service;

import pe.albrugroup.lead_service.entity.Lead;
import pe.albrugroup.lead_service.entity.Plan;
import pe.albrugroup.lead_service.entity.PlanPrecioPromocional;
import pe.albrugroup.lead_service.exception.BadRequestException;

import java.util.List;
import java.util.Map;

/**
 * Congela en el lead el plan ofrecido: etiqueta, cargo fijo (precio regular) y la opción de precio
 * promocional elegida con su precio y meses del momento. Editar el plan después no altera nada de esto.
 * Lo usan venta/preventa, freelance y subsanación para que las tres registren lo mismo.
 */
public final class LeadPlanAsignacion {

    private LeadPlanAsignacion() {
    }

    /**
     * @param idOpcion            opción de precio promocional elegida; debe ser activa y del plan.
     * @param sinPrecioPromocional true = el asesor eligió "Precio regular" explícitamente.
     *                             Si no llega ni opción ni esta marca (cliente anterior a rework 69): se conserva
     *                             la opción actual si sigue siendo válida para el plan, o se toma la única
     *                             opción del plan si tiene exactamente una (lo que el sistema asumía antes).
     */
    public static void aplicar(Lead lead, Plan plan, Long idOpcion, Boolean sinPrecioPromocional) {
        lead.setPlan(plan);
        lead.setNombrePlanSnapshot(plan == null ? null : PlanEtiqueta.de(plan));
        lead.setPrecioPlanSnapshot(plan == null ? null : plan.getPrecio());
        aplicarOpcion(lead, plan, resolverOpcion(lead, plan, idOpcion, sinPrecioPromocional));
    }

    public static PlanPrecioPromocional resolverOpcion(Lead lead, Plan plan, Long idOpcion, Boolean sinPrecioPromocional) {
        if (plan == null || Boolean.TRUE.equals(sinPrecioPromocional)) {
            return null;
        }
        if (idOpcion != null) {
            return plan.precioPromocionalActivo(idOpcion).orElseThrow(() -> new BadRequestException(
                    "La opcion de precio promocional no pertenece al plan o esta inactiva",
                    idOpcion,
                    Map.of("idPlan", plan.getId(), "idPlanPrecioPromocional", idOpcion)
            ));
        }
        PlanPrecioPromocional actual = lead.getPlanPrecioPromocional();
        if (actual != null && actual.getPlan() != null && plan.getId() != null
                && plan.getId().equals(actual.getPlan().getId())) {
            return actual;
        }
        List<PlanPrecioPromocional> activas = plan.preciosPromocionalesActivos();
        return activas.size() == 1 ? activas.get(0) : null;
    }

    private static void aplicarOpcion(Lead lead, Plan plan, PlanPrecioPromocional opcion) {
        PlanPrecioPromocional actual = lead.getPlanPrecioPromocional();
        boolean misma = opcion != null && actual != null && opcion.getId() != null
                && opcion.getId().equals(actual.getId()) && lead.getPrecioPromocionalSnapshot() != null;
        lead.setPlanPrecioPromocional(opcion);
        if (misma) {
            return; // ya congelada: conservar los valores del momento en que se vendió
        }
        lead.setPrecioPromocionalSnapshot(opcion == null ? null : opcion.getPrecio());
        lead.setMesesPromocionPrecioSnapshot(opcion == null ? null : opcion.getMeses());
    }
}
