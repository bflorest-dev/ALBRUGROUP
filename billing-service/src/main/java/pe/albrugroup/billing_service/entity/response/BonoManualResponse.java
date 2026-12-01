package pe.albrugroup.billing_service.entity.response;

import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.math.BigDecimal;
import java.time.Instant;

public record BonoManualResponse(
        Long id,
        Long idEmpleado,
        Integer anio,
        Integer mes,
        TipoBono tipoBono,
        BigDecimal monto,
        String registradoPor,
        Instant registradoAt
) {
}
