export interface ReporteEmpleado {
  idEmpleado: number;
  nombreAgencia: string | null;
  nombres: string | null;
  apellidoPaterno: string | null;
  apellidoMaterno: string | null;
  correoPersonal: string | null;
  celularPersonal: string | null;
  tipoDocumento: string | null;
  numeroDocumento: string | null;
  direccion: string | null;
  fechaNacimiento: string | null;
}
