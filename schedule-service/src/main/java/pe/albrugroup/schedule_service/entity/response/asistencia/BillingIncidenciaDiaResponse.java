package pe.albrugroup.schedule_service.entity.response.asistencia;

import java.time.LocalDate;

public record BillingIncidenciaDiaResponse(
        LocalDate fecha,
        boolean falta,
        boolean tardanza,
        // Llego despues de su hora de entrada SIN aplicar la tolerancia (minutos > 0). "tardanza"
        // usa la tolerancia (es la descontable); esto es el hecho crudo que el bono de puntualidad
        // necesita: un solo ingreso tarde, aunque sea 1 minuto, descalifica el bono.
        boolean ingresoTarde,
        Integer minutosTarde,
        Integer minutosExtra,
        Integer minutosTrabajados,
        Integer minutosJornada
) {
}
