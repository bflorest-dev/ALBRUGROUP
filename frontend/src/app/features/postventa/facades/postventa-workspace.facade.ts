import { HttpErrorResponse } from '@angular/common/http';
import { DestroyRef, Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, firstValueFrom } from 'rxjs';
import { ConfirmationService, MessageService } from 'primeng/api';
import { BrowserSessionService } from '../../../core/services/browser-session.service';
import { CurrentUserProviderScopeService } from '../../../core/services/current-user-provider-scope.service';
import { OperationalGateService } from '../../../core/services/operational-gate.service';
import { PresenceService } from '../../../core/services/presence.service';
import { SessionService } from '../../../core/services/session.service';
import { buildTelUrl, buildWhatsAppUrl } from '../../../shared/utils/phone-link';
import { MetricsPeriodo } from '../../../shared/components/period-selector/period-selector.component';
import { TreeSelectGroup, TreeSelectSelection } from '../../../shared/components/tree-select/tree-select.component';
import { MetricsRango, localToday, resolveMetricsRange } from '../../../shared/utils/metrics-period';
import { LeadRealtimeService } from '../../preventa/services/lead-realtime.service';
import {
  CatalogoResponse,
  EventoResponse,
  LeadDetalleResponse,
  LeadPromocionDetalleResponse,
  PromocionComercialResponse,
  SubtipificacionResponse,
  TipificacionResponse
} from '../../../shared/models/preventa/preventa.models';
import {
  CambioCorteLeadRequest,
  CredencialPlataformaResponse,
  EncuestaPostventaRequest,
  EncuestaPostventaResponse,
  EntregaCredencialPlataformaRequest,
  EntregaCredencialPlataformaResponse,
  CerrarPeriodoFacturacionRequest,
  ProveedorCiclosPostventaResponse,
  CortePostventaResponse,
  PostventaBandejaQuery,
  LeadPostventaBandejaResponse,
  LeadTipificacionPostventaRequest,
  PagoPostventaRequest,
  PagoPostventaResponse,
  PaquetePlataformaResponse,
  PeriodoFacturacionFacturaRequest,
  PeriodoFacturacionPostventaResponse,
  PlataformaDigitalResponse,
  PostventaAsignacionConflictDetails,
  PostventaLeadService,
  SatisfaccionPostventaResponse
} from '../services/postventa-lead.service';
import { VisualLeadPostventa, splitNombreAsesor, splitNombreDosLineas } from '../models/postventa.vm';

type ToastSeverity = 'success' | 'info' | 'warn' | 'error';
const ESTADOS_PERIODO_CERRADO = [
  'CERRADO_PAGO_CLIENTE',
  'CERRADO_PAGO_EMPRESA',
  'CERRADO_BAJA',
  'CERRADO_BAJA_ADEUDO'
];

type BeforeTipificarTask = () => Promise<boolean>;

export interface CicloPostventaOption {
  readonly label: string;
  readonly value: number | null;
  readonly vencimiento: string | null;
}

/**
 * Facade del workspace de POSTVENTA. Unica puerta funcional del feature: mantiene el estado
 * reactivo (bandeja + contexto de gestion) y orquesta las llamadas al servicio. La pagina lo
 * provee y los sub-componentes (board, drawer y paneles) lo comparten por DI.
 */
@Injectable()
export class PostventaWorkspaceFacade {
  private readonly service = inject(PostventaLeadService);
  private readonly messageService = inject(MessageService);
  private readonly confirmationService = inject(ConfirmationService);
  private readonly realtime = inject(LeadRealtimeService);
  private readonly session = inject(SessionService);
  private readonly browserSession = inject(BrowserSessionService);
  private readonly providerScope = inject(CurrentUserProviderScopeService);
  private readonly presence = inject(PresenceService);
  private readonly operationalGateService = inject(OperationalGateService);
  private readonly destroyRef = inject(DestroyRef);
  private lastProviderId: number | null | undefined = undefined;
  private initializeInFlight = false;
  private lastAttendanceStatus: string | null = null;
  private readonly operationalGate = this.operationalGateService.createGate('postventa-workspace');

  readonly canDisplayOperationalData = this.operationalGate.canDisplayOperationalData;
  readonly canMutateOperationalData = this.operationalGate.canMutateOperationalData;
  readonly operationalGateMessage = this.operationalGate.blockedMessage;

  constructor() {
    effect(() => {
      const status = this.operationalGateService.currentStatus();

      // Solo limpiamos con un OFFLINE confirmado por el backend. Durante la carga o un re-login,
      // el estado OFFLINE inicial significa "verificando" y no debe vaciar la bandeja.
      if (this.operationalGateService.isConfirmedOffline()) {
        this.clearOperationalData();
        this.lastAttendanceStatus = status;
        return;
      }

      if (
        this.operationalGate.canActivateOperationalData() &&
        !this.operationalGate.hasActivatedOperationalData() &&
        !this.initializeInFlight
      ) {
        untracked(() => void this.initialize());
      } else if (
        this.operationalGate.canActivateOperationalData() &&
        this.lastAttendanceStatus !== 'ONLINE'
      ) {
        untracked(() => {
          this.startRealtime();
          void this.loadBoard(this._pageNumber(), true);
        });
      }

      this.lastAttendanceStatus = status;
    });

    // Cambio de proveedor activo (selector del sidebar): recargar la bandeja desde la primera página
    // con el nuevo proveedor (el header X-Proveedor-Id lo aplica el interceptor). Nunca se mezclan
    // bandejas. La primera ejecución solo registra el valor inicial.
    effect(() => {
      const activeId = this.providerScope.activeId();
      if (this.lastProviderId === undefined) {
        this.lastProviderId = activeId;
        return;
      }
      if (activeId === this.lastProviderId) {
        return;
      }
      this.lastProviderId = activeId;
      if (this.initializeInFlight) {
        return;
      }
      this.boardRequestSeq++;
      this._loadingBoard.set(false);
      this._rows.set([]);
      this._totalRows.set(0);
      this._pageNumber.set(0);
      this._selectedCicloValue.set(null);
        this._selectedCorteValue.set(null);
        this._cortesWin.set([]);
      void this.loadCiclos(true).then(async (ready) => { if (ready) await this.loadBoard(0); });
    });

    this.destroyRef.onDestroy(() => this.setPostventaManagingPresence(false));
  }

  readonly pageSize = 12;

  // Realtime: eventos que justifican refrescar la bandeja (un lead entra/sale de POSTVENTA,
  // se toma/libera o se tipifica). Ej.: BACKOFFICE tipifica "instalado" -> el lead aparece solo.
  private static readonly REALTIME_RELEVANTE = new Set(['ASIGNACION', 'CONTACTO', 'TIPIFICACION']);
  private readonly _reconciling = signal(false);
  private realtimeIniciado = false;
  private boardRequestSeq = 0;
  private ciclosRequestSeq = 0;

  // --- Bandeja ---
  private readonly _rows = signal<VisualLeadPostventa[]>([]);
  private readonly _totalRows = signal(0);
  private readonly _pageNumber = signal(0);
  private readonly _loadingBoard = signal(false);
  private readonly _selectedCicloValue = signal<number | null>(null);
  private readonly _selectedCorteValue = signal<string | null>(null);
  private readonly _cortesWin = signal<CortePostventaResponse[]>([]);
  private readonly _proveedorCiclos = signal<ProveedorCiclosPostventaResponse | null>(null);
  private readonly _fechaGestion = signal<string | null>(null);
  private readonly _loadingCiclos = signal(false);
  private readonly _coincidenciasBusqueda = signal<VisualLeadPostventa[]>([]);
  readonly rows = this._rows.asReadonly();
  readonly totalRows = this._totalRows.asReadonly();
  readonly pageNumber = this._pageNumber.asReadonly();
  readonly loadingBoard = this._loadingBoard.asReadonly();
  readonly loadingCiclos = this._loadingCiclos.asReadonly();
  readonly selectedCicloValue = this._selectedCicloValue.asReadonly();
  readonly selectedCorteValue = this._selectedCorteValue.asReadonly();
  readonly coincidenciasBusqueda = this._coincidenciasBusqueda.asReadonly();
  readonly proveedorNombre = computed(() => this._proveedorCiclos()?.proveedor ?? this.providerScope.proveedorActivo()?.nombre ?? '');
  readonly mostrarExpediente = computed(() => this._proveedorCiclos()?.tipoRegla === 'CLARO');
  readonly usarCortesWin = computed(() => this._proveedorCiclos()?.tipoRegla === 'WIN');
  readonly corteOptions = computed(() => [
    { label: 'Todos los cortes', value: null as string | null },
    ...this._cortesWin().filter(c => c.mesCorteBase && c.numeroCorteBase).map(c => ({
      label: this.corteLabel(c), value: `${c.mesCorteBase}|${c.numeroCorteBase}`
    }))
  ]);
  readonly selectedFiltroLabel = computed(() => this.usarCortesWin()
    ? this.corteOptions().find(o => o.value === this._selectedCorteValue())?.label ?? 'Todos los cortes'
    : this.selectedCicloLabel());
  readonly cicloOptions = computed<CicloPostventaOption[]>(() => [
    { label: 'Todos los ciclos', value: null, vencimiento: null },
    ...(this._proveedorCiclos()?.ciclos ?? []).map((ciclo) => ({
      label: `Ciclo ${ciclo.ciclo}`,
      value: ciclo.ciclo,
      vencimiento: ciclo.proximoVencimiento
    }))
  ]);
  readonly selectedCicloLabel = computed(() =>
    this.cicloOptions().find((option) => option.value === this._selectedCicloValue())?.label ?? 'Todos los ciclos'
  );
  readonly proximoVencimiento = computed(() =>
    this.usarCortesWin() ? null
      : this.cicloOptions().find((option) => option.value === this._selectedCicloValue())?.vencimiento ?? null
  );
  readonly filtrarInstalacion = signal(false);
  readonly semaforosActivos = computed(() => {
    const keys = new Set([...this.selectedSemaforoParents(), ...this.selectedSemaforoChildren()]);
    return this.semaforoGroups.flatMap((grupo) => grupo.nodes
      .filter((nodo) => keys.has(nodo.key)).map((nodo) => `${grupo.label}: ${nodo.label}`));
  });

  // --- Búsqueda auto (debounce) ---
  readonly searchInput = signal('');
  readonly searchActive = signal('');
  private searchDebounceTimer: ReturnType<typeof setTimeout> | null = null;

  // --- Periodo ---
  readonly periodo = signal<MetricsPeriodo>('semana');
  readonly dia = signal<string | null>(null);
  readonly hasta = signal<string | null>(null);

  // --- Semáforo tree-select ---
  readonly selectedSemaforoParents = signal<string[]>([]);
  readonly selectedSemaforoChildren = signal<string[]>([]);
  readonly semaforoGroups: TreeSelectGroup[] = [
    { label: 'Estado', nodes: [
      { key: 'ACTIVO', label: 'Activo' },
      { key: 'SUSPENDIDO', label: 'Suspendido' },
      { key: 'BAJA', label: 'Baja' }
    ]},
    { label: 'Plataforma', nodes: [
      { key: 'ENTREGADAS', label: 'Entregadas' },
      { key: 'PENDIENTES', label: 'Pendientes' },
      { key: 'NO_REQUIERE', label: 'No requiere' }
    ]},
    { label: 'Pago', nodes: [
      { key: 'POR_EMITIR', label: 'Por emitir' },
      { key: 'PENDIENTE_PAGO', label: 'Pendiente' },
      { key: 'VENCIDA', label: 'Vencida' },
      { key: 'PAGADA', label: 'Pagada' }
    ]},
    { label: 'Servicio', nodes: [
      { key: 'SIN_CALIFICAR', label: 'Sin calificar' },
      { key: 'INSATISFECHO', label: 'Insatisfecho' },
      { key: 'SATISFECHO', label: 'Satisfecho' },
      { key: 'MUY_SATISFECHO', label: 'Muy satisfecho' }
    ]}
  ];
  readonly semaforoFilterCount = computed(() =>
    this.selectedSemaforoParents().length + this.selectedSemaforoChildren().length
  );

  // --- Organizar ---
  readonly sortBy = signal<string>('fechaInstalacion');
  readonly direction = signal<'asc' | 'desc'>('desc');

  // --- Gestion (drawer) ---
  private readonly _drawerOpen = signal(false);
  private readonly _selectedLead = signal<VisualLeadPostventa | null>(null);
  private readonly _loadingContext = signal(false);
  private readonly _saving = signal(false);
  private readonly _consultaOnly = signal(false);
  // Marca si el asesor guardo algun cambio operativo en esta gestion: si es asi, no puede cerrar el
  // drawer sin tipificar (la tipificacion cierra la gestion y libera el lead).
  private readonly _gestionModificada = signal(false);
  // Ultimo medio de contacto usado (boton Llamar/Chat). La encuesta lo infiere de aqui y se bloquea
  // si aun no se ha contactado al cliente.
  private readonly _medioContacto = signal<'LLAMADA' | 'CHAT' | null>(null);
  readonly drawerOpen = this._drawerOpen.asReadonly();
  readonly selectedLead = this._selectedLead.asReadonly();
  readonly loadingContext = this._loadingContext.asReadonly();
  readonly saving = this._saving.asReadonly();
  readonly consultaOnly = this._consultaOnly.asReadonly();
  readonly gestionModificada = this._gestionModificada.asReadonly();
  readonly medioContacto = this._medioContacto.asReadonly();

  // --- Contexto del lead abierto ---
  private readonly _detail = signal<LeadDetalleResponse | null>(null);
  private readonly _eventos = signal<EventoResponse[]>([]);
  private readonly _catalogo = signal<CatalogoResponse | null>(null);
  private readonly _entregas = signal<EntregaCredencialPlataformaResponse[]>([]);
  private readonly _periodos = signal<PeriodoFacturacionPostventaResponse[]>([]);
  private readonly _encuestas = signal<EncuestaPostventaResponse[]>([]);
  private readonly _resumenEncuestas = signal<SatisfaccionPostventaResponse | null>(null);
  private readonly _pagos = signal<PagoPostventaResponse[]>([]);
  private readonly beforeTipificarTasks = new Map<string, BeforeTipificarTask>();
  private readonly _plataformas = signal<PlataformaDigitalResponse[]>([]);
  private readonly _paquetes = signal<PaquetePlataformaResponse[]>([]);
  private readonly _credenciales = signal<CredencialPlataformaResponse[]>([]);
  private readonly _marcas = signal<PlataformaDigitalResponse[]>([]);
  readonly detail = this._detail.asReadonly();
  readonly eventos = this._eventos.asReadonly();
  readonly entregas = this._entregas.asReadonly();
  readonly periodos = this._periodos.asReadonly();
  readonly encuestas = this._encuestas.asReadonly();
  readonly resumenEncuestas = this._resumenEncuestas.asReadonly();
  readonly pagos = this._pagos.asReadonly();
  readonly plataformas = this._plataformas.asReadonly();
  readonly paquetes = this._paquetes.asReadonly();
  readonly credenciales = this._credenciales.asReadonly();
  readonly marcas = this._marcas.asReadonly();

  // --- Promociones por etapa ---
  private readonly _promosPreventaDisponibles = signal<PromocionComercialResponse[]>([]);
  private readonly _promosPvDisponibles = signal<PromocionComercialResponse[]>([]);
  readonly promosPreventaDisponibles = this._promosPreventaDisponibles.asReadonly();
  readonly promosPvDisponibles = this._promosPvDisponibles.asReadonly();

  readonly promoPreventa = computed<LeadPromocionDetalleResponse | null>(() =>
    this._detail()?.promocionesInternas?.find(p => p.etapa === 'PREVENTA') ?? null
  );
  readonly promoPostventa = computed<LeadPromocionDetalleResponse | null>(() =>
    this._detail()?.promocionesInternas?.find(p => p.etapa === 'POSTVENTA') ?? null
  );

  // Periodo elegido en la tab Facturacion. Por defecto el vigente; permite navegar el historico.
  private readonly _selectedPeriodoId = signal<number | null>(null);

  // --- Derivados ---
  readonly activePeriodo = computed<PeriodoFacturacionPostventaResponse | null>(() => {
    const abiertos = this._periodos().filter(
      (periodo) => !ESTADOS_PERIODO_CERRADO.includes(String(periodo.estado ?? ''))
    );
    return abiertos[0] ?? this._periodos()[0] ?? null;
  });
  readonly selectedPeriodo = computed<PeriodoFacturacionPostventaResponse | null>(() => {
    const id = this._selectedPeriodoId();
    return this._periodos().find((periodo) => periodo.id === id) ?? this.activePeriodo();
  });
  // Un periodo cerrado (pagado, baja o anulado) es solo lectura.
  readonly selectedPeriodoCerrado = computed(() =>
    ESTADOS_PERIODO_CERRADO.includes(String(this.selectedPeriodo()?.estado ?? ''))
  );
  // Pagos del periodo seleccionado (los del backend vienen por lead).
  readonly pagosDelPeriodo = computed<PagoPostventaResponse[]>(() => {
    const periodoId = this.selectedPeriodo()?.id;
    if (!periodoId) {
      return this._pagos();
    }
    return this._pagos().filter((pago) => pago.idPeriodoFacturacion === periodoId);
  });
  readonly tipificaciones = computed<TipificacionResponse[]>(() =>
    [...(this._catalogo()?.tipificaciones ?? [])].sort((a, b) => a.orden - b.orden)
  );
  readonly tienePlataformaOfrecida = computed(() => Boolean(this._selectedLead()?.idPlataformaDigitalOfrecida));

  subtipificacionesDe(codigoTipificacion: string): SubtipificacionResponse[] {
    const tipificacion = this.tipificaciones().find((t) => t.codigo === codigoTipificacion);
    return [...(tipificacion?.subtipificaciones ?? [])].sort((a, b) => a.orden - b.orden);
  }

  selectPeriodo(idPeriodo: number | null): void {
    this._selectedPeriodoId.set(idPeriodo);
  }


  // ---------------------------------------------------------------------------
  // Bandeja
  // ---------------------------------------------------------------------------
  async loadBoard(pageNumber = this._pageNumber(), silent = false): Promise<void> {
    if (!this.canLoadOperationalData()) {
      return;
    }
    if (!silent) {
      this._coincidenciasBusqueda.set([]);
    }
    const requestSeq = ++this.boardRequestSeq;
    const requestKey = this.boardRequestKey(pageNumber);
    if (!silent) {
      this._loadingBoard.set(true);
    }
    try {
      const ciclo = this._selectedCicloValue();
      const corte = this.usarCortesWin() ? this._selectedCorteValue()?.split('|') : null;
      const busquedaActiva = Boolean(this.searchActive());
      // Una búsqueda concreta debe encontrar el lead aunque su fecha de instalación quede
      // fuera del ciclo o periodo seleccionado. Los semáforos explícitos se conservan.
      const range = !this.filtrarInstalacion() || busquedaActiva
        ? null
        : resolveMetricsRange(this.periodo(), this.dia(), this.hasta());
      const semaforoQuery = this.buildSemaforoQuery();
      const query: PostventaBandejaQuery = {
        pageNumber,
        pageSize: this.pageSize,
        sortBy: this.sortBy(),
        direction: this.direction(),
        ciclo: busquedaActiva || this.usarCortesWin() ? null : ciclo,
        mesCorteBase: busquedaActiva ? null : corte?.[0] ?? null,
        numeroCorteBase: busquedaActiva || !corte ? null : Number(corte[1]),
        fechaGestion: this._fechaGestion(),
        agruparPorRecibo: true,
        buscar: this.searchActive() || null,
        fechaDesde: range?.desde ?? null,
        fechaHasta: range?.hasta ?? (range?.desde ? localToday() : null),
        ...semaforoQuery
      };
      const page = await firstValueFrom(
        this.service.listarBandeja(query)
      );
      if (requestSeq !== this.boardRequestSeq || requestKey !== this.boardRequestKey(pageNumber)) {
        return;
      }
      this._pageNumber.set(page.page);
      this._totalRows.set(page.totalElements);
      this._rows.set(page.content.map((row) => this.withReciboGroup(row)));
    } catch (error) {
      // En refrescos silenciosos (realtime) no molestamos con un toast: stompjs reintenta solo.
      if (!silent && requestSeq === this.boardRequestSeq) {
        this._rows.set([]);
        this._totalRows.set(0);
        this.notify('error', this.errorMessage(error, 'No se pudo cargar la bandeja de Postventa.'));
      }
    } finally {
      if (requestSeq === this.boardRequestSeq) {
        this._loadingBoard.set(false);
      }
    }
  }

  async loadCiclos(seleccionarProximo = false): Promise<boolean> {
    if (!this.canLoadOperationalData()) return false;
    const requestSeq = ++this.ciclosRequestSeq;
    const proveedorId = this.providerScope.activeId();
    this._loadingCiclos.set(true);
    try {
      const catalogo = await firstValueFrom(this.service.listarCiclos());
      if (requestSeq !== this.ciclosRequestSeq || proveedorId !== this.providerScope.activeId()) return false;
      const proveedor = catalogo.proveedores.find((item) => item.idProveedor === proveedorId)
        ?? (catalogo.proveedores.length === 1 ? catalogo.proveedores[0] : null);
      if (!proveedor) throw new Error('Proveedor sin catálogo de facturación');
      const cortes = proveedor.tipoRegla === 'WIN' ? await firstValueFrom(this.service.listarCortes()) : [];
      if (requestSeq !== this.ciclosRequestSeq || proveedorId !== this.providerScope.activeId()) return false;
      this._proveedorCiclos.set(proveedor ?? null);
      this._cortesWin.set(cortes);
      this._fechaGestion.set(catalogo.fechaGestion);
      if (proveedor.tipoRegla === 'WIN') {
        this._selectedCicloValue.set(null);
        if (seleccionarProximo || !this.corteOptions().some(c => c.value === this._selectedCorteValue())) {
          this._selectedCorteValue.set(null);
        }
      } else if (seleccionarProximo) {
        this._selectedCorteValue.set(null);
        const proximo = [...proveedor.ciclos].sort((a, b) =>
          a.proximoVencimiento.localeCompare(b.proximoVencimiento) || a.ciclo - b.ciclo)[0];
        this._selectedCicloValue.set(proveedor.cicloSugerido ?? proximo?.ciclo ?? null);
      }
      return true;
    } catch (error) {
      if (requestSeq === this.ciclosRequestSeq && proveedorId === this.providerScope.activeId()) {
        this._proveedorCiclos.set(null);
        this.notify('error', this.errorMessage(error, 'No se pudieron cargar los filtros de facturación. Actualiza para reintentar.'));
      }
      return false;
    } finally {
      if (requestSeq === this.ciclosRequestSeq) this._loadingCiclos.set(false);
    }
  }

  async refreshBoard(): Promise<void> {
    if (await this.loadCiclos(this._proveedorCiclos() === null)) await this.loadBoard();
  }

  /**
   * Suscribe la bandeja al realtime de leads para que se actualice sola cuando un lead entra o sale
   * de POSTVENTA (p. ej. BACKOFFICE tipifica "instalado"), se toma/libera o se tipifica. Idempotente.
   */
  startRealtime(): void {
    if (this.realtimeIniciado || !this.canLoadOperationalData()) {
      return;
    }
    this.realtimeIniciado = true;

    this.realtime
      .watchTopic('/topic/leads/etapa/POSTVENTA')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (event) => {
          if (PostventaWorkspaceFacade.REALTIME_RELEVANTE.has(event.tipo)) {
            void this.reconcile();
          }
        },
        error: () => undefined
      });

    const empleadoId = this.session.getSession()?.empleadoId;
    if (empleadoId) {
      this.realtime
        .watchTopic(`/topic/leads/asesor/${empleadoId}`)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: (event) => {
            if (PostventaWorkspaceFacade.REALTIME_RELEVANTE.has(event.tipo)) {
              void this.reconcile();
            }
          },
          error: () => undefined
        });
    }
  }

  private async reconcile(): Promise<void> {
    if (this._reconciling() || !this.canDisplayOperationalData()) {
      return;
    }
    this._reconciling.set(true);
    try {
      await this.loadBoard(this._pageNumber(), true);
    } finally {
      this._reconciling.set(false);
    }
  }

  async changePage(pageNumber: number): Promise<void> {
    if (pageNumber === this._pageNumber()) {
      return;
    }
    await this.loadBoard(pageNumber);
  }

  async changeCiclo(value: number | null): Promise<void> {
    if (value === this._selectedCicloValue()) return;
    this._selectedCicloValue.set(value);
    this._pageNumber.set(0);
    await this.loadBoard(0);
  }

  async changeCorte(value: string | null): Promise<void> {
    if (!this.usarCortesWin() || !this.corteOptions().some(o => o.value === value)) return;
    this._selectedCorteValue.set(value);
    this._pageNumber.set(0);
    await this.loadBoard(0);
  }

  private corteLabel(corte: CortePostventaResponse): string {
    const meses = ['ENE', 'FEB', 'MAR', 'ABR', 'MAY', 'JUN', 'JUL', 'AGO', 'SEP', 'OCT', 'NOV', 'DIC'];
    const mes = Number(corte.mesCorteBase?.slice(5, 7));
    return `${meses[mes - 1]} ${corte.numeroCorteBase} · ${corte.mesCorteBase?.slice(0, 4)}`;
  }

  // --- Búsqueda auto con debounce ---
  onSearchInput(value: string): void {
    this.searchInput.set(value);
    this.cancelSearchDebounce();
    this.searchDebounceTimer = setTimeout(() => {
      this.searchDebounceTimer = null;
      const raw = this.searchInput().trim();
      if (raw && !this.normalizeSearch(raw)) {
        return;
      }
      void this.buscar();
    }, 320);
  }

  async buscar(): Promise<void> {
    this.cancelSearchDebounce();
    const term = this.normalizeSearch(this.searchInput());
    if (term === this.searchActive() && term === this.searchInput()) {
      return;
    }
    this.searchInput.set(term);
    this.searchActive.set(term);
    this._pageNumber.set(0);
    await this.loadBoard(0);
  }

  async limpiarBusqueda(): Promise<void> {
    this.cancelSearchDebounce();
    this.searchInput.set('');
    this.searchActive.set('');
    this._pageNumber.set(0);
    await this.loadBoard(0);
  }

  private cancelSearchDebounce(): void {
    if (this.searchDebounceTimer) {
      clearTimeout(this.searchDebounceTimer);
      this.searchDebounceTimer = null;
    }
  }

  // --- Filtro opcional por instalación; por defecto incluye todas las cohortes ---
  async onPeriodoChange(periodo: MetricsPeriodo): Promise<void> {
    this.periodo.set(periodo);
    this.dia.set(null);
    this.hasta.set(null);
    this.filtrarInstalacion.set(true);
    this._pageNumber.set(0);
    await this.loadBoard(0);
  }

  async onRangoChange(rango: MetricsRango): Promise<void> {
    this.dia.set(rango.desde);
    this.hasta.set(rango.hasta);
    this.filtrarInstalacion.set(true);
    this._pageNumber.set(0);
    await this.loadBoard(0);
  }

  async toggleFechasInstalacion(): Promise<void> {
    this.filtrarInstalacion.update((activo) => !activo);
    this._pageNumber.set(0);
    await this.loadBoard(0);
  }

  async limpiarSemaforos(): Promise<void> {
    await this.onSemaforoSelectionChange({ parents: [], children: [] });
  }

  // --- Semáforo filter ---
  async onSemaforoSelectionChange(selection: TreeSelectSelection): Promise<void> {
    this.selectedSemaforoParents.set([...selection.parents]);
    this.selectedSemaforoChildren.set([...selection.children]);
    this._pageNumber.set(0);
    await this.loadBoard(0);
  }

  private buildSemaforoQuery(): Record<string, string[]> {
    const result: Record<string, string[]> = {};
    const SEMAFORO_GROUP_KEYS: Record<string, string> = {
      Estado: 'estadoCliente',
      Plataforma: 'estadoCredenciales',
      Pago: 'estadoPago',
      Servicio: 'estadoServicio'
    };
    const selectedParents = this.selectedSemaforoParents();
    // Cada estado (ACTIVO, VENCIDA, ...) es un nodo de primer nivel del tree-select: al marcarlo
    // llega en `parents`, no en `children`. Se consideran ambas listas.
    const selectedKeys = new Set([...selectedParents, ...this.selectedSemaforoChildren()]);
    for (const group of this.semaforoGroups) {
      const paramKey = SEMAFORO_GROUP_KEYS[group.label];
      if (!paramKey) continue;
      if (selectedParents.includes(group.label)) {
        result[paramKey] = group.nodes.map(n => n.key);
      } else {
        const childKeys = group.nodes.filter(n => selectedKeys.has(n.key)).map(n => n.key);
        if (childKeys.length > 0) {
          result[paramKey] = childKeys;
        }
      }
    }
    return result;
  }

  // --- Sort ---
  changeColumnSort(field: string): void {
    if (this.sortBy() === field) {
      this.direction.set(this.direction() === 'desc' ? 'asc' : 'desc');
    } else {
      this.sortBy.set(field);
      this.direction.set('desc');
    }
    void this.loadBoard(0);
  }

  sortIcon(field: string): string {
    if (this.sortBy() !== field) return 'ti ti-arrows-sort';
    return this.direction() === 'asc' ? 'ti ti-sort-ascending' : 'ti ti-sort-descending';
  }

  async buscarRapido(term: string): Promise<void> {
    const buscar = this.normalizeSearch(term);
    this._coincidenciasBusqueda.set([]);
    if (!buscar) {
      this.notify('warn', 'Escribe el lead, documento o @usermeta que quieres buscar.');
      return;
    }
    this._loadingBoard.set(true);
    try {
      const response = await firstValueFrom(this.service.buscarLead(buscar));
      const coincidencias = (response.coincidencias ?? []).map((row) => this.withReciboGroup(row));
      if (coincidencias.length > 1) {
        this._coincidenciasBusqueda.set(coincidencias);
        this.notify('info', response.mensajeUsuario || 'Encontramos mas de una oportunidad en Postventa.');
        return;
      }
      const lead = response.lead ?? coincidencias[0] ?? null;
      if (!lead) {
        this.notify('warn', response.mensajeUsuario || 'No encontramos ese lead en Postventa.');
        return;
      }
      const row = this.withReciboGroup(lead);
      if ((row.etapa ?? response.etapaActual) === 'COBRANZA') {
        await this.openDrawer(row, true);
        this.notify('info', 'Lead en COBRANZA: se abre en modo consulta.');
        return;
      }
      await this.gestionar(row);
    } catch (error) {
      this.notify('error', this.errorMessage(error, 'No se pudo buscar el lead.'));
    } finally {
      this._loadingBoard.set(false);
    }
  }

  async gestionarCoincidenciaBusqueda(row: VisualLeadPostventa): Promise<void> {
    this._coincidenciasBusqueda.set([]);
    if (row.etapa === 'COBRANZA') {
      await this.openDrawer(row, true);
      this.notify('info', 'Lead en COBRANZA: se abre en modo consulta.');
      return;
    }
    await this.gestionar(row);
  }

  // ---------------------------------------------------------------------------
  // Abrir gestion (tomar con relevo) y cerrar
  // ---------------------------------------------------------------------------
  async gestionar(row: VisualLeadPostventa, confirmarReasignacion = false): Promise<void> {
    if (this._saving() || !this.ensureCanMutate()) {
      return;
    }
    this._saving.set(true);
    try {
      await firstValueFrom(this.service.tomarLead(row.idLead, { confirmarReasignacion }));
      await this.openDrawer(row, false);
    } catch (error) {
      if (!this.pedirConfirmacionRelevo(error, row)) {
        this.notify('error', this.errorMessage(error, 'No se pudo abrir la gestion del lead.'));
        await this.loadBoard();
      }
    } finally {
      this._saving.set(false);
    }
  }

  private pedirConfirmacionRelevo(error: unknown, row: VisualLeadPostventa): boolean {
    if (!(error instanceof HttpErrorResponse) || error.status !== 409) {
      return false;
    }
    const details = (error.error as { details?: PostventaAsignacionConflictDetails } | null)?.details;
    const requiere =
      Boolean(details?.requiereConfirmarReasignacion) ||
      Boolean(details?.requiereConfirmarLeadEnGestion) ||
      details?.tipo === 'CONFIRMACION_ASIGNACION_REQUERIDA' ||
      details?.tipo === 'LEAD_EN_GESTION';
    if (!requiere) {
      return false;
    }
    const asesor = details?.nombreAsesorActual || 'otro asesor de Postventa';
    this.confirmationService.confirm({
      header: 'Lead en gestion',
      message: `${asesor} tiene este lead en gestion ahora mismo. Si continuas, pasara a la tuya.`,
      icon: 'pi pi-exclamation-triangle',
      acceptLabel: 'Si, continuar',
      rejectLabel: 'Cancelar',
      acceptButtonStyleClass: 'p-button-warning',
      rejectButtonStyleClass: 'p-button-text',
      accept: () => void this.gestionar(row, true)
    });
    return true;
  }

  private async openDrawer(row: VisualLeadPostventa, consultaOnly: boolean): Promise<void> {
    this._selectedLead.set(row);
    this._drawerOpen.set(true);
    this.resetContext();
    this._consultaOnly.set(consultaOnly);
    await this.loadContext(row, false, consultaOnly);
    this.setPostventaManagingPresence(!consultaOnly);
  }

  // Cierre solicitado por el usuario (mask, icono X o boton): si hubo cambios sin tipificar, se
  // bloquea el cierre y se pide tipificar; si no, cierra normal.
  requestCloseDrawer(): void {
    if (this._gestionModificada()) {
      this.notify('warn', 'Registraste cambios en esta gestion. Tipificala para poder cerrarla.');
      return;
    }
    this.closeDrawer();
  }

  closeDrawer(): void {
    this.setPostventaManagingPresence(false);
    this._drawerOpen.set(false);
    this._selectedLead.set(null);
    this.resetContext();
  }

  private async reloadOpenLead(): Promise<void> {
    const row = this._selectedLead();
    if (!row) {
      return;
    }
    await this.loadContext(row, true, this._consultaOnly());
    await this.loadBoard(this._pageNumber());
  }

  private async loadContext(row: VisualLeadPostventa, silent = false, consultaOnly = false): Promise<void> {
    if (!this.canLoadOperationalData()) {
      return;
    }
    if (!silent) {
      this._loadingContext.set(true);
    }
    try {
      const [detail, eventos, catalogo, plataformas, marcas, entregas, periodos, encuestas, resumen, pagos] = await Promise.all([
        firstValueFrom(consultaOnly ? this.service.obtenerDetalleConsulta(row.idLead) : this.service.obtenerDetalle(row.idLead)),
        consultaOnly ? Promise.resolve({ content: [] as EventoResponse[] }) : firstValueFrom(this.service.listarEventos(row.idLead, this.recentPage())),
        consultaOnly ? Promise.resolve(null) : firstValueFrom(this.service.getCatalogoTipificaciones(row.idLead)),
        firstValueFrom(this.service.listarPlataformasDigitales()),
        firstValueFrom(this.service.listarMarcasDispositivo()),
        firstValueFrom(this.service.listarEntregas(row.idLead)),
        firstValueFrom(this.service.listarPeriodos(row.idLead)),
        firstValueFrom(this.service.listarEncuestas(row.idLead, this.recentPage())),
        firstValueFrom(this.service.obtenerResumenEncuestas(row.idLead)),
        firstValueFrom(this.service.listarPagos(row.idLead, this.recentPage()))
      ]);
      if (!this.canLoadOperationalData()) {
        return;
      }
      this._detail.set(detail);
      this._eventos.set(eventos.content);
      this._catalogo.set(catalogo);
      this._plataformas.set(plataformas);
      this._marcas.set(marcas);
      this._entregas.set(entregas);
      this._periodos.set(periodos);
      this._encuestas.set(encuestas.content);
      this._resumenEncuestas.set(resumen);
      this._pagos.set(pagos.content);

      if (!consultaOnly) {
        const idProv = detail.idProveedorEquipo ?? null;
        const idZona = detail.idZona ?? null;
        const [promosPreventa, promosPostventa] = await Promise.all([
          firstValueFrom(this.service.listarPromociones('PREVENTA', idProv, idZona)),
          firstValueFrom(this.service.listarPromociones('POSTVENTA', idProv, idZona))
        ]);
        this._promosPreventaDisponibles.set(promosPreventa);
        this._promosPvDisponibles.set(promosPostventa);
      }
      this._selectedPeriodoId.set(this.activePeriodo()?.id ?? null);
    } catch (error) {
      this.notify('error', this.errorMessage(error, 'No se pudo cargar la gestion del lead.'));
    } finally {
      this._loadingContext.set(false);
    }
  }

  // ---------------------------------------------------------------------------
  // Plataforma digital
  // ---------------------------------------------------------------------------
  async onPlataformaChanged(idPlataforma: number | null): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      return;
    }
    this._paquetes.set([]);
    this._credenciales.set([]);
    if (!idPlataforma) {
      return;
    }
    try {
      this._paquetes.set(await firstValueFrom(this.service.listarPaquetesPlataforma(idPlataforma)));
    } catch (error) {
      this.notify('error', this.errorMessage(error, 'No se pudieron cargar los paquetes.'));
    }
  }

  async onPaqueteChanged(idPaquete: number | null): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      return;
    }
    this._credenciales.set([]);
    if (!idPaquete) {
      return;
    }
    try {
      this._credenciales.set(await firstValueFrom(this.service.listarCredencialesPlataformaDisponibles(idPaquete)));
    } catch (error) {
      this.notify('error', this.errorMessage(error, 'No se pudieron cargar las credenciales.'));
    }
  }

  async entregarCredencial(request: EntregaCredencialPlataformaRequest): Promise<boolean> {
    const lead = this._selectedLead();
    if (!lead) {
      return false;
    }
    return this.run(
      () => this.service.entregarCredencial(lead.idLead, request),
      'Credencial entregada.',
      'No se pudo entregar la credencial.'
    );
  }

  async cambiarCorteLead(request: CambioCorteLeadRequest): Promise<boolean> {
    const lead = this._selectedLead();
    if (!lead) return false;
    return this.run(
      () => this.service.cambiarCorteLead(lead.idLead, request),
      'Corte actualizado correctamente.',
      'No se pudo cambiar el corte.'
    );
  }

  async asignarPromocion(idPromocion: number | null, etapa: 'PREVENTA' | 'POSTVENTA'): Promise<boolean> {
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return false;
    }
    const lead = this._selectedLead();
    if (!lead) return false;
    const msg = etapa === 'PREVENTA' ? 'Promocion de preventa actualizada.' : 'Oferta de retencion actualizada.';
    const failMsg = etapa === 'PREVENTA' ? 'No se pudo actualizar la promocion.' : 'No se pudo actualizar la oferta de retencion.';
    return this.run(
      () => this.service.asignarPromocionPostventa(lead.idLead, idPromocion, etapa),
      msg,
      failMsg
    );
  }

  async actualizarEstadoExpediente(estadoExpediente: string): Promise<boolean> {
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return false;
    }
    const lead = this._selectedLead();
    if (!lead) return false;
    return this.run(
      () => this.service.actualizarEstadoExpediente(lead.idLead, estadoExpediente),
      'Estado de expediente actualizado.',
      'No se pudo actualizar el estado de expediente.'
    );
  }

  // ---------------------------------------------------------------------------
  // Contacto externo (abre la app del sistema y registra el evento de contacto)
  // ---------------------------------------------------------------------------
  llamar(): void {
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return;
    }
    const detail = this._detail();
    const url = detail ? buildTelUrl(detail.prefijo, detail.lead) : null;
    if (!url) {
      this.notify('warn', 'El lead no tiene un numero valido para llamar.');
      return;
    }
    this.browserSession.allowExternalNavigation();
    window.location.assign(url);
    this.registrarContacto('LLAMADA');
  }

  registrarLlamadaOperativa(): void {
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return;
    }
    this.registrarContacto('LLAMADA');
  }

  showCallError(message: string): void {
    this.notify('warn', message);
  }

  chat(): void {
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return;
    }
    const detail = this._detail();
    const url = detail ? buildWhatsAppUrl(detail.prefijo, detail.lead) : null;
    if (!url) {
      this.notify('warn', 'El lead no tiene un numero valido para abrir WhatsApp.');
      return;
    }
    window.open(url, '_blank', 'noopener,noreferrer');
    this.registrarContacto('CHAT');
  }

  // Recuerda el medio y registra el evento de contacto (best-effort). Marca la gestion como
  // modificada: tras contactar, el asesor debe tipificar el resultado antes de cerrar.
  private registrarContacto(medio: 'LLAMADA' | 'CHAT'): void {
    const lead = this._selectedLead();
    if (!lead) {
      return;
    }
    this._medioContacto.set(medio);
    this._gestionModificada.set(true);
    firstValueFrom(this.service.registrarContacto(lead.idLead)).catch(() => undefined);
  }

  // ---------------------------------------------------------------------------
  // Encuesta
  // ---------------------------------------------------------------------------
  async registrarEncuesta(request: EncuestaPostventaRequest): Promise<boolean> {
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return false;
    }
    const lead = this._selectedLead();
    if (!lead) {
      return false;
    }
    const medio = this._medioContacto();
    if (!medio) {
      this.notify('warn', 'No puedes registrar una encuesta sin haberte comunicado con el cliente. Usa Llamar o Chat primero.');
      return false;
    }
    return this.run(
      () =>
        this.service.registrarEncuesta(lead.idLead, {
          ...request,
          tipoContacto: medio,
          idPeriodoFacturacion: this.activePeriodo()?.id ?? null
        }),
      'Encuesta registrada.',
      'No se pudo registrar la encuesta.'
    );
  }

  // ---------------------------------------------------------------------------
  // Facturacion
  // ---------------------------------------------------------------------------
  async confirmarFactura(request: PeriodoFacturacionFacturaRequest): Promise<boolean> {
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return false;
    }
    const periodo = this.selectedPeriodo();
    if (!periodo) {
      this.notify('warn', 'No hay periodo de facturacion seleccionado.');
      return false;
    }
    return this.run(
      () => this.service.confirmarFactura(periodo.id, request),
      'Factura actualizada.',
      'No se pudo actualizar la factura.'
    );
  }

  async registrarPago(request: Omit<PagoPostventaRequest, 'idPeriodoFacturacion'>): Promise<boolean> {
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return false;
    }
    const lead = this._selectedLead();
    const periodo = this.selectedPeriodo();
    if (!lead || !periodo) {
      this.notify('warn', 'No hay periodo de facturacion seleccionado.');
      return false;
    }
    return this.run(
      () => this.service.registrarPago(lead.idLead, { ...request, idPeriodoFacturacion: periodo.id }),
      'Pago registrado.',
      'No se pudo registrar el pago.'
    );
  }

  async cerrarPeriodo(request: CerrarPeriodoFacturacionRequest): Promise<boolean> {
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return false;
    }
    const periodo = this.selectedPeriodo();
    if (!periodo) {
      return false;
    }
    return this.run(
      () => this.service.cerrarPeriodo(periodo.id, request),
      'Periodo cerrado.',
      'No se pudo cerrar el periodo.'
    );
  }

  registerBeforeTipificarTask(key: string, task: BeforeTipificarTask): void {
    this.beforeTipificarTasks.set(key, task);
  }

  // ---------------------------------------------------------------------------
  // Tipificacion (cierra la gestion y libera el lead)
  // ---------------------------------------------------------------------------
  async tipificar(request: LeadTipificacionPostventaRequest): Promise<void> {
    const lead = this._selectedLead();
    if (!lead || this._saving() || !this.ensureCanMutate()) {
      return;
    }
    if (this._consultaOnly()) {
      this.notify('warn', 'Este lead esta abierto en modo consulta.');
      return;
    }
    if (!(await this.ejecutarCambiosPendientesAntesDeTipificar())) {
      this.notify('warn', 'Completa o corrige los cambios pendientes antes de tipificar.');
      return;
    }
    this._saving.set(true);
    try {
      // El contacto se registra al presionar Llamar/Chat; aqui solo tipificamos el resultado.
      await firstValueFrom(this.service.tipificarLead(lead.idLead, request));
      this.notify('success', 'Gestion tipificada.');
      this.closeDrawer();
      await this.loadBoard(this._pageNumber());
    } catch (error) {
      this.notify('error', this.errorMessage(error, 'No se pudo tipificar la gestion.'));
    } finally {
      this._saving.set(false);
    }
  }

  // ---------------------------------------------------------------------------
  // Utilidades internas
  // ---------------------------------------------------------------------------
  private async run(
    action: () => Observable<unknown>,
    okMessage: string,
    failMessage: string
  ): Promise<boolean> {
    if (!this.ensureCanMutate()) {
      return false;
    }
    this._saving.set(true);
    try {
      await firstValueFrom(action());
      this._gestionModificada.set(true);
      this.notify('success', okMessage);
      await this.reloadOpenLead();
      return true;
    } catch (error) {
      this.notify('error', this.errorMessage(error, failMessage));
      return false;
    } finally {
      this._saving.set(false);
    }
  }

  private async ejecutarCambiosPendientesAntesDeTipificar(): Promise<boolean> {
    for (const task of this.beforeTipificarTasks.values()) {
      const ok = await task();
      if (!ok) {
        return false;
      }
    }
    return true;
  }

  private resetContext(): void {
    this._detail.set(null);
    this._eventos.set([]);
    this._catalogo.set(null);
    this._entregas.set([]);
    this._periodos.set([]);
    this._encuestas.set([]);
    this._resumenEncuestas.set(null);
    this._pagos.set([]);
    this._paquetes.set([]);
    this._credenciales.set([]);
    this._selectedPeriodoId.set(null);
    this._promosPreventaDisponibles.set([]);
    this._promosPvDisponibles.set([]);
    this._gestionModificada.set(false);
    this._medioContacto.set(null);
    this._consultaOnly.set(false);
  }

  async initialize(): Promise<void> {
    if (!this.operationalGate.canActivateOperationalData() || this.initializeInFlight) {
      return;
    }

    this.initializeInFlight = true;
    try {
      // Resolver el proveedor activo antes de la primera bandeja evita mezclar proveedores.
      await this.providerScope.load();
      let proveedorId = this.providerScope.activeId();
      let ready = await this.loadCiclos(true);
      if (proveedorId !== this.providerScope.activeId()) {
        proveedorId = this.providerScope.activeId();
        ready = await this.loadCiclos(true);
      }
      if (ready && proveedorId === this.providerScope.activeId()) await this.loadBoard(0);
      if (this.operationalGate.canActivateOperationalData()) {
        this.startRealtime();
        this.operationalGate.markActivated();
      }
    } finally {
      this.initializeInFlight = false;
    }
  }

  private canLoadOperationalData(): boolean {
    return this.canDisplayOperationalData() || this.initializeInFlight;
  }

  private ensureCanMutate(): boolean {
    if (this.canMutateOperationalData()) {
      return true;
    }

    this.notify('warn', this.operationalGateMessage());
    return false;
  }

  private clearOperationalData(): void {
    this.operationalGate.clearActivation();
    this.setPostventaManagingPresence(false);
    this.boardRequestSeq += 1;
    this._rows.set([]);
    this._totalRows.set(0);
    this._pageNumber.set(0);
    this._loadingBoard.set(false);
    this._coincidenciasBusqueda.set([]);
    this.ciclosRequestSeq++;
    this._proveedorCiclos.set(null);
    this._selectedCicloValue.set(null);
    this._selectedCorteValue.set(null);
    this._cortesWin.set([]);
    this._fechaGestion.set(null);
    this._loadingCiclos.set(false);
    this.filtrarInstalacion.set(false);
    this.searchInput.set('');
    this.searchActive.set('');
    this.selectedSemaforoParents.set([]);
    this.selectedSemaforoChildren.set([]);
    this._drawerOpen.set(false);
    this._selectedLead.set(null);
    this._loadingContext.set(false);
    this.resetContext();
  }

  private recentPage() {
    return { pageNumber: 0, pageSize: 20, sortBy: 'createdAt', direction: 'desc' as const };
  }

  private withReciboGroup(row: LeadPostventaBandejaResponse): VisualLeadPostventa {
    const cliente = splitNombreDosLineas(row.nombreCliente);
    const asesorVentas = splitNombreAsesor(row.nombreAsesorVentas);
    const recibo = row.numeroReciboGestion;
    return {
      ...row,
      reciboGroupKey: recibo != null && recibo > 0 ? String(recibo) : 'POR_INICIAR',
      reciboGroupLabel: recibo != null && recibo > 0 ? `Recibo ${recibo}` : 'Por iniciar',
      clienteLinea1: cliente.linea1,
      clienteLinea2: cliente.linea2,
      asesorVentasLinea1: asesorVentas.linea1,
      asesorVentasLinea2: asesorVentas.linea2
    };
  }

  private normalizeSearch(value: string): string {
    const raw = (value ?? '').trim();
    if (!raw) {
      return '';
    }
    if (raw.startsWith('@')) {
      const usermeta = raw.replace(/\s+/g, '').replace(/^@+/, '');
      return usermeta ? `@${usermeta}` : '';
    }
    return raw.replace(/\D/g, '').trim();
  }

  private boardRequestKey(pageNumber: number): string {
    return JSON.stringify({
      pageNumber,
      pageSize: this.pageSize,
      proveedor: this.providerScope.activeId(),
      ciclo: this._selectedCicloValue(),
      corte: this._selectedCorteValue(),
      fechaGestion: this._fechaGestion(),
      buscar: this.searchActive(),
      filtrarInstalacion: this.filtrarInstalacion(),
      periodo: this.periodo(),
      desde: this.dia(),
      hasta: this.hasta(),
      semaforos: this.buildSemaforoQuery(),
      sortBy: this.sortBy(),
      direction: this.direction()
    });
  }

  private notify(severity: ToastSeverity, detail: string): void {
    this.messageService.add({ severity, summary: severity === 'error' ? 'Error' : 'Postventa', detail });
  }

  private setPostventaManagingPresence(active: boolean): void {
    if (!this.isPostventaPresenceRole() || (active && this._consultaOnly())) {
      return;
    }
    void this.presence.actualizarDisponibilidad(active ? 'GESTIONANDO' : 'DISPONIBLE').catch(() => undefined);
  }

  private isPostventaPresenceRole(): boolean {
    const role = this.session.getPrimaryRole();
    return role === 'ASESOR_POSTVENTA' || role === 'SUPERVISOR_POSTVENTA';
  }

  private errorMessage(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse) {
      const message = (error.error as { message?: string; detail?: string } | null)?.message
        ?? (error.error as { detail?: string } | null)?.detail
        ?? error.message;
      return message || fallback;
    }
    return fallback;
  }
}
