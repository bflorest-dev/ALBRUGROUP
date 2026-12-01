package pe.albrugroup.billing_service.entity.response;

import pe.albrugroup.billing_service.entity.enums.TipoBono;

/** Estado de asignacion de un bono para un empleado: el bono y si lo tiene asignado (activo). */
public record EmpleadoBonoResponse(
        TipoBono tipoBono,
        String nombre,
        boolean asignado
) {
}
