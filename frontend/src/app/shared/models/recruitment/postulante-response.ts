export interface PostulanteResponse {
  id: number;
  nombres: string;
  apellidos: string;
  tipoDocumento: string;
  documento: string;
  celular: string;
  numeroExclusivoLlamadas?: string | null;
  usuarioMeta?: string | null;
  fechaNacimiento: string;
  esListaNegra: boolean;
  createdAt: string;
  updatedAt: string;
}
