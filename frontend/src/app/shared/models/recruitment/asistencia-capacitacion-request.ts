import { EstadoAsistenciaCapacitacion } from './asistencia-capacitacion-response';

export interface AsistenciaCapacitacionRequest {
  idPostulacion: number;
  fecha: string;
  estado: EstadoAsistenciaCapacitacion;
  observacion?: string | null;
}

export interface RegistrarAsistenciasCapacitacionRequest {
  registros: AsistenciaCapacitacionRequest[];
}
