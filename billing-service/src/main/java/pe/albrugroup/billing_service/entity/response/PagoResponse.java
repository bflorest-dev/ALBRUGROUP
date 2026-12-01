package pe.albrugroup.billing_service.entity.response;

import java.math.BigDecimal;
import java.time.Instant;

public record PagoResponse(
        Long idEmpleado,
        Integer anio,
        Integer mes,
        BigDecimal montoCalculado,
        BigDecimal montoReal,
        String comentario,
        Instant fechaPago,
        String registradoPor
) {
}
