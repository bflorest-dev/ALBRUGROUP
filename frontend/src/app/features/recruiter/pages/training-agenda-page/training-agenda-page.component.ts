import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  effect,
  inject,
  signal
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Observable } from 'rxjs';
import { RecruitmentRealtimeService } from '../../../../core/services/recruitment-realtime.service';
import { GrupoCapacitacionResponse } from '../../../../shared/models/recruitment/grupo-capacitacion-response';
import { PostulacionResponse } from '../../../../shared/models/recruitment/postulacion-response';
import { AsistenciaCapacitacionResponse, EstadoAsistenciaCapacitacion } from '../../../../shared/models/recruitment/asistencia-capacitacion-response';
import { CatalogoTipificacionResponse } from '../../../../shared/models/recruitment/catalogo-tipificacion-response';
import { RegistrarAsistenciasCapacitacionRequest } from '../../../../shared/models/recruitment/asistencia-capacitacion-request';
import { TrainingGroupFormPanelComponent } from '../../components/training-group-form-panel/training-group-form-panel.component';
import { RecruiterTrainingGroupsFacade } from '../../facades/recruiter-training-groups.facade';
import { RecruiterPostulantesService } from '../../services/recruiter-postulantes.service';
import { RecruiterTrainingGroupsService } from '../../services/recruiter-training-groups.service';
import { CurrentUserRecruitmentNegocioScopeService } from '../../../../core/services/current-user-recruitment-negocio-scope.service';
import { PostulationCloseConfirmationComponent } from '../../../../shared/components/postulation-close-confirmation/postulation-close-confirmation.component';
import { DarBajaPostulacionRequest } from '../../../../shared/models/recruitment/dar-baja-postulacion-request';

interface ChipView {
  id: number;
  codigo: string;
  estadoClass: string;
  turnoClass: string;
  count: number;
  draggable: boolean;
  nombres: string[];
}

interface DayCell {
  day: number;
  dateStr: string;
  out: boolean;
  today: boolean;
  past: boolean;
  openUp: boolean;
  openLeft: boolean;
  groups: ChipView[];
}

interface MonthView {
  label: string;
  current: boolean;
  cells: DayCell[];
}

interface AttendanceDay {
  dateStr: string;
  label: string;
  future: boolean;
}

const MESES = [
  'enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio',
  'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'
];
const DOW_CORTO = ['dom', 'lun', 'mar', 'mié', 'jue', 'vie', 'sáb'];

@Component({
  selector: 'app-training-agenda-page',
  imports: [FormsModule, TrainingGroupFormPanelComponent, PostulationCloseConfirmationComponent],
  providers: [RecruiterTrainingGroupsFacade],
  templateUrl: './training-agenda-page.component.html',
  styleUrl: './training-agenda-page.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class TrainingAgendaPageComponent implements OnInit {
  protected readonly facade = inject(RecruiterTrainingGroupsFacade);
  private readonly groupsApi = inject(RecruiterTrainingGroupsService);
  private readonly postulantesApi = inject(RecruiterPostulantesService);
  private readonly realtime = inject(RecruitmentRealtimeService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute);
  private readonly negocioScope = inject(CurrentUserRecruitmentNegocioScopeService);

  /** true para el Reclutador (gestiona); false para el Capacitador (solo visualiza). */
  protected readonly canManage = this.route.snapshot.data['canManage'] !== false;

  protected readonly todayIso = this.iso(new Date());

  protected readonly view = signal(this.firstOfMonth(new Date()));
  protected readonly agenda = signal<GrupoCapacitacionResponse[]>([]);
  protected readonly loading = signal(false);
  protected readonly errorMsg = signal('');

  protected readonly selectedGroupId = signal<number | null>(null);
  protected readonly selectedGroupDetail = signal<GrupoCapacitacionResponse | null>(null);
  protected readonly selectedGroupDetailLoading = signal(false);
  protected readonly expandedTrainingDetailId = signal<number | null>(null);
  protected readonly pool = signal<PostulacionResponse[]>([]);
  protected readonly selectedPoolIds = signal<number[]>([]);
  protected readonly movingDetalleId = signal<number | null>(null);
  protected readonly moveDestinoId = signal<number | null>(null);
  protected readonly opBusy = signal(false);
  protected readonly opMsg = signal('');
  protected readonly opError = signal('');
  protected readonly resultDraft = signal<Record<number, string>>({});
  protected readonly resultBusy = signal<number | null>(null);
  protected readonly resultMessage = signal('');
  protected readonly resultError = signal('');
  protected readonly resultErrorByDetail = signal<Record<number, string>>({});
  protected readonly resultMessageByDetail = signal<Record<number, string>>({});
  protected readonly resultMotivoDraft = signal<Record<number, string>>({});
  protected readonly resultObservacionDraft = signal<Record<number, string>>({});
  protected readonly attendanceByPostulacion = signal<Record<number, AsistenciaCapacitacionResponse[]>>({});
  protected readonly attendanceDraft = signal<Record<string, EstadoAsistenciaCapacitacion>>({});
  protected readonly attendanceComment = signal<Record<number, string>>({});
  protected readonly attendanceBusy = signal<number | null>(null);
  protected readonly attendanceErrorByDetail = signal<Record<number, string>>({});
  protected readonly attendanceMessageByDetail = signal<Record<number, string>>({});
  protected readonly capacitacionCatalog = signal<CatalogoTipificacionResponse | null>(null);
  protected readonly bajaPostulacion = signal<PostulacionResponse | null>(null);
  protected readonly bajaContext = signal('');
  protected readonly bajaRelated = signal('');
  protected readonly bajaBusy = signal(false);
  protected readonly bajaError = signal('');
  protected readonly resultOptions = ['APROBADO', 'DESAPROBADO'];

  protected readonly dragGroupId = signal<number | null>(null);
  protected readonly dragOverDate = signal<string | null>(null);
  protected readonly createDrawerOpen = signal(false);
  protected readonly toastMsg = signal('');
  private toastTimer: ReturnType<typeof setTimeout> | null = null;
  private initialized = false;

  private readonly reloadAgendaOnBusinessChange = effect(
    () => {
      this.negocioScope.active();
      if (!this.initialized) return;
      this.loadAgenda();
      if (this.canManage && this.selectedGroupId() !== null) this.loadPool();
    },
    { allowSignalWrites: true }
  );

  protected readonly months = computed<MonthView[]>(() => {
    const v = this.view();
    return [this.buildMonth(v.getFullYear(), v.getMonth())];
  });

  protected readonly rangeLabel = computed(() => {
    const v = this.view();
    return `${MESES[v.getMonth()]} ${v.getFullYear()}`;
  });

  protected readonly selectedGroup = computed(
    () => this.selectedGroupDetail() ?? this.agenda().find((g) => g.id === this.selectedGroupId()) ?? null
  );

  protected readonly moveTargets = computed(() =>
    this.agenda().filter((g) => g.estado === 'ABIERTO' && g.fechaInicio > this.todayIso && g.id !== this.selectedGroupId())
  );

  constructor() {
    // Cierra el drawer de creación y refresca la agenda cuando se crea un grupo.
    effect(
      () => {
        if (this.facade.createSuccessMessage() && this.createDrawerOpen()) {
          this.createDrawerOpen.set(false);
          this.loadAgenda();
        }
      },
      { allowSignalWrites: true }
    );
  }

  ngOnInit(): void {
    this.initialized = true;
    this.loadAgenda();
    if (!this.canManage) {
      this.loadCapacitacionCatalog();
    }
    this.realtime.watchTopic('/topic/grupos-capacitacion')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.refresh());
    this.realtime.watchTopic('/topic/postulaciones')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.refresh());
  }

  // ---- carga ----
  protected loadAgenda(): void {
    const v = this.view();
    const desde = this.iso(new Date(v.getFullYear(), v.getMonth(), 1));
    const hasta = this.iso(new Date(v.getFullYear(), v.getMonth() + 1, 0));
    this.loading.set(true);
    this.errorMsg.set('');
    this.groupsApi.listarAgenda(desde, hasta)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (grupos) => {
          this.agenda.set(grupos);
          this.loading.set(false);
          this.refreshSelectedGroupDetail();
        },
        error: () => {
          this.loading.set(false);
          this.errorMsg.set('No fue posible cargar la agenda de capacitación.');
        }
      });
  }

  private refresh(): void {
    this.loadAgenda();
    if (this.canManage && this.selectedGroupId() !== null) {
      this.loadPool();
    }
  }

  private loadPool(): void {
    this.postulantesApi.listarBandejaCapacitacion(this.negocioScope.active(), true)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (page) => this.pool.set(page.content),
        error: () => this.pool.set([])
      });
  }

  private loadCapacitacionCatalog(): void {
    this.postulantesApi.obtenerCatalogoCapacitacion()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: catalogo => this.capacitacionCatalog.set(catalogo),
        error: () => this.capacitacionCatalog.set(null)
      });
  }

  // ---- navegación ----
  protected prevMonth(): void {
    const v = this.view();
    this.view.set(new Date(v.getFullYear(), v.getMonth() - 1, 1));
    this.loadAgenda();
  }

  protected nextMonth(): void {
    const v = this.view();
    this.view.set(new Date(v.getFullYear(), v.getMonth() + 1, 1));
    this.loadAgenda();
  }

  protected goToday(): void {
    this.view.set(this.firstOfMonth(new Date()));
    this.loadAgenda();
  }

  // ---- drag & drop (reprogramar) ----
  protected onDragStart(event: DragEvent, chip: ChipView): void {
    if (!chip.draggable) {
      return;
    }
    this.dragGroupId.set(chip.id);
    if (event.dataTransfer) {
      event.dataTransfer.effectAllowed = 'move';
    }
  }

  protected onDragEnd(): void {
    this.dragGroupId.set(null);
    this.dragOverDate.set(null);
  }

  protected onDragOver(event: DragEvent, cell: DayCell): void {
    if (this.dragGroupId() === null || cell.out || cell.past) {
      return;
    }
    event.preventDefault();
    this.dragOverDate.set(cell.dateStr);
  }

  protected onDragLeave(cell: DayCell): void {
    if (this.dragOverDate() === cell.dateStr) {
      this.dragOverDate.set(null);
    }
  }

  protected onDrop(event: DragEvent, cell: DayCell): void {
    event.preventDefault();
    const id = this.dragGroupId();
    this.dragOverDate.set(null);
    this.dragGroupId.set(null);
    if (!this.canManage || id === null || cell.out || cell.dateStr <= this.todayIso || this.opBusy()) {
      return;
    }
    const grupo = this.agenda().find((g) => g.id === id);
    if (!grupo || grupo.fechaInicio === cell.dateStr) {
      return;
    }
    this.opBusy.set(true);
    this.groupsApi.reprogramarGrupo(id, cell.dateStr)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.opBusy.set(false);
          this.toast(`${grupo.codigo}: inicio movido al ${this.fmtLong(cell.dateStr)}.`);
          this.loadAgenda();
        },
        error: () => {
          this.opBusy.set(false);
          this.toast('No se pudo reprogramar el grupo. Debe seguir Abierto.');
        }
      });
  }

  // ---- drawer de gestión ----
  protected openGroup(chip: ChipView): void {
    this.selectedGroupId.set(chip.id);
    this.selectedGroupDetail.set(null);
    this.selectedPoolIds.set([]);
    this.expandedTrainingDetailId.set(null);
    this.cancelMove();
    this.opMsg.set('');
    this.opError.set('');
    this.attendanceByPostulacion.set({});
    this.attendanceDraft.set({});
    this.attendanceErrorByDetail.set({});
    this.attendanceMessageByDetail.set({});
    this.resultErrorByDetail.set({});
    this.loadSelectedGroupDetail(chip.id);
    if (this.canManage) this.loadPool();
  }

  protected closeGroup(): void {
    this.selectedGroupId.set(null);
    this.selectedGroupDetail.set(null);
    this.selectedGroupDetailLoading.set(false);
    this.expandedTrainingDetailId.set(null);
    this.cancelMove();
    this.attendanceByPostulacion.set({});
    this.attendanceDraft.set({});
  }

  private refreshSelectedGroupDetail(): void {
    const groupId = this.selectedGroupId();
    if (groupId !== null) this.loadSelectedGroupDetail(groupId);
  }

  private loadSelectedGroupDetail(groupId: number): void {
    this.selectedGroupDetailLoading.set(true);
    this.groupsApi.obtenerGrupo(groupId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (grupo) => {
          if (this.selectedGroupId() === groupId) {
            this.selectedGroupDetail.set(grupo);
            this.selectedGroupDetailLoading.set(false);
            if (!this.canManage) {
              const expandedId = this.expandedTrainingDetailId();
              const expandedStillExists = expandedId !== null && grupo.detalles.some(detalle => detalle.id === expandedId);
              if (!expandedStillExists) {
                const firstActionable = grupo.detalles.find(detalle => !this.resultLocked(detalle));
                this.expandedTrainingDetailId.set(firstActionable?.id ?? grupo.detalles[0]?.id ?? null);
              }
            }
            if (!this.canManage) this.loadAttendance(groupId);
          }
        },
        error: () => {
          if (this.selectedGroupId() === groupId) {
            this.selectedGroupDetail.set(null);
            this.selectedGroupDetailLoading.set(false);
            this.opError.set('No fue posible cargar el detalle del grupo.');
          }
        }
      });
  }

  private loadAttendance(groupId: number): void {
    this.groupsApi.listarAsistencias(groupId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: registros => {
          const agrupadas: Record<number, AsistenciaCapacitacionResponse[]> = {};
          for (const registro of registros) {
            (agrupadas[registro.idPostulacion] ??= []).push(registro);
          }
          this.attendanceByPostulacion.set(agrupadas);
        },
        error: () => this.opError.set('No fue posible cargar la asistencia del grupo.')
      });
  }

  protected togglePool(idPostulacion: number): void {
    this.selectedPoolIds.update((ids) =>
      ids.includes(idPostulacion) ? ids.filter((i) => i !== idPostulacion) : [...ids, idPostulacion]
    );
  }

  protected isPoolSelected(idPostulacion: number): boolean {
    return this.selectedPoolIds().includes(idPostulacion);
  }

  protected assignSelected(): void {
    const groupId = this.selectedGroupId();
    const ids = this.selectedPoolIds();
    if (groupId === null || !ids.length) {
      return;
    }
    this.runOp(
      this.groupsApi.asignarPostulaciones(groupId, ids),
      `${ids.length} postulante${ids.length > 1 ? 's' : ''} asignado${ids.length > 1 ? 's' : ''}.`,
      'No se pudieron asignar los postulantes.',
      () => this.selectedPoolIds.set([])
    );
  }

  protected startMove(detalleId: number): void {
    this.movingDetalleId.set(detalleId);
    this.moveDestinoId.set(null);
  }

  protected setMoveDestino(value: string): void {
    this.moveDestinoId.set(Number(value) || null);
  }

  protected isMoving(detalleId: number): boolean {
    return this.movingDetalleId() === detalleId;
  }

  protected cancelMove(): void {
    this.movingDetalleId.set(null);
    this.moveDestinoId.set(null);
  }

  protected confirmMove(idPostulacion: number): void {
    const origen = this.selectedGroupId();
    const destino = this.moveDestinoId();
    if (origen === null || destino === null) {
      return;
    }
    this.runOp(
      this.groupsApi.trasladarPostulaciones(destino, origen, [idPostulacion]),
      'Postulante trasladado.',
      'No se pudo mover al postulante. Ambos grupos deben estar Abiertos.',
      () => this.cancelMove()
    );
  }

  protected retire(idPostulacion: number): void {
    const groupId = this.selectedGroupId();
    if (groupId === null) {
      return;
    }
    this.runOp(
      this.groupsApi.retirarPostulacion(groupId, idPostulacion),
      'Postulante retirado · vuelve a aprobados sin grupo.',
      'No se pudo retirar al postulante. El grupo debe estar Abierto.'
    );
  }

  protected openBaja(postulacion: PostulacionResponse, grupo: GrupoCapacitacionResponse): void {
    this.bajaPostulacion.set(postulacion);
    this.bajaContext.set(`Agenda de capacitación · ${grupo.codigo}`);
    this.bajaRelated.set(`${grupo.codigo} · ${this.estadoLabel(grupo.estado)}`);
    this.bajaError.set('');
  }

  protected closeBaja(): void {
    if (this.bajaBusy()) return;
    this.bajaPostulacion.set(null);
    this.bajaError.set('');
  }

  protected confirmBaja(request: DarBajaPostulacionRequest): void {
    const postulacion = this.bajaPostulacion();
    if (!postulacion || this.bajaBusy()) return;
    this.bajaBusy.set(true);
    this.bajaError.set('');
    this.postulantesApi.darDeBajaPostulacion(postulacion.id, request)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.bajaBusy.set(false);
          this.bajaPostulacion.set(null);
          this.loadAgenda();
        },
        error: error => {
          this.bajaBusy.set(false);
          this.bajaError.set(error?.error?.message || 'No se pudo dar de baja la postulación.');
        }
      });
  }

  protected resultValue(detalle: { id: number; estadoCapacitacion: string }): string {
    return this.resultDraft()[detalle.id] ?? '';
  }

  protected setResultValue(idDetalle: number, value: string): void {
    this.resultDraft.update(current => ({ ...current, [idDetalle]: value }));
    this.resultMessage.set('');
    this.resultError.set('');
    this.resultErrorByDetail.update(current => ({ ...current, [idDetalle]: '' }));
  }

  protected resultMotivoValue(idDetalle: number): string {
    return this.resultMotivoDraft()[idDetalle] ?? '';
  }

  protected resultObservacionValue(idDetalle: number): string {
    return this.resultObservacionDraft()[idDetalle] ?? '';
  }

  protected setResultMotivo(idDetalle: number, value: string): void {
    this.resultMotivoDraft.update(current => ({ ...current, [idDetalle]: value }));
    this.resultErrorByDetail.update(current => ({ ...current, [idDetalle]: '' }));
  }

  protected setResultObservacion(idDetalle: number, value: string): void {
    this.resultObservacionDraft.update(current => ({ ...current, [idDetalle]: value }));
  }

  protected resultMotivos(): { codigo: string; descripcion: string }[] {
    const tipificacion = this.capacitacionCatalog()?.tipificaciones.find(item => item.codigo === 'DESAPROBADO');
    return tipificacion?.subtipificaciones.map(item => ({ codigo: item.codigo, descripcion: item.descripcion })) ?? [];
  }

  protected saveTrainingResult(
    grupo: GrupoCapacitacionResponse,
    detalle: { id: number; postulacion: { id: number; }; estadoCapacitacion: string }
  ): void {
    if (this.canManage || !this.canShowResult(grupo, detalle) || this.resultBusy() !== null) return;
    const resultado = this.resultValue(detalle);
    const motivo = this.resultMotivoValue(detalle.id) || null;
    if (!resultado || (resultado === 'DESAPROBADO' && !motivo)) {
      this.resultErrorByDetail.update(current => ({
        ...current,
        [detalle.id]: resultado === 'DESAPROBADO'
          ? 'Selecciona el motivo de desaprobación.'
          : 'Selecciona un veredicto final.'
      }));
      return;
    }
    this.resultBusy.set(detalle.id);
    this.resultMessage.set('');
    this.resultError.set('');
    this.groupsApi.actualizarResultadoCapacitacion(grupo.id, detalle.postulacion.id, {
      estadoCapacitacion: resultado,
      motivo,
      observacion: this.resultObservacionValue(detalle.id) || null
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.resultBusy.set(null);
        this.resultMessageByDetail.update(current => ({ ...current, [detalle.id]: 'Veredicto guardado.' }));
        this.loadSelectedGroupDetail(grupo.id);
        this.loadAgenda();
      },
      error: error => {
        this.resultBusy.set(null);
        this.resultErrorByDetail.update(current => ({
          ...current,
          [detalle.id]: error?.error?.message || 'No se pudo guardar el veredicto del participante.'
        }));
      }
    });
  }

  protected attendanceDays(grupo: GrupoCapacitacionResponse, detalle: { fechaAsignacion: string | null }): AttendanceDay[] {
    if (!grupo.fechaInicio || !grupo.fechaFin) return [];
    const start = detalle.fechaAsignacion && detalle.fechaAsignacion > grupo.fechaInicio
      ? detalle.fechaAsignacion
      : grupo.fechaInicio;
    const days: AttendanceDay[] = [];
    for (let date = start; date <= grupo.fechaFin; date = this.addDays(date, 1)) {
      if (!this.isTrainingDay(date)) continue;
      const [, month, day] = date.split('-').map(Number);
      days.push({
        dateStr: date,
        label: `${day} ${MESES[month - 1].slice(0, 3)}`,
        future: date > this.todayIso
      });
    }
    return days;
  }

  protected attendanceState(idPostulacion: number, date: string): EstadoAsistenciaCapacitacion | null {
    const key = this.attendanceKey(idPostulacion, date);
    return this.attendanceDraft()[key]
      ?? this.attendanceByPostulacion()[idPostulacion]?.find(item => item.fecha === date)?.estado
      ?? null;
  }

  protected setAttendance(idPostulacion: number, date: string, state: EstadoAsistenciaCapacitacion): void {
    this.attendanceDraft.update(current => ({ ...current, [this.attendanceKey(idPostulacion, date)]: state }));
    this.attendanceErrorByDetail.update(current => ({ ...current, [idPostulacion]: '' }));
  }

  protected attendanceCommentValue(idPostulacion: number): string {
    return this.attendanceComment()[idPostulacion] ?? '';
  }

  protected setAttendanceComment(idPostulacion: number, value: string): void {
    this.attendanceComment.update(current => ({ ...current, [idPostulacion]: value }));
  }

  protected saveAttendance(
    grupo: GrupoCapacitacionResponse,
    detalle: { id: number; postulacion: { id: number }; fechaAsignacion: string | null; estadoCapacitacion: string }
  ): void {
    if (this.canManage || this.attendanceBusy() !== null || !this.canEditAttendance(grupo, detalle)) return;
    const registros = this.attendanceDays(grupo, detalle)
      .flatMap(day => {
        const estado = this.attendanceState(detalle.postulacion.id, day.dateStr);
        const draft = this.attendanceDraft()[this.attendanceKey(detalle.postulacion.id, day.dateStr)];
        return draft && !day.future && estado ? [{
          idPostulacion: detalle.postulacion.id,
          fecha: day.dateStr,
          estado,
          observacion: this.attendanceCommentValue(detalle.postulacion.id) || null
        }] : [];
      })
      ;
    if (!registros.length) {
      this.attendanceErrorByDetail.update(current => ({ ...current, [detalle.id]: 'Selecciona al menos un día para guardar.' }));
      return;
    }
    this.attendanceBusy.set(detalle.id);
    this.attendanceErrorByDetail.update(current => ({ ...current, [detalle.id]: '' }));
    this.groupsApi.registrarAsistencias(grupo.id, { registros })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.attendanceBusy.set(null);
          this.attendanceMessageByDetail.update(current => ({ ...current, [detalle.id]: 'Asistencia guardada.' }));
          this.loadAttendance(grupo.id);
          this.clearAttendanceDraft(detalle.postulacion.id);
        },
        error: error => {
          this.attendanceBusy.set(null);
          this.attendanceErrorByDetail.update(current => ({
            ...current,
            [detalle.id]: error?.error?.message || 'No se pudo guardar la asistencia.'
          }));
        }
      });
  }

  protected canEditAttendance(grupo: GrupoCapacitacionResponse, detalle: { estadoCapacitacion: string }): boolean {
    return (grupo.estado === 'EN_CURSO' || grupo.estado === 'CERRADO')
      && detalle.estadoCapacitacion !== 'RETIRADO'
      && detalle.estadoCapacitacion !== 'APROBADO'
      && detalle.estadoCapacitacion !== 'DESAPROBADO';
  }

  protected canShowResult(
    grupo: GrupoCapacitacionResponse,
    detalle: { estadoCapacitacion: string }
  ): boolean {
    return !this.canManage
      && (grupo.estado === 'EN_CURSO' || grupo.estado === 'CERRADO')
      && !!grupo.fechaFin
      && this.todayIso >= grupo.fechaFin
      && !['RETIRADO', 'APROBADO', 'DESAPROBADO'].includes(detalle.estadoCapacitacion);
  }

  protected resultLocked(detalle: { estadoCapacitacion: string }): boolean {
    return ['RETIRADO', 'APROBADO', 'DESAPROBADO'].includes(detalle.estadoCapacitacion);
  }

  protected resultStateLabel(estado: string): string {
    if (estado === 'APROBADO') return 'Aprobado';
    if (estado === 'DESAPROBADO') return 'Desaprobado';
    if (estado === 'RETIRADO') return 'Retirado';
    return 'En capacitación';
  }

  protected toggleTrainingDetail(idDetalle: number): void {
    this.expandedTrainingDetailId.update(current => current === idDetalle ? null : idDetalle);
  }

  protected isTrainingDetailExpanded(idDetalle: number): boolean {
    return this.expandedTrainingDetailId() === idDetalle;
  }

  protected trainingStateIcon(estado: string): string {
    if (estado === 'APROBADO') return 'ti ti-circle-check';
    if (estado === 'DESAPROBADO') return 'ti ti-circle-x';
    if (estado === 'RETIRADO') return 'ti ti-user-off';
    return 'ti ti-user';
  }

  protected trainingStateClass(estado: string): string {
    if (estado === 'APROBADO') return 'training-state--approved';
    if (estado === 'DESAPROBADO') return 'training-state--rejected';
    if (estado === 'RETIRADO') return 'training-state--retired';
    return 'training-state--active';
  }

  protected trainingDateRange(grupo: GrupoCapacitacionResponse): string {
    const inicio = this.shortDate(grupo.fechaInicio);
    return grupo.fechaFin ? `${inicio} – ${this.shortDate(grupo.fechaFin)}` : inicio;
  }

  protected attendanceResolvedCount(
    grupo: GrupoCapacitacionResponse,
    detalle: { fechaAsignacion: string | null; postulacion: { id: number } }
  ): number {
    return this.attendanceDays(grupo, detalle)
      .filter(day => this.attendanceState(detalle.postulacion.id, day.dateStr) !== null)
      .length;
  }

  protected attendanceProgressLabel(
    grupo: GrupoCapacitacionResponse,
    detalle: { fechaAsignacion: string | null; postulacion: { id: number } }
  ): string {
    return `${this.attendanceResolvedCount(grupo, detalle)}/${this.attendanceDays(grupo, detalle).length} días`;
  }

  protected groupPendingCount(grupo: GrupoCapacitacionResponse): number {
    return grupo.detalles.filter(detalle =>
      !this.resultLocked(detalle) && this.attendancePending(grupo, detalle)
    ).length;
  }

  protected groupReadyCount(grupo: GrupoCapacitacionResponse): number {
    return grupo.detalles.filter(detalle => this.canShowResult(grupo, detalle)).length;
  }

  protected groupFinalCount(grupo: GrupoCapacitacionResponse): number {
    return grupo.detalles.filter(detalle => this.resultLocked(detalle)).length;
  }

  protected shortDate(dateStr: string): string {
    const [, month, day] = dateStr.split('-').map(Number);
    return `${day} ${MESES[month - 1].slice(0, 3).toUpperCase()}`;
  }

  protected attendancePending(grupo: GrupoCapacitacionResponse, detalle: { fechaAsignacion: string | null; postulacion: { id: number } }): boolean {
    return this.attendanceDays(grupo, detalle).some(day => !day.future && !this.attendanceState(detalle.postulacion.id, day.dateStr));
  }

  private attendanceKey(idPostulacion: number, date: string): string {
    return `${idPostulacion}:${date}`;
  }

  private clearAttendanceDraft(idPostulacion: number): void {
    const prefix = `${idPostulacion}:`;
    this.attendanceDraft.update(current => Object.fromEntries(
      Object.entries(current).filter(([key]) => !key.startsWith(prefix))
    ));
  }

  private addDays(date: string, days: number): string {
    const [year, month, day] = date.split('-').map(Number);
    const result = new Date(year, month - 1, day + days);
    return this.iso(result);
  }

  private isTrainingDay(date: string): boolean {
    const [year, month, day] = date.split('-').map(Number);
    return new Date(Date.UTC(year, month - 1, day)).getUTCDay() !== 0;
  }

  private runOp(
    operation: Observable<unknown>,
    successMessage: string,
    errorMessage: string,
    onSuccess?: () => void
  ): void {
    this.opBusy.set(true);
    this.opMsg.set('');
    this.opError.set('');
    operation.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.opBusy.set(false);
        this.opMsg.set(successMessage);
        onSuccess?.();
        this.loadAgenda();
        this.loadPool();
      },
      error: () => {
        this.opBusy.set(false);
        this.opError.set(errorMessage);
      }
    });
  }

  // ---- crear grupo ----
  protected openCreateDrawer(): void {
    this.facade.createSuccessMessage.set('');
    this.facade.createErrorMessage.set('');
    this.createDrawerOpen.set(true);
  }

  protected closeCreateDrawer(): void {
    this.createDrawerOpen.set(false);
  }

  // ---- helpers de presentación ----
  protected capacitadorNombre(id: number | null | undefined): string {
    return this.facade.capacitadorNombre(id);
  }

  protected estadoLabel(estado: string): string {
    switch (estado) {
      case 'ABIERTO': return 'Abierto';
      case 'EN_CURSO': return 'En curso';
      case 'CERRADO': return 'Cerrado';
      case 'ANULADO': return 'Anulado';
      default: return this.label(estado);
    }
  }

  protected estadoClass(estado: string): string {
    switch (estado) {
      case 'ABIERTO': return 'abierto';
      case 'EN_CURSO': return 'curso';
      case 'CERRADO': return 'cerrado';
      case 'ANULADO': return 'anulado';
      default: return 'cerrado';
    }
  }

  protected turnoLabel(turno: string): string {
    switch (turno) {
      case 'MORNING': return 'Mañana';
      case 'AFTERNOON': return 'Tarde';
      case 'NIGHT': return 'Noche';
      default: return this.label(turno);
    }
  }

  protected label(value: string | null | undefined): string {
    if (!value) {
      return '-';
    }
    return value
      .toLowerCase()
      .split('_')
      .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
      .join(' ');
  }

  protected nombreCompleto(postulacion: PostulacionResponse | null | undefined): string {
    const p = postulacion?.postulante;
    return p ? `${p.nombres} ${p.apellidos}`.trim() : 'Postulante sin datos';
  }

  protected iniciales(postulacion: PostulacionResponse | null | undefined): string {
    const p = postulacion?.postulante;
    return p ? `${p.nombres.charAt(0)}${p.apellidos.charAt(0)}`.toUpperCase() : '?';
  }

  protected documento(postulacion: PostulacionResponse | null | undefined): string {
    return postulacion?.postulante?.documento || 'Documento pendiente';
  }

  protected fmtLong(dateStr: string): string {
    const [y, m, d] = dateStr.split('-').map(Number);
    const date = new Date(y, m - 1, d);
    return `${DOW_CORTO[date.getDay()]} ${d} ${MESES[m - 1].slice(0, 3)} ${y}`;
  }

  // ---- construcción del calendario ----
  private buildMonth(year: number, month: number): MonthView {
    const first = new Date(year, month, 1);
    const startDow = (first.getDay() + 6) % 7; // lunes = 0
    const start = new Date(first);
    start.setDate(1 - startDow);

    const cells: DayCell[] = [];
    for (let i = 0; i < 42; i++) {
      const d = new Date(start);
      d.setDate(start.getDate() + i);
      const dateStr = this.iso(d);
      const out = d.getMonth() !== month;
      cells.push({
        day: d.getDate(),
        dateStr,
        out,
        today: !out && dateStr === this.todayIso,
        past: !out && dateStr < this.todayIso,
        openUp: Math.floor(i / 7) >= 4,
        openLeft: (i % 7) >= 5,
        groups: out ? [] : this.chipsOn(dateStr)
      });
    }

    const now = new Date();
    return {
      label: `${MESES[month]} ${year}`,
      current: year === now.getFullYear() && month === now.getMonth(),
      cells
    };
  }

  private chipsOn(dateStr: string): ChipView[] {
    return this.agenda()
      .filter((g) => g.fechaInicio === dateStr)
      .sort((a, b) => a.turno.localeCompare(b.turno))
      .map((g) => this.toChip(g));
  }

  private toChip(g: GrupoCapacitacionResponse): ChipView {
    const nombres = (g.detalles ?? [])
      .map((d) => this.nombreCompleto(d.postulacion))
      .sort((a, b) => a.localeCompare(b, 'es'));
    return {
      id: g.id,
      codigo: g.codigo,
      estadoClass: this.estadoClass(g.estado),
      turnoClass: g.turno === 'AFTERNOON' ? 't' : g.turno === 'NIGHT' ? 'n' : '',
      count: g.detalles?.length ?? 0,
      draggable: this.canManage && g.estado === 'ABIERTO' && g.fechaInicio > this.todayIso,
      nombres
    };
  }

  private firstOfMonth(d: Date): Date {
    return new Date(d.getFullYear(), d.getMonth(), 1);
  }

  private iso(d: Date): string {
    const pad = (v: number) => String(v).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  }

  private toast(message: string): void {
    this.toastMsg.set(message);
    if (this.toastTimer) {
      clearTimeout(this.toastTimer);
    }
    this.toastTimer = setTimeout(() => this.toastMsg.set(''), 2600);
  }
}
