/** Origen de un lead (catalogo `GET /leads/origenes`). */
export interface OrigenResponse {
  id: number;
  codigo: string;
  nombre: string;
  esOrganico: boolean;
  esCampana: boolean;
}
