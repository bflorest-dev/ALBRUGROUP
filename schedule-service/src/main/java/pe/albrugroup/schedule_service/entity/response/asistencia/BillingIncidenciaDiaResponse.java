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
        Integer minutosJornada,
        // Rework 70 (liquidacion de horas): mismos valores que el detalle diario del expediente.
        // Objetivo del dia (modalidad; 0 en feriado/descanso/descanso medico, el PERMISO no lo baja).
        Integer minutosObjetivoDia,
        // Marcacionales netas topadas (concepto 3) y operativas (concepto 4); 0 si hubo cierre forzado.
        Integer minutosMarcacionales,
        Integer minutosOperativos,
        Boolean laborable
) {
    /** Copia con las horas del expediente para ese dia. */
    public BillingIncidenciaDiaResponse conHoras(Integer objetivo, Integer marcacionales, Integer operativos, Boolean laborable) {
        return new BillingIncidenciaDiaResponse(fecha, falta, tardanza, ingresoTarde, minutosTarde, minutosExtra,
                minutosTrabajados, minutosJornada, objetivo, marcacionales, operativos, laborable);
    }
}
