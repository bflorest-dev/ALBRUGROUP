import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { FormArray, FormControl, FormGroup } from '@angular/forms';
import { catchError, firstValueFrom, forkJoin, of, timeout } from 'rxjs';
import { AttendanceService } from '../../../core/services/attendance.service';
import { ScheduleAdjustmentService } from '../../../core/services/schedule-adjustment.service';
import { JornadaEfectivaPeriodoResponse } from '../../models/schedule/jornada-efectiva-periodo-response';
import { ScheduleWeekEditorComponent } from '../schedule-week-editor/schedule-week-editor.component';
import { CumplimientoDetalleDiaResponse } from '../../models/schedule/cumplimiento-response';
import { HorarioMesResponse, HorarioMesVigenciaResponse } from '../../models/schedule/horario-mes-response';
import { resumirFaltasTardanzas } from '../../utils/asistencia-faltas-tardanzas';
import { formatApiErrorMessage } from '../../utils/api-error.utils';
import {
  PersonalAttendanceDayState,
  personalAttendanceBalanceLabel,
  personalAttendanceDayState
} from '../../../features/personal/components/personal-attendance-panel/personal-attendance-panel.component';

const REQUEST_TIMEOUT_MS = 20_000;

const WEEK_ORDER = ['LUNES', 'MARTES', 'MIERCOLES', 'JUEVES', 'VIERNES', 'SABADO', 'DOMINGO'];
const WEEK_LABEL: Record<string, string> = {
  LUNES: 'Lun', MARTES: 'Mar', MIERCOLES: 'Mié', JUEVES: 'Jue', VIERNES: 'Vie', SABADO: 'Sáb', DOMINGO: 'Dom'
};
const MODALIDAD_LABEL: Record<string, string> = {
  PART_TIME: 'Part time', SEMI_FULL: 'Semi full', FULL_TIME: 'Full time', SUPER_FULL: 'Super full'
};
const CHANGE_LABEL: Record<string, string> = {
  CAMBIO_COMPLETO: 'Cambio de horario',
  DIA_LIBRE: 'Día libre',
  COMPENSACION: 'Compensación',
  AMPLIACION: 'Ampliación',
  FERIADO: 'Feriado',
  VACACIONES: 'Vacaciones',
  DESCANSO_MEDICO: 'Descanso médico',
  PERMISO: 'Permiso'
};
const STATE_LABEL: Record<PersonalAttendanceDayState, string> = {
  libre: 'Descanso', feriado: 'Feriado', vacaciones: 'Vacaciones', medico: 'D. médico', permiso: 'Permiso',
  pendiente: 'Pendiente', 'en-curso': 'En curso', futuro: 'Próximo', falta: 'Falta', 'falta-sin-salida': 'Sin salida',
  tardanza: 'Tardanza', presente: 'Presente', extra: 'Jornada extra'
};

type CategoriaPersonal = 'ESTRUCTURAL' | 'OPERATIVO' | 'MANTENIMIENTO' | null;

interface MonthOption { value: string; label: string; }
interface WeekRow { dia: string; label: string; horario: string; almuerzo: string; laborable: boolean; }
interface ScheduleBlock { id: number; modalidad: string; vigencia: string; semana: WeekRow[]; vigenciaRaw: HorarioMesVigenciaResponse; }
interface ChangeRow { fecha: string; fechaLabel: string; tipo: string; detalle: string; motivo: string; libre: boolean; }
interface DayRow {
  fecha: string; fechaLabel: string; state: PersonalAttendanceDayState; stateLabel: string;
  programado: string; marcaciones: string; nota: string; balance: number;
}

/**
 * "Mi horario": vista de solo lectura, común a todos los empleados, de su horario vigente, los cambios del
 * mes y su asistencia diaria (mes actual o anterior). Versión compacta del expediente de /app/personal:
 * reutiliza sus reglas de estado del día y el timeline del tab Horario (en modo lectura) para no divergir.
 *
 * Balance: OPERATIVO ve el balance operacional (concepto 4); cualquier otro contrato, el marcacional
 * (concepto 3). Al empleado solo se le muestra "Balance".
 */
@Component({
  selector: 'app-my-schedule-drawer',
  standalone: true,
  imports: [ScheduleWeekEditorComponent],
  templateUrl: './my-schedule-drawer.component.html',
  styleUrl: './my-schedule-drawer.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown.escape)': 'close()' }
})
export class MyScheduleDrawerComponent {
  private readonly attendanceService = inject(AttendanceService);
  private readonly adjustmentService = inject(ScheduleAdjustmentService);

  readonly displayName = input('');

  protected readonly visible = signal(false);
  protected readonly month = signal(monthValue(0));
  protected readonly isLoading = signal(false);
  protected readonly error = signal('');
  protected readonly scheduleError = signal('');
  protected readonly days = signal<CumplimientoDetalleDiaResponse[]>([]);
  protected readonly horario = signal<HorarioMesResponse | null>(null);
  protected readonly categoria = signal<CategoriaPersonal>(null);
  /** Semana operativa actual con sus cambios efectivos (igual que el tab Horario del admin). */
  protected readonly jornadaPeriodo = signal<JornadaEfectivaPeriodoResponse | null>(null);
  protected readonly changesOpen = signal(false);
  /** La semana efectiva solo aplica al mes en curso; un mes pasado muestra el horario base de su vigencia. */
  protected readonly weekPeriod = computed(() => this.month() === monthValue(0) ? this.jornadaPeriodo() : null);
  private loadSequence = 0;
  private weekLoadedFor: number | null = null;

  protected readonly monthOptions: MonthOption[] = [monthValue(-1), monthValue(0)]
    .map((value) => ({ value, label: monthLabel(value) }));

  protected readonly metrics = computed(() => {
    const today = todayValue();
    const days = this.days();
    const operativo = this.categoria() === 'OPERATIVO';
    let presentes = 0;
    let balance = 0;
    for (const day of days) {
      if (!day.laborable) continue;
      if (!day.salidaForzada && day.horaEntradaAsistencia) presentes += 1;
      if (countsForBalance(day, today)) balance += dayBalance(day, operativo);
    }
    const { faltas, tardanzas } = resumirFaltasTardanzas(days, today);
    return { presentes, faltas, tardanzas, balance, balanceLabel: personalAttendanceBalanceLabel(balance) };
  });

  /** Vigencias del mes, la más reciente primero: la primera se muestra, las anteriores van plegadas. */
  protected readonly schedules = computed<ScheduleBlock[]>(() =>
    [...(this.horario()?.vigencias ?? [])]
      .sort((a, b) => b.fechaInicio.localeCompare(a.fechaInicio))
      .map((vigencia) => toScheduleBlock(vigencia))
  );
  protected readonly currentSchedule = computed(() => this.schedules()[0] ?? null);
  protected readonly previousSchedules = computed(() => this.schedules().slice(1));

  /** Form de solo lectura para el timeline (respaldo si no carga la semana efectiva). */
  protected readonly weekForm = computed(() => {
    const vigencia = this.currentSchedule()?.vigenciaRaw;
    if (!vigencia) return null;
    const byDay = new Map(vigencia.detallesBase.map((detail) => [detail.dia, detail]));
    return new FormGroup({
      fechaInicio: new FormControl(vigencia.fechaInicio),
      compensable: new FormControl(String(vigencia.compensable)),
      modoAvanzado: new FormControl('true'),
      detalles: new FormArray(WEEK_ORDER.map((dia) => {
        const detail = byDay.get(dia);
        return new FormGroup({
          dia: new FormControl(dia),
          horaEntrada: new FormControl(detail?.horaEntrada?.slice(0, 5) ?? ''),
          horaSalida: new FormControl(detail?.horaSalida?.slice(0, 5) ?? ''),
          inicioAlmuerzo: new FormControl(detail?.inicioAlmuerzo?.slice(0, 5) ?? ''),
          finAlmuerzo: new FormControl(detail?.finAlmuerzo?.slice(0, 5) ?? ''),
          laborable: new FormControl(detail?.laborable ? 'true' : 'false'),
          descansoPrincipal: new FormControl('false')
        });
      }))
    });
  });

  protected readonly changes = computed<ChangeRow[]>(() => {
    const byDate = new Map<string, ChangeRow>();
    for (const vigencia of this.horario()?.vigencias ?? []) {
      for (const mod of vigencia.modificaciones ?? []) {
        const libre = mod.tipo === 'DIA_LIBRE' || mod.laborable === false;
        byDate.set(mod.fecha, {
          fecha: mod.fecha,
          fechaLabel: dayLabel(mod.fecha),
          tipo: CHANGE_LABEL[mod.tipo] ?? 'Modificación',
          detalle: libre ? 'No se trabaja' : range(mod.horaEntrada ?? null, mod.horaSalida ?? null),
          motivo: mod.motivo ?? '',
          libre
        });
      }
    }
    // Días liberados por declaración (feriado, vacaciones, permiso, descanso médico): la etiqueta del tipo
    // declarado es más útil para el empleado que el "día libre" genérico de la excepción.
    for (const day of this.days()) {
      if (!day.tipoDiaNoLaborable) continue;
      const previous = byDate.get(day.fecha);
      byDate.set(day.fecha, {
        fecha: day.fecha,
        fechaLabel: dayLabel(day.fecha),
        tipo: CHANGE_LABEL[day.tipoDiaNoLaborable] ?? 'Día libre',
        detalle: 'No se trabaja',
        motivo: day.motivoDiaNoLaborable ?? previous?.motivo ?? '',
        libre: true
      });
    }
    return [...byDate.values()].sort((a, b) => a.fecha.localeCompare(b.fecha));
  });

  /** Registro diario: solo días ya transcurridos (lo futuro está en el horario), el más reciente primero. */
  protected readonly dayRows = computed<DayRow[]>(() => {
    const today = todayValue();
    const operativo = this.categoria() === 'OPERATIVO';
    return this.days()
      .filter((day) => day.fecha <= today)
      .map((day) => {
        const state = personalAttendanceDayState(day, today);
        return {
          fecha: day.fecha,
          fechaLabel: dayLabel(day.fecha),
          state,
          stateLabel: STATE_LABEL[state],
          programado: day.laborable ? range(day.horaEntradaEstablecida, day.horaSalidaEstablecida) : '—',
          marcaciones: marksLabel(day),
          nota: day.salidaForzada ? 'Sin marca de salida' : '',
          balance: day.laborable && countsForBalance(day, today) ? dayBalance(day, operativo) : 0
        };
      })
      .reverse();
  });

  open(): void {
    this.visible.set(true);
    this.changesOpen.set(false);
    this.month.set(monthValue(0));
    this.weekLoadedFor = null;
    this.jornadaPeriodo.set(null);
    void this.load();
  }

  close(): void {
    if (!this.visible()) return;
    // Escape primero cierra el panel de cambios, luego el drawer.
    if (this.changesOpen()) {
      this.changesOpen.set(false);
      return;
    }
    this.visible.set(false);
    this.loadSequence += 1;
  }

  protected toggleChanges(): void {
    this.changesOpen.update((open) => !open);
  }

  protected selectMonth(value: string): void {
    if (value === this.month() || this.isLoading()) return;
    this.month.set(value);
    void this.load();
  }

  protected retry(): void {
    void this.load();
  }

  protected balanceLabel(minutes: number): string {
    return personalAttendanceBalanceLabel(minutes);
  }

  private async load(): Promise<void> {
    const sequence = ++this.loadSequence;
    const [anio, mes] = this.month().split('-').map(Number);
    this.isLoading.set(true);
    this.error.set('');
    this.scheduleError.set('');
    this.days.set([]);
    this.horario.set(null);
    try {
      const result = await firstValueFrom(forkJoin({
        cumplimiento: this.attendanceService.getMiCumplimiento(anio, mes).pipe(timeout(REQUEST_TIMEOUT_MS)),
        // El horario es secundario: si falla, se muestra igual el registro de asistencia.
        categoria: this.attendanceService.getMiCategoriaPersonal().pipe(
          timeout(REQUEST_TIMEOUT_MS),
          catchError(() => of({ categoriaPersonal: null as CategoriaPersonal }))
        ),
        horario: this.attendanceService.getHorarioMes(anio, mes).pipe(
          timeout(REQUEST_TIMEOUT_MS),
          catchError((error: HttpErrorResponse) => {
            if (sequence === this.loadSequence) {
              this.scheduleError.set(formatApiErrorMessage(error, 'No se pudo cargar tu horario.'));
            }
            return of(null);
          })
        )
      }));
      if (sequence !== this.loadSequence) return;
      this.days.set(result.cumplimiento?.dias ?? []);
      this.categoria.set(result.categoria?.categoriaPersonal ?? null);
      this.horario.set(result.horario);
      if (result.horario?.idEmpleado) void this.loadWeek(result.horario.idEmpleado);
    } catch (error) {
      if (sequence === this.loadSequence) {
        this.error.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo cargar tu asistencia.'));
      }
    } finally {
      if (sequence === this.loadSequence) this.isLoading.set(false);
    }
  }

  /** Semana operativa actual (lun–dom) con cambios efectivos: no depende del mes consultado. */
  private async loadWeek(idEmpleado: number): Promise<void> {
    if (this.weekLoadedFor === idEmpleado) return;
    this.weekLoadedFor = idEmpleado;
    const { desde, hasta } = currentWeek();
    try {
      const periodo = await firstValueFrom(
        this.adjustmentService.getJornadaPeriodo(idEmpleado, desde, hasta).pipe(timeout(REQUEST_TIMEOUT_MS))
      );
      if (this.visible()) this.jornadaPeriodo.set(periodo);
    } catch {
      // Sin semana efectiva el timeline muestra el horario base (form).
      this.weekLoadedFor = null;
    }
  }
}

/** Hoy solo cuenta para el balance cuando la jornada ya cerró (no "en curso" ni "pendiente"). */
function countsForBalance(day: CumplimientoDetalleDiaResponse, today: string): boolean {
  if (day.fecha < today) return true;
  if (day.fecha > today) return false;
  const state = personalAttendanceDayState(day, today);
  return state !== 'en-curso' && state !== 'pendiente';
}

/**
 * Déficit del día vs lo programado (mismo criterio que el expediente): operacional (concepto 4) para
 * contratos OPERATIVO, marcacional (concepto 3) para el resto.
 */
function dayBalance(day: CumplimientoDetalleDiaResponse, operativo: boolean): number {
  const cumplido = Math.max((operativo ? day.minutosTrabajados : day.minutosTrabajadosMarcacion) ?? 0, 0);
  const programado = Math.max(day.minutosProgramadoDia ?? 0, 0);
  return Math.min(cumplido - programado, 0);
}

function toScheduleBlock(vigencia: HorarioMesVigenciaResponse): ScheduleBlock {
  const byDay = new Map(vigencia.detallesBase.map((detail) => [detail.dia, detail]));
  const days = WEEK_ORDER.map((dia) => {
    const detail = byDay.get(dia);
    const laborable = !!detail?.laborable && !!detail.horaEntrada;
    return {
      dia,
      laborable,
      horario: laborable ? range(detail!.horaEntrada, detail!.horaSalida) : 'Descanso',
      almuerzo: laborable && detail!.inicioAlmuerzo ? range(detail!.inicioAlmuerzo, detail!.finAlmuerzo) : ''
    };
  });
  // Agrupa días consecutivos con el mismo horario: "Lun – Sáb 13:00 – 18:00", "Dom Descanso".
  const semana: WeekRow[] = [];
  let start = 0;
  for (let i = 1; i <= days.length; i += 1) {
    const prev = days[i - 1];
    const current = days[i];
    if (current && current.horario === prev.horario && current.almuerzo === prev.almuerzo) continue;
    const first = days[start];
    semana.push({
      dia: first.dia,
      label: start === i - 1 ? WEEK_LABEL[first.dia] : `${WEEK_LABEL[first.dia]} – ${WEEK_LABEL[prev.dia]}`,
      laborable: first.laborable,
      horario: first.horario,
      almuerzo: first.almuerzo
    });
    start = i;
  }
  const desde = shortDate(vigencia.fechaInicio);
  const vigenciaLabel = vigencia.fechaFin ? `Del ${desde} al ${shortDate(vigencia.fechaFin)}` : `Desde el ${desde}`;
  return {
    id: vigencia.idHorario,
    modalidad: MODALIDAD_LABEL[vigencia.modalidad] ?? vigencia.modalidad?.replace(/_/g, ' ').toLowerCase() ?? '',
    vigencia: vigenciaLabel,
    semana,
    vigenciaRaw: vigencia
  };
}

function marksLabel(day: CumplimientoDetalleDiaResponse): string {
  if (!day.horaEntradaAsistencia) return '—';
  const exit = day.horaSalidaAsistencia && !day.salidaForzada ? time(day.horaSalidaAsistencia) : '—';
  return `${time(day.horaEntradaAsistencia)} – ${exit}`;
}

function range(start: string | null, end: string | null): string {
  if (!start) return '—';
  return `${time(start)} – ${end ? time(end) : '—'}`;
}

function time(value: string): string {
  // Acepta "HH:mm:ss" o "yyyy-MM-ddTHH:mm:ss".
  const clock = value.includes('T') ? value.split('T')[1] : value;
  return clock.slice(0, 5);
}

function dayLabel(date: string): string {
  const [year, month, day] = date.split('-').map(Number);
  const weekday = new Intl.DateTimeFormat('es-PE', { weekday: 'short' }).format(new Date(year, month - 1, day));
  return `${weekday.replace('.', '')} ${String(day).padStart(2, '0')}/${String(month).padStart(2, '0')}`;
}

function shortDate(date: string): string {
  const [year, month, day] = date.split('-');
  return `${day}/${month}/${year}`;
}

function monthValue(offset: number): string {
  const now = new Date();
  const date = new Date(now.getFullYear(), now.getMonth() + offset, 1);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`;
}

function monthLabel(value: string): string {
  const [year, month] = value.split('-').map(Number);
  const label = new Intl.DateTimeFormat('es-PE', { month: 'long' }).format(new Date(year, month - 1, 1));
  return label.charAt(0).toUpperCase() + label.slice(1);
}

function todayValue(): string {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}

function currentWeek(): { desde: string; hasta: string } {
  const now = new Date();
  const monday = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 12);
  const dow = monday.getDay();
  monday.setDate(monday.getDate() - (dow === 0 ? 6 : dow - 1));
  const sunday = new Date(monday);
  sunday.setDate(monday.getDate() + 6);
  const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  return { desde: iso(monday), hasta: iso(sunday) };
}
