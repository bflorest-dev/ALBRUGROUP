package pe.albrugroup.rrhh_service.entity.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ContratoPlanillaResponse(
        Long idContrato,
        String modalidad,
        // Categoria del contrato (OPERATIVO/ESTRUCTURAL/MANTENIMIENTO). billing la usa como capa de
        // elegibilidad de bonos: los de asistencia solo aplican a OPERATIVO.
        String categoriaPersonal,
        BigDecimal sueldoBasico,
        LocalDate fechaInicio,
        LocalDate fechaFin
) {
}
