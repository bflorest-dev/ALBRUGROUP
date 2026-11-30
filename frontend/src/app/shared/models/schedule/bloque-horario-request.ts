export interface BloqueHorarioRequest {
  dia: string;
  horaEntrada: string;
  horaSalida: string;
  inicioAlmuerzo: string | null;
  finAlmuerzo: string | null;
  laborable: boolean;
  /** Solo aplica a descansos (laborable=false): el principal libera un día del objetivo mensual. */
  descansoPrincipal?: boolean;
}
