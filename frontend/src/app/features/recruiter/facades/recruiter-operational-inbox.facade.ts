import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DestroyRef, Injectable, computed, effect, inject, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { Subject, catchError, forkJoin, Observable, of } from 'rxjs';
import { debounceTime, distinctUntilChanged, finalize, map, switchMap, timeout } from 'rxjs/operators';
import { ApiErrorResponse } from '../../../shared/models/api/api-error-response';
import { CatalogoTipificacionResponse } from '../../../shared/models/recruitment/catalogo-tipificacion-response';
import { EventoResponse } from '../../../shared/models/recruitment/evento-response';
import { GrupoCapacitacionResponse } from '../../../shared/models/recruitment/grupo-capacitacion-response';
import { PostulacionResponse } from '../../../shared/models/recruitment/postulacion-response';
import { ResumenReclutadorResponse } from '../../../shared/models/recruitment/resumen-reclutador-response';
import { RegistrarContactoPostulacionRequest } from '../../../shared/models/recruitment/registrar-contacto-postulacion-request';
import { SubtipificacionResponse } from '../../../shared/models/recruitment/subtipificacion-response';
import { TipificarPostulacionRequest } from '../../../shared/models/recruitment/tipificar-postulacion-request';
import { EmpleadoAccesoResponse, RecruiterPostulantesService } from '../services/recruiter-postulantes.service';
import { CurrentUserRecruitmentNegocioScopeService, RecruitmentNegocio } from '../../../core/services/current-user-recruitment-negocio-scope.service';

export type RecruiterOperationalDrawer = 'none' | 'detail';
export type RecruiterOperationalActionState = 'idle' | 'loading' | 'success' | 'error';
export type ContactChannel = 'LLAMADA' | 'WHATSAPP';
export type RecruiterOperationalPeriod = 'RECIENTES' | 'MES_ACTUAL' | 'MES_ANTERIOR' | 'HISTORICO' | 'PERSONALIZADO';
export type RecruiterOperationalSortField = 'createdAt' | 'ultimaGestionAt';
export type RecruiterOperationalSortDirection = 'asc' | 'desc';

const EMPTY_SUMMARY: ResumenReclutadorResponse = {
  negocio: 'WIN',
  fechaReferencia: '',
  nuevosHoy: 0,
  porContactar: 0,
  sinContactoHoy: 0,
  meetsProgramadas: 0,
  aprobadosHoy: 0,
  desaprobadosHoy: 0
};

const EMPTY_CATALOG: CatalogoTipificacionResponse = {
  etapa: 'RECLUTAMIENTO',
  tipificaciones: []
};

@Injectable()
export class RecruiterOperationalInboxFacade {
  private readonly service = inject(RecruiterPostulantesService);
  private readonly negocioScope = inject(CurrentUserRecruitmentNegocioScopeService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly searchChanges$ = new Subject<string>();
  private readonly requestTimeoutMs = 30000;
  private readonly statuses = ['POSTULANTE', 'SIN_CONTACTO', 'EN_GESTION', 'RECHAZADO'];

  readonly typifyForm = this.formBuilder.nonNullable.group({
    idTipificacion: [0, [Validators.required, Validators.min(1)]],
    idSubtipificacion: [0, [Validators.required, Validators.min(1)]],
    idGrupoCapacitacion: [0],
    modalidadContacto: [''],
    fechaHoraGestion: [''],
    observacion: ['']
  });

  readonly rows = signal<PostulacionResponse[]>([]);
  readonly trainingRows = signal<PostulacionResponse[]>([]);
  readonly responsibleEmployees = signal<Record<number, EmpleadoAccesoResponse>>({});
  readonly selectedPostulacion = signal<PostulacionResponse | null>(null);
  readonly eventos = signal<EventoResponse[]>([]);
  readonly catalogo = signal<CatalogoTipificacionResponse>(EMPTY_CATALOG);
  readonly groups = signal<GrupoCapacitacionResponse[]>([]);
  readonly drawer = signal<RecruiterOperationalDrawer>('none');
  readonly listLoading = signal(false);
  readonly listError = signal('');
  readonly catalogLoading = signal(false);
  readonly catalogError = signal('');
  readonly eventsLoading = signal(false);
  readonly eventsError = signal('');
  readonly actionState = signal<RecruiterOperationalActionState>('idle');
  readonly actionMessage = signal('');
  readonly actionError = signal('');
  readonly contactChannel = signal<ContactChannel | null>(null);
  readonly summary = signal<ResumenReclutadorResponse>(EMPTY_SUMMARY);
  private readonly trainingGroupAssignmentRequired = signal(false);
  private initialized = false;
  readonly summaryLoading = signal(false);
  readonly summaryError = signal('');
  readonly searchTerm = signal('');
  readonly estadoFilter = signal('');
  readonly tipificacionFilter = signal(0);
  readonly periodoFilter = signal<RecruiterOperationalPeriod>('RECIENTES');
  readonly customFechaDesde = signal('');
  readonly customFechaHasta = signal('');
  readonly sortField = signal<RecruiterOperationalSortField>('createdAt');
  readonly sortDirection = signal<RecruiterOperationalSortDirection>('desc');
  readonly directSearchActive = computed(() => this.normalize(this.searchTerm()).length > 0);

  readonly tipificaciones = computed(() => this.catalogo().tipificaciones);
  readonly filteredRows = computed(() => {
    const term = this.normalize(this.searchTerm());
    if (term) return this.rows();

    const periodRows = this.rows().filter((row) => this.matchesPeriod(row));
    return periodRows;
  });

  constructor() {
    this.searchChanges$
      .pipe(
        debounceTime(250),
        distinctUntilChanged(),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(() => this.load());
    this.typifyForm.valueChanges.subscribe(() => this.refreshTrainingGroupAssignmentRequirement());
    effect(() => {
      this.negocioScope.active();
      if (!this.initialized) return;
      this.rows.set([]);
      this.trainingRows.set([]);
      this.summary.set(EMPTY_SUMMARY);
      this.summaryError.set('');
      this.selectedPostulacion.set(null);
      this.drawer.set('none');
      this.load();
    });
  }

  initialize(): void {
    this.initialized = true;
    this.loadCatalogs();
    this.load();
  }

  load(periodQueryOverride?: { fechaDesde: string | null; fechaHasta: string | null; incluirHistoricos: boolean }): void {
    this.listLoading.set(true);
    this.listError.set('');
    this.loadSummary();
    this.loadTrainingPool();
    const selectedStatus = this.estadoFilter();
    const directSearch = this.directSearchActive();
    const soloListaNegra = !directSearch && selectedStatus === 'LISTA_NEGRA';
    const statuses = directSearch || soloListaNegra ? [''] : selectedStatus ? [selectedStatus] : this.statuses;
    const idTipificacion = directSearch ? undefined : this.tipificacionFilter() || undefined;
    const buscar = directSearch ? this.searchTerm().trim() : undefined;

    const negocio = this.negocioScope.active();
    const periodQuery = periodQueryOverride ?? this.periodQuery();
    const effectivePeriodQuery = directSearch
      ? { fechaDesde: null, fechaHasta: null, incluirHistoricos: true }
      : soloListaNegra
      ? { ...periodQuery, incluirHistoricos: true }
      : selectedStatus === 'NO_INTERESADO'
      && !periodQueryOverride
      && this.periodoFilter() === 'RECIENTES'
      ? { ...periodQuery, incluirHistoricos: true }
      : periodQuery;
    forkJoin(statuses.map((status) => this.loadAllPages(status, negocio, idTipificacion, effectivePeriodQuery, soloListaNegra, buscar)))
      .pipe(
        timeout(this.requestTimeoutMs),
        finalize(() => {
          this.listLoading.set(false);
        })
      )
      .subscribe({
        next: (rowsByStatus) => {
          const rowsById = new Map<number, PostulacionResponse>();

          rowsByStatus.forEach((rows) => {
            rows.forEach((row) => rowsById.set(row.id, row));
          });

          const rows = [...rowsById.values()].sort((left, right) => this.compareRows(left, right));
          this.rows.set(rows);
          this.loadResponsibleEmployees(rows);
        },
        error: (error: HttpErrorResponse) => {
          this.rows.set([]);
          this.listError.set(this.errorMessage(error, 'No fue posible cargar la bandeja operativa.'));
        }
      });
  }

  private loadAllPages(
    status: string,
    negocio: RecruitmentNegocio,
    idTipificacion: number | undefined,
    periodQuery: { fechaDesde: string | null; fechaHasta: string | null; incluirHistoricos: boolean },
    soloListaNegra = false,
    buscar?: string
  ): Observable<PostulacionResponse[]> {
    const pageSize = 100;
    return this.service.listarBandejaReclutamiento(
      status,
      negocio,
      0,
      pageSize,
      idTipificacion,
      periodQuery.fechaDesde,
      periodQuery.fechaHasta,
      periodQuery.incluirHistoricos,
      this.sortField(),
      this.sortDirection(),
      soloListaNegra,
      buscar
    ).pipe(
      switchMap((firstPage) => {
        const totalPages = Math.max(firstPage.totalPages || 0, firstPage.content.length ? 1 : 0);
        const remainingPages = Array.from({ length: Math.max(totalPages - 1, 0) }, (_, index) =>
          this.service.listarBandejaReclutamiento(
            status,
            negocio,
            index + 1,
            pageSize,
            idTipificacion,
            periodQuery.fechaDesde,
            periodQuery.fechaHasta,
            periodQuery.incluirHistoricos,
            this.sortField(),
            this.sortDirection(),
            soloListaNegra,
            buscar
          )
        );

        if (!remainingPages.length) {
          return of(firstPage.content);
        }

        return forkJoin(remainingPages).pipe(
          map((pages) => [firstPage, ...pages].flatMap((page) => page.content))
        );
      })
    );
  }

  refresh(): void {
    this.load();
    this.loadCatalogs(true);
  }

  handleRealtime(): void {
    this.load();
    const selected = this.selectedPostulacion();
    if (selected) this.loadEvents(selected.id);
  }

  setSearchTerm(value: string): void {
    this.searchTerm.set(value);
    this.searchChanges$.next(value.trim());
  }

  setEstadoFilter(value: string): void {
    this.estadoFilter.set(value);
    this.load();
  }

  setTipificacionFilter(value: string): void {
    this.tipificacionFilter.set(Number(value) || 0);
    this.load();
  }

  setSort(field: RecruiterOperationalSortField): void {
    if (this.sortField() === field) {
      this.sortDirection.set(this.sortDirection() === 'desc' ? 'asc' : 'desc');
    } else {
      this.sortField.set(field);
      this.sortDirection.set('desc');
    }
    this.load();
  }

  setPeriodoFilter(value: RecruiterOperationalPeriod): void {
    this.periodoFilter.set(value);
    if (value === 'PERSONALIZADO') {
      return;
    }
    this.load();
  }

  setCustomFechaDesde(value: string): void {
    this.customFechaDesde.set(value);
  }

  setCustomFechaHasta(value: string): void {
    this.customFechaHasta.set(value);
  }

  applyCustomPeriodo(fechaDesde?: string, fechaHasta?: string): boolean {
    const desde = fechaDesde ?? this.customFechaDesde();
    const hasta = fechaHasta ?? this.customFechaHasta();
    if (!desde || !hasta || desde > hasta) {
      this.listError.set('Selecciona un rango válido: la fecha desde debe ser anterior o igual a la fecha hasta.');
      return false;
    }
    this.customFechaDesde.set(desde);
    this.customFechaHasta.set(hasta);
    this.periodoFilter.set('PERSONALIZADO');
    this.load({ fechaDesde: desde, fechaHasta: hasta, incluirHistoricos: false });
    return true;
  }

  private periodQuery(): { fechaDesde: string | null; fechaHasta: string | null; incluirHistoricos: boolean } {
    switch (this.periodoFilter()) {
      case 'MES_ACTUAL':
        return this.monthRange(0);
      case 'MES_ANTERIOR':
        return this.monthRange(-1);
      case 'HISTORICO':
        return { fechaDesde: null, fechaHasta: null, incluirHistoricos: true };
      case 'PERSONALIZADO':
        return {
          fechaDesde: this.customFechaDesde() || null,
          fechaHasta: this.customFechaHasta() || null,
          incluirHistoricos: false
        };
      default:
        return { fechaDesde: null, fechaHasta: null, incluirHistoricos: false };
    }
  }

  private monthRange(offset: number): { fechaDesde: string; fechaHasta: string; incluirHistoricos: boolean } {
    const today = new Date();
    const first = new Date(today.getFullYear(), today.getMonth() + offset, 1);
    const last = offset === 0
      ? today
      : new Date(today.getFullYear(), today.getMonth() + offset + 1, 0);
    return {
      fechaDesde: this.formatDate(first),
      fechaHasta: this.formatDate(last),
      incluirHistoricos: false
    };
  }

  private formatDate(date: Date): string {
    const month = `${date.getMonth() + 1}`.padStart(2, '0');
    const day = `${date.getDate()}`.padStart(2, '0');
    return `${date.getFullYear()}-${month}-${day}`;
  }

  private compareRows(left: PostulacionResponse, right: PostulacionResponse): number {
    const leftValue = this.sortField() === 'createdAt' ? left.createdAt : left.ultimaGestionAt;
    const rightValue = this.sortField() === 'createdAt' ? right.createdAt : right.ultimaGestionAt;

    if (!leftValue && rightValue) return 1;
    if (leftValue && !rightValue) return -1;
    if (!leftValue && !rightValue) return right.id - left.id;

    const comparison = new Date(leftValue as string).getTime() - new Date(rightValue as string).getTime();
    if (comparison !== 0) {
      return this.sortDirection() === 'asc' ? comparison : -comparison;
    }
    return right.id - left.id;
  }

  private matchesPeriod(row: PostulacionResponse): boolean {
    const { fechaDesde, fechaHasta } = this.periodQuery();
    if (!fechaDesde && !fechaHasta) return true;

    const createdAt = new Date(row.createdAt);
    if (!Number.isFinite(createdAt.getTime())) return false;

    const parts = new Intl.DateTimeFormat('en-US', {
      timeZone: 'America/Lima',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit'
    }).formatToParts(createdAt);
    const dateParts = Object.fromEntries(parts.map(({ type, value }) => [type, value]));
    const createdDate = `${dateParts['year']}-${dateParts['month']}-${dateParts['day']}`;

    return (!fechaDesde || createdDate >= fechaDesde)
      && (!fechaHasta || createdDate <= fechaHasta);
  }

  openDetail(postulacion: PostulacionResponse): void {
    this.selectedPostulacion.set(postulacion);
    this.drawer.set('detail');
    this.actionState.set('idle');
    this.actionMessage.set('');
    this.actionError.set('');
    this.contactChannel.set(null);
    this.resetTypifyForm();
    this.loadCatalogs();
    this.loadEvents(postulacion.id);
  }

  closeDrawer(): void {
    this.drawer.set('none');
    this.selectedPostulacion.set(null);
    this.eventos.set([]);
    this.eventsError.set('');
    this.actionState.set('idle');
    this.actionMessage.set('');
    this.actionError.set('');
    this.contactChannel.set(null);
  }

  contact(channel: ContactChannel): void {
    const selected = this.selectedPostulacion();
    if (!selected || this.actionState() === 'loading') return;

    const request: RegistrarContactoPostulacionRequest = {
      modalidadContacto: channel,
      observacion: channel === 'WHATSAPP' ? 'Contacto iniciado por WhatsApp.' : 'Contacto iniciado por llamada.'
    };
    this.actionState.set('loading');
    this.contactChannel.set(channel);
    this.actionMessage.set('Registrando contacto…');
    this.actionError.set('');

    this.service.registrarContacto(selected.id, request).pipe(timeout(this.requestTimeoutMs)).subscribe({
      next: () => {
        this.actionState.set('success');
        this.actionMessage.set(channel === 'WHATSAPP' ? 'WhatsApp registrado' : 'Llamada registrada');
        this.loadEvents(selected.id);
        this.load();
        this.openExternalContact(selected, channel);
      },
      error: (error: HttpErrorResponse) => this.failAction(error, 'No fue posible registrar el contacto.')
    });
  }

  submitTypification(): void {
    const selected = this.selectedPostulacion();
    if (!selected || this.actionState() === 'loading') return;

    this.typifyForm.markAllAsTouched();
    if (this.typifyForm.invalid) return;

    const raw = this.typifyForm.getRawValue();
    if (raw.modalidadContacto && !raw.fechaHoraGestion) {
      this.actionError.set('Indica la fecha y hora de gestión para el contacto.');
      return;
    }
    if (this.requiresTrainingGroupAssignment() && Number(raw.idGrupoCapacitacion) <= 0) {
      this.actionError.set('Selecciona un grupo de capacitación abierto para avanzar.');
      return;
    }

    const payload: TipificarPostulacionRequest = {
      idTipificacion: Number(raw.idTipificacion),
      idSubtipificacion: Number(raw.idSubtipificacion),
      idGrupoCapacitacion: this.requiresTrainingGroupAssignment() ? Number(raw.idGrupoCapacitacion) : null,
      modalidadContacto: raw.modalidadContacto || null,
      fechaHoraGestion: raw.fechaHoraGestion || null,
      observacion: raw.observacion.trim() || null
    };
    this.actionState.set('loading');
    this.actionMessage.set('Procesando tipificación…');
    this.actionError.set('');
    this.service.tipificarPostulacion(selected.id, payload).pipe(timeout(this.requestTimeoutMs)).subscribe({
      next: (updated) => {
        this.selectedPostulacion.set(updated);
        this.actionState.set('success');
        this.actionMessage.set('Tipificación guardada');
        this.resetTypifyForm();
        this.loadEvents(updated.id);
        this.load();
      },
      error: (error: HttpErrorResponse) => this.failAction(error, 'No fue posible guardar la tipificación.')
    });
  }

  getSubtipificaciones(idTipificacion: number): SubtipificacionResponse[] {
    return this.tipificaciones().find((item) => item.id === idTipificacion)?.subtipificaciones ?? [];
  }

  resetSubtipificacion(): void {
    this.typifyForm.controls.idSubtipificacion.setValue(0);
    this.typifyForm.controls.idGrupoCapacitacion.setValue(0);
    this.actionError.set('');
  }

  requiresTrainingGroupAssignment(): boolean {
    return this.trainingGroupAssignmentRequired();
  }

  label(value: string | null | undefined): string {
    if (!value) return 'Pendiente';
    const labels: Record<string, string> = {
      POSTULANTE: 'Por revisar',
      SIN_CONTACTO: 'Sin contacto',
      EN_GESTION: 'En gestión',
      NO_INTERESADO: 'Dado de baja',
      LISTA_NEGRA: 'Lista negra',
      RECHAZADO: 'Rechazado',
      RECLUTAMIENTO: 'Postulación',
      CAPACITACION: 'Capacitación',
      CONTRATACION: 'Contratación',
      WHATSAPP: 'WhatsApp',
      LLAMADA: 'Llamada'
    };
    return labels[value] ?? value.toLowerCase().split('_').map((part) => part.charAt(0).toUpperCase() + part.slice(1)).join(' ');
  }

  recruiterName(row: PostulacionResponse): string {
    const id = row.ultimaGestionResponsableId;
    if (!id) return 'Sin gestión registrada';
    const employee = this.responsibleEmployees()[id];
    if (!employee) return 'Responsable no disponible';
    const words = employee.nombreCompleto.trim().split(/\s+/).filter(Boolean);
    return words.length >= 3 ? `${words[0]} ${words[2]}` : words.join(' ');
  }

  recruiterInitials(row: PostulacionResponse): string {
    const id = row.ultimaGestionResponsableId;
    const employee = id ? this.responsibleEmployees()[id] : null;
    if (!employee) return id ? '?' : '—';
    const words = employee.nombreCompleto.trim().split(/\s+/).filter(Boolean);
    return `${words[0]?.charAt(0) ?? ''}${words[words.length - 1]?.charAt(0) ?? ''}`.toUpperCase();
  }

  isNewPostulacion(row: PostulacionResponse): boolean {
    if (row.postulante.esListaNegra || row.estadoBandeja !== 'POSTULANTE' || row.ultimaGestionAt || row.ultimoResultado) return false;
    const createdAt = new Date(row.createdAt).getTime();
    if (!Number.isFinite(createdAt)) return false;
    const ageInHours = (Date.now() - createdAt) / (1000 * 60 * 60);
    return ageInHours >= -1 && ageInHours <= 48;
  }

  effectiveStatus(row: PostulacionResponse): string {
    return row.postulante.esListaNegra ? 'LISTA_NEGRA' : row.estadoBandeja;
  }

  date(value: string | null | undefined): string {
    if (!value) return 'Pendiente';
    const parsed = /^\d{4}-\d{2}-\d{2}$/.test(value)
      ? (() => { const [year, month, day] = value.split('-').map(Number); return new Date(year, month - 1, day); })()
      : new Date(value);
    return parsed.toLocaleDateString('es-PE', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  dateTime(value: string | null | undefined): string {
    if (!value) return 'Sin fecha';
    return new Date(value).toLocaleString('es-PE', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' });
  }

  eventIcon(action: string | null | undefined): string {
    if (action === 'CONTACTO') return 'ti ti-phone-call';
    if (action === 'TIPIFICACION') return 'ti ti-tags';
    if (action === 'ASIGNACION_GRUPO_CAPACITACION') return 'ti ti-users-group';
    if (action === 'ASIGNACION_OFERTA_LABORAL') return 'ti ti-briefcase';
    if (action === 'ACTUALIZACION_POSTULACION') return 'ti ti-pencil';
    return 'ti ti-activity';
  }

  contactButtonLabel(channel: ContactChannel): string {
    if (this.actionState() === 'loading' && this.contactChannel() === channel) return 'Procesando…';
    if (this.actionState() === 'success' && this.contactChannel() === channel) return 'Listo';
    return channel === 'WHATSAPP' ? 'Abrir WhatsApp' : 'Llamar';
  }

  private loadEvents(idPostulacion: number): void {
    this.eventsLoading.set(true);
    this.eventsError.set('');
    this.service.listarEventos(idPostulacion).pipe(
      timeout(this.requestTimeoutMs),
      finalize(() => this.eventsLoading.set(false))
    ).subscribe({
      next: (page) => this.eventos.set(page.content),
      error: (error: HttpErrorResponse) => {
        this.eventos.set([]);
        this.eventsError.set(this.errorMessage(error, 'No fue posible cargar la trazabilidad.'));
      }
    });
  }

  private loadSummary(): void {
    this.summaryLoading.set(true);
    this.summaryError.set('');
    this.service.obtenerResumenReclutador(this.negocioScope.active()).pipe(
      timeout(this.requestTimeoutMs),
      finalize(() => this.summaryLoading.set(false))
    ).subscribe({
      next: summary => this.summary.set(summary),
      error: (error: HttpErrorResponse) => {
        this.summary.set({ ...EMPTY_SUMMARY, negocio: this.negocioScope.active() });
        this.summaryError.set(this.errorMessage(error, 'No fue posible cargar las métricas operativas.'));
      }
    });
  }

  private loadResponsibleEmployees(rows: PostulacionResponse[]): void {
    const ids = [...new Set(rows
      .map(row => row.ultimaGestionResponsableId)
      .filter((id): id is number => id != null && Number.isInteger(id) && id > 0))];

    if (!ids.length) {
      this.responsibleEmployees.set({});
      return;
    }

    forkJoin(ids.map(id => this.service.obtenerAccesoEmpleado(id).pipe(catchError(() => of(null))))).pipe(
      timeout(this.requestTimeoutMs)
    ).subscribe(employees => {
      const directory = employees.filter((employee): employee is EmpleadoAccesoResponse => !!employee)
        .reduce<Record<number, EmpleadoAccesoResponse>>((accumulator, employee) => {
          accumulator[employee.empleadoId] = employee;
          return accumulator;
        }, {});
      this.responsibleEmployees.set(directory);
    });
  }

  private loadTrainingPool(): void {
    this.service.listarBandejaCapacitacion(this.negocioScope.active(), true, 0, 100)
      .pipe(timeout(this.requestTimeoutMs))
      .subscribe({
        next: page => this.trainingRows.set(page.content),
        error: () => this.trainingRows.set([])
      });
  }

  private loadCatalogs(force = false): void {
    if (!force && (this.catalogo().tipificaciones.length || this.groups().length)) return;
    this.catalogLoading.set(true);
    this.catalogError.set('');
    forkJoin({
      catalogo: this.service.obtenerCatalogoReclutamiento().pipe(
        catchError((error: HttpErrorResponse) => {
          this.catalogError.set(this.errorMessage(error, 'No fue posible cargar las tipificaciones.'));
          return of(EMPTY_CATALOG);
        })
      ),
      groups: this.service.listarGruposCapacitacionAbiertos(this.negocioScope.active()).pipe(
        catchError((error: HttpErrorResponse) => {
          this.catalogError.set(this.errorMessage(error, 'No fue posible cargar los grupos de capacitación.'));
          return of(null);
        })
      )
    }).pipe(
      timeout(this.requestTimeoutMs),
      finalize(() => this.catalogLoading.set(false))
    ).subscribe({
      next: (catalogs) => {
        this.catalogo.set(catalogs.catalogo);
        this.groups.set(catalogs.groups?.content ?? []);
      },
      error: (error: HttpErrorResponse) => this.catalogError.set(this.errorMessage(error, 'No fue posible cargar los catálogos operativos.'))
    });
  }

  private completeAction(updated: PostulacionResponse, message: string): void {
    this.selectedPostulacion.set(updated);
    this.actionState.set('success');
    this.actionMessage.set(message);
    this.loadEvents(updated.id);
    this.load();
  }

  private failAction(error: HttpErrorResponse, fallback: string): void {
    this.actionState.set('error');
    this.actionMessage.set('');
    this.actionError.set(this.errorMessage(error, fallback));
  }

  private resetTypifyForm(): void {
    this.typifyForm.reset({
      idTipificacion: 0,
      idSubtipificacion: 0,
      idGrupoCapacitacion: 0,
      modalidadContacto: '',
      fechaHoraGestion: '',
      observacion: ''
    });
  }

  private refreshTrainingGroupAssignmentRequirement(): void {
    const raw = this.typifyForm.getRawValue();
    const requiresAssignment = this.getSubtipificaciones(Number(raw.idTipificacion))
      .some((item) => item.id === Number(raw.idSubtipificacion) &&
        (item.etapaDestino === 'CAPACITACION' || item.codigo === 'APTO_PARA_CAPACITACION'));
    this.trainingGroupAssignmentRequired.set(requiresAssignment);
  }

  private openExternalContact(postulacion: PostulacionResponse, channel: ContactChannel): void {
    const number = (postulacion.postulante.numeroExclusivoLlamadas || postulacion.postulante.celular).replace(/\D/g, '');
    if (!number) return;
    const normalized = number.length === 9 ? `51${number}` : number;
    const url = channel === 'WHATSAPP' ? `https://wa.me/${normalized}` : `tel:${number}`;
    window.open(url, '_blank', 'noopener,noreferrer');
  }

  private normalize(value: string): string {
    return value.toLocaleLowerCase('es-PE').normalize('NFD').replace(/[\u0300-\u036f]/g, '');
  }

  private errorMessage(error: HttpErrorResponse, fallback: string): string {
    const apiError = error.error as ApiErrorResponse | null;
    if (apiError?.details?.length) return `${apiError.message}: ${apiError.details.join(', ')}`;
    return apiError?.message ?? fallback;
  }
}
