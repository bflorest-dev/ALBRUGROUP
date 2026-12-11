import { EmpleoResumenResponse } from './persona-response';

export interface EmpleadoResponse {
  id: number;
  nombres: string;
  apellidos: string;
  tipoDocumento: string;
  numeroDocumento: string;
  nacionalidad: string;
  fechaNacimiento: string;
  estadoCivil: string;
  tieneHijos: boolean;
  celularPersonal: string;
  correoPersonal: string;
  celularCorporativo?: string | null;
  correoCorporativo?: string | null;
  origen: string;
  distrito: string;
  direccion: string;
  banco: string;
  cuentaBancaria: string;
  cuentaInterbancaria: string;
  cuentaPropia: boolean;
  parentesco?: string | null;
  celularTransferencia?: string | null;
  idEmpresaContratista?: number | null;
  empresaContratista?: string | null;
  estadoOperativo: string;
  compania?: string | null;
  listaNegra: boolean;
  /** Persona del empleo y sus otros empleos en otras empresas (reworks/62). */
  idPersona?: number | null;
  otrosEmpleos?: EmpleoResumenResponse[] | null;
  createdAt: string;
  updatedAt: string;
}
