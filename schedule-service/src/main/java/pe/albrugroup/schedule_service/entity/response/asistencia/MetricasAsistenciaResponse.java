package pe.albrugroup.schedule_service.entity.response.asistencia;

import java.time.LocalDate;
import java.util.List;

/** Indicadores del expediente, calculados sobre el detalle diario del periodo. */
public record MetricasAsistenciaResponse(
        int presentes, int faltas, int tardanzas,
        int feriados, int descansosMedicos, int permisos, int vacaciones, int descansoBase,
        int faltasCompletas, int faltasSinSalida, int minutosRetraso, int minutosTardanza,
        int objetivo, int programadas, int marcacionales, int operativas,
        int balanceMarcacional, int balanceOperacional
) {
    public static MetricasAsistenciaResponse desdeDias(List<CumplimientoDetalleDiaResponse> dias, LocalDate hoy) {
        int presentes = 0, tardanzas = 0;
        int feriados = 0, descansosMedicos = 0, permisos = 0, vacaciones = 0, descansoBase = 0;
        int faltasCompletas = 0, faltasSinSalida = 0, retraso = 0, demora = 0;
        int objetivo = 0, programadas = 0, marcacionales = 0, operativas = 0;
        int balanceMarcacional = 0, balanceOperacional = 0;

        for (CumplimientoDetalleDiaResponse dia : dias) {
            int marcacionalDia = minutos(dia.getMinutosTrabajadosMarcacion());
            int operativoDia = minutos(dia.getMinutosTrabajados());
            objetivo += minutos(dia.getMinutosObjetivoDia());
            marcacionales += marcacionalDia;
            operativas += operativoDia;

            if (!Boolean.TRUE.equals(dia.getLaborable())) {
                String tipo = dia.getTipoDiaNoLaborable();
                switch (tipo == null ? "" : tipo) {
                    case "FERIADO" -> feriados++;
                    case "DESCANSO_MEDICO" -> descansosMedicos++;
                    case "PERMISO" -> permisos++;
                    case "VACACIONES" -> vacaciones++;
                    default -> descansoBase++;
                }
                continue;
            }

            int programadoDia = minutos(dia.getMinutosProgramadoDia());
            programadas += programadoDia;
            if (Boolean.TRUE.equals(dia.getSalidaForzada())) {
                faltasSinSalida++;
            } else if (dia.getHoraEntradaAsistencia() != null) {
                presentes++;
                if (Boolean.TRUE.equals(dia.getTardanza())) tardanzas++;
                retraso += minutos(dia.getMinutosRetrasoDia());
                demora += minutos(dia.getMinutosTardanzaDia());
            } else if (dia.getFecha().isBefore(hoy)) {
                faltasCompletas++;
            }

            // Un superávit de un día no cancela el déficit de otro.
            if (!dia.getFecha().isAfter(hoy)) {
                balanceMarcacional += Math.min(marcacionalDia - programadoDia, 0);
                balanceOperacional += Math.min(operativoDia - programadoDia, 0);
            }
        }

        return new MetricasAsistenciaResponse(
                presentes, faltasCompletas + faltasSinSalida, tardanzas,
                feriados, descansosMedicos, permisos, vacaciones, descansoBase,
                faltasCompletas, faltasSinSalida, retraso, demora, objetivo, programadas,
                marcacionales, operativas, balanceMarcacional, balanceOperacional);
    }

    private static int minutos(Integer valor) {
        return valor == null ? 0 : Math.max(valor, 0);
    }
}
