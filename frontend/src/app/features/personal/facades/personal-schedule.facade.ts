import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { firstValueFrom, timeout } from 'rxjs';
import { AttendanceService } from '../../../core/services/attendance.service';
import { OperationalGateService } from '../../../core/services/operational-gate.service';
import { ScheduleAdjustmentService } from '../../../core/services/schedule-adjustment.service';
import { SessionService } from '../../../core/services/session.service';
import { AdminRrhhService } from '../../admin/services/admin-rrhh.service';
import { RrhhAsistenciaService } from '../../rrhh/asistencia/services/rrhh-asistencia.service';
import { ContratoResponse } from '../../../shared/models/rrhh/contrato-response';
import { CorregirHorarioRequest } from '../../../shared/models/schedule/corregir-horario-request';
import { DeclararDiaNoLaborableRequest, TipoDiaNoLaborable } from '../../../shared/models/schedule/dia-no-laborable-request';
import { HorarioResponse } from '../../../shared/models/schedule/horario-response';
import { AjusteJornadaRequest, JornadaEfectivaResponse, RazonAjuste, RegistrarAjusteV2Request } from '../../../shared/models/schedule/jornada-efectiva-response';
import {
  JornadaEfectivaPeriodoDiaResponse,
  JornadaEfectivaPeriodoResponse
} from '../../../shared/models/schedule/jornada-efectiva-periodo-response';
import { ReporteDiaResponse } from '../../../shared/models/schedule/reporte-dia-response';
import { RegistrarExcepcionHorarioRequest } from '../../../shared/models/schedule/registrar-excepcion-horario-request';
import { RegistrarHorarioRequest } from '../../../shared/models/schedule/registrar-horario-request';
import { ReemplazarHorarioRequest } from '../../../shared/models/schedule/reemplazar-horario-request';
import { formatApiErrorMessage } from '../../../shared/utils/api-error.utils';

const REQUEST_TIMEOUT_MS = 20_000;
const DAYS = ['LUNES', 'MARTES', 'MIERCOLES', 'JUEVES', 'VIERNES', 'SABADO', 'DOMINGO'];
const MODALITIES_WITHOUT_LUNCH = new Set(['PART_TIME', 'SEMI_FULL']);

export type ScheduleHistoryKind = 'actual' | 'futuro' | 'anterior';

export interface PersonalScheduleHistoryItem {
  schedule: HorarioResponse;
  kind: ScheduleHistoryKind;
  label: string;
  range: string;
  validity: string;
  restDay: string;
}

export type CorrectionAction = 'today' | 'tomorrow' | 'today-and-tomorrow' | 'custom';
export type ScheduleSaveDecision = 'corregir' | 'reemplazar';

@Injectable()
export class PersonalScheduleFacade {
  private readonly service = inject(AdminRrhhService);
  private readonly adjustmentService = inject(ScheduleAdjustmentService);
  private readonly attendanceService = inject(AttendanceService);
  private readonly attendanceReviewService = inject(RrhhAsistenciaService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly gate = inject(OperationalGateService).createGate('personal-schedule');
  private readonly session = inject(SessionService);

  private employeeId = 0;
  private contract: ContratoResponse | null = null;
  private editingSchedule: HorarioResponse | null = null;
  private pendingCorrection: {
    schedule: HorarioResponse;
    request: ReemplazarHorarioRequest;
  } | null = null;

  readonly schedule = signal<HorarioResponse | null>(null);
  readonly jornadaPeriodo = signal<JornadaEfectivaPeriodoResponse | null>(null);
  readonly isLoadingJornadaPeriodo = signal(false);
  readonly jornadaPeriodoError = signal('');
  readonly specificScheduleDay = signal<JornadaEfectivaPeriodoDiaResponse | null>(null);
  readonly isLoadingSpecificScheduleDay = signal(false);
  readonly specificScheduleDayError = signal('');
  readonly showEffectiveChanges = signal(true);
  readonly history = signal<HorarioResponse[]>([]);
  readonly isLoadingHistory = signal(false);
  readonly historyError = signal('');
  readonly isSaving = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly correctionVisible = signal(false);
  readonly correctionReason = signal('Corrección administrativa');
  readonly correctionDate = signal(this.tomorrow());
  readonly isApplyingCorrection = signal(false);
  readonly saveDecisionVisible = signal(false);
  readonly isDeleting = signal(false);
  readonly isCreatingFutureSchedule = signal(false);
  readonly editorKey = signal(0);

  readonly adjustmentDate = signal(this.today());
  readonly adjustmentJornada = signal<JornadaEfectivaResponse | null>(null);
  readonly adjustmentReport = signal<ReporteDiaResponse | null>(null);
  readonly isLoadingAdjustment = signal(false);
  readonly isSavingAdjustment = signal(false);
  readonly adjustmentError = signal('');
  readonly adjustmentReportError = signal('');
  readonly adjustmentSuccess = signal('');
  readonly monthlyBalanceMinutes = signal<number | null>(null);
  readonly isLoadingMonthlyBalance = signal(false);
  readonly monthlyBalanceError = signal('');
  readonly monthlyDebtMinutes = computed(() => Math.max(0, -(this.monthlyBalanceMinutes() ?? 0)));

  readonly canMutateOperationalData = this.gate.canMutateOperationalData;
  readonly blockedMessage = this.gate.blockedMessage;
  readonly canApplyRetroactiveCorrection = computed(() => this.session.getActiveRole() === 'ADMINISTRADOR');
  readonly canEditScheduleWithoutContract = computed(() => this.session.hasRole('ADMINISTRADOR'));

  readonly form = this.formBuilder.nonNullable.group({
    fechaInicio: [this.tomorrow(), [Validators.required]],
    compensable: ['true', [Validators.required]],
    horaEntrada: ['09:00', [Validators.required]],
    horaSalida: ['18:00', [Validators.required]],
    inicioAlmuerzo: ['13:00'],
    finAlmuerzo: ['14:00'],
    modoAvanzado: ['true', [Validators.required]],
    detalles: this.formBuilder.nonNullable.array(this.buildDefaultRows())
  });

  readonly historyItems = computed<PersonalScheduleHistoryItem[]>(() => {
    const today = this.today();
    return this.history().map((schedule) => {
      const kind: ScheduleHistoryKind = schedule.fechaInicio > today
        ? 'futuro'
        : schedule.fechaFin && schedule.fechaFin < today
          ? 'anterior'
          : 'actual';
      const restDay = this.restDaysLabel(schedule);
      return {
        schedule,
        kind,
        label: kind === 'actual' ? 'Actual' : kind === 'futuro' ? 'Futuro' : 'Anterior',
        range: this.scheduleRange(schedule),
        validity: `${schedule.fechaInicio} — ${schedule.fechaFin ?? 'vigente'}`,
        restDay: this.labelDay(restDay)
      };
    });
  });

  requiresLunch(): boolean {
    const modalidad = this.contract?.modalidad ?? this.editingSchedule?.modalidad ?? this.schedule()?.modalidad ?? 'FULL_TIME';
    return !MODALITIES_WITHOUT_LUNCH.has(modalidad);
  }

  initialize(employeeId: number, contract: ContratoResponse | null, schedule: HorarioResponse | null): void {
    this.employeeId = employeeId;
    this.contract = contract;
    this.schedule.set(schedule);
    this.jornadaPeriodo.set(null);
    this.jornadaPeriodoError.set('');
    this.clearSpecificScheduleDay();
    this.showEffectiveChanges.set(true);
    this.editingSchedule = schedule;
    this.isCreatingFutureSchedule.set(false);
    this.saveDecisionVisible.set(false);
    this.clearMessages();
    this.closeCorrection();
    this.resetAdjustmentState();
    void this.loadMonthlyBalance(employeeId);
    void this.loadJornadaPeriodo(employeeId);
    this.resetForm(schedule);
    void this.loadHistory(employeeId);
  }

  reset(): void {
    this.employeeId = 0;
    this.contract = null;
    this.editingSchedule = null;
    this.isCreatingFutureSchedule.set(false);
    this.saveDecisionVisible.set(false);
    this.schedule.set(null);
    this.jornadaPeriodo.set(null);
    this.isLoadingJornadaPeriodo.set(false);
    this.jornadaPeriodoError.set('');
    this.clearSpecificScheduleDay();
    this.showEffectiveChanges.set(true);
    this.history.set([]);
    this.historyError.set('');
    this.resetForm(null);
    this.clearMessages();
    this.closeCorrection();
    this.resetAdjustmentState();
    this.monthlyBalanceMinutes.set(null);
    this.monthlyBalanceError.set('');
  }

  openEditor(schedule: HorarioResponse | null = this.schedule()): void {
    this.editingSchedule = schedule;
    this.isCreatingFutureSchedule.set(false);
    this.saveDecisionVisible.set(false);
    this.resetForm(schedule);
    this.clearMessages();
    this.closeCorrection();
  }

  openFutureSchedule(): void {
    this.editingSchedule = null;
    this.isCreatingFutureSchedule.set(true);
    this.saveDecisionVisible.set(false);
    this.resetForm(this.schedule());
    this.form.controls.fechaInicio.setValue(this.tomorrow());
    this.clearMessages();
    this.closeCorrection();
  }

  closeEditor(): void {
    this.clearMessages();
    this.closeCorrection();
    this.saveDecisionVisible.set(false);
    this.isCreatingFutureSchedule.set(false);
    this.editingSchedule = this.schedule();
    this.resetForm(this.schedule());
  }

  setCorrectionReason(value: string): void {
    this.correctionReason.set(value);
  }

  setCorrectionDate(value: string): void {
    this.correctionDate.set(value);
  }

  cancelCorrection(): void {
    this.closeCorrection();
    this.error.set('');
  }

  async loadHistory(employeeId = this.employeeId): Promise<void> {
    if (!employeeId) return;
    this.isLoadingHistory.set(true);
    this.historyError.set('');
    try {
      const page = await firstValueFrom(
        this.service.listarHistoricoHorarios(employeeId).pipe(timeout(REQUEST_TIMEOUT_MS))
      );
      this.history.set(page.content ?? []);
    } catch (error) {
      this.history.set([]);
      this.historyError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo cargar el historial de horarios.'));
    } finally {
      this.isLoadingHistory.set(false);
    }
  }

  async loadJornadaPeriodo(employeeId = this.employeeId): Promise<void> {
    if (!employeeId) return;
    const { desde, hasta } = this.currentOperationalWeek();
    this.isLoadingJornadaPeriodo.set(true);
    this.jornadaPeriodoError.set('');
    try {
      const periodo = await firstValueFrom(
        this.adjustmentService.getJornadaPeriodo(employeeId, desde, hasta).pipe(timeout(REQUEST_TIMEOUT_MS))
      );
      this.jornadaPeriodo.set(periodo);
    } catch (error) {
      this.jornadaPeriodo.set(null);
      this.jornadaPeriodoError.set(
        formatApiErrorMessage(error as HttpErrorResponse, 'No pudimos cargar los cambios de esta semana.')
      );
    } finally {
      this.isLoadingJornadaPeriodo.set(false);
    }
  }

  async loadSpecificScheduleDay(
    fecha: string,
    employeeId = this.employeeId
  ): Promise<JornadaEfectivaPeriodoDiaResponse | null> {
    if (!employeeId || !fecha) return null;
    this.isLoadingSpecificScheduleDay.set(true);
    this.specificScheduleDayError.set('');
    try {
      const periodo = await firstValueFrom(
        this.adjustmentService
          .getJornadaPeriodo(employeeId, fecha, fecha)
          .pipe(timeout(REQUEST_TIMEOUT_MS))
      );
      const day = periodo.dias.find((item) => item.fecha === fecha) ?? null;
      if (!day?.idHorario) {
        this.specificScheduleDay.set(null);
        this.specificScheduleDayError.set('La fecha seleccionada no tiene un horario vigente.');
        return null;
      }
      this.specificScheduleDay.set(day);
      return day;
    } catch (error) {
      this.specificScheduleDay.set(null);
      this.specificScheduleDayError.set(
        formatApiErrorMessage(error as HttpErrorResponse, 'No fue posible cargar el horario de esa fecha.')
      );
      return null;
    } finally {
      this.isLoadingSpecificScheduleDay.set(false);
    }
  }

  clearSpecificScheduleDay(): void {
    this.specificScheduleDay.set(null);
    this.isLoadingSpecificScheduleDay.set(false);
    this.specificScheduleDayError.set('');
  }

  setShowEffectiveChanges(value: boolean): void {
    this.showEffectiveChanges.set(value);
  }

  async save(): Promise<boolean> {
    if (!this.canMutateOperationalData()) {
      this.error.set(this.blockedMessage());
      return false;
    }

    if (!this.employeeId) return false;
    const current = this.isCreatingFutureSchedule() ? null : (this.editingSchedule ?? this.schedule());
    const canEditExistingWithoutContract = !!current && this.canEditScheduleWithoutContract();
    if (!this.contract && !canEditExistingWithoutContract) return false;
    this.form.updateValueAndValidity({ emitEvent: false });
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set('Completa los datos del horario antes de guardar.');
      return false;
    }

    const raw = this.form.getRawValue();
    const fechaInicio = raw.fechaInicio;
    const contractStart = this.upcomingContractStart();
    if (contractStart && fechaInicio < contractStart) {
      this.error.set(`El contrato empieza el ${contractStart}: el horario no puede empezar antes.`);
      return false;
    }
    const baseSchedule = this.schedule();
    const retroactiveSchedule = current ?? (this.isCreatingFutureSchedule() ? baseSchedule : null);
    const isRetroactiveCorrection = !!retroactiveSchedule && fechaInicio <= this.today();
    const isRrhhSameDayFutureSchedule = this.isCreatingFutureSchedule()
      && !!baseSchedule
      && fechaInicio === this.today()
      && !this.canApplyRetroactiveCorrection();
    if (isRetroactiveCorrection && !isRrhhSameDayFutureSchedule && !this.canApplyRetroactiveCorrection()) {
      this.error.set(this.isCreatingFutureSchedule()
        ? 'RRHH solo puede crear un horario nuevo desde hoy o una fecha futura.'
        : 'Solo ADMINISTRADOR puede aplicar correcciones retroactivas.');
      return false;
    }

    this.isSaving.set(true);
    this.clearMessages();
    try {
      const request = this.buildRequest(this.contract?.modalidad ?? current?.modalidad ?? 'FULL_TIME');
      if (!current) {
        if (!this.contract) return false;
        if (
          this.isCreatingFutureSchedule()
          && baseSchedule
          && isRetroactiveCorrection
          && !isRrhhSameDayFutureSchedule
        ) {
          if (!fechaInicio || fechaInicio <= baseSchedule.fechaInicio) {
            this.error.set('La nueva vigencia debe empezar después del inicio del horario actual.');
            return false;
          }
          const replaced = await firstValueFrom(
            this.service.reemplazarHorario(baseSchedule.id, {
              ...request,
              fechaInicio,
              correccionRetroactiva: true
            } satisfies ReemplazarHorarioRequest).pipe(timeout(REQUEST_TIMEOUT_MS))
          );
          await this.finishMutation(replaced, 'Horario reemplazado correctamente. Se conservó la vigencia anterior.');
          return true;
        }

        const created = await firstValueFrom(
          this.service.registrarHorario({
            idEmpleado: this.employeeId,
            idContrato: this.contract.id,
            fechaInicio,
            ...request
          } satisfies RegistrarHorarioRequest).pipe(timeout(REQUEST_TIMEOUT_MS))
        );
        await this.finishMutation(created, 'Horario registrado correctamente.');
        return true;
      }

      // Si se mueve hacia adelante una vigencia retroactiva, la UI pide elegir entre
      // corregir el registro actual o crear una nueva versión para conservar el tramo anterior.
      if (
        isRetroactiveCorrection
        && fechaInicio !== current.fechaInicio
        && current.id === this.schedule()?.id
        && fechaInicio > current.fechaInicio
      ) {
        this.saveDecisionVisible.set(true);
        return false;
      }

      await this.persistSchedule(current, request, isRetroactiveCorrection, undefined);
      return !this.correctionVisible();
    } catch (error) {
      this.error.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo guardar el horario.'));
      return false;
    } finally {
      this.isSaving.set(false);
    }
  }

  async confirmSaveDecision(decision: ScheduleSaveDecision): Promise<boolean> {
    if (!this.saveDecisionVisible()) return false;

    const current = this.isCreatingFutureSchedule() ? null : (this.editingSchedule ?? this.schedule());
    if (!current) {
      this.saveDecisionVisible.set(false);
      return false;
    }

    this.isSaving.set(true);
    this.saveDecisionVisible.set(false);
    this.clearMessages();
    try {
      const raw = this.form.getRawValue();
      const fechaInicio = raw.fechaInicio;
      const request = this.buildRequest(this.contract?.modalidad ?? current.modalidad ?? 'FULL_TIME');
      const isRetroactiveCorrection = fechaInicio <= this.today();
      await this.persistSchedule(current, request, isRetroactiveCorrection, decision);
      return !this.correctionVisible();
    } catch (error) {
      this.error.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo guardar el horario.'));
      return false;
    } finally {
      this.isSaving.set(false);
    }
  }

  cancelSaveDecision(): void {
    this.saveDecisionVisible.set(false);
  }

  async deleteSchedule(schedule: HorarioResponse): Promise<boolean> {
    if (!this.canMutateOperationalData() || !this.employeeId || !schedule?.id) return false;

    if (schedule.id === this.schedule()?.id) {
      this.error.set('El horario vigente no se puede eliminar. Puedes editarlo o finalizarlo.');
      return false;
    }

    this.isDeleting.set(true);
    this.clearMessages();
    try {
      await firstValueFrom(this.service.eliminarHorario(schedule.id).pipe(timeout(REQUEST_TIMEOUT_MS)));
      this.success.set('Horario eliminado correctamente.');
      await this.loadHistory(this.employeeId);
      return true;
    } catch (error) {
      this.error.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo eliminar el horario.'));
      return false;
    } finally {
      this.isDeleting.set(false);
    }
  }

  private async persistSchedule(
    current: HorarioResponse,
    request: ReturnType<PersonalScheduleFacade['buildRequest']>,
    isRetroactiveCorrection: boolean,
    decision: ScheduleSaveDecision | undefined
  ): Promise<void> {
    const fechaInicio = this.form.controls.fechaInicio.value;
    if (decision === 'reemplazar') {
      const replaced = await firstValueFrom(
        this.service.reemplazarHorario(current.id, {
          ...request,
          fechaInicio,
          correccionRetroactiva: true
        } satisfies ReemplazarHorarioRequest).pipe(timeout(REQUEST_TIMEOUT_MS))
      );
      await this.finishMutation(replaced, 'Horario reemplazado correctamente. Se conservó la vigencia anterior.');
      return;
    }

    await this.correct(current, {
      ...request,
      correccionRetroactiva: isRetroactiveCorrection,
      ...(fechaInicio !== current.fechaInicio ? { fechaInicio } : {})
    });
  }

  async applyCorrection(action: CorrectionAction): Promise<boolean> {
    if (!this.canMutateOperationalData() || !this.pendingCorrection || !this.employeeId
      || (!this.contract && !this.canEditScheduleWithoutContract())) {
      return false;
    }

    const customDate = this.correctionDate();
    if (action === 'custom' && (!customDate || customDate <= this.today())) {
      this.error.set('La fecha debe ser posterior a hoy.');
      return false;
    }

    this.isApplyingCorrection.set(true);
    this.clearMessages();
    try {
      const { schedule, request } = this.pendingCorrection;
      if (action === 'today' || action === 'today-and-tomorrow') {
        await firstValueFrom(
          this.service.registrarExcepcionHorario(schedule.id, this.buildTodayException()).pipe(timeout(REQUEST_TIMEOUT_MS))
        );
      }

      if (action === 'tomorrow' || action === 'today-and-tomorrow' || action === 'custom') {
        const fechaInicio = action === 'custom' ? customDate : this.tomorrow();
        await firstValueFrom(
          this.service.reemplazarHorario(schedule.id, { ...request, fechaInicio }).pipe(timeout(REQUEST_TIMEOUT_MS))
        );
      }

      const refreshed = await firstValueFrom(
        this.service.getHorarioVigente(this.employeeId, this.today()).pipe(timeout(REQUEST_TIMEOUT_MS))
      );
      await this.finishMutation(refreshed, 'La corrección del horario fue aplicada correctamente.');
      this.closeCorrection();
      return true;
    } catch (error) {
      this.error.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo aplicar la corrección del horario.'));
      return false;
    } finally {
      this.isApplyingCorrection.set(false);
    }
  }

  async loadDayAdjustment(employeeId = this.employeeId, fecha = this.adjustmentDate()): Promise<void> {
    if (!employeeId || !fecha) return;
    this.adjustmentDate.set(fecha);
    this.isLoadingAdjustment.set(true);
    this.adjustmentError.set('');
    this.adjustmentReportError.set('');
    const [jornada, reporte] = await Promise.allSettled([
      firstValueFrom(this.adjustmentService.getJornada(employeeId, fecha).pipe(timeout(REQUEST_TIMEOUT_MS))),
      firstValueFrom(this.attendanceService.getReporteDia(employeeId, fecha).pipe(timeout(REQUEST_TIMEOUT_MS)))
    ]);

    if (jornada.status === 'fulfilled') {
      this.adjustmentJornada.set(jornada.value);
    } else {
      this.adjustmentJornada.set(null);
      this.adjustmentError.set(formatApiErrorMessage(jornada.reason as HttpErrorResponse, 'No fue posible cargar el horario de ese día.'));
    }
    if (reporte.status === 'fulfilled') {
      this.adjustmentReport.set(reporte.value);
    } else {
      this.adjustmentReport.set(null);
      this.adjustmentReportError.set(formatApiErrorMessage(reporte.reason as HttpErrorResponse, 'No fue posible cargar el detalle operativo de ese día.'));
    }
    this.isLoadingAdjustment.set(false);
  }

  private async loadMonthlyBalance(employeeId: number): Promise<void> {
    if (!employeeId) return;
    this.isLoadingMonthlyBalance.set(true);
    this.monthlyBalanceMinutes.set(null);
    this.monthlyBalanceError.set('');
    const { desde, hasta } = this.currentMonthRange();
    try {
      const detail = await firstValueFrom(
        this.attendanceReviewService
          .getCumplimientoDetalle({ empleadoIds: [employeeId], desde, hasta })
          .pipe(timeout(REQUEST_TIMEOUT_MS))
      );
      const days = detail.empleados.find((item) => item.idEmpleado === employeeId)?.dias ?? [];
      this.monthlyBalanceMinutes.set(days.reduce((total, day) => total + (day.minutosBalance ?? 0), 0));
    } catch (error) {
      this.monthlyBalanceMinutes.set(null);
      this.monthlyBalanceError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No fue posible consultar el saldo del mes.'));
    } finally {
      this.isLoadingMonthlyBalance.set(false);
    }
  }

  async submitDayExtension(requests: AjusteJornadaRequest[], razon: RazonAjuste): Promise<boolean> {
    if (!this.canMutateOperationalData() || !this.employeeId || !requests.length) return false;
    this.startAdjustmentSave();
    let saved = 0;
    try {
      for (const request of requests) {
        await firstValueFrom(this.adjustmentService.registrarV2(this.employeeId, { ...request, razon }).pipe(timeout(REQUEST_TIMEOUT_MS)));
        saved += 1;
      }
      this.adjustmentSuccess.set(razon === 'COMPENSACION' ? 'Compensación registrada.' : 'Horas extra registradas.');
      await this.finishAdjustmentMutation();
      return true;
    } catch (error) {
      const partial = saved ? ` (${saved} de ${requests.length} guardados)` : '';
      this.adjustmentError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo guardar el ajuste.') + partial);
      await this.loadDayAdjustment();
      return false;
    } finally {
      this.isSavingAdjustment.set(false);
    }
  }

  async submitCorrimiento(request: RegistrarAjusteV2Request): Promise<boolean> {
    const fecha = request.inicio.slice(0, 10);
    if (fecha < this.today() && !this.canApplyRetroactiveCorrection()) {
      this.adjustmentError.set('Solo ADMINISTRADOR puede correr horarios de fechas pasadas.');
      return false;
    }
    return this.submitSingleAdjustment({
      ...request,
      correccionRetroactiva: fecha < this.today() || undefined
    }, 'Horario corrido.');
  }

  async submitJornadaExtraordinaria(fecha: string, inicio: string, fin: string, motivo: string, razon: RazonAjuste): Promise<boolean> {
    // Jornada en un día liberado pasado: solo ADMIN, con autorización retroactiva explícita.
    const retroactiva = fecha < this.today() && this.canApplyRetroactiveCorrection();
    return this.submitSingleAdjustment({
      inicio: `${fecha}T${inicio}:00`,
      fin: `${fecha}T${fin}:00`,
      motivo,
      razon,
      correccionRetroactiva: retroactiva || undefined
    }, razon === 'COMPENSACION' ? 'Compensación registrada.' : 'Jornada habilitada.');
  }

  async submitLunchAdjustment(inicio: string | null, fin: string | null): Promise<boolean> {
    if (!this.canMutateOperationalData() || !this.employeeId) return false;
    this.startAdjustmentSave();
    try {
      await firstValueFrom(this.adjustmentService.ajustarAlmuerzo(this.employeeId, inicio, fin, this.adjustmentDate()).pipe(timeout(REQUEST_TIMEOUT_MS)));
      this.adjustmentSuccess.set(inicio ? 'Almuerzo del día actualizado.' : 'Almuerzo del día quitado.');
      await this.finishAdjustmentMutation();
      return true;
    } catch (error) {
      this.adjustmentError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo ajustar el almuerzo.'));
      return false;
    } finally {
      this.isSavingAdjustment.set(false);
    }
  }

  async submitDiaLibre(fecha: string, tipo: TipoDiaNoLaborable, motivo: string, global: boolean, hasta?: string): Promise<boolean> {
    if (!this.canMutateOperationalData() || !this.employeeId) return false;
    this.startAdjustmentSave();
    // Un feriado SIEMPRE es para todos (global), sin importar el flag del formulario.
    const esGlobal = global || tipo === 'FERIADO';
    const request: DeclararDiaNoLaborableRequest = {
      fecha,
      hasta: hasta && hasta !== fecha ? hasta : undefined,
      tipo,
      motivo,
      laborable: false,
      empleadoIds: esGlobal ? undefined : [this.employeeId]
    };
    try {
      await firstValueFrom(this.adjustmentService.declararDiaNoLaborable(request).pipe(timeout(REQUEST_TIMEOUT_MS)));
      this.adjustmentSuccess.set(esGlobal ? 'Excepción declarada para todos los empleados.' : 'Excepción declarada para este empleado.');
      await this.finishAdjustmentMutation();
      return true;
    } catch (error) {
      this.adjustmentError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo declarar la excepción.'));
      return false;
    } finally {
      this.isSavingAdjustment.set(false);
    }
  }

  async submitSingleDaySchedule(
    fecha: string,
    request: RegistrarExcepcionHorarioRequest
  ): Promise<boolean> {
    if (!this.canMutateOperationalData() || !this.employeeId) return false;
    if (!fecha) {
      this.adjustmentError.set('Selecciona la fecha que deseas reprogramar.');
      return false;
    }
    if (fecha < this.today() && !this.canApplyRetroactiveCorrection()) {
      this.adjustmentError.set('Solo ADMINISTRADOR puede modificar fechas pasadas.');
      return false;
    }
    const day = this.specificScheduleDay()?.fecha === fecha
      ? this.specificScheduleDay()
      : this.jornadaPeriodo()?.dias.find((item) => item.fecha === fecha) ?? null;
    const idHorario = day?.idHorario;
    if (!day || !idHorario) {
      this.adjustmentError.set('Este día no tiene un horario vigente sobre el que se pueda aplicar el cambio.');
      return false;
    }
    this.startAdjustmentSave();
    this.adjustmentDate.set(fecha);
    try {
      const existingException = day.cambios.find((change) =>
        change.tipo === 'EXCEPCION_HORARIO' && change.codigo === 'CAMBIO_COMPLETO'
      );
      if (existingException) {
        if (!existingException.id) {
          this.adjustmentError.set('La excepción existente no tiene un identificador válido para actualizarse.');
          return false;
        }
        await firstValueFrom(
          this.service
            .actualizarExcepcionHorario(idHorario, existingException.id, request)
            .pipe(timeout(REQUEST_TIMEOUT_MS))
        );
      } else {
        await firstValueFrom(
          this.service.registrarExcepcionHorario(idHorario, request).pipe(timeout(REQUEST_TIMEOUT_MS))
        );
      }
      this.adjustmentSuccess.set('El cambio del día fue guardado.');
      await this.finishAdjustmentMutation(fecha);
      return true;
    } catch (error) {
      this.adjustmentError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo guardar el cambio del día.'));
      return false;
    } finally {
      this.isSavingAdjustment.set(false);
    }
  }

  async resetDay(fecha: string): Promise<boolean> {
    if (!this.canMutateOperationalData() || !this.employeeId) return false;
    if (!fecha) {
      this.adjustmentError.set('Selecciona la fecha que deseas restablecer.');
      return false;
    }
    if (fecha < this.today() && !this.canApplyRetroactiveCorrection()) {
      this.adjustmentError.set('Solo ADMINISTRADOR puede restablecer fechas pasadas.');
      return false;
    }
    this.startAdjustmentSave();
    this.adjustmentDate.set(fecha);
    try {
      await firstValueFrom(
        this.adjustmentService.restablecerDia(this.employeeId, fecha).pipe(timeout(REQUEST_TIMEOUT_MS))
      );
      this.adjustmentSuccess.set('El horario base del día fue restablecido.');
      await this.finishAdjustmentMutation(fecha);
      return true;
    } catch (error) {
      this.adjustmentError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo restablecer el horario del día.'));
      return false;
    } finally {
      this.isSavingAdjustment.set(false);
    }
  }

  private async correct(schedule: HorarioResponse, request: CorregirHorarioRequest): Promise<void> {
    try {
      const corrected = await firstValueFrom(
        this.service.corregirHorario(schedule.id, request).pipe(timeout(REQUEST_TIMEOUT_MS))
      );
      await this.finishMutation(corrected, 'Horario corregido. Los cambios aplican desde la vigencia actual.');
    } catch (error) {
      if ((error as HttpErrorResponse)?.status === 409) {
        this.pendingCorrection = { schedule, request: { ...request, fechaInicio: schedule.fechaInicio } };
        this.correctionReason.set('Corrección administrativa');
        this.correctionDate.set(this.tomorrow());
        this.correctionVisible.set(true);
        return;
      }
      throw error;
    }
  }

  private async submitSingleAdjustment(request: RegistrarAjusteV2Request, success: string): Promise<boolean> {
    if (!this.canMutateOperationalData() || !this.employeeId) return false;
    this.startAdjustmentSave();
    try {
      await firstValueFrom(this.adjustmentService.registrarV2(this.employeeId, request).pipe(timeout(REQUEST_TIMEOUT_MS)));
      this.adjustmentSuccess.set(success);
      await this.finishAdjustmentMutation();
      return true;
    } catch (error) {
      this.adjustmentError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo guardar el ajuste.'));
      return false;
    } finally {
      this.isSavingAdjustment.set(false);
    }
  }

  private async finishAdjustmentMutation(fecha = this.adjustmentDate()): Promise<void> {
    if (!this.employeeId) return;
    try {
      this.schedule.set(await firstValueFrom(this.service.getHorarioVigente(this.employeeId).pipe(timeout(REQUEST_TIMEOUT_MS))));
      const specificDate = this.specificScheduleDay()?.fecha;
      await Promise.all([
        this.loadHistory(this.employeeId),
        this.loadJornadaPeriodo(this.employeeId),
        specificDate ? this.loadSpecificScheduleDay(specificDate, this.employeeId) : Promise.resolve(null)
      ]);
    } finally {
      await this.loadDayAdjustment(this.employeeId, fecha);
    }
  }

  private startAdjustmentSave(): void {
    this.isSavingAdjustment.set(true);
    this.adjustmentError.set('');
    this.adjustmentSuccess.set('');
  }

  private resetAdjustmentState(): void {
    this.adjustmentDate.set(this.today());
    this.adjustmentJornada.set(null);
    this.adjustmentReport.set(null);
    this.isLoadingAdjustment.set(false);
    this.isSavingAdjustment.set(false);
    this.adjustmentError.set('');
    this.adjustmentReportError.set('');
    this.adjustmentSuccess.set('');
  }

  private currentMonthRange(): { desde: string; hasta: string } {
    const now = new Date();
    const year = now.getFullYear();
    const month = now.getMonth();
    const pad = (value: number) => String(value).padStart(2, '0');
    return {
      desde: `${year}-${pad(month + 1)}-01`,
      hasta: `${year}-${pad(month + 1)}-${pad(new Date(year, month + 1, 0).getDate())}`
    };
  }

  private currentOperationalWeek(): { desde: string; hasta: string } {
    const [year, month, day] = this.today().split('-').map(Number);
    const monday = new Date(year, month - 1, day, 12);
    const dayOfWeek = monday.getDay();
    const daysFromMonday = dayOfWeek === 0 ? 6 : dayOfWeek - 1;
    monday.setDate(monday.getDate() - daysFromMonday);
    const sunday = new Date(monday);
    sunday.setDate(monday.getDate() + 6);
    return {
      desde: this.formatDate(monday),
      hasta: this.formatDate(sunday)
    };
  }

  private formatDate(value: Date): string {
    const pad = (part: number) => String(part).padStart(2, '0');
    return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}`;
  }

  private async finishMutation(schedule: HorarioResponse, message: string): Promise<void> {
    this.schedule.set(schedule);
    this.isCreatingFutureSchedule.set(false);
    this.success.set(message);
    this.error.set('');
    await Promise.all([
      this.loadHistory(this.employeeId),
      this.loadJornadaPeriodo(this.employeeId)
    ]);
  }

  private buildRequest(modalidad: string): {
    modalidad: string;
    compensable: boolean;
    detalles: Array<{
      dia: string;
      horaEntrada: string;
      horaSalida: string;
      inicioAlmuerzo: string | null;
      finAlmuerzo: string | null;
      laborable: boolean;
      descansoPrincipal: boolean;
    }>;
  } {
    const raw = this.form.getRawValue();
    return {
      modalidad,
      compensable: raw.compensable === 'true',
      detalles: raw.detalles.map((detail) => ({
        dia: detail.dia,
        horaEntrada: detail.horaEntrada,
        horaSalida: detail.horaSalida,
        inicioAlmuerzo: detail.inicioAlmuerzo || null,
        finAlmuerzo: detail.finAlmuerzo || null,
        laborable: detail.laborable === 'true',
        descansoPrincipal: detail.laborable !== 'true' && detail.descansoPrincipal === 'true'
      }))
    };
  }

  private buildTodayException(): RegistrarExcepcionHorarioRequest {
    const raw = this.form.getRawValue();
    const detail = raw.detalles.find((item) => item.laborable) ?? raw.detalles[0];
    return {
      fecha: this.today(),
      tipo: 'CAMBIO_COMPLETO',
      horaEntrada: detail.horaEntrada,
      horaSalida: detail.horaSalida,
      inicioAlmuerzo: detail.inicioAlmuerzo || null,
      finAlmuerzo: detail.finAlmuerzo || null,
      laborable: true,
      motivo: this.correctionReason().trim() || 'Corrección administrativa'
    };
  }

  /** Inicio del contrato si todavía no empieza (contrato programado); null si ya está vigente. */
  private upcomingContractStart(): string | null {
    const start = this.contract?.fechaInicio;
    return start && start > this.today() ? start : null;
  }

  private resetForm(schedule: HorarioResponse | null): void {
    this.editorKey.update((value) => value + 1);
    const details = schedule?.detalles ?? [];
    const firstWorking = details.find((detail) => detail.laborable) ?? details[0];
    this.form.reset({
      fechaInicio: schedule?.fechaInicio ?? this.upcomingContractStart() ?? '',
      compensable: String(schedule?.compensable ?? true),
      horaEntrada: firstWorking?.horaEntrada?.slice(0, 5) ?? '09:00',
      horaSalida: firstWorking?.horaSalida?.slice(0, 5) ?? '18:00',
      inicioAlmuerzo: firstWorking?.inicioAlmuerzo?.slice(0, 5) ?? '13:00',
      finAlmuerzo: firstWorking?.finAlmuerzo?.slice(0, 5) ?? '14:00',
      modoAvanzado: 'true',
      detalles: DAYS.map((dia) => {
        const detail = details.find((item) => item.dia === dia);
        return {
          dia,
          horaEntrada: detail?.horaEntrada?.slice(0, 5) ?? '09:00',
          horaSalida: detail?.horaSalida?.slice(0, 5) ?? '18:00',
          inicioAlmuerzo: detail?.inicioAlmuerzo?.slice(0, 5) ?? '',
          finAlmuerzo: detail?.finAlmuerzo?.slice(0, 5) ?? '',
          laborable: detail?.laborable === false ? 'false' : 'true',
          descansoPrincipal: detail?.descansoPrincipal ? 'true' : 'false'
        };
      })
    });
  }

  private buildDefaultRows() {
    return DAYS.map((dia) =>
      this.formBuilder.nonNullable.group({
        dia: [dia, [Validators.required]],
        horaEntrada: ['09:00', [Validators.required]],
        horaSalida: ['18:00', [Validators.required]],
        inicioAlmuerzo: ['13:00'],
        finAlmuerzo: ['14:00'],
        laborable: [dia === 'DOMINGO' ? 'false' : 'true', [Validators.required]],
        descansoPrincipal: [dia === 'DOMINGO' ? 'true' : 'false']
      })
    );
  }

  private closeCorrection(): void {
    this.correctionVisible.set(false);
    this.pendingCorrection = null;
    this.isApplyingCorrection.set(false);
  }

  private clearMessages(): void {
    this.error.set('');
    this.success.set('');
  }

  private scheduleRange(schedule: HorarioResponse): string {
    const working = schedule.detalles.filter((detail) => detail.laborable);
    if (!working.length) return 'Sin horario laborable';
    const entries = working.map((detail) => `${this.shortDay(detail.dia)} ${detail.horaEntrada.slice(0, 5)}–${detail.horaSalida.slice(0, 5)}`);
    const ranges = [...new Set(working.map((detail) => `${detail.horaEntrada.slice(0, 5)}–${detail.horaSalida.slice(0, 5)}`))];
    if (ranges.length === 1) return ranges[0];
    const visible = entries.slice(0, 3);
    const remaining = entries.length - visible.length;
    return `${visible.join(' · ')}${remaining > 0 ? ` · +${remaining} días` : ''}`;
  }

  private shortDay(day: string): string {
    return ({
      LUNES: 'Lun',
      MARTES: 'Mar',
      MIERCOLES: 'Mié',
      JUEVES: 'Jue',
      VIERNES: 'Vie',
      SABADO: 'Sáb',
      DOMINGO: 'Dom'
    } as Record<string, string>)[day] ?? day;
  }

  private labelDay(day: string): string {
    return day.charAt(0) + day.slice(1).toLowerCase();
  }

  private restDaysLabel(schedule: HorarioResponse): string {
    const restDays = schedule.detalles
      .filter((detail) => !detail.laborable)
      .map((detail) => this.labelDay(detail.dia));
    return restDays.length ? restDays.join(' · ') : '—';
  }

  private today(): string {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  }

  private tomorrow(): string {
    const date = new Date();
    date.setDate(date.getDate() + 1);
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
  }
}
