export interface EmpleadoSueldoResponse {
  idEmpleado: number;
  sueldoContratoActual: number | null;
  nombres: string | null;
  apellidos: string | null;
  tipoDocumento: string | null;
  numeroDocumento: string | null;
  rolPrincipal: string | null;
}
