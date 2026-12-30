export interface CumplimientoResumenEmpleadoResponse {
  idEmpleado: number;
  diasLaborables: number;
  diasConRegistro: number;
  diasSinRegistro: number;
  diasCerrados: number;
  cantidadTardanzas: number;
  cantidadFaltas: number;
  minutosObjetivo: number;
  minutosTrabajados: number;
  minutosBalance: number;
  minutosServiciosAcumulados: number;
  cantidadDiasConExcesoServicios: number;
}

export interface CumplimientoResumenResponse {
  desde: string;
  hasta: string;
  empleados: CumplimientoResumenEmpleadoResponse[];
}

export interface CumplimientoDetalleDiaResponse {
  fecha: string;
  laborable: boolean;
  /** Tipo del día no laborable (FERIADO/VACACIONES/DESCANSO_MEDICO/PERMISO) cuando el día es libre por
   *  declaración; null si es laborable o si el día libre viene del horario base (descanso) o excepción genérica. */
  tipoDiaNoLaborable: string | null;
  /** Motivo/comentario de la declaración que liberó el día, cuando existe. */
  motivoDiaNoLaborable: string | null;
  horaEntradaEstablecida: string | null;
  horaEntradaAsistencia: string | null;
  horaSalidaEstablecida: string | null;
  horaSalidaAsistencia: string | null;
  salidaForzada: boolean;
  jornadaCerrada: boolean;
  marcacionEditadaAdministrativamente: boolean;
  marcacionEditadaPor: number | null;
  marcacionEditadaAt: string | null;
  minutosObjetivoDia: number;
  minutosProgramadoDia: number;
  minutosTrabajados: number;
  minutosTrabajadosMarcacion: number;
  minutosBalance: number;
  minutosServiciosAcumulados: number;
  excedioServicios: boolean;
  tardanza: boolean;
  /** Minutos de retraso crudos del día: max(0, ingreso − entrada establecida), sin tolerancia. */
  minutosRetrasoDia: number;
  /** Minutos de tardanza del día: retraso penalizado por la tolerancia (0 si retraso < 5; si no, retraso − 4). */
  minutosTardanzaDia: number;
  inicioAlmuerzoProgramado: string | null;
  finAlmuerzoProgramado: string | null;
  almuerzoRealInicio: string | null;
  almuerzoRealFin: string | null;
  minutosExtra: number;
  minutosCompensados: number;
  tramos: TramoAsistenciaResponse[];
}

export type OrigenTramo =
  | 'BASE'
  | 'AMPLIACION'
  | 'REEMPLAZO_BASE'
  | 'JORNADA_EXTRAORDINARIA'
  | 'TRAMO_ADICIONAL';

export interface TramoAsistenciaResponse {
  origen: OrigenTramo;
  horaEntradaEstablecida: string | null;
  horaSalidaEstablecida: string | null;
  horaEntradaAsistencia: string | null;
  horaSalidaAsistencia: string | null;
  minutosObjetivo: number;
  minutosTrabajados: number;
  motivo: string | null;
  creadoPor: number | null;
}

export interface MetricasAsistencia {
  presentes: number;
  faltas: number;
  tardanzas: number;
  feriados: number;
  descansosMedicos: number;
  permisos: number;
  vacaciones: number;
  descansoBase: number;
  faltasCompletas: number;
  faltasSinSalida: number;
  minutosRetraso: number;
  minutosTardanza: number;
  objetivo: number;
  programadas: number;
  marcacionales: number;
  operativas: number;
  balanceMarcacional: number;
  balanceOperacional: number;
}

export interface MetricasAsistenciaEmpleado {
  idEmpleado: number;
  metricas: MetricasAsistencia;
}

export interface CumplimientoDetalleEmpleadoResponse extends MetricasAsistenciaEmpleado {
  dias: CumplimientoDetalleDiaResponse[];
}

export interface CumplimientoDetalleResponse {
  desde: string;
  hasta: string;
  empleados: CumplimientoDetalleEmpleadoResponse[];
}

export interface EstadoMonitorResponse {
  idEmpleado: number;
  fecha: string;
  idHorario?: number | null;
  tieneHorarioVigente: boolean;
  laborableHoy: boolean;
  esperadoHoy: boolean;
  tieneRegistroHoy: boolean;
  estadoActual?: string | null;
  operativo: boolean;
  entradaProgramada?: string | null;
  [key: string]: unknown;
}
