/** Un empleo (persona x empresa contratista). Cada empleo tiene su propio idEmpleado. */
export interface EmpleoResumenResponse {
  idEmpleado: number;
  idEmpresaContratista: number;
  empresaContratista: string;
  estadoOperativo: string;
}

/** Identidad de la persona, compartida por todos sus empleos (reworks/62). */
export interface PersonaResponse {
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
  distrito: string;
  direccion: string;
  listaNegra: boolean;
  empleos: EmpleoResumenResponse[];
}
