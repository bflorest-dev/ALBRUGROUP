package pe.albrugroup.billing_service.entity.response;

import pe.albrugroup.billing_service.entity.enums.TipoBono;

public record BonoResponse(
        Long id,
        TipoBono tipoBono,
        String nombre,
        boolean activo
) {
}
