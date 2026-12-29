import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { AbstractControl, NonNullableFormBuilder, Validators } from '@angular/forms';
import { Observable, Subscription, firstValueFrom, map, tap } from 'rxjs';
import { AttendanceFacade } from '../../../core/facades/attendance.facade';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { DireccionCatalogoService } from '../../../core/services/direccion-catalogo.service';
import { AsesorVentasWorkspaceStateService } from '../../../core/services/asesor-ventas-workspace-state.service';
import { BrowserSessionService } from '../../../core/services/browser-session.service';
import { OperationalGateService } from '../../../core/services/operational-gate.service';
import { DisponibilidadOperativa, PresenceService } from '../../../core/services/presence.service';
import { SessionService } from '../../../core/services/session.service';
import { EstadoAsistencia } from '../../../shared/models/schedule/estado-asistencia';
import {
  AdicionalResponse,
  CampoCaptura,
  CampoConfigItem,
  CatalogoResponse,
  LeadAsesorVentasResponse,
  LeadDireccionRequest,
  LeadDetalleResponse,
  LeadIdentidadRequest,
  LeadOfertaComercialRequest,
  LeadSnapshotsRequest,
  OportunidadHermana,
  PageQuery,
  PlanOfertaFilterChange,
  PlanOfertaFilterState,
  PlanOfertaFilters,
  PlanResponse,
  PlataformaDigitalResponse,
  PromocionComercialResponse,
  SubtipificacionResponse,
  Tecnologia,
  TipoDomicilioOption,
  UbigeoItem
} from '../../../shared/models/preventa/preventa.models';
import { buildTelUrl, buildWhatsAppUrl, formatLeadIdentity } from '../../../shared/utils/phone-link';
import { formatApiErrorMessage } from '../../../shared/utils/api-error.utils';
import { looksLikeIdentificationDocument } from '../../../shared/utils/identification-document';
import { personNameValidator } from '../../../shared/utils/person-name';
import { PRIORITY_CAMPAIGN_LABEL, isPriorityCampaignName } from '../../../shared/utils/priority-campaign';
import { providerLogo as resolveProviderLogo } from '../../../shared/utils/provider-logo';
import { LeadRealtimeService } from '../../preventa/services/lead-realtime.service';
import { PreventaLeadService } from '../../preventa/services/preventa-lead.service';
import { opcionPrecioInicial, opcionPrecioParaPlanNuevo, opcionPrecioPendiente, opcionPrecioRequest, opcionesPrecioDe } from '../../../shared/utils/plan-precio-opcion';

type VisualLeadAsesor = LeadAsesorVentasResponse & { isNew?: boolean };
type ActiveDataTab = 'datos' | 'direccion' | 'oferta';
type SubtipificacionSelectOption = SubtipificacionResponse & { disabled?: boolean };
type OfertaProviderOption = { id: number; nombre: string };
type PreventaCompletaChecklistItem = { tab: ActiveDataTab; campo: string; completo: boolean };
type OfertaAdditionalSelection = {
  idAdicional: number;
  nombre: string;
  precioUnitario?: number;
  cantidad: number;
};

function identificationDocumentValidator(control: AbstractControl): { identificationDocument: true } | null {
  return looksLikeIdentificationDocument(String(control.value ?? '')) ? { identificationDocument: true } : null;
}

function coordinateValidator(control: AbstractControl): { coordinate: true } | null {
  const value = String(control.value ?? '').trim();
  return !value || /^-?\d+(?:\.\d+)?$/.test(value) ? null : { coordinate: true };
}

const DEFAULT_PLAN_OFERTA_FILTERS: PlanOfertaFilterState = {
  tienePrecioPromocional: true,
  tieneVelocidadPromocional: false,
  tienePromocionInterna: true,
  tipoServicio: null
};

const PERU_PHONE_PREFIX = '+51';
const PERU_LEAD_PATTERN = /^9\d{8}$/;
const INTERNATIONAL_LEAD_PATTERN = /^\d{6,15}$/;

// Mapa de cada campo configurable a su control de formulario y etiqueta (la misma que muestra el
// modal), para validar los obligatorios al cerrar venta. La fuente de verdad de que se muestra/exige
// es la config efectiva (proveedor del plan si existe; si no, equipo del lead).
const CAMPOS_CONFIGURABLES: Record<CampoCaptura, { tab: 'datos' | 'direccion'; control: string; label: string }> = {
  NOMBRE_MADRE: { tab: 'datos', control: 'nombreMadre', label: 'Madre' },
  NOMBRE_PADRE: { tab: 'datos', control: 'nombrePadre', label: 'Padre' },
  DOC_TITULAR_CELULAR: {
    tab: 'datos',
    control: 'numeroDocumentoTitularCelularRegistro',
    label: 'Numero de Documento del Titular del Celular'
  },
  NOMBRE_TITULAR_CELULAR: { tab: 'datos', control: 'nombreTitularCelularRegistro', label: 'Nombre del Titular del Celular' },
  PLANO: { tab: 'direccion', control: 'plano', label: 'Plano' }
};
const TIPIFICACION_NO_DESEA = 'NO DESEA';
const SUBTIPIFICACION_PREVENTA_DESAPROBADA = 'PREVENTA DESAPROBADA';

export function resolveSalesAdvisorAvailability(
  status: EstadoAsistencia,
  totalLeads: number,
  isManagingLead: boolean
): DisponibilidadOperativa | null {
  if (status === 'OFFLINE') {
    return null;
  }

  if (status === 'ALMUERZO' || status === 'SERVICIOS' || status === 'CAPACITACION') {
    return 'OCUPADO';
  }

  if (totalLeads >= 10) {
    return 'SATURADO';
  }

  if (isManagingLead) {
    return 'GESTIONANDO';
  }

  if (totalLeads >= 3) {
    return 'SIN_GESTIONAR';
  }

  if (totalLeads >= 1) {
    return 'CON_LEADS';
  }

  return 'DISPONIBLE';
}

@Injectable()
export class AsesorVentasWorkspaceFacade {
  private readonly browserSessionService = inject(BrowserSessionService);
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly operationalGateService = inject(OperationalGateService);
  private readonly attendanceFacade = inject(AttendanceFacade);
  private readonly presenceService = inject(PresenceService);
  private readonly sessionService = inject(SessionService);
  private readonly workspaceState = inject(AsesorVentasWorkspaceStateService);
  protected readonly preventaService = inject(PreventaLeadService);
  protected readonly direccionCatalogoService = inject(DireccionCatalogoService);
  private readonly realtimeService = inject(LeadRealtimeService);
  private readonly realtimeSubscription = new Subscription();
  private readonly newRowTimers = new Map<number, number>();
  private readonly saturationThreshold = 10;
  private initialized = false;
  private initializeInFlight = false;
  private reconcileQueued = false;
  private reconcileQueuedLeadId: number | null = null;
  private planOfertaLoadSequence = 0;
  private planOfertaZoneProviderId: number | null = null;
  private lastAttendanceStatus: EstadoAsistencia | null = null;
  private lastNotificationAt = 0;
  private readonly operationalGate = this.operationalGateService.createGate('asesor-ventas-workspace');
  private sharedCatalogsInFlight: Promise<void> | null = null;
  private domicilioLocationRequest = 0;

  readonly pageSize = 12;
  // Tope de gestiones "aparcadas" (EN_GESTION) a la vez. Debe coincidir con MAX_GESTIONES_SIMULTANEAS
  // del backend, que es quien lo impone de verdad (el asesor puede abrir varias pestañas).
  readonly maxGestionesSimultaneas = 3;
  readonly isLoading = signal(false);
  readonly isReconciling = signal(false);
  readonly isSaving = signal(false);
  readonly identidadEditorOpen = signal(false);
  readonly identidadNumberMaxLength = signal(9);
  readonly successMessage = signal<string | null>(null);
  readonly warningMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);
  readonly rows = signal<VisualLeadAsesor[]>([]);
  readonly detail = signal<LeadDetalleResponse | null>(null);
  // Multi-titular: oportunidades del contacto del lead en gestión (para el selector del modal).
  readonly oportunidadesContacto = signal<OportunidadHermana[]>([]);
  // Ids de oportunidades del contacto ya tipificadas en esta sesión de gestión (para avanzar
  // a la siguiente pendiente al tipificar, en vez de cerrar). Se reinicia al abrir/cerrar.
  private readonly tipificadasEnSesion = signal<Set<number>>(new Set());
  // Chips visibles para el asesor: oportunidades del contacto aún en PREVENTA y NO tipificadas en
  // esta sesión (una vez tipificada, sale de su alcance y abrirla daría "Lead no encontrado").
  readonly chipsOportunidades = computed(() =>
    this.oportunidadesContacto().filter(
      (op) =>
        !this.tipificadasEnSesion().has(op.id) &&
        // PREVENTA: oportunidades hermanas normales. Además, el lead en otra etapa que se está
        // atendiendo (atención GTR) para poder volver a él y tipificarlo informativamente.
        (op.etapa === 'PREVENTA' || op.id === this.atencionLeadId())
    )
  );
  // Oportunidades que el asesor DEBE resolver en esta sesión: la que abrió + las que creó con
  // "Nueva oportunidad". Las demás hermanas asignadas son visibles y editables pero opcionales.
  private oportunidadesActivasSesion = new Set<number>();
  // Oportunidades CREADAS en esta sesión (no la principal): candidatas a descartar con la "X" si
  // siguen vacías. La principal nunca está aquí, así que nunca se puede descartar.
  private oportunidadesCreadasSesion = new Set<number>();
  // Atención GTR: id del lead que se está atendiendo aunque siga en otra etapa. Sus campos van en
  // solo lectura; tipificarlo es OPCIONAL (informativo) y al cerrar se libera si no se tipificó.
  readonly atencionLeadId = signal<number | null>(null);
  readonly selectedLeadId = signal<number | null>(null);
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);
  readonly pageNumber = signal(0);
  readonly catalogo = signal<CatalogoResponse | null>(null);
  readonly selectedTipificacionCode = signal('');
  readonly selectedSubtipificacionCode = signal('');
  readonly planes = signal<PlanResponse[]>([]);
  readonly planOfertaFilters = signal<PlanOfertaFilterState>({ ...DEFAULT_PLAN_OFERTA_FILTERS });
  readonly planOfertaLoading = signal(false);
  readonly planOfertaError = signal<string | null>(null);
  readonly planOfertaZoneFallback = signal(false);
  readonly promociones = signal<PromocionComercialResponse[]>([]);
  readonly adicionales = signal<AdicionalResponse[]>([]);
  readonly selectedOfertaProviderId = signal<number | null>(null);
  private readonly camposConfigByProviderId = signal<Record<number, CampoConfigItem[]>>({});
  readonly selectedOfertaAdditionals = signal<OfertaAdditionalSelection[]>([]);
  readonly departamentos = signal<UbigeoItem[]>([]);
  readonly plataformasDigitales = signal<PlataformaDigitalResponse[]>([]);
  readonly provinciasDomicilio = signal<UbigeoItem[]>([]);
  readonly distritosDomicilio = signal<UbigeoItem[]>([]);
  readonly domicilioLocationLoading = signal(false);
  readonly isManagingLead = signal(false);
  readonly detailDialogOpen = signal(false);
  readonly activeDataTab = signal<ActiveDataTab>('datos');
  readonly showComment = signal(false);
  readonly canViewPreviousComment = computed(() => !this.isSalesAdvisorOrOjt());
  readonly skeletonRows = Array.from({ length: 8 });
  readonly todayLabel = this.capitalizeFirst(
    new Intl.DateTimeFormat('es-PE', {
      weekday: 'long',
      day: 'numeric',
      month: 'long'
    }).format(new Date())
  );
  readonly tipoDocumentoOptions = ['DNI', 'CE', 'RUC'];
  readonly tipoDomicilioOptions = signal<TipoDomicilioOption[]>([]);
  readonly tipoUrbanizacionOptions = signal<string[]>([]);
  readonly tipoViaOptions = ['AVENIDA', 'JIRON', 'CALLE', 'PASAJE', 'PROLONGACION'];
  readonly tecnologiaOptions: Tecnologia[] = ['HFC', 'FTTH', 'HIBRIDA'];

  readonly datosForm = this.fb.group({
    tipoDocumento: ['', [Validators.required]],
    numeroDocumentoTitularServicio: ['', [Validators.required]],
    ubigeoNacimiento: [''],
    nombreTitularServicio: ['', [personNameValidator]],
    celularRegistro: [''],
    celularReferencia: [''],
    celularGrabacion: [''],
    correo: ['', [Validators.required, Validators.email]],
    fechaNacimiento: [''],
    parentesco: [''],
    nombreMadre: ['', [personNameValidator]],
    nombrePadre: ['', [personNameValidator]],
    numeroDocumentoTitularCelularRegistro: [''],
    nombreTitularCelularRegistro: ['', [personNameValidator]]
  });

  readonly direccionForm = this.fb.group({
    idDepartamentoDomicilio: [0],
    idProvinciaDomicilio: [0],
    idDistritoDomicilio: [0],
    ubigeoDomicilio: [''],
    idTipoDomicilio: [null as number | null],
    tipoUrbanizacion: [''],
    tipoVia: [''],
    via: [''],
    direccion: ['', [identificationDocumentValidator]],
    referencia: [''],
    latitud: [null as number | string | null, [coordinateValidator]],
    longitud: [null as number | string | null, [coordinateValidator]],
    urbanizacion: [''],
    numero: [''],
    manzana: [''],
    lote: [''],
    nombreEdificio: [''],
    nombreCondominio: [''],
    piso: ['', [Validators.pattern(/^\d*$/)]],
    interior: [''],
    plano: [''],
    esJalaCobertura: [false],
    esZonaPintada: [false]
  });

  readonly ofertaForm = this.fb.group({
    idProveedor: [0],
    idPlan: [0],
    /** Opción de precio promocional elegida ('' | 'REGULAR' | id). Ver shared/utils/plan-precio-opcion. */
    opcionPrecio: [''],
    idPromocionInterna: [0]
  });

  readonly identidadForm = this.fb.group({
    prefijo: [PERU_PHONE_PREFIX, [Validators.required, Validators.pattern(/^\+\d{1,3}$/)]],
    lead: ['', [Validators.required, Validators.pattern(PERU_LEAD_PATTERN)]]
  });

  readonly tipificacionForm = this.fb.group({
    codigoTipificacion: ['', [Validators.required]],
    codigoSubtipificacion: ['', [Validators.required]],
    comentario: [''],
    horaProgramada: [''],
    idPlataformaDigitalOfrecida: [null as number | null],
    tecnologia: ['' as Tecnologia | ''],
    esFullClaro: [false]
  });

  readonly subtipificaciones = computed<SubtipificacionSelectOption[]>(() => {
    const codigo = this.selectedTipificacionCode();
    const subtipificaciones =
      this.catalogo()?.tipificaciones.find((tipificacion) => tipificacion.codigo === codigo)?.subtipificaciones ?? [];

    return [...subtipificaciones]
      .sort((left, right) => left.orden - right.orden)
      .map((subtipificacion) => ({
        ...subtipificacion,
        disabled: this.isSubtipificacionManualBloqueada(codigo, subtipificacion.codigo)
      }));
  });
  readonly tipificaciones = computed(() => {
    return [...(this.catalogo()?.tipificaciones ?? [])].sort((left, right) => left.orden - right.orden);
  });
  readonly ofertaProviderOptions = computed<OfertaProviderOption[]>(() => {
    const providersById = new Map<number, OfertaProviderOption>();
    for (const proveedor of this.detail()?.proveedoresEquipo ?? []) {
      if (proveedor.id) {
        providersById.set(proveedor.id, {
          id: proveedor.id,
          nombre: proveedor.nombre ?? `Proveedor ${proveedor.id}`
        });
      }
    }
    if (providersById.size) {
      return [...providersById.values()].sort((left, right) => left.nombre.localeCompare(right.nombre));
    }
    for (const plan of this.planes()) {
      if (plan.idProveedor) {
        providersById.set(plan.idProveedor, {
          id: plan.idProveedor,
          nombre: plan.nombreProveedor ?? `Proveedor ${plan.idProveedor}`
        });
      }
    }
    return [...providersById.values()].sort((left, right) => left.nombre.localeCompare(right.nombre));
  });
  readonly planOfertaZoneLabel = computed(() => this.detail()?.nombreZona ?? this.detail()?.plan?.nombreZona ?? null);
  readonly planOfertaZoneAvailable = computed(() => {
    const idZona = this.detail()?.idZona;
    return typeof idZona === 'number' && idZona > 0;
  });
  // Config efectiva de campos: si hay proveedor elegido en oferta, usa sus reglas de captura; si no,
  // usa la configuracion del equipo del lead que viaja en el detalle.
  readonly camposConfig = computed<CampoConfigItem[]>(() => {
    const idProveedor = this.selectedOfertaProviderId();
    if (idProveedor) {
      const providerConfig = this.camposConfigByProviderId()[idProveedor];
      if (providerConfig) {
        return providerConfig;
      }
      return [];
    }
    return this.detail()?.camposConfig ?? [];
  });
  // Set de keys visibles para el componente. Ref estable por detalle (computed memoiza) y .has()
  // devuelve un primitivo: seguro con PrimeNG + OnPush (no genera refs nuevas por change detection).
  readonly camposVisibles = computed<ReadonlySet<string>>(
    () => new Set(this.camposConfig().filter((campo) => campo.visible).map((campo) => campo.campo))
  );
  readonly planOptions = computed(() => {
    const idProveedor = this.selectedOfertaProviderId();
    const providerPlans = idProveedor ? this.planes().filter((plan) => plan.idProveedor === idProveedor) : [];
    return [{ id: 0, nombre: 'Sin plan' }, ...providerPlans];
  });
  readonly promocionOptions = computed(() => [
    { id: 0, reglaComercial: 'Sin promoción' },
    ...this.promociones()
  ]);
  readonly ofertaAdditionalsTotal = computed(() =>
    this.selectedOfertaAdditionals().reduce((total, adicional) => total + (adicional.precioUnitario ?? 0) * adicional.cantidad, 0)
  );
  // El lead abierto está en otra etapa: se atiende en solo lectura (atención GTR).
  readonly atencionOtraEtapa = computed(() => !!this.detail()?.atencionOtraEtapa);
  readonly esProveedorClaroSeleccionado = computed(() => {
    const idProveedor = this.selectedOfertaProviderId();
    const proveedor = this.ofertaProviderOptions().find((item) => item.id === idProveedor);
    const nombreProveedor = proveedor?.nombre ?? this.detail()?.plan?.nombreProveedor ?? this.detail()?.nombreProveedorPlan;
    return nombreProveedor?.trim().toUpperCase() === 'CLARO';
  });
  readonly esProveedorWinSeleccionado = computed(() => {
    const idProveedor = this.selectedOfertaProviderId();
    const proveedor = this.ofertaProviderOptions().find((item) => item.id === idProveedor);
    const nombreProveedor = proveedor?.nombre ?? this.detail()?.plan?.nombreProveedor ?? this.detail()?.nombreProveedorPlan;
    return nombreProveedor?.trim().toUpperCase() === 'WIN';
  });
  readonly mostrarDatosClaro = computed(() => this.esProveedorClaroSeleccionado() && !this.atencionOtraEtapa());
  readonly mostrarDatosWin = computed(() => this.esProveedorWinSeleccionado() && !this.atencionOtraEtapa());
  readonly requiereTecnologiaClaro = computed(() => this.mostrarDatosClaro() && this.requiresVentaCompleta());
  // Subtipi seleccionada (objeto del catálogo) para leer sus comportamientos data-driven.
  readonly selectedSubtipificacion = computed(() =>
    this.subtipificaciones().find((sub) => sub.codigo === this.selectedSubtipificacionCode()) ?? null
  );
  readonly requiresScheduledTime = computed(
    () => this.selectedSubtipificacion()?.comportamientos?.includes('REQUIERE_HORA_PROGRAMADA') ?? false
  );
  readonly requiresVentaCompleta = computed(
    () => this.selectedSubtipificacion()?.comportamientos?.includes('ES_CIERRE_PREVENTA') ?? false
  );
  // Métodos (NO computed): `form.dirty` no es una señal, así que un computed quedaría congelado en
  // su primer valor (pristine = false) y nunca detectaría cambios. Como métodos se evalúan frescos.
  hasUnsavedDataChanges(): boolean {
    return this.datosForm.dirty || this.direccionForm.dirty || this.ofertaForm.dirty;
  }
  hasPendingIdentityChange(): boolean {
    const detail = this.detail();
    if (!detail || this.hasLeadPhone(detail)) {
      return false;
    }
    return this.identidadForm.controls.lead.value.trim().length > 0;
  }
  hasPendingPreTipifyChanges(): boolean {
    return this.hasUnsavedDataChanges() || this.hasPendingIdentityChange();
  }
  hasUnsavedModalChanges(): boolean {
    return this.hasPendingPreTipifyChanges() || this.tipificacionForm.dirty;
  }
  preventaCompletaChecklist(): PreventaCompletaChecklistItem[] {
    return this.buildVentaCompletaChecklist();
  }
  readonly canDisplayOperationalData = this.operationalGate.canDisplayOperationalData;
  readonly canMutateOperationalData = this.operationalGate.canMutateOperationalData;
  readonly allowsNewOpportunity: boolean = true;
  /** El horario termino pero el asesor sigue con un lead en gestion: puede terminarlo (gracia de cierre). */
  /** Turno terminado: se muestra siempre que la salida ya paso, gestionando o no. */
  readonly wrapUpActive = computed(() => this.attendanceFacade.isPastSalida());
  /** Permite actuar sobre el lead que se esta gestionando aunque el horario haya terminado. */
  readonly canFinishManagedLead = computed(
    () => this.canMutateOperationalData() || this.isManagingLead()
  );

  /** Endpoints del selector de números; los contextos especializados pueden sobrescribirlos. */
  phoneNumbersUrl(idLead: number): string {
    return `${API_CONSTANTS.gatewayBaseUrl}/leads/${idLead}/numeros-llamada`;
  }

  phoneNumberUpdateUrl(idLead: number): string {
    return `${API_CONSTANTS.gatewayBaseUrl}/leads/${idLead}/numero-para-llamar`;
  }


  constructor() {
    effect(() => {
      const status = this.operationalGateService.currentStatus();
      this.totalElements();
      this.isManagingLead();
      void this.syncDisponibilidadOperativa();
      // Solo limpiamos con un OFFLINE CONFIRMADO por el backend. Un OFFLINE "no confirmado" (estado aun
      // sin cargar / re-login) es en realidad "verificando" y no debe vaciar la bandeja.
      if (this.operationalGateService.isConfirmedOffline()) {
        // Gracia de cierre: si su horario termino pero esta gestionando un lead, NO limpiar la
        // bandeja ni cerrar el modal; debe poder terminar ese lead antes de cerrar su turno.
        if (this.isManagingLead()) {
          this.lastAttendanceStatus = status;
          return;
        }
        this.clearBoardForOffline();
        this.lastAttendanceStatus = status;
        return;
      }
      if (this.operationalGate.canActivateOperationalData() && !this.initialized && !this.initializeInFlight) {
        void this.initialize();
      } else if (this.operationalGate.canActivateOperationalData() && this.lastAttendanceStatus !== 'ONLINE') {
        void this.refreshPage(true).catch(() => undefined);
      }
      this.lastAttendanceStatus = status;
    });

    // Mientras el asesor gestiona un lead, conservar su presencia aunque su horario termine,
    // para que pueda terminarlo antes de cerrar turno (y el GTR no lo marque como abandonador aun).
    effect(() => {
      this.attendanceFacade.setManagingLeadActive(this.isManagingLead());
    });
  }

  start(): void {
    this.realtimeSubscription.add(
      this.tipificacionForm.controls.codigoTipificacion.valueChanges.subscribe((codigo) => {
        this.selectedTipificacionCode.set(codigo);
        // Al cambiar de tipificación se resetea la subtipi; su suscripción limpia hora si ya no aplica.
        this.tipificacionForm.controls.codigoSubtipificacion.setValue('');
      })
    );

    this.realtimeSubscription.add(
      this.tipificacionForm.controls.codigoSubtipificacion.valueChanges.subscribe((codigo) => {
        this.selectedSubtipificacionCode.set(codigo ?? '');
        if (!this.requiresScheduledTime()) {
          this.tipificacionForm.controls.horaProgramada.setValue('');
        }
      })
    );

    this.realtimeSubscription.add(
      this.identidadForm.controls.prefijo.valueChanges.subscribe((prefijo) => {
        this.updateIdentidadLeadValidation(prefijo);
      })
    );

    const empleadoId = this.sessionService.getSession()?.empleadoId;
    if (empleadoId) {
      this.realtimeSubscription.add(
        this.realtimeService.watchTopic(`/topic/leads/asesor/${empleadoId}`).subscribe({
          next: (event) => {
            if (
              [
                'ASIGNACION',
                'CONTACTO',
                'DATOS_PREVENTA_ACTUALIZADOS',
                'DIRECCION_ACTUALIZADA',
                'OFERTA_COMERCIAL_ACTUALIZADA',
                'GESTION_INICIADA',
                'TIPIFICACION',
                // El GTR llena documento/direccion (snapshots) del lead ya asignado: refrescar bandeja
                // y modal para que el asesor vea esos datos sin recargar.
                'SNAPSHOTS_ACTUALIZADOS',
                'IDENTIDAD_ACTUALIZADA'
              ].includes(event.tipo)
            ) {
              void this.reconcile(event.idLead);
            }
          },
          error: () => {
            this.errorMessage.set(
              'Se perdio conexion con el sistema. Si estamos en una actualizacion, recarga la pagina en unos segundos hasta que esta alerta desaparezca.'
            );
          }
        })
      );
    }
  }

  stop(): void {
    this.realtimeSubscription.unsubscribe();
    for (const timerId of this.newRowTimers.values()) {
      window.clearTimeout(timerId);
    }
    this.newRowTimers.clear();
  }

  async initialize(): Promise<void> {
    if (!this.operationalGate.canActivateOperationalData() || this.initializeInFlight) {
      return;
    }

    this.initializeInFlight = true;
    this.isLoading.set(true);
    this.clearMessages();
    try {
      await Promise.all([this.refreshPage(false), this.ensureDrawerCatalogs()]);
      await this.restoreManagingLeadAfterRefresh();
      this.initialized = true;
      this.operationalGate.markActivated();
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cargar la operacion de asesor.'));
    } finally {
      this.initializeInFlight = false;
      this.isLoading.set(false);
    }
  }

  async openDetail(idLead: number): Promise<void> {
    if (!this.canMutateOperationalData()) {
      this.errorMessage.set('Marca ONLINE para gestionar Leads.');
      return;
    }
    if (this.isManagingLead() && this.selectedLeadId() !== idLead) {
      this.errorMessage.set('Tipifica o minimiza el Lead actual antes de abrir otro.');
      return;
    }
    if (this.hasUnsavedModalChanges() && this.selectedLeadId() !== idLead) {
      this.errorMessage.set('Guarda los datos pendientes o limpia los cambios antes de gestionar otro lead.');
      return;
    }
    // Reset de la sesión de gestión (oportunidades) despues de pasar los guards: si el open se aborta
    // arriba, no tocamos el estado de la sesión que pueda seguir viva en otro lead.
    this.tipificadasEnSesion.set(new Set());
    this.oportunidadesActivasSesion = new Set([idLead]);
    this.oportunidadesCreadasSesion = new Set();
    this.atencionLeadId.set(null);
    this.selectedLeadId.set(idLead);
    this.clearMessages();
    this.isSaving.set(true);
    try {
      await firstValueFrom(this.preventaService.iniciarGestionLead(idLead));
      const detail = await firstValueFrom(this.preventaService.obtenerDetalleAsesor(idLead));
      this.detail.set(detail);
      // Atención GTR: el lead sigue en otra etapa. Es opcional tipificarlo, así que no lo marcamos
      // como obligatorio de la sesión; solo las oportunidades que el asesor cree serán obligatorias.
      if (detail.atencionOtraEtapa) {
        this.atencionLeadId.set(idLead);
        this.oportunidadesActivasSesion.delete(idLead);
      }
      this.patchForms(detail);
      await this.refreshOfferCatalogs(detail.idPlan ?? 0, this.resolveProveedorOfertaInicial(detail));
      await this.cargarCatalogoDelLead(idLead, this.selectedOfertaProviderId());
      this.detailDialogOpen.set(true);
      this.isManagingLead.set(true);
      this.workspaceState.setManagingLeadState(idLead);
      await this.cargarOportunidadesContacto(idLead);
      await this.refreshPage(true);
    } catch (error) {
      this.selectedLeadId.set(null);
      this.workspaceState.clearManagingLeadState();
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo abrir el detalle.'));
    } finally {
      this.isSaving.set(false);
    }
  }

  /** Carga las oportunidades del contacto del lead (para el selector del modal). */
  private async cargarOportunidadesContacto(idLead: number): Promise<void> {
    try {
      const lista = await firstValueFrom(this.preventaService.listarOportunidadesContacto(idLead));
      this.oportunidadesContacto.set(lista ?? []);
    } catch {
      this.oportunidadesContacto.set([]);
    }
  }

  /** Cambia el modal a otra oportunidad (hermana) del mismo contacto, en la misma llamada. */
  async cambiarOportunidad(idLead: number): Promise<void> {
    if (idLead === this.selectedLeadId()) {
      return;
    }
    // Auto-guardar lo ingresado en la oportunidad actual antes de cambiar, para no perderlo.
    // Si los datos están incompletos para guardar, guardarAntesDeTipificar avisa y no se cambia.
    const actual = this.detail();
    if (actual && this.hasPendingPreTipifyChanges()) {
      const guardado = await this.guardarAntesDeTipificar(actual, false);
      if (!guardado) {
        return;
      }
    }
    this.selectedLeadId.set(idLead);
    this.clearMessages();
    this.isSaving.set(true);
    try {
      await firstValueFrom(this.preventaService.iniciarGestionLead(idLead));
      const detail = await firstValueFrom(this.preventaService.obtenerDetalleAsesor(idLead));
      this.detail.set(detail);
      this.patchForms(detail);
      await this.refreshOfferCatalogs(detail.idPlan ?? 0, this.resolveProveedorOfertaInicial(detail));
      await this.cargarCatalogoDelLead(idLead, this.selectedOfertaProviderId());
      this.isManagingLead.set(true);
      this.workspaceState.setManagingLeadState(idLead);
      await this.cargarOportunidadesContacto(idLead);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cambiar de oportunidad.'));
    } finally {
      this.isSaving.set(false);
    }
  }

  /** Crea otra oportunidad para el mismo contacto (otro titular) y cambia el modal a ella. */
  async crearOportunidadAdicional(): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }
    // Atención GTR: el lead actual es de solo lectura, no hay nada que guardar ni validar antes de
    // crear la nueva oportunidad. En PREVENTA normal sí guardamos lo ingresado para no perderlo.
    if (this.hasPendingIdentityChange() || !detail.atencionOtraEtapa) {
      // Sin restricciones de documento: el asesor crea la oportunidad a voluntad (su responsabilidad).
      // Guardamos lo que ya ingresó en la oportunidad actual (sin tipificar) para no perderlo.
      const guardado = await this.guardarAntesDeTipificar(detail, false);
      if (!guardado) {
        return;
      }
    }
    this.isSaving.set(true);
    let nuevoId: number;
    try {
      nuevoId = await firstValueFrom(this.preventaService.crearOportunidadAdicional(detail.id));
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo crear la nueva oportunidad.'));
      return;
    } finally {
      this.isSaving.set(false);
    }
    // La creó el asesor: queda activa (obligatoria) y descartable si sigue vacía.
    this.oportunidadesActivasSesion.add(nuevoId);
    this.oportunidadesCreadasSesion.add(nuevoId);
    await this.cambiarOportunidad(nuevoId);
    this.mostrarExito('Nueva oportunidad creada para el mismo contacto (otro titular).');
  }

  // La "X" solo aparece en oportunidades creadas en esta sesión que siguen vacías (sin documento).
  // La principal nunca está en `oportunidadesCreadasSesion`, así que nunca se puede descartar.
  puedeDescartar(op: OportunidadHermana): boolean {
    return this.oportunidadesCreadasSesion.has(op.id) && !op.numeroDocumentoTitular;
  }

  async descartarOportunidad(idLead: number, event?: Event): Promise<void> {
    event?.stopPropagation();
    const esActual = idLead === this.detail()?.id;
    this.isSaving.set(true);
    try {
      await firstValueFrom(this.preventaService.descartarOportunidad(idLead));
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo descartar la oportunidad.'));
      return;
    } finally {
      this.isSaving.set(false);
    }
    this.oportunidadesActivasSesion.delete(idLead);
    this.oportunidadesCreadasSesion.delete(idLead);
    this.tipificadasEnSesion.update((s) => {
      const copia = new Set(s);
      copia.delete(idLead);
      return copia;
    });

    if (esActual) {
      // Redirigir solo a oportunidades aún gestionables (no tipificadas/liberadas): una hermana ya
      // tipificada o el lead de otra etapa ya liberado no se pueden reabrir (saldría "no encontrado").
      const restante = this.oportunidadesContacto().find(
        (op) => op.id !== idLead && !this.tipificadasEnSesion().has(op.id)
      );
      if (restante) {
        await this.cambiarOportunidad(restante.id);
      } else {
        // No queda nada por gestionar: liberar el lead de otra etapa (si no se tipificó) y cerrar.
        await this.liberarAtencionPendiente();
        this.closeDetail();
      }
    } else {
      const actual = this.detail();
      if (actual) {
        await this.cargarOportunidadesContacto(actual.id);
      }
    }
    this.mostrarExito('Oportunidad descartada.');
  }

  requestCloseDetail(): void {
    // Atención GTR: tipificar el lead en otra etapa es opcional. Solo se bloquea el cierre si quedan
    // oportunidades NUEVAS (creadas en esta sesión) sin tipificar; el lead en otra etapa se libera.
    if (this.atencionLeadId() !== null) {
      const pendientes = [...this.oportunidadesActivasSesion].filter((id) => !this.tipificadasEnSesion().has(id));
      if (pendientes.length) {
        this.errorMessage.set('Tipifica las nuevas oportunidades que creaste antes de cerrar.');
        this.detailDialogOpen.set(true);
        return;
      }
      if (this.hasPendingPreTipifyChanges()) {
        this.errorMessage.set('Hay datos sin guardar. Guarda los cambios o limpia lo ultimo ingresado antes de cerrar.');
        this.detailDialogOpen.set(true);
        return;
      }
      this.closeDetail();
      return;
    }
    if (this.isManagingLead()) {
      this.errorMessage.set('Debes tipificar el Lead antes de cerrar esta gestion.');
      this.detailDialogOpen.set(true);
      return;
    }
    if (this.hasPendingPreTipifyChanges()) {
      this.errorMessage.set('Hay datos sin guardar. Guarda los cambios o limpia lo ultimo ingresado antes de cerrar.');
      this.detailDialogOpen.set(true);
      return;
    }
    this.closeDetail();
  }

  private closeDetail(): void {
    // Atención GTR: si el lead en otra etapa no se tipificó (informativo), liberarlo al cerrar para
    // que vuelva a estar disponible en su etapa. Si se tipificó, el backend ya lo liberó.
    const atencionId = this.atencionLeadId();
    const atencionSinTipificar = atencionId !== null && !this.tipificadasEnSesion().has(atencionId);
    this.resetDetailSignals();
    if (atencionId !== null && atencionSinTipificar) {
      void this.liberarAtencionEnSegundoPlano(atencionId);
    }
  }

  /**
   * Minimiza la gestión actual: guarda lo ingresado y cierra el modal SIN tipificar. El lead queda
   * EN_GESTION (aparcado) y vuelve a la bandeja como "Retomar", para que el asesor gestione otros
   * mientras este se destraba. A diferencia de cerrar, no exige tipificación ni libera la atención de
   * un lead en otra etapa: se retoma tal cual quedó.
   */
  async minimizeDetail(): Promise<void> {
    const detail = this.detail();
    if (!detail || !this.detailDialogOpen()) {
      return;
    }
    this.clearMessages();
    // Guardar lo válido para no perderlo. En atención GTR los datos son de solo lectura: no hay
    // nada que guardar. Si algún form está dirty pero inválido, lo descartamos (markAsPristine)
    // para no bloquear: minimizar es "aparcar", no requiere datos completos.
    if (this.hasPendingIdentityChange() || (!this.atencionOtraEtapa() && this.hasUnsavedDataChanges())) {
      this.discardInvalidDirtyForms();
      if (this.hasPendingIdentityChange() || this.hasUnsavedDataChanges()) {
        const guardado = await this.guardarAntesDeTipificar(detail, false);
        if (!guardado) {
          return;
        }
      }
    }
    this.resetDetailSignals();
    // El lead sigue EN_GESTION en el backend; refrescamos la bandeja para que aparezca como "Retomar".
    await this.refreshPage(true).catch(() => undefined);
  }

  private discardInvalidDirtyForms(): void {
    for (const form of [this.datosForm, this.direccionForm, this.ofertaForm]) {
      if (form.dirty && form.invalid) {
        form.markAsPristine();
      }
    }
  }

  // Limpia todo el estado del modal/sesión de gestión (formularios, oportunidades, banderas). No
  // decide qué pasa con la atención de un lead en otra etapa: eso lo resuelve cada caller.
  private resetDetailSignals(): void {
    this.domicilioLocationRequest++;
    this.domicilioLocationLoading.set(false);
    this.detailDialogOpen.set(false);
    this.detail.set(null);
    this.oportunidadesContacto.set([]);
    this.tipificadasEnSesion.set(new Set());
    this.oportunidadesActivasSesion = new Set();
    this.oportunidadesCreadasSesion = new Set();
    this.atencionLeadId.set(null);
    this.selectedLeadId.set(null);
    this.isManagingLead.set(false);
    this.workspaceState.clearManagingLeadState();
    this.tipificacionForm.reset({
      codigoTipificacion: '',
      codigoSubtipificacion: '',
      comentario: '',
      horaProgramada: '',
      idPlataformaDigitalOfrecida: null,
      tecnologia: '',
      esFullClaro: false
    });
    this.identidadForm.reset({
      prefijo: PERU_PHONE_PREFIX,
      lead: ''
    });
    this.identidadEditorOpen.set(false);
    this.identidadNumberMaxLength.set(9);
    this.selectedTipificacionCode.set('');
    this.showComment.set(false);
    this.activeDataTab.set('datos');
  }

  // Libera la atención de un lead en otra etapa que no se tipificó (queda disponible en su etapa).
  private async liberarAtencionEnSegundoPlano(idLead: number): Promise<void> {
    try {
      await firstValueFrom(this.preventaService.cerrarAtencion(idLead));
      await this.refreshPage(true);
    } catch {
      // El cierre de atención es best-effort; si falla, el job de reconciliación lo liberará luego.
    }
  }

  // Liberación AWAITED del lead en otra etapa cuando la gestión termina sin tipificarlo (p. ej. el
  // asesor solo gestionó las oportunidades nuevas). Limpia atencionLeadId para que closeDetail no lo
  // vuelva a liberar, y surfacea el error si falla (en vez de silenciarlo).
  private async liberarAtencionPendiente(): Promise<void> {
    const atencionId = this.atencionLeadId();
    if (atencionId === null || this.tipificadasEnSesion().has(atencionId)) {
      return;
    }
    this.atencionLeadId.set(null);
    try {
      await firstValueFrom(this.preventaService.cerrarAtencion(atencionId));
      // Refrescamos aquí mismo: el reconcile posterior puede saltarse si ya hay uno en curso.
      await this.refreshPage(true);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cerrar la atención del lead en otra etapa.'));
    }
  }

  async registrarLlamada(): Promise<void> {
    const detail = this.detail();
    const telUrl = detail ? this.telUrl(detail) : null;
    if (!telUrl) {
      this.errorMessage.set('El lead no tiene un numero valido para iniciar la llamada.');
      return;
    }

    this.browserSessionService.allowExternalNavigation();
    window.location.assign(telUrl);
    await this.registrarContactoOperativo('Llamada registrada.');
  }

  async registrarLlamadaOperativa(): Promise<void> {
    await this.registrarContactoOperativo('Llamada registrada.');
  }

  showCallError(message: string): void {
    this.errorMessage.set(message);
  }

  async registrarChat(): Promise<void> {
    const detail = this.detail();
    const url = detail ? buildWhatsAppUrl(detail.prefijo, detail.lead, detail.usermeta) : null;
    if (!url) {
      this.errorMessage.set('El lead no tiene telefono ni usermeta para abrir WhatsApp.');
      return;
    }
    window.open(url, '_blank', 'noopener,noreferrer');
    await this.registrarContactoOperativo('Chat registrado.');
  }

  private async registrarContactoOperativo(successMessage: string): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }
    await this.saveAction(
      () => this.preventaService.registrarContacto(detail.id),
      successMessage,
      async () => {
        this.isManagingLead.set(true);
        await this.refreshPage(true);
      }
    );
  }

  async tipificar(crearNuevaOportunidad = false): Promise<void> {
    if (!this.canFinishManagedLead()) {
      this.errorMessage.set('Marca ONLINE para realizar esta accion.');
      return;
    }
    // Si el horario ya termino y esta cerrando su ultimo lead en gestion, se lo indicamos al
    // terminar. Ya NO se cierra el turno automaticamente: el asesor decide cuando marcar OFFLINE.
    const wasLastManagedInWrapUp = this.wrapUpActive() && this.isManagingLead();
    const detail = this.detail();
    if (!detail || this.tipificacionForm.invalid) {
      this.errorMessage.set('Selecciona tipificacion y subtipificacion.');
      return;
    }
    if (this.requiresScheduledTime() && !this.tipificacionForm.controls.horaProgramada.value) {
      this.errorMessage.set('La hora programada es obligatoria para AGENDADO.');
      return;
    }

    // Atención GTR: la tipificación es informativa y no impacta el lead (no pasa a VENTA), así que
    // no se valida la preventa completa ni se fuerza el guardado de los datos (son de solo lectura).
    const esAtencion = this.atencionOtraEtapa();

    if (!esAtencion && this.requiresVentaCompleta()) {
      const identidadMessage = this.getVentaCompletaIdentidadMessage(detail);
      if (identidadMessage) {
        this.errorMessage.set(identidadMessage);
        return;
      }
      const idProveedor = this.selectedOfertaProviderId();
      if (idProveedor) {
        await this.ensureProviderCamposConfig(idProveedor);
      }
      const message = this.getVentaCompletaMissingMessage();
      if (message) {
        this.errorMessage.set(message);
        return;
      }
    }

    this.clearMessages();

    // Capturamos la tipificacion ANTES de guardar: los guardados disparan
    // notificaciones realtime que recargan el detalle y resetean este formulario.
    // Si leyeramos los valores despues, llegarian vacios al backend.
    const raw = this.tipificacionForm.getRawValue();
    if (this.isSubtipificacionManualBloqueada(raw.codigoTipificacion, raw.codigoSubtipificacion)) {
      this.errorMessage.set('Esta opcion no esta disponible para asesores.');
      return;
    }
    const tipificacionPayload = {
      codigoTipificacion: raw.codigoTipificacion,
      codigoSubtipificacion: raw.codigoSubtipificacion,
      comentario: this.showComment() ? raw.comentario || null : null,
      horaProgramada: this.requiresScheduledTime() ? raw.horaProgramada || null : null,
      idProveedor: this.selectedOfertaProviderId(),
      idPlataformaDigitalOfrecida: raw.idPlataformaDigitalOfrecida || null,
      tecnologia: this.mostrarDatosClaro() ? (raw.tecnologia || null) : null,
      esFullClaro: this.mostrarDatosClaro() ? raw.esFullClaro : false
    };

    // Al cerrar una venta NO confiamos en el flag "dirty": forzamos el guardado de
    // Datos, Direccion y Oferta para garantizar que el backend tenga la informacion
    // antes de validar la preventa completa. El pre-chequeo ya verifico que esta todo.
    const forceFullSave = !esAtencion && this.requiresVentaCompleta();

    if (this.hasPendingIdentityChange() || (!esAtencion && (forceFullSave || this.hasUnsavedDataChanges()))) {
      const canProceed = await this.guardarAntesDeTipificar(detail, forceFullSave);
      if (!canProceed) {
        return;
      }
    }

    let idNuevaOportunidad: number | null = null;
    await this.saveAction(
      () => crearNuevaOportunidad
        ? this.preventaService.tipificarLeadV2(detail.id, { ...tipificacionPayload, crearNuevaOportunidad: true }).pipe(
            tap((response) => { idNuevaOportunidad = response.idNuevaOportunidad ?? null; }),
            map(() => void 0)
          )
        : this.preventaService.tipificarLead(detail.id, tipificacionPayload),
      'Lead tipificado.',
      async () => {
        this.tipificadasEnSesion.update((s) => new Set(s).add(detail.id));
        if (idNuevaOportunidad) {
          this.oportunidadesActivasSesion.add(idNuevaOportunidad);
          this.oportunidadesCreadasSesion.add(idNuevaOportunidad);
          await this.cambiarOportunidad(idNuevaOportunidad);
          this.mostrarExito('Preventa cerrada. Continúa con la nueva oportunidad del mismo contacto.');
          await this.reconcile(detail.id);
          return;
        }
        // Multi-titular: si el contacto tiene otra oportunidad aún no tipificada en esta sesión,
        // avanzar a ella en la misma comunicación en vez de cerrar el modal.
        // Solo se obliga a continuar con las oportunidades ACTIVAS de la sesión (las creadas por el
        // asesor). El lead de otra etapa es OPCIONAL: nunca cuenta como "siguiente" obligatoria; si
        // se incluyera, el flujo saltaría a él y se saltaría la liberación + el refresco de bandeja.
        const siguiente = [...this.oportunidadesActivasSesion].find(
          (id) => id !== detail.id && id !== this.atencionLeadId() && !this.tipificadasEnSesion().has(id)
        );
        if (siguiente) {
          await this.cambiarOportunidad(siguiente);
          this.mostrarExito('Oportunidad tipificada. Continúa con la siguiente del mismo contacto.');
          return;
        }
        // No quedan oportunidades pendientes: si el lead de otra etapa no se tipificó, liberarlo
        // (awaited) antes de cerrar para que salga de la bandeja del asesor y del GTR.
        await this.liberarAtencionPendiente();
        this.closeDetail();
        // Tu turno ya terminó, pero no cerramos nada automáticamente: sigues ONLINE y decides
        // cuándo marcar OFFLINE.
        if (wasLastManagedInWrapUp) {
          this.mostrarExito('Lead tipificado. Tu turno ya terminó: puedes marcar OFFLINE cuando quieras.');
        }
        this.removeLeadFromBoard(detail.id);
        await this.reconcile(detail.id);
      }
    );
  }

  /**
   * V2: solo para un lead invocado temporalmente desde otra etapa. El backend libera el original y
   * crea la oportunidad PREVENTA vacía en una operación atómica; no reutiliza la operación legacy.
   */
  async crearOportunidadV2(): Promise<void> {
    const detail = this.detail();
    if (!detail || !detail.atencionOtraEtapa) {
      this.errorMessage.set('La nueva oportunidad inmediata solo aplica a un lead que proviene de otra etapa.');
      return;
    }
    this.isSaving.set(true);
    this.clearMessages();
    try {
      const response = await firstValueFrom(this.preventaService.crearOportunidadV2(detail.id));
      const idNuevaOportunidad = response.idNuevaOportunidad;
      if (!idNuevaOportunidad) {
        throw new Error('La operación no devolvió la nueva oportunidad.');
      }
      this.atencionLeadId.set(null);
      this.oportunidadesActivasSesion = new Set([idNuevaOportunidad]);
      this.oportunidadesCreadasSesion = new Set([idNuevaOportunidad]);
      await this.cambiarOportunidad(idNuevaOportunidad);
      this.mostrarExito('Nueva oportunidad creada y asignada para continuar la gestión.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo crear la nueva oportunidad.'));
    } finally {
      this.isSaving.set(false);
    }
  }

  private async guardarAntesDeTipificar(detail: LeadDetalleResponse, forceFullSave = false): Promise<boolean> {
    if (!forceFullSave && !this.hasPendingIdentityChange() && this.isSnapshotOnly()) {
      return this.saveSnapshotOnly(detail);
    }

    const tasks: { label: string; action: () => Promise<void>; form: { markAsPristine: () => void } }[] = [];

    const identidadRequest = this.getIdentidadRequest(detail);
    if (identidadRequest) {
      if (this.identidadForm.invalid) {
        this.identidadForm.markAllAsTouched();
        this.errorMessage.set(this.identidadErrorMessage() ?? 'Completa un numero de contacto valido.');
        return false;
      }
      tasks.push({
        label: 'Identidad',
        form: this.identidadForm,
        action: () => firstValueFrom(this.preventaService.completarIdentidadLead(detail.id, identidadRequest))
      });
    }

    if (forceFullSave || this.datosForm.dirty) {
      if (this.datosForm.invalid) {
        this.errorMessage.set(this.getDatosValidationMessage());
        return false;
      }
      tasks.push({
        label: 'Datos Preventa',
        form: this.datosForm,
        action: () =>
          firstValueFrom(this.preventaService.actualizarDatosPreventa(detail.id, this.cleanObject(this.datosForm.getRawValue())))
      });
    }

    if (forceFullSave || this.direccionForm.dirty) {
      if (this.direccionForm.invalid) {
        this.errorMessage.set(this.getDireccionValidationMessage());
        return false;
      }
      tasks.push({
        label: 'Direccion',
        form: this.direccionForm,
        action: () =>
          firstValueFrom(this.preventaService.actualizarDireccion(detail.id, this.getDireccionRequest()))
      });
    }

    if (forceFullSave || this.ofertaForm.dirty) {
      tasks.push({
        label: 'Oferta Comercial',
        form: this.ofertaForm,
        action: () =>
          firstValueFrom(this.preventaService.actualizarOfertaComercial(detail.id, this.getOfertaRequest()))
      });
    }

    this.isSaving.set(true);
    const saved: string[] = [];
    const failed: string[] = [];
    let direccionSaveFailed = false;

    try {
      for (const task of tasks) {
        if (task.label === 'Oferta Comercial' && direccionSaveFailed) {
          continue;
        }
        try {
          await task.action();
          task.form.markAsPristine();
          saved.push(task.label);
        } catch (error) {
          if (task.label === 'Direccion') {
            direccionSaveFailed = true;
          }
          failed.push(`${task.label}: ${this.getErrorMessage(error, 'No se pudo guardar')}`);
        }
      }
    } finally {
      this.isSaving.set(false);
    }

    if (failed.length) {
      const okMsg = saved.length ? `OK: ${saved.join(', ')}. ` : '';
      this.errorMessage.set(`Guardado parcial. ${okMsg}Fallo: ${failed.join(' | ')}. Corrige e intenta tipificar de nuevo.`);
      return false;
    }

    return true;
  }

  /**
   * Detecta si los unicos campos modificados son aquellos que corresponden
   * al endpoint de snapshots (numeroDocumentoTitularServicio y/o direccion),
   * opcionalmente acompanados por tipoDocumento que se ignora en el guardado.
   * Si hay cualquier otro campo del formulario de datos, direccion u oferta
   * modificado, se usa el flujo normal de 3 endpoints.
   */
  private isSnapshotOnly(): boolean {
    const dc = this.datosForm.controls;
    const datosExtrasDirty =
      dc.ubigeoNacimiento.dirty ||
      dc.nombreTitularServicio.dirty ||
      dc.celularRegistro.dirty ||
      dc.celularReferencia.dirty ||
      dc.correo.dirty ||
      dc.numeroDocumentoTitularCelularRegistro.dirty ||
      dc.nombreTitularCelularRegistro.dirty;

    const ic = this.direccionForm.controls;
    const dirExtrasDirty =
      ic.idDepartamentoDomicilio.dirty ||
      ic.idProvinciaDomicilio.dirty ||
      ic.idDistritoDomicilio.dirty ||
      ic.ubigeoDomicilio.dirty ||
      ic.idTipoDomicilio.dirty ||
      ic.tipoVia.dirty ||
      ic.via.dirty ||
      ic.referencia.dirty ||
      ic.latitud.dirty ||
      ic.longitud.dirty ||
      ic.urbanizacion.dirty ||
      ic.numero.dirty ||
      ic.manzana.dirty ||
      ic.lote.dirty ||
      ic.nombreEdificio.dirty ||
      ic.nombreCondominio.dirty ||
      ic.piso.dirty ||
      ic.interior.dirty;

    const hasSnapshotChange =
      dc.numeroDocumentoTitularServicio.dirty || ic.direccion.dirty;

    return (
      hasSnapshotChange &&
      !datosExtrasDirty &&
      !dirExtrasDirty &&
      !this.ofertaForm.dirty
    );
  }

  private async saveSnapshotOnly(detail: LeadDetalleResponse): Promise<boolean> {
    if (this.direccionForm.controls.direccion.invalid) {
      this.direccionForm.controls.direccion.markAsTouched();
      this.errorMessage.set('La direccion de instalacion no puede contener un numero de documento.');
      return false;
    }
    const request: LeadSnapshotsRequest = {
      numeroDocumentoTitularServicio:
        this.datosForm.controls.numeroDocumentoTitularServicio.value || null,
      direccion: this.direccionForm.controls.direccion.value || null
    };

    this.isSaving.set(true);
    try {
      await firstValueFrom(this.preventaService.actualizarSnapshotsLead(detail.id, request));
      this.datosForm.markAsPristine();
      this.direccionForm.markAsPristine();
      return true;
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo guardar los datos de gestion.'));
      return false;
    } finally {
      this.isSaving.set(false);
    }
  }

  async onPlanChanged(): Promise<void> {
    const idPlan = this.ofertaForm.controls.idPlan.value;
    const plan = this.planes().find((item) => item.id === idPlan);
    const idProveedor = plan?.idProveedor ?? this.selectedOfertaProviderId();
    this.selectedOfertaProviderId.set(idProveedor ?? null);
    this.limpiarDatosClaroSiNoCorresponde();
    this.ofertaForm.controls.idProveedor.setValue(idProveedor ?? 0);
    this.ofertaForm.controls.opcionPrecio.setValue(opcionPrecioParaPlanNuevo(plan));
    this.ofertaForm.controls.idPromocionInterna.setValue(0);
    await Promise.all([
      this.refreshPlanPromotions(idPlan),
      idProveedor ? this.refreshProviderAdditionals(idProveedor) : Promise.resolve(this.adicionales.set([])),
      idProveedor ? this.ensureProviderCamposConfig(idProveedor) : Promise.resolve()
    ]);
    await this.cargarCatalogoProveedorActual();
  }

  async onOfertaProviderChanged(idProveedor: number): Promise<void> {
    this.selectedOfertaProviderId.set(idProveedor || null);
    this.planOfertaZoneProviderId = null;
    this.limpiarDatosClaroSiNoCorresponde();
    this.ofertaForm.patchValue({
      idProveedor: idProveedor || 0,
      idPlan: 0,
      opcionPrecio: '',
      idPromocionInterna: 0
    });
    this.selectedOfertaAdditionals.set([]);
    this.promociones.set([]);
    this.adicionales.set([]);
    this.ofertaForm.markAsDirty();
    await this.cargarCatalogoProveedorActual();
    this.refreshDireccionCatalogos(idProveedor || null);
    if (idProveedor) {
      try {
        await Promise.all([
          this.refreshProviderAdditionals(idProveedor),
          this.ensureProviderCamposConfig(idProveedor),
          this.refreshPlanesOferta()
        ]);
      } catch (error) {
        this.errorMessage.set(this.getErrorMessage(error, 'No pudimos actualizar los campos de este proveedor. Intenta elegirlo otra vez.'));
      }
    }
  }

  async onPlanOfertaFilterChanged(change: PlanOfertaFilterChange): Promise<void> {
    this.planOfertaFilters.update((current) => ({
      ...current,
      [change.key]: change.value
    }));
    await this.refreshPlanesOferta();
  }

  async initializePlanOfertaFiltersV2(): Promise<void> {
    this.planOfertaFilters.set({
      tienePrecioPromocional: false,
      tieneVelocidadPromocional: false,
      tienePromocionInterna: false,
      tipoServicio: null
    });
    await this.refreshPlanesOferta();
  }

  adicionalCantidad(idAdicional: number): number {
    return this.selectedOfertaAdditionals().find((item) => item.idAdicional === idAdicional)?.cantidad ?? 0;
  }

  incrementarAdicional(adicional: AdicionalResponse): void {
    const current = this.selectedOfertaAdditionals();
    const existing = current.find((item) => item.idAdicional === adicional.id);
    const updated = existing
      ? current.map((item) =>
          item.idAdicional === adicional.id ? { ...item, cantidad: item.cantidad + 1 } : item
        )
      : [
          ...current,
          {
            idAdicional: adicional.id,
            nombre: adicional.nombre,
            precioUnitario: adicional.precioUnitario,
            cantidad: 1
          }
        ];
    this.selectedOfertaAdditionals.set(updated);
    this.ofertaForm.markAsDirty();
  }

  disminuirAdicional(adicional: AdicionalResponse): void {
    const updated = this.selectedOfertaAdditionals()
      .map((item) => (item.idAdicional === adicional.id ? { ...item, cantidad: item.cantidad - 1 } : item))
      .filter((item) => item.cantidad > 0);
    this.selectedOfertaAdditionals.set(updated);
    this.ofertaForm.markAsDirty();
  }

  async onDepartamentoDomicilioChanged(): Promise<void> {
    const request = ++this.domicilioLocationRequest;
    const idDepartamento = this.direccionForm.controls.idDepartamentoDomicilio.value;
    this.direccionForm.patchValue({
      idProvinciaDomicilio: 0,
      idDistritoDomicilio: 0,
      ubigeoDomicilio: ''
    });
    this.provinciasDomicilio.set([]);
    this.distritosDomicilio.set([]);
    if (idDepartamento <= 0) {
      this.domicilioLocationLoading.set(false);
      return;
    }
    this.domicilioLocationLoading.set(true);
    try {
      await this.loadProvinciasDomicilio(idDepartamento, request);
    } finally {
      if (request === this.domicilioLocationRequest) {
        this.domicilioLocationLoading.set(false);
      }
    }
  }

  async onProvinciaDomicilioChanged(): Promise<void> {
    const request = ++this.domicilioLocationRequest;
    const idProvincia = this.direccionForm.controls.idProvinciaDomicilio.value;
    this.direccionForm.patchValue({
      idDistritoDomicilio: 0,
      ubigeoDomicilio: ''
    });
    this.distritosDomicilio.set([]);
    if (idProvincia <= 0) {
      this.domicilioLocationLoading.set(false);
      return;
    }
    this.domicilioLocationLoading.set(true);
    try {
      await this.loadDistritosDomicilio(idProvincia, request);
    } finally {
      if (request === this.domicilioLocationRequest) {
        this.domicilioLocationLoading.set(false);
      }
    }
  }

  onDistritoDomicilioChanged(): void {
    const idDistrito = this.direccionForm.controls.idDistritoDomicilio.value;
    const distrito = this.distritosDomicilio().find((item) => item.id === idDistrito);
    this.direccionForm.controls.ubigeoDomicilio.setValue(distrito?.codigo ?? '');
    this.direccionForm.controls.ubigeoDomicilio.markAsDirty();
  }

  async setActiveDataTab(value: string | number | undefined): Promise<void> {
    if (value === 'datos' || value === 'direccion' || value === 'oferta') {
      this.activeDataTab.set(value);
      if (value === 'oferta') {
        await this.refreshPlanesOferta();
      }
    }
  }

  async limpiarTabActiva(): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }

    this.clearMessages();
    switch (this.activeDataTab()) {
      case 'datos':
        this.patchDatosForm(detail);
        this.datosForm.markAsPristine();
        this.mostrarExito('Cambios de Datos Preventa limpiados.');
        return;
      case 'direccion':
        this.patchDireccionForm(detail);
        this.direccionForm.markAsPristine();
        void this.resolveDomicilioSelection(detail.ubigeoDomicilio ?? null);
        this.mostrarExito('Cambios de Direccion limpiados.');
        return;
      case 'oferta':
        this.patchOfertaForm(detail);
        this.ofertaForm.markAsPristine();
        await this.refreshOfferCatalogs(detail.idPlan ?? 0);
        this.mostrarExito('Cambios de Oferta Comercial limpiados.');
        return;
    }
  }

  async changePage(pageNumber: number): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      return;
    }
    if (pageNumber === this.pageNumber()) {
      return;
    }
    this.pageNumber.set(pageNumber);
    await this.refreshPage(false);
  }

  async nextPage(): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      return;
    }
    if (this.pageNumber() + 1 >= this.totalPages()) {
      return;
    }
    this.pageNumber.update((value) => value + 1);
    await this.refreshPage(false);
  }

  async previousPage(): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      return;
    }
    if (this.pageNumber() === 0) {
      return;
    }
    this.pageNumber.update((value) => value - 1);
    await this.refreshPage(false);
  }

  display(value: unknown): string {
    if (value === null || value === undefined || value === '') {
      return '-';
    }
    return String(value);
  }

  leadPhone(row: LeadAsesorVentasResponse | LeadDetalleResponse): string {
    return formatLeadIdentity(row);
  }

  hasLeadPhone(row: Pick<LeadAsesorVentasResponse, 'prefijo' | 'lead'>): boolean {
    return !!this.telUrl(row);
  }

  hasLeadChat(row: Pick<LeadAsesorVentasResponse, 'prefijo' | 'lead' | 'usermeta'>): boolean {
    return !!buildWhatsAppUrl(row.prefijo, row.lead, row.usermeta);
  }

  // Logo del origen del lead: proveedor de la campaña si lo tiene; si no, el fallback del equipo del
  // lead. Mismo criterio que la bandeja GTR, para que el asesor (sobre todo el multi-equipo) sepa de
  // qué equipo/proveedor viene cada lead.
  canShowIdentityCompletion(row: LeadDetalleResponse): boolean {
    return !this.hasLeadPhone(row);
  }

  openIdentidadEditor(): void {
    const detail = this.detail();
    if (!detail || this.hasLeadPhone(detail)) {
      return;
    }
    this.identidadEditorOpen.set(true);
    if (!this.identidadForm.controls.prefijo.value.trim()) {
      this.identidadForm.controls.prefijo.setValue(PERU_PHONE_PREFIX);
    }
    this.identidadForm.markAsPristine();
    this.identidadForm.markAsUntouched();
  }

  cancelIdentidadEditor(): void {
    const detail = this.detail();
    const resetToEmptyIdentity = !detail || !this.hasLeadPhone(detail);
    this.identidadForm.reset({
      prefijo: resetToEmptyIdentity ? '' : detail.prefijo ?? PERU_PHONE_PREFIX,
      lead: resetToEmptyIdentity ? '' : detail.lead ?? ''
    });
    this.updateIdentidadLeadValidation(this.identidadForm.controls.prefijo.value);
    this.identidadForm.markAsPristine();
    this.identidadForm.markAsUntouched();
    this.identidadEditorOpen.set(false);
  }

  normalizeIdentidadLeadNumber(value: string): void {
    const normalized = this.normalizePhoneInput(value);
    if (this.identidadForm.controls.lead.value !== normalized) {
      this.identidadForm.controls.lead.setValue(normalized);
    }
  }

  identidadErrorMessage(): string | null {
    const prefijo = this.identidadForm.controls.prefijo;
    const lead = this.identidadForm.controls.lead;
    if (!prefijo.dirty && !prefijo.touched && !lead.dirty && !lead.touched) {
      return null;
    }
    if (prefijo.hasError('required') || lead.hasError('required')) {
      return 'Completa prefijo y numero de contacto.';
    }
    if (prefijo.hasError('pattern')) {
      return 'El prefijo debe tener formato internacional, por ejemplo +51.';
    }
    if (lead.hasError('pattern')) {
      return this.identidadForm.controls.prefijo.value === PERU_PHONE_PREFIX
        ? 'El numero peruano debe iniciar en 9 y tener 9 digitos.'
        : 'El numero debe tener entre 6 y 15 digitos.';
    }
    return null;
  }

  providerLogo(row: { nombreProveedorCampana?: string | null; nombreProveedorEquipo?: string | null }): string | null {
    return resolveProviderLogo(row.nombreProveedorCampana ?? row.nombreProveedorEquipo);
  }

  priorityCampaignLabel(): string {
    return PRIORITY_CAMPAIGN_LABEL;
  }

  isPriorityCampaign(row: { nombreCampana?: string | null }): boolean {
    return isPriorityCampaignName(row.nombreCampana);
  }

  private telUrl(row: Pick<LeadAsesorVentasResponse, 'prefijo' | 'lead'>): string | null {
    return buildTelUrl(row.prefijo, row.lead);
  }

  estadoSeverity(estado: string | null | undefined): 'success' | 'info' | 'warn' | 'danger' | 'secondary' {
    if (estado === 'GESTIONADO') {
      return 'success';
    }
    if (estado === 'EN_GESTION') {
      return 'warn';
    }
    if (estado === 'AGENDADO') {
      return 'info';
    }
    if (estado === 'NUEVO') {
      return 'secondary';
    }
    return 'info';
  }

  toggleComment(): void {
    this.showComment.update((value) => !value);
  }

  isManageActionDisabled(idLead: number): boolean {
    return this.isSaving() || !this.canMutateOperationalData() || (this.isManagingLead() && this.selectedLeadId() !== idLead);
  }

  // Un lead ya EN_GESTION (aparcado): su acción es "Retomar", no "Gestionar". Retomar nunca consume
  // un cupo nuevo del tope; solo abrir una gestión de un lead ASIGNADO cuenta.
  isRetomar(row: LeadAsesorVentasResponse): boolean {
    return row.estadoSeguimiento === 'EN_GESTION';
  }

  // Gestiones aparcadas visibles en la bandeja. Es solo un espejo para el hint/estado del botón: el
  // tope real lo impone el backend (que ve todas las pestañas del asesor).
  readonly gestionesAbiertas = computed(
    () => this.rows().filter((row) => row.estadoSeguimiento === 'EN_GESTION').length
  );
  readonly capGestionesAlcanzado = computed(() => this.gestionesAbiertas() >= this.maxGestionesSimultaneas);

  manageActionLabel(row: LeadAsesorVentasResponse): string {
    return this.isRetomar(row) ? 'Retomar' : 'Gestionar';
  }

  manageActionIcon(row: LeadAsesorVentasResponse): string {
    return this.isRetomar(row) ? 'pi pi-arrow-right' : 'pi pi-briefcase';
  }

  manageActionSeverity(row: LeadAsesorVentasResponse): 'warn' | undefined {
    return this.isRetomar(row) ? 'warn' : undefined;
  }

  // Deshabilita el botón por fila: mientras hay un modal abierto, el resto queda bloqueado (una
  // gestión activa a la vez); y si se alcanzó el tope, se bloquea abrir NUEVAS gestiones (retomar sí).
  isManageActionDisabledRow(row: LeadAsesorVentasResponse): boolean {
    if (this.isManageActionDisabled(row.id)) {
      return true;
    }
    return !this.isRetomar(row) && this.capGestionesAlcanzado();
  }

  manageActionTitle(row: LeadAsesorVentasResponse): string {
    if (this.isManagingLead() && this.selectedLeadId() !== row.id) {
      return 'Tipifica o minimiza el Lead actual antes de gestionar otro.';
    }
    if (!this.isRetomar(row) && this.capGestionesAlcanzado()) {
      return `Tienes ${this.maxGestionesSimultaneas} gestiones abiertas. Retoma y tipifica una antes de abrir otra.`;
    }
    return this.isRetomar(row) ? 'Retoma esta gestión donde la dejaste.' : '';
  }

  private async restoreManagingLeadAfterRefresh(): Promise<void> {
    const workspaceSnapshot = this.workspaceState.snapshot();

    // Solo restauramos una gestión que quedó ACTIVA (modal abierto) e interrumpida, p. ej. por un
    // refresh del navegador. Los leads que el asesor minimizó a propósito limpian este estado y se
    // quedan como "Retomar" en la bandeja: no se reabren solos.
    if (workspaceSnapshot.isManagingLead && workspaceSnapshot.activeLeadId) {
      const restored = await this.reopenManagedLead(
        workspaceSnapshot.activeLeadId,
        'Se restauro tu lead en gestion para que continues donde quedaste.'
      );

      if (!restored) {
        this.workspaceState.clearManagingLeadState();
      }
    }
  }

  private async reopenManagedLead(idLead: number, restoredMessage?: string): Promise<boolean> {
    try {
      const detail = await firstValueFrom(this.preventaService.obtenerDetalleAsesor(idLead));
      if (detail.estadoSeguimiento !== 'EN_GESTION') {
        return false;
      }

      this.selectedLeadId.set(idLead);
      this.detail.set(detail);
      this.patchForms(detail);
      await this.refreshOfferCatalogs(detail.idPlan ?? 0, this.resolveProveedorOfertaInicial(detail));
      await this.cargarCatalogoDelLead(idLead, this.selectedOfertaProviderId());
      this.detailDialogOpen.set(true);
      this.isManagingLead.set(true);
      this.workspaceState.setManagingLeadState(idLead);

      if (restoredMessage) {
        this.mostrarExito(restoredMessage);
      }

      return true;
    } catch {
      return false;
    }
  }

  private async reconcile(changedLeadId?: number): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      return;
    }

    if (this.isReconciling()) {
      this.reconcileQueued = true;
      if (changedLeadId) {
        this.reconcileQueuedLeadId = changedLeadId;
      }
      return;
    }

    this.isReconciling.set(true);
    try {
      let leadIdToRefresh: number | null | undefined = changedLeadId ?? null;
      do {
        this.reconcileQueued = false;
        this.reconcileQueuedLeadId = null;
        await this.refreshPage(true);
        if (leadIdToRefresh && this.selectedLeadId() === leadIdToRefresh) {
          await this.refreshOpenDetail(leadIdToRefresh);
        }
        leadIdToRefresh = this.reconcileQueuedLeadId;
      } while (this.reconcileQueued && this.canDisplayOperationalData());
    } finally {
      this.isReconciling.set(false);
    }
  }

  private removeLeadFromBoard(idLead: number): void {
    const before = this.rows().length;
    this.rows.update((rows) => rows.filter((row) => row.id !== idLead));
    if (this.rows().length === before) {
      return;
    }
    this.totalElements.update((total) => Math.max(0, total - 1));
    this.workspaceState.setAssignedLeadCount(this.totalElements());
  }

  private async refreshOpenDetail(idLead: number): Promise<void> {
    try {
      const detail = await firstValueFrom(this.preventaService.obtenerDetalleAsesor(idLead));
      const activeTab = this.activeDataTab();
      this.detail.set(detail);
      if (!this.hasUnsavedModalChanges()) {
        this.patchForms(detail);
        // La reconciliacion llega tambien despues de guardar la direccion para resolver la zona.
        // Rehidratar el detalle no debe sacar al asesor del tab que estaba usando.
        this.activeDataTab.set(activeTab);
      }
    } catch {
      // Un fallo de sincronizacion en segundo plano (p. ej. red intermitente) NO debe
      // cerrar el modal ni borrar el trabajo del asesor. Si tiene cambios sin guardar,
      // conservamos detalle y formularios tal cual y solo avisamos; sigue donde estaba.
      if (this.hasUnsavedModalChanges()) {
        this.errorMessage.set(
          'No pudimos sincronizar este lead en segundo plano. Tus datos siguen aqui; continua y guarda normalmente.'
        );
        return;
      }
      this.detail.set(null);
      this.selectedLeadId.set(null);
      this.isManagingLead.set(false);
      this.detailDialogOpen.set(false);
      this.workspaceState.clearManagingLeadState();
    }
  }

  private async refreshPage(silent: boolean): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      return;
    }

    const previous = this.rows();
    const page = await firstValueFrom(this.preventaService.listarBandejaAsesorVentas(this.currentQuery()));
    this.totalElements.set(page.totalElements);
    this.totalPages.set(page.totalPages);
    this.workspaceState.setAssignedLeadCount(page.totalElements);
    this.rows.set(this.mergeVisualRows(previous, page.content, silent));
  }

  // El catálogo de tipificaciones ya no se precarga global: depende del equipo del lead y se trae por
  // lead al abrir su gestión (ver openDetail/reopenManagedLead). Los planes se consultan por oferta
  // al entrar al tab Plan, ya acotados por proveedor, zona y filtros.
  protected async ensureDrawerCatalogs(): Promise<void> {
    if (this.departamentos().length && this.plataformasDigitales().length) {
      return;
    }
    if (!this.sharedCatalogsInFlight) {
      this.sharedCatalogsInFlight = Promise.all([
        this.departamentos().length
          ? Promise.resolve(this.departamentos())
          : firstValueFrom(this.preventaService.listarDepartamentos()),
        this.plataformasDigitales().length
          ? Promise.resolve(this.plataformasDigitales())
          : firstValueFrom(this.preventaService.listarPlataformasDigitales())
      ])
        .then(([departamentos, plataformas]) => {
          if (!this.departamentos().length) {
            this.departamentos.set(departamentos);
          }
          if (!this.plataformasDigitales().length) {
            this.plataformasDigitales.set(plataformas);
          }
        })
        .finally(() => {
          this.sharedCatalogsInFlight = null;
        });
    }
    await this.sharedCatalogsInFlight;
  }

  // Catálogo de tipificaciones del proveedor efectivo del lead. En PREVENTA puede venir del plan,
  // del selector de Oferta Comercial o del fallback del equipo.
  protected async cargarCatalogoDelLead(idLead: number, idProveedor?: number | null): Promise<void> {
    this.catalogo.set(await firstValueFrom(this.preventaService.getCatalogoTipificaciones(idLead, 'PREVENTA', idProveedor)));
    this.reconcileTipificacionSelectionWithCatalog();
  }

  private async cargarCatalogoProveedorActual(): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }
    await this.cargarCatalogoDelLead(detail.id, this.selectedOfertaProviderId());
  }

  private refreshDireccionCatalogos(idProveedor: number | null): void {
    if (idProveedor) {
      firstValueFrom(this.direccionCatalogoService.listarTiposDomicilio(idProveedor))
        .then((tipos) => this.tipoDomicilioOptions.set(tipos))
        .catch(() => this.tipoDomicilioOptions.set([]));
    } else {
      this.tipoDomicilioOptions.set([]);
    }
    if (!this.tipoUrbanizacionOptions().length) {
      firstValueFrom(this.direccionCatalogoService.listarTiposUrbanizacion())
        .then((tipos) => this.tipoUrbanizacionOptions.set(tipos))
        .catch(() => {});
    }
  }

  protected async refreshOfferCatalogs(idPlan: number, idProveedorBase?: number | null): Promise<void> {
    const plan = this.planes().find((item) => item.id === idPlan);
    const idProveedor = plan?.idProveedor ?? idProveedorBase ?? this.selectedOfertaProviderId() ?? null;
    const idZona = this.detail()?.idZona;
    this.selectedOfertaProviderId.set(idProveedor);
    this.ofertaForm.controls.idProveedor.setValue(idProveedor ?? 0);
    this.refreshDireccionCatalogos(idProveedor);
    const [promociones, adicionales] = await Promise.all([
      firstValueFrom(this.preventaService.listarPromociones({
        ...(idProveedor ? { idProveedor } : {}),
        ...(idZona ? { idZona } : {}),
        ...(idPlan ? { idPlan } : {})
      })),
      idProveedor ? firstValueFrom(this.preventaService.listarAdicionales(idProveedor)) : Promise.resolve([]),
      idProveedor ? this.ensureProviderCamposConfig(idProveedor) : Promise.resolve(),
      this.refreshPlanesOferta()
    ]);
    this.promociones.set(promociones);
    this.adicionales.set(adicionales);
  }

  protected async refreshPlanesOferta(): Promise<void> {
    const sequence = ++this.planOfertaLoadSequence;
    const detail = this.detail();
    const idProveedor = this.selectedOfertaProviderId();

    this.planOfertaLoading.set(true);
    this.planOfertaError.set(null);
    this.planOfertaZoneFallback.set(false);

    try {
      const zoneResolution = await this.ensurePlanOfertaZone(detail);
      if (sequence !== this.planOfertaLoadSequence) {
        return;
      }
      const idZona = this.detail()?.idZona ?? null;
      if (!idProveedor || zoneResolution === 'BLOCKED') {
        this.planes.set([]);
        return;
      }

      const uiFilters = this.planOfertaFilters();
      const filters: PlanOfertaFilters = {
        idProveedor,
        idZona,
        tipoServicio: uiFilters.tipoServicio
      };
      // En este drawer una casilla apagada significa "sin filtro". El endpoint
      // conserva el significado explícito de false para otros consumidores,
      // por eso solo enviamos las condiciones activas.
      if (uiFilters.tienePrecioPromocional) {
        filters.tienePrecioPromocional = true;
      }
      if (uiFilters.tieneVelocidadPromocional) {
        filters.tieneVelocidadPromocional = true;
      }
      if (uiFilters.tienePromocionInterna) {
        filters.tienePromocionInterna = true;
      }
      let planes = await firstValueFrom(
        this.preventaService.listarPlanesOferta({
          ...filters,
          ignorarZona: zoneResolution === 'FALLBACK'
        })
      );
      let usedZoneFallback = zoneResolution === 'FALLBACK';
      if (!planes.length && idZona && zoneResolution === 'READY') {
        planes = await firstValueFrom(
          this.preventaService.listarPlanesOferta({
            ...filters,
            ignorarZona: true
          })
        );
        usedZoneFallback = true;
      }
      if (sequence === this.planOfertaLoadSequence) {
        this.planOfertaZoneFallback.set(usedZoneFallback);
        this.planes.set(planes);
      }
    } catch (error) {
      if (sequence === this.planOfertaLoadSequence) {
        this.planes.set([]);
        this.planOfertaError.set(this.getErrorMessage(error, 'No pudimos consultar los planes para esta zona.'));
      }
    } finally {
      if (sequence === this.planOfertaLoadSequence) {
        this.planOfertaLoading.set(false);
      }
    }
  }

  protected async ensurePlanOfertaZone(detail: LeadDetalleResponse | null): Promise<'READY' | 'FALLBACK' | 'BLOCKED'> {
    const currentUbigeo = String(this.direccionForm.controls.ubigeoDomicilio.value ?? '').trim();
    const savedUbigeo = String(detail?.ubigeoDomicilio ?? '').trim();
    const idProveedor = this.selectedOfertaProviderId();

    if (!detail || !idProveedor) {
      return 'BLOCKED';
    }
    if (!currentUbigeo) {
      this.planOfertaError.set('Completa el ubigeo del domicilio para consultar planes disponibles.');
      return 'BLOCKED';
    }
    if (detail.idZona && currentUbigeo === savedUbigeo && this.planOfertaZoneProviderId === idProveedor) {
      return 'READY';
    }

    try {
      await firstValueFrom(this.preventaService.actualizarDireccion(detail.id, this.getDireccionRequest()));
      const refreshedDetail = await firstValueFrom(this.preventaService.obtenerDetalleAsesor(detail.id));
      this.detail.set(refreshedDetail);
      this.direccionForm.markAsPristine();
      if (refreshedDetail.idZona) {
        this.planOfertaZoneProviderId = idProveedor;
        return 'READY';
      }
      this.planOfertaError.set(null);
      return 'FALLBACK';
    } catch (error) {
      this.planOfertaError.set(this.getErrorMessage(error, 'No pudimos actualizar la dirección para resolver la zona.'));
      return 'BLOCKED';
    }
  }

  private async refreshPlanPromotions(idPlan: number): Promise<void> {
    const idProveedor = this.selectedOfertaProviderId() ?? undefined;
    const idZona = this.detail()?.idZona;
    this.promociones.set(
      await firstValueFrom(this.preventaService.listarPromociones({
        idProveedor,
        ...(idZona ? { idZona } : {}),
        ...(idPlan ? { idPlan } : {})
      }))
    );
  }

  protected async refreshProviderAdditionals(idProveedor: number): Promise<void> {
    this.adicionales.set(await firstValueFrom(this.preventaService.listarAdicionales(idProveedor)));
  }

  protected async ensureProviderCamposConfig(idProveedor: number): Promise<void> {
    if (this.camposConfigByProviderId()[idProveedor]) {
      return;
    }
    const config = await firstValueFrom(this.preventaService.listarCamposCapturaProveedor(idProveedor));
    this.camposConfigByProviderId.update((current) => ({
      ...current,
      [idProveedor]: config
    }));
  }

  private currentQuery(): PageQuery {
    return {
      pageNumber: this.pageNumber(),
      pageSize: 12,
      sortBy: 'lastEntryAt',
      direction: 'desc'
    };
  }

  protected patchForms(detail: LeadDetalleResponse): void {
    this.patchIdentidadForm(detail);
    this.patchDatosForm(detail);
    this.patchDireccionForm(detail);
    this.patchOfertaForm(detail);
    this.tipificacionForm.reset({
      codigoTipificacion: '',
      codigoSubtipificacion: '',
      comentario: this.canViewPreviousComment() ? detail.comentario ?? '' : '',
      horaProgramada: '',
      idPlataformaDigitalOfrecida: null,
      tecnologia: '',
      esFullClaro: false
    });
    this.selectedTipificacionCode.set('');
    this.showComment.set(false);
    this.activeDataTab.set('datos');
    this.markFormsPristine();
    // Atención GTR: el bloqueo de campos del lead en otra etapa es solo de presentación (input
    // `readonly` del componente de tabs). No deshabilitamos los FormGroup para no interferir con el
    // seguimiento de cambios ni el guardado de las nuevas oportunidades (que sí son editables).
  }

  private patchDatosForm(detail: LeadDetalleResponse): void {
    this.datosForm.patchValue({
      tipoDocumento: detail.tipoDocumento ?? '',
      numeroDocumentoTitularServicio: detail.numeroDocumentoTitularServicio ?? '',
      ubigeoNacimiento: detail.ubigeoNacimiento ?? '',
      nombreTitularServicio: detail.nombreTitular ?? '',
      celularRegistro: detail.celularRegistro ?? '',
      celularReferencia: detail.celularReferencia ?? '',
      celularGrabacion: detail.celularGrabacion ?? '',
      correo: detail.correo ?? '',
      fechaNacimiento: detail.fechaNacimiento ?? '',
      parentesco: detail.parentesco ?? '',
      nombreMadre: detail.nombreMadre ?? '',
      nombrePadre: detail.nombrePadre ?? '',
      numeroDocumentoTitularCelularRegistro: detail.numeroDocumentoTitularCelularRegistro ?? '',
      nombreTitularCelularRegistro: detail.nombreTitularCelularRegistro ?? ''
    });
  }

  private patchDireccionForm(detail: LeadDetalleResponse): void {
    this.direccionForm.patchValue({
      idDepartamentoDomicilio: 0,
      idProvinciaDomicilio: 0,
      idDistritoDomicilio: 0,
      ubigeoDomicilio: detail.ubigeoDomicilio ?? '',
      idTipoDomicilio: detail.idTipoDomicilio ?? null,
      tipoUrbanizacion: detail.tipoUrbanizacion ?? '',
      tipoVia: detail.tipoVia ?? '',
      via: detail.via ?? '',
      direccion: detail.direccion ?? '',
      referencia: detail.referencia ?? '',
      latitud: this.toCoordinateValue(detail.latitud),
      longitud: this.toCoordinateValue(detail.longitud),
      urbanizacion: detail.urbanizacion ?? '',
      numero: detail.numero ?? '',
      manzana: detail.manzana ?? '',
      lote: detail.lote ?? '',
      nombreEdificio: detail.nombreEdificio ?? '',
      nombreCondominio: detail.nombreCondominio ?? '',
      piso: detail.piso ?? '',
      interior: detail.interior ?? '',
      plano: detail.plano ?? '',
      esJalaCobertura: detail.esJalaCobertura ?? false,
      esZonaPintada: detail.esZonaPintada ?? false
    });
    void this.resolveDomicilioSelection(detail.ubigeoDomicilio ?? null);
  }

  private patchOfertaForm(detail: LeadDetalleResponse): void {
    const idPlan = detail.idPlan ?? 0;
    const idProveedor = this.resolveProveedorOfertaInicial(detail);
    this.selectedOfertaProviderId.set(idProveedor);
    this.planOfertaZoneProviderId = null;
    this.selectedOfertaAdditionals.set([]);
    this.planOfertaFilters.set({ ...DEFAULT_PLAN_OFERTA_FILTERS });
    this.planOfertaError.set(null);
    this.planOfertaZoneFallback.set(false);
    this.ofertaForm.patchValue({
      idProveedor: idProveedor ?? 0,
      idPlan,
      opcionPrecio: opcionPrecioInicial(idPlan, detail.idPlanPrecioPromocional),
      idPromocionInterna: detail.idPromocionInterna ?? 0
    });
    this.limpiarDatosClaroSiNoCorresponde();
  }

  private limpiarDatosClaroSiNoCorresponde(): void {
    if (!this.esProveedorClaroSeleccionado()) {
      this.tipificacionForm.controls.tecnologia.setValue('');
      this.tipificacionForm.controls.esFullClaro.setValue(false);
    }
    if (!this.esProveedorWinSeleccionado()) {
      this.direccionForm.controls.esJalaCobertura.setValue(false);
      this.direccionForm.controls.esZonaPintada.setValue(false);
    }
  }

  protected resolveProveedorOfertaInicial(detail: LeadDetalleResponse): number | null {
    const proveedorFallback = detail.proveedoresEquipo?.find((proveedor) => proveedor.fallbackLeadSinCampana)?.id;
    const planProviderName = detail.nombreProveedorPlan?.trim().toUpperCase();
    const providerFromPlan = planProviderName
      ? detail.proveedoresEquipo?.find((proveedor) => proveedor.nombre?.trim().toUpperCase() === planProviderName)?.id
      : null;
    // Cada asesor trabaja con un solo proveedor: si el equipo tiene uno, queda resuelto sin elegirlo.
    const proveedoresEquipo = (detail.proveedoresEquipo ?? []).filter((proveedor) => !!proveedor.id);
    const proveedorUnico = proveedoresEquipo.length === 1 ? proveedoresEquipo[0].id : null;
    return providerFromPlan ?? proveedorUnico ?? proveedorFallback ?? detail.idProveedorEquipo ?? null;
  }

  private reconcileTipificacionSelectionWithCatalog(): void {
    const raw = this.tipificacionForm.getRawValue();
    if (!raw.codigoTipificacion) {
      return;
    }

    const tipificacion = this.catalogo()?.tipificaciones.find((item) => item.codigo === raw.codigoTipificacion);
    if (!tipificacion) {
      this.tipificacionForm.patchValue({
        codigoTipificacion: '',
        codigoSubtipificacion: '',
        horaProgramada: ''
      });
      this.selectedTipificacionCode.set('');
      this.selectedSubtipificacionCode.set('');
      return;
    }

    if (raw.codigoSubtipificacion && !tipificacion.subtipificaciones.some((item) => item.codigo === raw.codigoSubtipificacion)) {
      this.tipificacionForm.patchValue({
        codigoSubtipificacion: '',
        horaProgramada: ''
      });
      this.selectedSubtipificacionCode.set('');
    }
  }

  private patchIdentidadForm(detail: LeadDetalleResponse): void {
    this.identidadEditorOpen.set(false);
    this.identidadForm.reset({
      prefijo: detail.prefijo ?? PERU_PHONE_PREFIX,
      lead: detail.lead ?? ''
    });
    this.updateIdentidadLeadValidation(this.identidadForm.controls.prefijo.value);
    this.identidadForm.markAsPristine();
    this.identidadForm.markAsUntouched();
  }

  private mergeVisualRows(previous: VisualLeadAsesor[], incoming: LeadAsesorVentasResponse[], animateNew: boolean): VisualLeadAsesor[] {
    const previousById = new Map(previous.map((row) => [row.id, row]));
    const newIds: number[] = [];
    const rows = incoming.map((row) => {
      const previousRow = previousById.get(row.id);
      const isNew = animateNew && !previousRow;
      if (isNew) {
        newIds.push(row.id);
      }
      return { ...row, isNew: isNew || previousRow?.isNew };
    });
    this.scheduleNewRowReset(newIds);
    if (animateNew && this.initialized && newIds.length) {
      this.playAssignmentSound();
    }
    return rows;
  }

  private scheduleNewRowReset(ids: number[]): void {
    for (const id of ids) {
      const existingTimer = this.newRowTimers.get(id);
      if (existingTimer) {
        window.clearTimeout(existingTimer);
      }
      const timerId = window.setTimeout(() => {
        this.rows.update((rows) => rows.map((row) => (row.id === id ? { ...row, isNew: false } : row)));
        this.newRowTimers.delete(id);
      }, 3500);
      this.newRowTimers.set(id, timerId);
    }
  }

  private markFormsPristine(): void {
    this.identidadForm.markAsPristine();
    this.datosForm.markAsPristine();
    this.direccionForm.markAsPristine();
    this.ofertaForm.markAsPristine();
    this.tipificacionForm.markAsPristine();
  }

  private playAssignmentSound(): void {
    const now = Date.now();
    if (now - this.lastNotificationAt < 1200) {
      return;
    }
    this.lastNotificationAt = now;

    try {
      const AudioContextConstructor = window.AudioContext ?? (window as Window & { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (!AudioContextConstructor) {
        return;
      }
      const context = new AudioContextConstructor();
      const oscillator = context.createOscillator();
      const gain = context.createGain();
      oscillator.type = 'sine';
      oscillator.frequency.setValueAtTime(880, context.currentTime);
      oscillator.frequency.exponentialRampToValueAtTime(660, context.currentTime + 0.16);
      gain.gain.setValueAtTime(0.001, context.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.16, context.currentTime + 0.02);
      gain.gain.exponentialRampToValueAtTime(0.001, context.currentTime + 0.22);
      oscillator.connect(gain);
      gain.connect(context.destination);
      oscillator.start();
      oscillator.stop(context.currentTime + 0.24);
      oscillator.onended = () => void context.close();
    } catch {
      // Algunos navegadores bloquean audio si el usuario aun no interactuo con la pagina.
    }
  }

  private async saveAction(action: () => Observable<void>, successMessage: string, afterSuccess: () => Promise<void>): Promise<void> {
    if (!this.canFinishManagedLead()) {
      this.errorMessage.set('Marca ONLINE para realizar esta accion.');
      return;
    }

    this.isSaving.set(true);
    this.clearMessages();
    try {
      await firstValueFrom(action());
      this.mostrarExito(successMessage);
      await afterSuccess();
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo completar la operacion.'));
    } finally {
      this.isSaving.set(false);
    }
  }

  // Muestra un mensaje de éxito que se auto-oculta a los pocos segundos (a menos que ya haya
  // sido reemplazado por otro mensaje más reciente).
  private mostrarExito(mensaje: string): void {
    this.successMessage.set(mensaje);
    setTimeout(() => {
      if (this.successMessage() === mensaje) {
        this.successMessage.set(null);
      }
    }, 4000);
  }

  private async syncDisponibilidadOperativa(): Promise<void> {
    const disponibilidad = this.resolveDisponibilidadOperativa();
    if (!disponibilidad) {
      return;
    }

    try {
      await this.presenceService.actualizarDisponibilidad(disponibilidad);
    } catch {
      // La presencia puede no estar lista durante el arranque o haber expirado entre heartbeats.
    }
  }

  private resolveDisponibilidadOperativa(): DisponibilidadOperativa | null {
    const status = this.operationalGateService.currentStatus();

    if (this.isSalesAdvisorOrOjt()) {
      return resolveSalesAdvisorAvailability(status, this.totalElements(), this.isManagingLead());
    }

    if (status === 'OFFLINE') {
      return null;
    }

    if (this.isBusyAttendanceStatus(status)) {
      return 'OCUPADO';
    }

    if (this.totalElements() >= this.saturationThreshold) {
      return 'SATURADO';
    }

    if (this.isManagingLead()) {
      return 'GESTIONANDO';
    }

    return 'DISPONIBLE';
  }

  private isBusyAttendanceStatus(status: EstadoAsistencia): boolean {
    return status === 'ALMUERZO' || status === 'SERVICIOS' || status === 'CAPACITACION';
  }

  private isSalesAdvisorOrOjt(): boolean {
    const primaryRole = this.sessionService.getActiveRole();
    return primaryRole === 'ASESOR_VENTAS' || primaryRole === 'OJT';
  }

  private isSubtipificacionManualBloqueada(codigoTipificacion: string, codigoSubtipificacion: string): boolean {
    return (
      codigoTipificacion === TIPIFICACION_NO_DESEA &&
      codigoSubtipificacion === SUBTIPIFICACION_PREVENTA_DESAPROBADA &&
      this.isSalesAdvisorOrOjt()
    );
  }

  /** Elimina caracteres no numericos y limita la longitud del control de formulario. */
  /** Maxima cantidad de digitos del documento del titular del servicio segun su tipo. */
  private documentoServicioMaxLength(): number {
    switch (this.datosForm.controls.tipoDocumento.value) {
      case 'DNI': return 8;
      case 'RUC': return 11;
      case 'CE': return 12;
      default: return 12;
    }
  }

  /** Al cambiar el tipo de documento, recorta el numero al nuevo limite. */
  onTipoDocumentoChanged(): void {
    const control = this.datosForm.controls.numeroDocumentoTitularServicio;
    this.setNumericDigits(control, control.value, this.documentoServicioMaxLength());
  }

  private setNumericDigits(control: AbstractControl | null, value: string, maxLength: number): void {
    if (!control) return;
    const normalized = value.replace(/\D/g, '').slice(0, maxLength);
    if (control.value !== normalized) {
      control.setValue(normalized);
    }
  }

  private normalizePhoneInput(value?: string | null): string {
    return (value ?? '').replace(/\D/g, '').slice(0, this.identidadNumberMaxLength());
  }

  protected updateIdentidadLeadValidation(prefijo?: string | null): void {
    const isPeruPrefix = (prefijo ?? '').trim() === PERU_PHONE_PREFIX;
    const pattern = isPeruPrefix ? PERU_LEAD_PATTERN : INTERNATIONAL_LEAD_PATTERN;
    this.identidadNumberMaxLength.set(isPeruPrefix ? 9 : 15);
    this.identidadForm.controls.lead.setValidators([Validators.required, Validators.pattern(pattern)]);
    this.identidadForm.controls.lead.updateValueAndValidity({ emitEvent: false });
  }

  protected cleanObject<T extends Record<string, unknown>>(value: T): T {
    return Object.fromEntries(Object.entries(value).map(([key, entryValue]) => [key, entryValue === '' ? null : entryValue])) as T;
  }

  protected getIdentidadRequest(detail: LeadDetalleResponse): LeadIdentidadRequest | null {
    if (this.hasLeadPhone(detail)) {
      return null;
    }
    const raw = this.identidadForm.getRawValue();
    const prefijo = raw.prefijo.trim();
    const lead = this.normalizePhoneInput(raw.lead);
    if (!lead) {
      return null;
    }
    return { prefijo, lead };
  }

  private getVentaCompletaIdentidadMessage(detail: LeadDetalleResponse): string | null {
    if (this.hasLeadPhone(detail)) {
      return null;
    }

    this.openIdentidadEditor();
    this.identidadForm.markAllAsTouched();

    if (this.identidadForm.controls.lead.hasError('required')) {
      return 'Para cerrar la venta, completa el numero de lead.';
    }

    if (this.identidadForm.invalid) {
      return this.identidadErrorMessage() ?? 'Completa un numero de lead valido.';
    }

    return null;
  }

  protected getOfertaRequest(): LeadOfertaComercialRequest {
    const raw = this.ofertaForm.getRawValue();
    const adicionales = this.selectedOfertaAdditionals()
      .filter((item) => item.cantidad > 0)
      .map((item) => ({
        idAdicional: item.idAdicional,
        cantidad: item.cantidad
      }));

    return {
      idPlan: raw.idPlan || null,
      ...(raw.idPlan ? opcionPrecioRequest(raw.opcionPrecio) : {}),
      idPromocionInterna: raw.idPromocionInterna || null,
      adicionales: adicionales.length ? adicionales : null
    };
  }

  /** Plan elegido en el formulario de oferta (null si "Sin plan"). */
  selectedOfertaPlan(): PlanResponse | null {
    const id = this.ofertaForm.controls.idPlan.value;
    return id ? this.planes().find((plan) => plan.id === id) ?? null : null;
  }

  /** Cambia la opción de precio elegida (componente app-plan-precio-opcion). */
  setOpcionPrecio(value: string): void {
    this.ofertaForm.controls.opcionPrecio.setValue(value);
    this.ofertaForm.markAsDirty();
  }

  protected getDireccionRequest(): LeadDireccionRequest {
    const raw = this.direccionForm.getRawValue();
    return this.cleanObject({
      ubigeoDomicilio: raw.ubigeoDomicilio,
      idProveedor: this.selectedOfertaProviderId(),
      idTipoDomicilio: raw.idTipoDomicilio,
      tipoUrbanizacion: raw.tipoUrbanizacion || null,
      tipoVia: raw.tipoVia,
      via: raw.via,
      direccion: raw.direccion,
      referencia: raw.referencia,
      latitud: this.toCoordinateValue(raw.latitud),
      longitud: this.toCoordinateValue(raw.longitud),
      urbanizacion: raw.urbanizacion,
      numero: raw.numero,
      manzana: raw.manzana,
      lote: raw.lote,
      nombreEdificio: raw.nombreEdificio,
      nombreCondominio: raw.nombreCondominio,
      piso: raw.piso,
      interior: raw.interior,
      plano: raw.plano,
      esJalaCobertura: raw.esJalaCobertura,
      esZonaPintada: raw.esZonaPintada
    });
  }

  private buildVentaCompletaChecklist(): PreventaCompletaChecklistItem[] {
    const blank = (value: unknown): boolean => value === null || value === undefined || String(value).trim().length === 0;
    const d = this.datosForm.controls;
    const a = this.direccionForm.controls;
    const checklist: PreventaCompletaChecklistItem[] = [];
    const add = (tab: ActiveDataTab, campo: string, value: unknown): void => {
      checklist.push({ tab, campo, completo: !blank(value) });
    };

    add('datos', 'Documento', d.tipoDocumento.value);
    add('datos', 'Numero de Documento', d.numeroDocumentoTitularServicio.value);
    add('datos', 'Titular del Servicio', d.nombreTitularServicio.value);
    add('datos', 'Celular a registrar', d.celularRegistro.value);
    add('datos', 'Correo', d.correo.valid ? d.correo.value : '');
    add('datos', 'Fecha de nacimiento', d.fechaNacimiento.value);
    if (this.esProveedorWinSeleccionado()) {
      add('datos', 'Parentesco', d.parentesco.value);
    }

    for (const campo of this.camposConfig()) {
      if (!campo.visible || !campo.requerido) continue;
      const meta = CAMPOS_CONFIGURABLES[campo.campo];
      if (!meta) continue;
      add(meta.tab, meta.label, meta.tab === 'datos' ? this.datosForm.get(meta.control)?.value : this.direccionForm.get(meta.control)?.value);
    }

    add('direccion', 'Distrito', a.ubigeoDomicilio.value);
    add('direccion', 'Tipo de Domicilio', a.idTipoDomicilio.value);
    // tipoVia y via son opcionales (opcion "Sin Via"); no se exigen para cerrar la preventa.
    add('direccion', 'Direccion', a.direccion.value);
    add('direccion', 'Referencia', a.referencia.value);
    add('direccion', 'Piso', a.piso.value);
    add('direccion', 'Interior', a.interior.value);
    if (this.requiereTecnologiaClaro()) {
      add('oferta', 'Tecnologia', this.tipificacionForm.controls.tecnologia.value);
    }
    checklist.push({ tab: 'oferta', campo: 'Plan', completo: !!this.ofertaForm.controls.idPlan.value });
    if (opcionesPrecioDe(this.selectedOfertaPlan()).length) {
      checklist.push({
        tab: 'oferta',
        campo: 'Precio ofrecido',
        completo: !opcionPrecioPendiente(this.selectedOfertaPlan(), this.ofertaForm.controls.opcionPrecio.value)
      });
    }

    return checklist;
  }

  /**
   * Refleja la validacion del backend para cerrar una venta (PREVENTA_COMPLETA).
   * Revisa de una sola vez todos los campos obligatorios, los agrupa por pestana
   * en lenguaje de usuario y navega a la primera pestana con datos faltantes.
   * Devuelve el mensaje a mostrar, o null si todo esta completo.
   */
  private getVentaCompletaMissingMessage(): string | null {
    const faltantes = this.buildVentaCompletaChecklist().filter((item) => !item.completo);

    if (!faltantes.length) {
      return null;
    }

    const tabsOrdenadas: { tab: ActiveDataTab; titulo: string }[] = [
      { tab: 'datos', titulo: 'Datos' },
      { tab: 'direccion', titulo: 'Direccion' },
      { tab: 'oferta', titulo: 'Oferta comercial' }
    ];

    const grupos = tabsOrdenadas
      .map(({ tab, titulo }) => {
        const campos = faltantes.filter((item) => item.tab === tab).map((item) => item.campo);
        return campos.length ? `${titulo}: ${campos.join(', ')}` : null;
      })
      .filter((grupo): grupo is string => grupo !== null);

    this.activeDataTab.set(faltantes[0].tab);

    return `Para cerrar la venta, completa estos datos. ${grupos.join('. ')}.`;
  }

  protected getDatosValidationMessage(): string {
    const camposConNumeros: string[] = [];
    const controls = this.datosForm.controls;

    if (controls.nombreTitularServicio.hasError('personName')) {
      camposConNumeros.push('Titular del Servicio');
    }
    if (controls.nombreMadre.hasError('personName')) {
      camposConNumeros.push('Madre');
    }
    if (controls.nombrePadre.hasError('personName')) {
      camposConNumeros.push('Padre');
    }
    if (controls.nombreTitularCelularRegistro.hasError('personName')) {
      camposConNumeros.push('Nombre del Titular del Celular');
    }

    if (camposConNumeros.length) {
      return `Revisa estos nombres: ${camposConNumeros.join(', ')}. Usa solo letras y un espacio entre palabras.`;
    }
    if (controls.correo.hasError('required')) {
      return 'El correo es obligatorio para registrar.';
    }
    if (controls.correo.hasError('email')) {
      return 'Ingresa un correo valido, por ejemplo nombre@dominio.com.';
    }

    return 'Datos Preventa incompleto: tipo y numero de documento son obligatorios.';
  }

  private toCoordinateValue(value: number | string | null | undefined): string {
    return this.stripTrailingCoordinateZeros(String(value ?? '').replace(',', '.').trim());
  }

  private stripTrailingCoordinateZeros(value: string): string {
    if (!value.includes('.')) {
      return value;
    }
    return value.replace(/(\.\d*?)0+$/, '$1').replace(/\.$/, '');
  }

  protected getDireccionValidationMessage(): string {
    const missing: string[] = [];
    if (this.direccionForm.controls.idDepartamentoDomicilio.invalid) {
      missing.push('departamento');
    }
    if (this.direccionForm.controls.idProvinciaDomicilio.invalid) {
      missing.push('provincia');
    }
    if (this.direccionForm.controls.idDistritoDomicilio.invalid) {
      missing.push('distrito');
    }
    if (this.direccionForm.controls.direccion.hasError('identificationDocument')) {
      return 'La direccion de instalacion no puede contener un numero de documento.';
    }
    if (this.direccionForm.controls.direccion.invalid) {
      missing.push('direccion');
    }
    if (this.direccionForm.controls.latitud.hasError('coordinate') || this.direccionForm.controls.longitud.hasError('coordinate')) {
      return 'Latitud y longitud solo aceptan numeros decimales.';
    }
    if (this.direccionForm.controls.piso.invalid) {
      return 'El piso solo acepta numeros.';
    }
    if (this.direccionForm.controls.latitud.invalid) {
      missing.push('latitud');
    }
    if (this.direccionForm.controls.longitud.invalid) {
      missing.push('longitud');
    }
    return missing.length ? `Direccion incompleta. Revisa: ${missing.join(', ')}.` : 'Direccion incompleta.';
  }

  private async resolveDomicilioSelection(ubigeoDomicilio: string | null): Promise<void> {
    const request = ++this.domicilioLocationRequest;
    this.domicilioLocationLoading.set(Boolean(ubigeoDomicilio));
    if (!ubigeoDomicilio) {
      this.provinciasDomicilio.set([]);
      this.distritosDomicilio.set([]);
      this.direccionForm.patchValue({
        idDepartamentoDomicilio: 0,
        idProvinciaDomicilio: 0,
        idDistritoDomicilio: 0
      });
      this.direccionForm.markAsPristine();
      this.domicilioLocationLoading.set(false);
      return;
    }

    try {
      const departamentos = this.departamentos().length
        ? this.departamentos()
        : await firstValueFrom(this.preventaService.listarDepartamentos());
      if (request !== this.domicilioLocationRequest) return;
      if (!this.departamentos().length) {
        this.departamentos.set(departamentos);
      }

      for (const departamento of departamentos) {
        const provincias = await firstValueFrom(this.preventaService.listarProvincias(departamento.id));
        if (request !== this.domicilioLocationRequest) return;
        for (const provincia of provincias) {
          const distritos = await firstValueFrom(this.preventaService.listarDistritos(provincia.id));
          if (request !== this.domicilioLocationRequest) return;
          const distrito = distritos.find((item) => item.codigo === ubigeoDomicilio);
          if (distrito) {
            this.provinciasDomicilio.set(provincias);
            this.distritosDomicilio.set(distritos);
            this.direccionForm.patchValue({
              idDepartamentoDomicilio: departamento.id,
              idProvinciaDomicilio: provincia.id,
              idDistritoDomicilio: distrito.id,
              ubigeoDomicilio
            });
            this.direccionForm.markAsPristine();
            return;
          }
        }
      }
    } catch {
      if (request === this.domicilioLocationRequest) {
        this.provinciasDomicilio.set([]);
        this.distritosDomicilio.set([]);
        this.errorMessage.set('No pudimos cargar la ubicación guardada. Selecciona nuevamente el departamento y la provincia.');
      }
    } finally {
      if (request === this.domicilioLocationRequest) {
        this.domicilioLocationLoading.set(false);
      }
    }
  }

  private async loadProvinciasDomicilio(idDepartamento: number, request: number): Promise<void> {
    try {
      const provincias = await firstValueFrom(this.preventaService.listarProvincias(idDepartamento));
      if (request === this.domicilioLocationRequest) {
        this.provinciasDomicilio.set(provincias);
      }
    } catch (error) {
      if (request === this.domicilioLocationRequest) {
        this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron cargar las provincias.'));
      }
    }
  }

  private async loadDistritosDomicilio(idProvincia: number, request: number): Promise<void> {
    try {
      const distritos = await firstValueFrom(this.preventaService.listarDistritos(idProvincia));
      if (request === this.domicilioLocationRequest) {
        this.distritosDomicilio.set(distritos);
      }
    } catch (error) {
      if (request === this.domicilioLocationRequest) {
        this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron cargar los distritos.'));
      }
    }
  }

  private clearMessages(): void {
    this.successMessage.set(null);
    this.warningMessage.set(null);
    this.errorMessage.set(null);
  }

  private clearBoardForOffline(): void {
    this.initialized = false;
    this.rows.set([]);
    this.detail.set(null);
    this.selectedLeadId.set(null);
    this.totalElements.set(0);
    this.totalPages.set(0);
    this.pageNumber.set(0);
    this.isLoading.set(false);
    this.isReconciling.set(false);
    this.isSaving.set(false);
    this.detailDialogOpen.set(false);
    this.isManagingLead.set(false);
    this.workspaceState.clear();
    this.operationalGate.clearActivation();
  }

  private getErrorMessage(error: unknown, fallback: string): string {
    return formatApiErrorMessage(error, fallback);
  }

  private capitalizeFirst(value: string): string {
    if (!value) {
      return value;
    }

    return value.charAt(0).toUpperCase() + value.slice(1);
  }
}
