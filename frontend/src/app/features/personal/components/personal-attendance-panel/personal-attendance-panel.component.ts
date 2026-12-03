import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, untracked } from '@angular/core';
import { TooltipModule } from 'primeng/tooltip';
import { CumplimientoDetalleDiaResponse } from '../../../../shared/models/schedule/cumplimiento-response';
import { AttendanceDayReportComponent } from '../../../rrhh/asistencia/components/attendance-day-report/attendance-day-report.component';
import { AttendanceMarksEditorComponent } from '../attendance-marks-editor/attendance-marks-editor.component';
import { PersonalAttendanceFacade } from '../../facades/personal-attendance.facade';
import {
  CorregirMarcacionesRequest,
  CrearMarcacionAdministrativaRequest
} from '../../../../shared/models/schedule/marcacion-editable-response';

export type PersonalAttendanceDayState =
  | 'libre' | 'feriado' | 'vacaciones' | 'medico' | 'permiso'
  | 'pendiente' | 'en-curso' | 'futuro' | 'falta' | 'falta-sin-salida' | 'tardanza' | 'presente' | 'extra';

function diaLibreState(tipo: string | null): PersonalAttendanceDayState {
  switch (tipo) {
    case 'FERIADO': return 'feriado';
    case 'VACACIONES': return 'vacaciones';
    case 'DESCANSO_MEDICO': return 'medico';
    case 'PERMISO': return 'permiso';
    default: return 'libre'; // descanso base, excepción genérica o tipo histórico (DESCANSO_EQUIPO)
  }
}

export function personalAttendanceDayState(day: CumplimientoDetalleDiaResponse, today = currentDateValue()): PersonalAttendanceDayState {
  if (!day.laborable) return diaLibreState(day.tipoDiaNoLaborable);
  if (day.fecha > today) return 'futuro';
  if (!day.horaEntradaAsistencia && day.fecha === today && day.horaEntradaEstablecida) return 'pendiente';
  if (!day.horaEntradaAsistencia) return 'falta';
  // Dia actual con entrada marcada y jornada aun abierta (sin salida real ni cierre forzado):
  // esta EN CURSO, no es falta. El cierre forzado solo aplica a dias ya terminados.
  if (day.fecha === today && !day.horaSalidaAsistencia && !day.salidaForzada) return 'en-curso';
  // Entro pero no marco salida (cierre forzado = "salida automatica"): la nueva logica lo cuenta
  // como falta sin salida, no como presente. Coincide con faltasSinSalida de la facade.
  if (day.salidaForzada) return 'falta-sin-salida';
  if (day.minutosExtra > 0 && !day.horaEntradaEstablecida) return 'extra';
  if (day.tardanza) return 'tardanza';
  return 'presente';
}

export function personalAttendanceBalanceLabel(minutes: number): string {
  const deficit = Math.max(0, Math.abs(Math.min(minutes, 0)));
  if (!deficit) return '0 h';
  const hours = Math.floor(deficit / 60);
  const rest = deficit % 60;
  if (!hours) return `−${rest} min`;
  if (!rest) return `−${hours} h`;
  return `−${hours} h ${rest} min`;
}

export function personalAttendanceCanEditDay(
  day: CumplimientoDetalleDiaResponse,
  canEdit: boolean
): boolean {
  return canEdit && (!!day.horaEntradaEstablecida || (day.tramos?.length ?? 0) > 0);
}

export function personalAttendanceCanReprogramDay(
  day: Pick<CumplimientoDetalleDiaResponse, 'fecha'>,
  canReprogram: boolean,
  canApplyRetroactive: boolean,
  today = currentDateValue()
): boolean {
  return canReprogram && (day.fecha >= today || canApplyRetroactive);
}

export function personalAttendanceDurationLabel(minutes: number): string {
  const value = Math.max(0, minutes);
  if (!value) return '0';
  const hours = Math.floor(value / 60);
  const rest = value % 60;
  if (!hours) return `${rest} min`;
  if (!rest) return `${hours} h`;
  return `${hours} h ${rest} min`;
}

/** Arma el HTML del tooltip de desglose (tarjeta oscura estilo Métricas). Valores internos, sin input de usuario. */
function tipCard(title: string, rows: ReadonlyArray<readonly [string, string | number]>): string {
  const items = rows
    .map(([label, value]) => `<span class="att-tip__row">${label}<b>${value}</b></span>`)
    .join('');
  return `<div class="att-tip__title">${title}</div><div class="att-tip__grid">${items}</div>`;
}

@Component({
  selector: 'app-personal-attendance-panel',
  standalone: true,
  imports: [TooltipModule, AttendanceDayReportComponent, AttendanceMarksEditorComponent],
  templateUrl: './personal-attendance-panel.component.html',
  styleUrl: './personal-attendance-panel.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PersonalAttendancePanelComponent {
  readonly employeeId = input(0);
  readonly employeeNames = input<Record<number, string>>({});
  readonly canReprogram = input(false);
  readonly canApplyRetroactive = input(false);
  readonly reprogramRequested = output<string>();
  protected readonly attendance = inject(PersonalAttendanceFacade);

  // Desgloses para los tooltips de las celdas (computed = ref estable, cumple PITFALLS #5).
  protected readonly presentesTip = computed(() => {
    const m = this.attendance.metrics();
    return tipCard('Días libres (no cuentan como presente)', [
      ['Feriados', m.feriados],
      ['Descansos médicos', m.descansosMedicos],
      ['Permisos', m.permisos],
      ['Vacaciones', m.vacaciones],
      ['Descanso base', m.descansoBase]
    ]);
  });

  protected readonly faltasTip = computed(() => {
    const m = this.attendance.metrics();
    return tipCard('Faltas', [
      ['Completas (no asistió)', m.faltasCompletas],
      ['Sin marcar salida', m.faltasSinSalida]
    ]);
  });

  protected readonly tardanzasTip = computed(() => {
    const m = this.attendance.metrics();
    return tipCard('Tardanzas (tolerancia 5 min)', [
      ['Días con tardanza', m.tardanzas],
      ['Minutos de retraso', `${m.minutosRetraso} min`],
      ['Minutos de tardanza', `${m.minutosTardanza} min`]
    ]);
  });

  constructor() {
    effect(() => {
      const employeeId = this.employeeId();
      this.attendance.canDisplayOperationalData();
      untracked(() => {
        if (employeeId) this.attendance.open(employeeId);
        else this.attendance.reset();
      });
    });
  }

  protected setMonth(value: string): void {
    this.attendance.setMonth(value);
  }

  protected retry(): void {
    void this.attendance.retry();
  }

  protected toggleDay(date: string): void {
    void this.attendance.toggleDay(date);
  }

  protected openEditor(event: Event, date: string): void {
    event.stopPropagation();
    void this.attendance.openEditDay(date);
  }

  protected openReprogram(event: Event, date: string): void {
    event.stopPropagation();
    if (!this.canReprogramDay({ fecha: date })) return;
    this.reprogramRequested.emit(date);
  }

  protected cancelEditor(): void {
    this.attendance.cancelEditDay();
  }

  protected saveEditor(date: string, request: CorregirMarcacionesRequest): void {
    void this.attendance.saveMarcaciones(date, request);
  }

  protected createEditor(date: string, request: CrearMarcacionAdministrativaRequest): void {
    void this.attendance.createMarcacionAdministrativa(date, request);
  }

  protected canEditDay(day: CumplimientoDetalleDiaResponse): boolean {
    return personalAttendanceCanEditDay(day, this.attendance.canEditMarcaciones());
  }

  protected canReprogramDay(day: Pick<CumplimientoDetalleDiaResponse, 'fecha'>): boolean {
    return personalAttendanceCanReprogramDay(day, this.canReprogram(), this.canApplyRetroactive());
  }

  protected retryDay(): void {
    void this.attendance.retryDay();
  }

  protected dayState(day: CumplimientoDetalleDiaResponse): PersonalAttendanceDayState {
    return personalAttendanceDayState(day);
  }

  protected dayStateLabel(day: CumplimientoDetalleDiaResponse): string {
    const labels: Record<PersonalAttendanceDayState, string> = {
      libre: 'Libre',
      feriado: 'Feriado',
      vacaciones: 'Vacaciones',
      medico: 'D. Médico',
      permiso: 'Permiso',
      pendiente: 'Pendiente',
      'en-curso': 'En curso',
      futuro: 'Futuro',
      falta: 'Falta',
      'falta-sin-salida': 'Falta',
      tardanza: 'Tardanza',
      presente: 'Presente',
      extra: 'Jornada extra'
    };
    return labels[this.dayState(day)];
  }

  protected dayDate(day: string): string {
    const [year, month, date] = day.split('-').map(Number);
    if (!year || !month || !date) return day;
    const weekday = new Intl.DateTimeFormat('es-PE', { weekday: 'short' }).format(new Date(year, month - 1, date));
    return `${weekday.replace('.', '')} ${String(date).padStart(2, '0')}/${String(month).padStart(2, '0')}`;
  }

  protected monthLabel(month: string): string {
    const [year, monthNumber] = month.split('-').map(Number);
    if (!year || !monthNumber) return month;
    return new Intl.DateTimeFormat('es-PE', { month: 'long', year: 'numeric' })
      .format(new Date(year, monthNumber - 1, 1));
  }

  protected monthStatus(month: string): string {
    const current = currentMonthValue();
    if (month < current) return 'Mes cerrado';
    if (month > current) return 'Mes futuro';
    return 'Mes actual';
  }

  protected scheduleLabel(day: CumplimientoDetalleDiaResponse): string {
    if (!day.laborable) return '—';
    return this.range(day.horaEntradaEstablecida, day.horaSalidaEstablecida);
  }

  protected connectionLabel(day: CumplimientoDetalleDiaResponse): string {
    if (!day.horaEntradaAsistencia) return '—';
    const exit = day.horaSalidaAsistencia && !day.salidaForzada ? this.time(day.horaSalidaAsistencia) : '—';
    return `${this.time(day.horaEntradaAsistencia)} – ${exit}`;
  }

  protected lunchLabel(day: CumplimientoDetalleDiaResponse, actual = false): string {
    const start = actual ? day.almuerzoRealInicio : day.inicioAlmuerzoProgramado;
    const end = actual ? day.almuerzoRealFin : day.finAlmuerzoProgramado;
    return start ? this.range(start, end) : '';
  }

  protected balanceLabel(minutes: number): string {
    return personalAttendanceBalanceLabel(minutes);
  }

  protected durationLabel(minutes: number): string {
    return personalAttendanceDurationLabel(minutes);
  }

  protected trackDay(_: number, day: CumplimientoDetalleDiaResponse): string {
    return day.fecha;
  }

  protected administrativeEditLabel(day: CumplimientoDetalleDiaResponse): string {
    if (!day.marcacionEditadaAdministrativamente) return '';
    const editorId = day.marcacionEditadaPor;
    if (editorId == null) return 'Editada administrativamente; autor histórico no disponible';
    const editorName = this.employeeNames()[editorId] ?? `Empleado #${editorId}`;
    return `Editada administrativamente por ${editorName}`;
  }

  private range(start: string | null, end: string | null): string {
    if (!start) return '—';
    return `${this.time(start)} – ${end ? this.time(end) : '—'}`;
  }

  private time(value: string): string {
    return value.slice(0, 5);
  }
}

function currentDateValue(): string {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}

function currentMonthValue(): string {
  return currentDateValue().slice(0, 7);
}
