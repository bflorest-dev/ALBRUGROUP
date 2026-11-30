export type EstadoAsistenciaCapacitacion = 'ASISTIO' | 'NO_ASISTIO';

export interface AsistenciaCapacitacionResponse {
  id: number;
  idPostulacion: number;
  fecha: string;
  estado: EstadoAsistenciaCapacitacion;
  observacion?: string | null;
  idEmpleadoRegistrador?: number | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}
