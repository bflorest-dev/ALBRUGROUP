import '@angular/compiler';
import { describe, expect, it } from 'vitest';
import { CumplimientoDetalleDiaResponse } from '../../../../shared/models/schedule/cumplimiento-response';
import {
  personalAttendanceBalanceLabel,
  personalAttendanceCanEditDay,
  personalAttendanceCanReprogramDay,
  personalAttendanceDayState
} from './personal-attendance-panel.component';

const baseDay: CumplimientoDetalleDiaResponse = {
  fecha: '2026-09-10',
  laborable: true,
  tipoDiaNoLaborable: null,
  motivoDiaNoLaborable: null,
  horaEntradaEstablecida: '09:00:00',
  horaEntradaAsistencia: '09:00:00',
  horaSalidaEstablecida: '18:00:00',
  horaSalidaAsistencia: '18:00:00',
  salidaForzada: false,
  jornadaCerrada: true,
  marcacionEditadaAdministrativamente: false,
  marcacionEditadaPor: null,
  marcacionEditadaAt: null,
  minutosObjetivoDia: 540,
  minutosProgramadoDia: 540,
  minutosTrabajados: 540,
  minutosTrabajadosMarcacion: 480,
  minutosBalance: 0,
  minutosServiciosAcumulados: 0,
  excedioServicios: false,
  tardanza: false,
  minutosRetrasoDia: 0,
  minutosTardanzaDia: 0,
  inicioAlmuerzoProgramado: null,
  finAlmuerzoProgramado: null,
  almuerzoRealInicio: null,
  almuerzoRealFin: null,
  minutosExtra: 0,
  minutosCompensados: 0,
  tramos: []
};

describe('presentación de asistencia en PERSONAL', () => {
  it('clasifica los estados principales del registro diario', () => {
    expect(personalAttendanceDayState({ ...baseDay, laborable: false }, '2026-09-23')).toBe('libre');
    expect(personalAttendanceDayState({ ...baseDay, laborable: false, tipoDiaNoLaborable: 'FERIADO' }, '2026-09-23')).toBe('feriado');
    expect(personalAttendanceDayState({ ...baseDay, laborable: false, tipoDiaNoLaborable: 'DESCANSO_MEDICO' }, '2026-09-23')).toBe('medico');
    expect(personalAttendanceDayState({ ...baseDay, fecha: '2026-09-24', horaEntradaAsistencia: null }, '2026-09-23')).toBe('futuro');
    expect(personalAttendanceDayState({ ...baseDay, fecha: '2026-09-23', horaEntradaAsistencia: null }, '2026-09-23')).toBe('pendiente');
    expect(personalAttendanceDayState({ ...baseDay, horaEntradaAsistencia: null }, '2026-09-23')).toBe('falta');
    expect(personalAttendanceDayState({ ...baseDay, salidaForzada: true }, '2026-09-23')).toBe('falta-sin-salida');
    expect(personalAttendanceDayState({ ...baseDay, salidaForzada: true, tardanza: true }, '2026-09-23')).toBe('falta-sin-salida');
    // Dia actual con entrada y jornada abierta (sin salida) = EN CURSO, nunca falta.
    expect(personalAttendanceDayState({ ...baseDay, fecha: '2026-09-23', horaSalidaAsistencia: null }, '2026-09-23')).toBe('en-curso');
    // Dia actual ya completado (con salida real) = presente, no en curso.
    expect(personalAttendanceDayState({ ...baseDay, fecha: '2026-09-23' }, '2026-09-23')).toBe('presente');
    expect(personalAttendanceDayState({ ...baseDay, tardanza: true }, '2026-09-23')).toBe('tardanza');
  });

  it('mantiene el balance en cero o negativo y separa las duraciones positivas', () => {
    expect(personalAttendanceBalanceLabel(120)).toBe('0 h');
    expect(personalAttendanceBalanceLabel(-90)).toBe('−1 h 30 min');
  });

  it('solo habilita la acción para administradores con horario efectivo', () => {
    expect(personalAttendanceCanEditDay(baseDay, true)).toBe(true);
    expect(personalAttendanceCanEditDay({ ...baseDay, horaEntradaEstablecida: null, tramos: [] }, true)).toBe(false);
    expect(personalAttendanceCanEditDay(baseDay, false)).toBe(false);
  });

  it('habilita reprogramar desde hoy y reserva fechas pasadas para administradores', () => {
    expect(personalAttendanceCanReprogramDay({ fecha: '2026-09-23' }, true, false, '2026-09-23')).toBe(true);
    expect(personalAttendanceCanReprogramDay({ fecha: '2026-09-22' }, true, false, '2026-09-23')).toBe(false);
    expect(personalAttendanceCanReprogramDay({ fecha: '2026-09-22' }, true, true, '2026-09-23')).toBe(true);
    expect(personalAttendanceCanReprogramDay({ fecha: '2026-09-23' }, false, true, '2026-09-23')).toBe(false);
  });
});
