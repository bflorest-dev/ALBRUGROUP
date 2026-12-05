export interface RegistrarContratoRequest {
  idPostulacion?: number | null;
  categoriaPersonal?: 'ESTRUCTURAL' | 'OPERATIVO' | 'MANTENIMIENTO';
  puestoTrabajo?: string | null;
  regimen: string;
  modalidad: string;
  seguroSalud?: string | null;
  sistemaPensiones?: string | null;
  sueldoBase?: number | null;
  fechaInicio: string;
  fechaFin?: string | null;
}
