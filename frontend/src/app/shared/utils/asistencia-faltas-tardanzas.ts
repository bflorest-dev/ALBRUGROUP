import { CumplimientoDetalleDiaResponse } from '../models/schedule/cumplimiento-response';

/** Faltas y tardanzas de un rango de días, con las reglas del tab Asistencia de /app/personal. */
export interface FaltasTardanzas {
  faltas: number;
  /** No asistió (día laborable ya pasado sin entrada). */
  faltasCompletas: number;
  /** Entró pero no marcó salida (cierre forzado): cuenta como falta. */
  faltasSinSalida: number;
  /** Días con tardanza (retraso >= tolerancia). */
  tardanzas: number;
  /** Minutos de retraso crudos, sin tolerancia. */
  minutosRetraso: number;
  /** Minutos de tardanza con tolerancia. */
  minutosTardanza: number;
}

/**
 * Fuente única para faltas y tardanzas a partir del detalle diario de cumplimiento
 * (POST /schedule/revision/asistencia/cumplimiento/detalle). La usan el drawer de Personal y
 * Comisión Mensual: si cambia una regla aquí, cambia en ambos.
 * Los días no laborables (descanso, feriado, permiso, vacaciones, descanso médico) no cuentan.
 * El día de hoy sin entrada todavía no es falta.
 */
export function resumirFaltasTardanzas(days: CumplimientoDetalleDiaResponse[], today: string): FaltasTardanzas {
  let faltasCompletas = 0;
  let faltasSinSalida = 0;
  let tardanzas = 0;
  let minutosRetraso = 0;
  let minutosTardanza = 0;

  for (const day of days) {
    if (!day.laborable) continue;
    if (day.salidaForzada) {
      faltasSinSalida += 1;
    } else if (day.horaEntradaAsistencia) {
      if (day.tardanza) tardanzas += 1;
      minutosRetraso += Math.max(day.minutosRetrasoDia ?? 0, 0);
      minutosTardanza += Math.max(day.minutosTardanzaDia ?? 0, 0);
    } else if (day.fecha < today) {
      faltasCompletas += 1;
    }
  }

  return {
    faltas: faltasCompletas + faltasSinSalida,
    faltasCompletas,
    faltasSinSalida,
    tardanzas,
    minutosRetraso,
    minutosTardanza
  };
}
