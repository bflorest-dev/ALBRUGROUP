package pe.albrugroup.billing_service.entity.response;

import pe.albrugroup.billing_service.entity.enums.BaseHoras;

import java.time.Instant;

public record LiquidacionHorasResponse(
        Long id,
        Long idEmpleado,
        Integer anio,
        Integer mes,
        BaseHoras baseHoras,
        String registradoPor,
        Instant registradoAt
) {
}
