export interface ContratoResponse {
  id: number;
  idEmpleado: number;
  categoriaPersonal?: 'ESTRUCTURAL' | 'OPERATIVO' | 'MANTENIMIENTO';
  puestoTrabajo: string;
  regimen: string;
  modalidad: string;
  seguroSalud?: string | null;
  sistemaPensiones?: string | null;
  sueldoBase: number | null;
  fechaInicio: string;
  fechaFin?: string | null;
  createdAt: string;
  updatedAt: string;
}
