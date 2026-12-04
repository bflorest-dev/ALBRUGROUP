export interface EventoResponse {
  id: number;
  idPostulacion: number;
  idEmpleadoResponsable: number;
  etapa: string;
  accion: string;
  motivoBaja?: string | null;
  estadoBandejaAnterior?: string | null;
  modalidadContacto: string | null;
  idTipificacion: number | null;
  idSubtipificacion: number | null;
  tipificacion: string | null;
  subtipificacion: string | null;
  observacion: string | null;
  fechaHoraGestion: string | null;
  createdAt: string;
}
