import { DestroyRef, Injectable, computed, effect, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, Validators, type FormControl, type FormGroup, type ValidatorFn } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { firstValueFrom } from 'rxjs';
import { OperationalGateService } from '../../../core/services/operational-gate.service';
import { SessionService } from '../../../core/services/session.service';
import {
  type PlanFormDraftContent,
  clearPlanFormDraft,
  readPlanFormDraft,
  savePlanFormDraft
} from '../utils/plan-form-draft';
import {
  AdicionalResponse,
  CampanaGastoCampanaResumenResponse,
  CampanaGastoRegistroEstadoResponse,
  CampanaGastoResponse,
  CampanaGastoResumenDiarioResponse,
  CampanaGastoResumenMensualResponse,
  CampanaResponse,
  CashbackPeriodoResponse,
  CommunityLeadService,
  CriterioZona,
  CredencialPlataformaResponse,
  CuentaPublicitariaResponse,
  NivelGeografico,
  PaquetePlataformaResponse,
  PlanCampanaResponse,
  PlanPrecioPromocionalResponse,
  PlanResponse,
  PlataformaDigitalResponse,
  PromocionComercialResponse,
  ProveedorResponse,
  ServiciosProveedorResponse,
  UbigeoItem,
  ZonaReglaResponse,
  ZonaResponse
} from '../services/community-lead.service';
import {
  FinanceMetricCard,
  FinanceRow,
  SnapshotFinanceRow,
  buildFinanceCards,
  financeCurrentDateValue,
  financeCurrentDateTimeValue,
  financeCurrentMonthValue,
  financeMonthMonth,
  financeMonthYear,
  formatFinanceDateTime,
  formatFinanceMoney,
  toFinanceRow,
  toSnapshotFinanceRows
} from '../../../shared/utils/campaign-finance.utils';

export type CommunitySection =
  | 'proveedores'
  | 'cuentas'
  | 'campanas'
  | 'zonas'
  | 'planes'
  | 'promociones'
  | 'plataformas-digitales';
export type CommunityPageMode = 'mantenimiento' | 'metricas' | 'finanzas';
export type CommunityAccessMode = 'community' | 'admin';

/** Roles que usan Mantenimiento acotado a los proveedores de su equipo (el backend aplica el mismo scope). */
const PROVIDER_SCOPED_ROLES = new Set(['SUPERVISOR_VENTAS']);
/** Pestañas de Mantenimiento disponibles para los roles acotados por proveedor. */
const PROVIDER_SCOPED_SECTIONS: readonly CommunitySection[] = ['planes', 'promociones'];

export type PlanDialogMode = 'create' | 'edit';
export type PlanType = 'ONE_PLAY' | 'TWO_PLAY' | 'THREE_PLAY';
export type PlanService = 'internet' | 'television' | 'telefono';

export type PlanTypeOption = {
  label: string;
  value: PlanType;
};

export type PlanServiceOption = {
  label: string;
  value: PlanService;
  description: string;
  icon: string;
};

type ZoneDialogMode = 'create' | 'edit';
type ZoneRuleDraft = ZonaReglaResponse & { label: string };
type PlanAdditionalDraft = {
  idAdicional: number;
  nombre: string;
  cantidadIncluida: number;
  permiteCompraAdicional: boolean;
  cantidadMaximaAdicional: number;
};
type PromotionPlanOption = PlanResponse & { promotionOptionLabel: string };
/** Opción de precio promocional en el diálogo de plan. `id` = opción existente (se conserva si no cambia). */
export type PlanPromoOptionDraft = {
  key: number;
  id: number | null;
  /** Texto tal como se escribe (se interpreta al validar/guardar, así no salta el cursor). */
  precio: string;
  meses: string;
  /** Valor con que se pinta el input; no cambia al escribir, así Angular no reescribe el campo. */
  precioInicial: string;
  mesesInicial: string;
};
/** Filtro de campaña del catálogo: 0 = todas, -1 = Regular (sin campaña), >0 = id de campaña. */
export const PLAN_CAMPAIGN_ALL = 0;
export const PLAN_CAMPAIGN_REGULAR = -1;
type PromotionScope = 'proveedor' | 'zona' | 'planes';
type PromotionScopeOption = {
  label: string;
  value: PromotionScope;
  icon: string;
  severity: 'info' | 'success' | 'warn';
};
type PlanCatalogSort = 'provider_name' | 'price_asc' | 'price_desc' | 'name_asc' | 'name_desc';
type PlanCatalogComposition =
  | 'ALL'
  | 'SOLO_INTERNET'
  | 'INTERNET_TV'
  | 'INTERNET_TELEFONIA'
  | 'TRIPLE_PACK'
  | 'SOLO_TV'
  | 'SOLO_TELEFONIA'
  | 'TV_TELEFONIA';
type PlanCatalogOption<T> = {
  label: string;
  value: T;
};
type PlanCatalogProviderFilter = ProveedorResponse & {
  planesCount: number;
  adicionalesCount: number;
};

@Injectable()
export class CommunityWorkspaceFacade {
  private readonly fb = inject(NonNullableFormBuilder);
  private readonly leadService = inject(CommunityLeadService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly operationalGateService = inject(OperationalGateService);
  private readonly operationalGate = this.operationalGateService.createGate('community-workspace');
  private readonly sessionService = inject(SessionService);
  private readonly ubigeoLabels = new Map<string, string>();
  private ubigeoDirectoryLoaded = false;
  private catalogLoadInFlight = false;
  private expenseRegistrationCheckId = 0;

  readonly currentMode = signal<CommunityPageMode>('mantenimiento');
  readonly accessMode = signal<CommunityAccessMode>('community');
  readonly section = signal<CommunitySection>('proveedores');
  readonly isLoading = signal(false);
  readonly isSaving = signal(false);
  readonly isLoadingUbigeo = signal(false);
  readonly isLoadingFinance = signal(false);
  readonly isLoadingFinanceSnapshots = signal(false);
  readonly successMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);
  readonly canDisplayOperationalData = this.operationalGate.canDisplayOperationalData;
  readonly canMutateOperationalData = this.operationalGate.canMutateOperationalData;
  readonly canUseFinanceExpenses = this.operationalGate.canUseFinanceData;
  readonly operationalGateMessage = this.operationalGate.blockedMessage;

  /** SUPERVISOR_VENTAS: solo Planes/Promociones y solo de los proveedores de su equipo. */
  readonly isProviderScoped = computed(() => PROVIDER_SCOPED_ROLES.has(this.sessionService.getActiveRole() ?? ''));
  /** Filtro por proveedor solo si el usuario puede elegir entre varios (acotado con 1 → oculto, también mientras carga). */
  readonly showProviderFilter = computed(() => !this.isProviderScoped() || this.proveedoresActivos().length > 1);
  /** Proveedor fijo cuando el usuario acotado tiene exactamente uno; 0 = sin bloqueo. */
  readonly lockedProviderId = computed(() => {
    if (!this.isProviderScoped()) return 0;
    const activos = this.proveedoresActivos();
    return activos.length === 1 ? activos[0].id : 0;
  });

  readonly proveedores = signal<ProveedorResponse[]>([]);
  readonly proveedoresActivos = computed(() => this.proveedores().filter((proveedor) => proveedor.activo !== false));
  readonly proveedoresSorted = computed(() =>
    [...this.proveedores()].sort((a, b) => (b.activo !== false ? 1 : 0) - (a.activo !== false ? 1 : 0))
  );
  readonly cuentas = signal<CuentaPublicitariaResponse[]>([]);
  readonly cuentasActivas = signal<CuentaPublicitariaResponse[]>([]);
  readonly cuentasSorted = computed(() =>
    [...this.cuentas()].sort((a, b) => (b.activo !== false ? 1 : 0) - (a.activo !== false ? 1 : 0))
  );
  readonly campanas = signal<CampanaResponse[]>([]);
  readonly mostrarCampanasInactivas = signal(false);
  readonly campanasActivas = computed(() => this.campanas().filter((campana) => campana.activo !== false));
  readonly campanasSorted = computed(() =>
    [...this.campanas()].sort((a, b) => (b.activo !== false ? 1 : 0) - (a.activo !== false ? 1 : 0))
  );
  readonly adicionales = signal<AdicionalResponse[]>([]);
  readonly adicionalesActivos = computed(() => this.adicionales().filter((adicional) => adicional.activo !== false));
  readonly planes = signal<PlanResponse[]>([]);
  readonly planesActivos = computed(() => this.planes().filter((plan) => plan.activo !== false));
  readonly selectedPlanCatalogProviderId = signal(0);
  readonly selectedPlanCatalogSort = signal<PlanCatalogSort>('provider_name');
  readonly selectedPlanCatalogComposition = signal<PlanCatalogComposition>('ALL');
  readonly planCatalogProviderFilters = computed<PlanCatalogProviderFilter[]>(() =>
    this.proveedores()
      .map((proveedor) => ({
        ...proveedor,
        planesCount: this.planes().filter((plan) => plan.idProveedor === proveedor.id).length,
        adicionalesCount: this.adicionales().filter((adicional) => adicional.idProveedor === proveedor.id).length
      }))
      .filter((proveedor) => proveedor.activo !== false || proveedor.planesCount || proveedor.adicionalesCount)
  );
  readonly planCatalogSortOptions: PlanCatalogOption<PlanCatalogSort>[] = [
    { label: 'Proveedor / Nombre', value: 'provider_name' },
    { label: 'Precio menor a mayor', value: 'price_asc' },
    { label: 'Precio mayor a menor', value: 'price_desc' },
    { label: 'Nombre A-Z', value: 'name_asc' },
    { label: 'Nombre Z-A', value: 'name_desc' }
  ];
  readonly planCatalogCompositionOptions: PlanCatalogOption<PlanCatalogComposition>[] = [
    { label: 'Todos los combos', value: 'ALL' },
    { label: '1 PLAY · Solo Internet', value: 'SOLO_INTERNET' },
    { label: '2 PLAY · Internet + TV', value: 'INTERNET_TV' },
    { label: '2 PLAY · Internet + Telefonía', value: 'INTERNET_TELEFONIA' },
    { label: '3 PLAY · Triple pack', value: 'TRIPLE_PACK' },
    { label: '1 PLAY · Solo TV', value: 'SOLO_TV' },
    { label: '1 PLAY · Solo Telefonía', value: 'SOLO_TELEFONIA' },
    { label: '2 PLAY · TV + Telefonía', value: 'TV_TELEFONIA' }
  ];
  readonly selectedPlanCatalogCampaign = signal<number>(PLAN_CAMPAIGN_ALL);
  /** Campañas del proveedor filtrado (o de todos), con conteo de planes del catálogo. */
  readonly planCatalogCampaignOptions = computed(() => {
    const idProveedor = this.selectedPlanCatalogProviderId();
    const planes = idProveedor ? this.planes().filter((plan) => plan.idProveedor === idProveedor) : this.planes();
    const counts = new Map<number, number>();
    let regular = 0;
    for (const plan of planes) {
      if (plan.idPlanCampana) {
        counts.set(plan.idPlanCampana, (counts.get(plan.idPlanCampana) ?? 0) + 1);
      } else {
        regular++;
      }
    }
    const showProvider = !idProveedor && !this.lockedProviderId();
    const campanas = this.planCampanas()
      .filter((campana) => !idProveedor || campana.idProveedor === idProveedor)
      // Solo campañas con planes en el catálogo: las que vienen de planes inactivos no filtran nada.
      .filter((campana) => counts.has(campana.id))
      .map((campana) => ({
        label: `${campana.nombre}${showProvider ? ` · ${campana.nombreProveedor ?? ''}` : ''} (${counts.get(campana.id) ?? 0})`,
        value: campana.id
      }));
    return [
      { label: `Todas las campañas (${planes.length})`, value: PLAN_CAMPAIGN_ALL },
      { label: `Regular (${regular})`, value: PLAN_CAMPAIGN_REGULAR },
      ...campanas
    ];
  });
  readonly filteredPlanes = computed(() => {
    const idProveedor = this.selectedPlanCatalogProviderId();
    const composition = this.selectedPlanCatalogComposition();
    const sort = this.selectedPlanCatalogSort();
    const campaign = this.selectedPlanCatalogCampaign();
    const filtered = (idProveedor ? this.planes().filter((plan) => plan.idProveedor === idProveedor) : this.planes())
      .filter((plan) => this.matchesPlanCatalogComposition(plan, composition))
      .filter((plan) =>
        campaign === PLAN_CAMPAIGN_ALL
          ? true
          : campaign === PLAN_CAMPAIGN_REGULAR
            ? !plan.idPlanCampana
            : plan.idPlanCampana === campaign
      );
    return [...filtered].sort((left, right) => this.comparePlanCatalogItems(left, right, sort));
  });
  /** Planes y adicionales comparten la pestaña; se muestra una lista a la vez. */
  readonly planCatalogView = signal<'planes' | 'adicionales'>('planes');
  readonly planCatalogProviderOptions = computed(() => {
    const view = this.planCatalogView();
    const count = (item: PlanCatalogProviderFilter) => (view === 'planes' ? item.planesCount : item.adicionalesCount);
    const total = view === 'planes' ? this.planes().length : this.adicionales().length;
    return [
      { label: `Todos los proveedores (${total})`, value: 0 },
      ...this.planCatalogProviderFilters().map((item) => ({ label: `${item.nombre} (${count(item)})`, value: item.id }))
    ];
  });
  readonly filteredAdicionales = computed(() => {
    const idProveedor = this.selectedPlanCatalogProviderId();
    return idProveedor ? this.adicionales().filter((adicional) => adicional.idProveedor === idProveedor) : this.adicionales();
  });
  readonly promociones = signal<PromocionComercialResponse[]>([]);
  readonly promocionesActivas = computed(() => this.promociones().filter((promocion) => promocion.activo !== false));
  readonly zonas = signal<ZonaResponse[]>([]);
  readonly zonasActivas = computed(() => this.zonas().filter((zona) => zona.activo !== false));
  readonly planZonasActivas = computed(() => {
    const idProveedor = this.selectedPlanProviderId();
    if (!idProveedor) {
      return [];
    }

    return this.zonasActivas().filter((zona) => zona.idProveedor === idProveedor);
  });
  readonly plataformasDigitales = signal<PlataformaDigitalResponse[]>([]);
  readonly plataformasDigitalesActivas = computed(() =>
    this.plataformasDigitales().filter((plataforma) => plataforma.activo !== false)
  );
  readonly paquetesPlataforma = signal<PaquetePlataformaResponse[]>([]);
  readonly credencialesPlataforma = signal<CredencialPlataformaResponse[]>([]);
  readonly mostrarCredencialesHistoricas = signal(false);
  readonly selectedDigitalPlatformId = signal(0);
  readonly selectedCredentialPackageId = signal(0);
  readonly serviciosProveedor = signal<ServiciosProveedorResponse | null>(null);
  readonly dailyExpenseSummary = signal<CampanaGastoResumenDiarioResponse | null>(null);
  readonly monthlyExpenseSummary = signal<CampanaGastoResumenMensualResponse | null>(null);
  readonly campaignExpenseSnapshots = signal<CampanaGastoResponse[]>([]);
  readonly selectedExpenseCampaign = signal<FinanceRow | null>(null);
  readonly expenseDialogOpen = signal(false);
  readonly expenseSnapshotsOpen = signal(false);
  readonly expenseEditingId = signal<number | null>(null);
  readonly expenseRegistrationStatus = signal<CampanaGastoRegistroEstadoResponse | null>(null);
  readonly expenseRegistrationCheckError = signal<string | null>(null);
  readonly financeDate = signal(financeCurrentDateValue());
  readonly financeMonth = signal(financeCurrentMonthValue());

  readonly billingDayOptions = Array.from({ length: 31 }, (_, index) => index + 1);
  readonly promotionScopeOptions: PromotionScopeOption[] = [
    { label: 'Proveedor', value: 'proveedor', icon: 'pi pi-building', severity: 'info' },
    { label: 'Zona', value: 'zona', icon: 'pi pi-map-marker', severity: 'success' },
    { label: 'Planes', value: 'planes', icon: 'pi pi-wifi', severity: 'warn' }
  ];
  readonly selectedBillingCuts = signal<number[]>([1, 15]);
  readonly selectedCampaign = signal<CampanaResponse | null>(null);
  readonly whatsappDialogOpen = signal(false);
  readonly editAccountDialogOpen = signal(false);
  readonly selectedAccountId = signal<number | null>(null);

  readonly zoneDialogOpen = signal(false);
  readonly zoneDialogMode = signal<ZoneDialogMode>('create');
  readonly activeZoneId = signal<number | null>(null);
  readonly zoneRules = signal<ZoneRuleDraft[]>([]);
  readonly selectedZoneCriterion = signal<CriterioZona>('INCLUIR');
  readonly levelOptions: NivelGeografico[] = ['DEPARTAMENTO', 'PROVINCIA', 'DISTRITO'];
  readonly departamentos = signal<UbigeoItem[]>([]);
  readonly provincias = signal<UbigeoItem[]>([]);
  readonly distritos = signal<UbigeoItem[]>([]);
  readonly additionalDialogOpen = signal(false);
  readonly createPlanDialogOpen = signal(false);
  readonly editPlanDialogOpen = signal(false);
  readonly activePlanId = signal<number | null>(null);
  readonly activePlanProviderName = signal('');
  readonly activePlanOriginalName = signal('');
  readonly selectedPlanProviderId = signal(0);
  readonly selectedPlanAdditionals = signal<PlanAdditionalDraft[]>([]);
  readonly selectedPlanType = signal<PlanType | null>(null);
  readonly selectedPlanServices = signal<PlanService[]>([]);
  readonly planPricePromotional = signal(false);
  /** Opciones de precio promocional del plan en edición (rework 69: un plan puede tener varias). */
  readonly planPromoOptions = signal<PlanPromoOptionDraft[]>([]);
  /** Texto del campo Campaña del diálogo de plan: existente, nueva o vacío (= Regular). */
  readonly planCampaignInput = signal('');
  readonly planCampanas = signal<PlanCampanaResponse[]>([]);
  /** El diálogo de plan se abrió con cambios sin guardar recuperados tras una recarga. */
  readonly planDraftRestored = signal(false);
  /** Estado del diálogo al abrirse: el borrador solo se guarda si el usuario cambió algo. */
  private planDraftBaseline: string | null = null;
  private planPromoKeySeq = 0;
  /** Campañas activas del proveedor del plan en edición, para sugerir en el campo Campaña. */
  readonly planCampaignSuggestions = computed(() => {
    const idProveedor = this.selectedPlanProviderId();
    return this.planCampanas()
      .filter((campana) => campana.activo && campana.idProveedor === idProveedor)
      .map((campana) => campana.nombre);
  });
  /** La campaña escrita no existe para el proveedor: se creará al guardar. */
  readonly planCampaignIsNew = computed(() => {
    const nombre = this.normalizePlanCampaignName(this.planCampaignInput());
    if (!nombre || nombre === 'REGULAR') return false;
    const idProveedor = this.selectedPlanProviderId();
    return !this.planCampanas().some(
      (campana) => campana.idProveedor === idProveedor && this.normalizePlanCampaignName(campana.nombre) === nombre
    );
  });
  /** Cómo se verá el plan en las listas: "<CAMPAÑA> · <N> PLAY" o "<N> PLAY" si es Regular. */
  readonly planLabelPreview = computed(() => {
    const type = this.selectedPlanType();
    const play = type === 'ONE_PLAY' ? '1 PLAY' : type === 'TWO_PLAY' ? '2 PLAY' : type === 'THREE_PLAY' ? '3 PLAY' : '';
    const campana = this.normalizePlanCampaignName(this.planCampaignInput());
    const regular = !campana || campana === 'REGULAR';
    if (!play) return regular ? '' : campana;
    return regular ? play : `${campana} · ${play}`;
  });
  readonly planSpeedPromotional = signal(false);
  readonly planTypeOptions: PlanTypeOption[] = [
    { label: '1 PLAY', value: 'ONE_PLAY' },
    { label: '2 PLAY', value: 'TWO_PLAY' },
    { label: '3 PLAY', value: 'THREE_PLAY' }
  ];
  readonly planServiceOptions: PlanServiceOption[] = [
    { label: 'Internet', value: 'internet', description: 'Velocidad y tecnología del servicio', icon: 'pi pi-wifi' },
    { label: 'Televisión', value: 'television', description: 'Paquete y cantidad de canales', icon: 'pi pi-desktop' },
    { label: 'Telefonía', value: 'telefono', description: 'Minutos y descripción del servicio', icon: 'pi pi-phone' }
  ];
  readonly selectedPromotionProviderId = signal(0);
  readonly promotionDialogOpen = signal(false);
  readonly editingPromotionId = signal<number | null>(null);
  readonly promotionCashbackPeriodos = signal<CashbackPeriodoResponse[]>([]);
  readonly etapaOptions = [
    { label: 'PREVENTA', value: 'PREVENTA' },
    { label: 'POSTVENTA', value: 'POSTVENTA' }
  ];
  readonly maxCashbackPeriodo = computed(() => {
    const idProveedor = this.selectedPromotionProviderId();
    if (!idProveedor) return null;
    const proveedor = this.proveedores().find((p) => p.id === idProveedor);
    return proveedor?.mesesPermanencia ?? null;
  });
  readonly availablePlanAdditionals = computed(() => {
    const idProveedor = this.selectedPlanProviderId();
    return this.adicionalesActivos().filter((adicional) => adicional.idProveedor === idProveedor);
  });
  readonly availablePlanAdditionalOptions = computed(() => [
    { id: 0, nombre: '(Ninguno)' },
    ...this.availablePlanAdditionals()
  ]);
  readonly canSelectPlanAdditional = computed(() => this.selectedPlanProviderId() > 0);
  readonly planAdditionalsHelperText = computed(() => {
    if (this.selectedPlanProviderId() === 0) {
      return 'Selecciona un proveedor para ver sus adicionales disponibles.';
    }

    if (!this.availablePlanAdditionals().length) {
      return 'Este proveedor no tiene adicionales activos.';
    }

    if (!this.selectedPlanAdditionals().length) {
      return 'Puedes agregar adicionales del proveedor si corresponde.';
    }

    return 'Los adicionales agregados quedaran incluidos en la configuracion del plan.';
  });
  readonly availablePromotionZonas = computed(() => {
    const idProveedor = this.selectedPromotionProviderId();
    const activas = this.zonasActivas().filter((zona) => !idProveedor || zona.idProveedor === idProveedor);
    const selectedIds = new Set(this.promotionForm.controls.idsZonas.value);
    if (!selectedIds.size) return activas;
    const activaIds = new Set(activas.map((z) => z.id));
    const inactivasReferenciadas = this.zonas().filter((z) => selectedIds.has(z.id) && !activaIds.has(z.id));
    return [...activas, ...inactivasReferenciadas];
  });
  readonly selectedFilterProviderId = signal(0);
  readonly availableFilterZonas = computed(() => {
    const idProveedor = this.selectedFilterProviderId();
    return idProveedor ? this.zonasActivas().filter((zona) => zona.idProveedor === idProveedor) : [];
  });
  readonly availablePromotionPlans = computed<PromotionPlanOption[]>(() => {
    const idProveedor = this.selectedPromotionProviderId();
    return this.planesActivos()
      .filter((plan) => !idProveedor || plan.idProveedor === idProveedor)
      .map((plan) => ({ ...plan, promotionOptionLabel: this.buildPromotionPlanLabel(plan) }));
  });
  readonly planNamePlaceholder = computed(() => this.planes()[0]?.nombre ?? 'Plan Fibra 200');
  readonly selectedPlanProviderName = computed(() => {
    const provider = this.proveedores().find((item) => item.id === this.selectedPlanProviderId());
    return provider?.nombre ?? this.activePlanProviderName();
  });
  readonly additionalNamePlaceholder = computed(() => this.adicionales()[0]?.nombre ?? 'Mesh WiFi');
  readonly dailyFinanceCards = computed(() => buildFinanceCards(this.dailyExpenseSummary()));
  readonly monthlyFinanceCards = computed(() => buildFinanceCards(this.monthlyExpenseSummary()));
  readonly dailyFinanceRows = computed<FinanceRow[]>(() => (this.dailyExpenseSummary()?.campanas ?? []).map((campana) => toFinanceRow(campana)));
  readonly snapshotRows = computed<SnapshotFinanceRow[]>(() => toSnapshotFinanceRows(this.campaignExpenseSnapshots()));
  readonly expenseRegistrationWarning = computed(() => null);

  readonly providerForm = this.fb.group({
    nombre: ['', [Validators.required]],
    mesesPermanencia: [6, [Validators.required, Validators.min(1)]]
  });

  readonly billingCutForm = this.fb.group({
    day: [1, [Validators.required, Validators.min(1), Validators.max(31)]]
  });

  readonly accountForm = this.fb.group({
    numeroCuenta: ['', [Validators.required]],
    nombreCuenta: ['', [Validators.required]],
    idProveedor: [0 as number, [Validators.required, Validators.min(1)]]
  });

  readonly expenseForm = this.fb.group({
    idCampana: [0, [Validators.required, Validators.min(1)]],
    leadsReportados: ['', [Validators.required, Validators.pattern(/^\d+$/)]],
    reportedAt: [financeCurrentDateTimeValue(), [Validators.required]],
    costoTotal: ['', [Validators.required, Validators.pattern(/^\d+(?:[,.]\d+)?$/)]]
  });

  readonly campaignForm = this.fb.group({
    nombre: ['', [Validators.required]],
    prefijo: ['+51', [Validators.required, Validators.pattern(/^\+\d{1,3}$/)]],
    numeroWhatsApp: ['', [Validators.required, Validators.pattern(/^\d{6,15}$/)]],
    idCuentaPublicitaria: [0, [Validators.required, Validators.min(1)]],
    idProveedor: [0, [Validators.required, Validators.min(1)]]
  });

  readonly campaignWhatsappForm = this.fb.group({
    prefijo: ['+51', [Validators.required, Validators.pattern(/^\+\d{1,3}$/)]],
    numeroWhatsApp: ['', [Validators.required, Validators.pattern(/^\d{6,15}$/)]]
  });

  readonly editAccountForm = this.fb.group({
    nombreCuenta: ['', [Validators.required]]
  });

  readonly additionalForm = this.fb.group({
    idProveedor: [0, [Validators.required, Validators.min(1)]],
    nombre: ['', [Validators.required]],
    precioUnitario: [0, [Validators.required, Validators.min(0.01)]]
  });

  readonly createPlanForm = this.fb.group({
    idProveedor: [0, [Validators.required, Validators.min(1)]],
    precio: [null as number | null, [Validators.required, Validators.min(0.01)]],
    vigenciaDesde: [''],
    vigenciaHasta: [''],
    internetVelocidad: [null as number | null],
    internetUnidad: ['MBPS'],
    internetTecnologia: ['FTTH'],
    televisionNombre: [''],
    televisionCanales: [null as number | null],
    telefonoMinutos: [null as number | null],
    telefonoDescripcion: [''],
    velocidadPromocional: [null as number | null, [Validators.min(1)]],
    mesesPromocionVelocidad: [{ value: null as number | null, disabled: true }, [Validators.required, Validators.min(1)]],
    idZona: [0]
  });

  readonly editPlanForm = this.fb.group({
    precio: [null as number | null, [Validators.required, Validators.min(0.01)]],
    vigenciaDesde: [''],
    vigenciaHasta: [''],
    internetVelocidad: [null as number | null],
    internetUnidad: ['MBPS'],
    internetTecnologia: ['FTTH'],
    televisionNombre: [''],
    televisionCanales: [null as number | null],
    telefonoMinutos: [null as number | null],
    telefonoDescripcion: [''],
    velocidadPromocional: [null as number | null, [Validators.min(1)]],
    mesesPromocionVelocidad: [{ value: null as number | null, disabled: true }, [Validators.required, Validators.min(1)]],
    idZona: [0]
  });

  readonly providerServicesForm = this.fb.group({
    idProveedor: [0, [Validators.required, Validators.min(1)]]
  });

  readonly promotionForm = this.fb.group({
    reglaComercial: ['', [Validators.required]],
    etapa: ['PREVENTA' as string, [Validators.required]],
    scopes: [[] as PromotionScope[]],
    idProveedor: [0],
    idsZonas: [[] as number[]],
    idsPlanes: [[] as number[]]
  });

  readonly promotionFiltersForm = this.fb.group({
    idProveedor: [0],
    idZona: [0],
    idPlan: [0],
    etapa: ['' as string]
  });

  readonly digitalPlatformForm = this.fb.group({
    nombre: ['', [Validators.required]]
  });

  readonly platformPackageForm = this.fb.group({
    idPlataforma: [0, [Validators.required, Validators.min(1)]],
    nombre: ['', [Validators.required]],
    cantidadMeses: [1, [Validators.required, Validators.min(1)]],
    cantidadUsuarios: [1, [Validators.required, Validators.min(1)]],
    consumeCreditos: [false],
    cantidadCreditosConsumidos: [0, [Validators.min(0)]],
    precioVenta: [0, [Validators.min(0)]]
  });

  readonly platformCredentialForm = this.fb.group({
    idPaquete: [0, [Validators.required, Validators.min(1)]],
    usuario: ['', [Validators.required]],
    password: ['', [Validators.required]],
    fechaCreacion: [this.currentDateInputValue(), [Validators.required]],
    observacion: ['']
  });

  readonly zoneForm = this.fb.group({
    nombre: ['', [Validators.required]],
    idProveedor: [null as number | null, [Validators.required]],
    esGeografica: [false]
  });

  readonly zoneRuleForm = this.fb.group({
    nivelGeografico: ['DEPARTAMENTO' as NivelGeografico, [Validators.required]],
    idDepartamento: [0],
    idProvincia: [0],
    geoId: [0, [Validators.required, Validators.min(1)]]
  });

  constructor() {
    this.bindPlanPromotionalMonthControls();
    this.bindPlanFormDraft();
  }

  // ── Borrador del diálogo de plan ──────────────────────────────
  private bindPlanFormDraft(): void {
    // Solo escribe en localStorage (no en signals): no hay riesgo de bucle (PITFALLS #4).
    effect(() => this.persistPlanDraft());
    this.createPlanForm.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.persistPlanDraft());
    this.editPlanForm.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.persistPlanDraft());
  }

  private openPlanDialogMode(): PlanDialogMode | null {
    if (this.createPlanDialogOpen()) return 'create';
    if (this.editPlanDialogOpen()) return 'edit';
    return null;
  }

  private planDraftContent(mode: PlanDialogMode): PlanFormDraftContent {
    return {
      mode,
      planId: mode === 'edit' ? this.activePlanId() : null,
      form: this.getPlanForm(mode).getRawValue() as Record<string, unknown>,
      providerId: this.selectedPlanProviderId(),
      additionals: this.selectedPlanAdditionals().map((item) => ({ ...item })),
      type: this.selectedPlanType(),
      services: [...this.selectedPlanServices()],
      pricePromotional: this.planPricePromotional(),
      promoOptions: this.planPromoOptions().map((option) => ({ id: option.id, precio: option.precio, meses: option.meses })),
      campaign: this.planCampaignInput(),
      speedPromotional: this.planSpeedPromotional()
    };
  }

  private persistPlanDraft(): void {
    const mode = this.openPlanDialogMode();
    if (!mode || this.planDraftBaseline === null) return;
    const content = this.planDraftContent(mode);
    if (JSON.stringify(content) === this.planDraftBaseline) {
      clearPlanFormDraft();
      return;
    }
    const owner = this.sessionService.getSession()?.username ?? '';
    if (!owner) return;
    savePlanFormDraft({ ...content, owner, savedAt: Date.now() });
  }

  /** Fija el estado "sin cambios" del diálogo recién abierto. */
  private markPlanDraftBaseline(mode: PlanDialogMode): void {
    this.planDraftBaseline = JSON.stringify(this.planDraftContent(mode));
    this.planDraftRestored.set(false);
  }

  private resetPlanDraft(): void {
    this.planDraftBaseline = null;
    this.planDraftRestored.set(false);
    clearPlanFormDraft();
  }

  /** Tras cargar el catálogo: si quedó un plan a medio crear/editar, reabre el diálogo con lo escrito. */
  private restorePlanDraft(): void {
    if (this.openPlanDialogMode()) return;
    const owner = this.sessionService.getSession()?.username ?? '';
    const draft = readPlanFormDraft(owner);
    if (!draft) return;

    if (draft.mode === 'edit') {
      const plan = this.planes().find((item) => item.id === draft.planId);
      if (!plan) {
        clearPlanFormDraft();
        return;
      }
      this.openEditPlanDialog(plan);
    } else {
      this.openCreatePlanDialog();
    }
    const mode = this.openPlanDialogMode();
    if (mode !== draft.mode) return; // sin permiso para editar: no se abrió

    const form = this.getPlanForm(mode);
    if (mode === 'create' && !this.lockedProviderId()) {
      this.createPlanForm.controls.idProveedor.setValue(draft.providerId, { emitEvent: false });
      this.onCreatePlanProviderChanged();
    }
    form.patchValue(draft.form, { emitEvent: false });
    this.selectedPlanAdditionals.set(draft.additionals.map((item) => ({ ...item })));
    this.selectedPlanType.set(draft.type as PlanType | null);
    this.selectedPlanServices.set(draft.services as PlanService[]);
    this.planPricePromotional.set(draft.pricePromotional);
    this.planPromoOptions.set(draft.promoOptions.map((option) => ({
      key: this.nextPlanPromoKey(),
      id: option.id,
      precio: option.precio,
      meses: option.meses,
      precioInicial: option.precio,
      mesesInicial: option.meses
    })));
    this.planCampaignInput.set(draft.campaign);
    this.planSpeedPromotional.set(draft.speedPromotional);
    this.syncPlanFormBehavior(mode);
    this.planDraftRestored.set(true);
    this.persistPlanDraft();
  }

  /** Descarta lo recuperado y vuelve al plan tal como está guardado (o a un formulario vacío). */
  discardPlanDraft(): void {
    const mode = this.openPlanDialogMode();
    const planId = this.activePlanId();
    // Sin baseline, los valueChanges de la reapertura no vuelven a escribir el borrador.
    this.planDraftBaseline = null;
    clearPlanFormDraft();
    if (mode === 'edit') {
      const plan = this.planes().find((item) => item.id === planId);
      if (plan) {
        this.openEditPlanDialog(plan);
        return;
      }
      this.closeEditPlanDialog();
    } else if (mode === 'create') {
      this.openCreatePlanDialog();
    }
  }

  private bindPlanPromotionalMonthControls(): void {
    this.bindPromotionalMonthControl(
      this.createPlanForm.controls.velocidadPromocional,
      this.createPlanForm.controls.mesesPromocionVelocidad
    );
    this.bindPromotionalMonthControl(
      this.editPlanForm.controls.velocidadPromocional,
      this.editPlanForm.controls.mesesPromocionVelocidad
    );
  }

  private bindPromotionalMonthControl(source: FormControl<number | null>, target: FormControl<number | null>): void {
    source.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((value) => {
      this.updatePromotionalMonthControl(target, value);
      this.setPlanMonthValidators(target, this.toOptionalPositiveNumber(value) !== null);
    });
    this.updatePromotionalMonthControl(target, source.value, false);
    this.setPlanMonthValidators(target, this.toOptionalPositiveNumber(source.value) !== null);
  }

  private setPlanMonthValidators(target: FormControl<number | null>, required: boolean): void {
    target.setValidators(required ? [Validators.required, Validators.min(1)] : []);
    target.updateValueAndValidity({ emitEvent: false });
  }

  private updatePromotionalMonthControl(target: FormControl<number | null>, sourceValue: unknown, clearWhenDisabled = true): void {
    if (this.toOptionalPositiveNumber(sourceValue) !== null) {
      target.enable({ emitEvent: false });
      return;
    }

    if (clearWhenDisabled) {
      target.reset(null, { emitEvent: false });
    }
    target.disable({ emitEvent: false });
  }

  private refreshPlanPromotionalMonthControls(): void {
    this.updatePromotionalMonthControl(
      this.createPlanForm.controls.mesesPromocionVelocidad,
      this.createPlanForm.controls.velocidadPromocional.value,
      false
    );
    this.updatePromotionalMonthControl(
      this.editPlanForm.controls.mesesPromocionVelocidad,
      this.editPlanForm.controls.velocidadPromocional.value,
      false
    );
  }

  private getPlanForm(mode: PlanDialogMode): FormGroup {
    return mode === 'create' ? this.createPlanForm : this.editPlanForm;
  }

  private applyPlanServices(mode: PlanDialogMode, services: PlanService[]): void {
    const uniqueServices = [...new Set(services)] as PlanService[];
    this.selectedPlanServices.set(uniqueServices);
    const form = this.getPlanForm(mode);

    if (!uniqueServices.includes('television')) {
      form.get('televisionNombre')?.reset('', { emitEvent: false });
      form.get('televisionCanales')?.reset(null, { emitEvent: false });
    }
    if (!uniqueServices.includes('telefono')) {
      form.get('telefonoDescripcion')?.reset('', { emitEvent: false });
      form.get('telefonoMinutos')?.reset(null, { emitEvent: false });
    }

    this.syncPlanFormBehavior(mode);
  }

  private syncPlanFormBehavior(mode: PlanDialogMode): void {
    this.syncPlanServiceValidators(mode);
    this.syncPlanPromotionValidators(mode);
    this.syncPlanTechnology(mode);
    this.syncPlanZoneControl(mode);
    this.refreshPlanPromotionalMonthControls();
  }

  private syncPlanZoneControl(mode: PlanDialogMode): void {
    const control = this.getPlanForm(mode).get('idZona');
    if (!control) return;

    if (this.selectedPlanProviderId() > 0) {
      control.enable({ emitEvent: false });
    } else {
      control.disable({ emitEvent: false });
    }
  }

  private syncPlanServiceValidators(mode: PlanDialogMode): void {
    const form = this.getPlanForm(mode);
    const type = this.selectedPlanType();
    const services = this.selectedPlanServices();
    const internetValidators = type ? [Validators.required, Validators.min(1)] : [];
    const televisionValidators = type && services.includes('television') ? [Validators.required] : [];
    const televisionChannelsValidators = type && services.includes('television')
      ? [Validators.required, Validators.min(0)]
      : [];
    const phoneValidators = type && services.includes('telefono') ? [Validators.required] : [];
    const phoneMinutesValidators = type && services.includes('telefono')
      ? [Validators.required, Validators.min(0)]
      : [];

    this.setPlanControlValidators(form, 'internetVelocidad', internetValidators);
    this.setPlanControlValidators(form, 'televisionNombre', televisionValidators);
    this.setPlanControlValidators(form, 'televisionCanales', televisionChannelsValidators);
    this.setPlanControlValidators(form, 'telefonoDescripcion', phoneValidators);
    this.setPlanControlValidators(form, 'telefonoMinutos', phoneMinutesValidators);
  }

  private syncPlanPromotionValidators(mode: PlanDialogMode): void {
    const form = this.getPlanForm(mode);
    const speedValidators = this.planSpeedPromotional() ? [Validators.required, Validators.min(1)] : [Validators.min(1)];
    this.setPlanControlValidators(form, 'velocidadPromocional', speedValidators);

    const speedValue = this.toOptionalPositiveInteger(form.get('velocidadPromocional')?.value);
    this.setPlanControlValidators(
      form,
      'mesesPromocionVelocidad',
      this.planSpeedPromotional() && speedValue !== null ? [Validators.required, Validators.min(1)] : []
    );
    this.refreshPlanPromotionalMonthControls();
  }

  private setPlanControlValidators(form: FormGroup, name: string, validators: ValidatorFn[]): void {
    const control = form.get(name);
    if (!control) return;
    control.setValidators(validators);
    control.updateValueAndValidity({ emitEvent: false });
  }

  private syncPlanTechnology(mode: PlanDialogMode): void {
    const form = this.getPlanForm(mode);
    const providerId = mode === 'create' ? this.createPlanForm.controls.idProveedor.value : this.selectedPlanProviderId();
    if (this.isClaroProviderId(providerId)) {
      form.get('internetTecnologia')?.setValue('HIBRIDA', { emitEvent: false });
    }
  }

  private isClaroProviderId(idProveedor: number | null | undefined): boolean {
    const providerName = this.proveedores().find((provider) => provider.id === idProveedor)?.nombre;
    return this.normalizeText(providerName).includes('CLARO');
  }

  private validatePlanForm(mode: PlanDialogMode): boolean {
    const type = this.selectedPlanType();
    const services = this.selectedPlanServices();
    if (!type) {
      this.errorMessage.set('Selecciona el tipo de plan para continuar.');
      return false;
    }

    const expectedServiceCount = type === 'ONE_PLAY' ? 1 : type === 'TWO_PLAY' ? 2 : 3;
    if (services.length !== expectedServiceCount) {
      this.errorMessage.set(type === 'TWO_PLAY'
        ? 'En un plan 2 PLAY debes seleccionar Internet y un servicio adicional.'
        : 'La combinación de servicios no coincide con el tipo de plan seleccionado.');
      return false;
    }

    this.syncPlanFormBehavior(mode);
    const form = this.getPlanForm(mode);
    if (form.invalid) {
      this.errorMessage.set('Completa los datos obligatorios del plan.');
      return false;
    }

    const promoError = this.validatePlanPromoOptions(this.toOptionalPositiveNumber(form.get('precio')?.value));
    if (promoError) {
      this.errorMessage.set(promoError);
      return false;
    }

    return true;
  }

  /** Cada opción: precio > 0 y menor al cargo fijo, meses enteros >= 1, sin repetir precio + meses. */
  private validatePlanPromoOptions(precioRegular: number | null): string | null {
    if (!this.planPricePromotional()) {
      return null;
    }
    const options = this.planPromoOptions();
    if (!options.length) {
      return 'Agrega al menos una opción de precio promocional o cambia a precio fijo.';
    }
    const seen = new Set<string>();
    for (const [index, option] of options.entries()) {
      const label = options.length > 1 ? `La opción ${index + 1}` : 'El precio promocional';
      const precio = this.toOptionalPositiveNumber(option.precio);
      const meses = this.toOptionalPositiveInteger(option.meses);
      if (precio === null || meses === null) {
        return `${label} necesita precio y meses.`;
      }
      if (precioRegular !== null && precio >= precioRegular) {
        return `${label} debe ser menor al cargo fijo (S/ ${precioRegular.toFixed(2)}).`;
      }
      const key = `${precio.toFixed(2)}|${meses}`;
      if (seen.has(key)) {
        return 'Hay dos opciones de precio promocional iguales.';
      }
      seen.add(key);
    }
    return null;
  }

  private resolvePlanType(plan: PlanResponse): PlanType | null {
    const hasInternet = this.getPlanInternetSpeed(plan) !== null;
    const hasTelevision = this.getPlanTelevisionName(plan) !== null || this.getPlanTelevisionChannels(plan) !== null;
    const hasTelefono = this.getPlanPhoneDescription(plan) !== null || this.getPlanPhoneMinutes(plan) !== null;
    if (hasInternet && hasTelevision && hasTelefono) return 'THREE_PLAY';
    if (hasInternet && (hasTelevision || hasTelefono)) return 'TWO_PLAY';
    if (hasInternet) return 'ONE_PLAY';

    const normalizedName = this.normalizeText(plan.nombre);
    if (/\b3\s*PLAY\b/.test(normalizedName)) return 'THREE_PLAY';
    if (/\b2\s*PLAY\b/.test(normalizedName)) return 'TWO_PLAY';
    if (/\b1\s*PLAY\b/.test(normalizedName)) return 'ONE_PLAY';
    return null;
  }

  private resolvePlanServices(plan: PlanResponse, type: PlanType | null): PlanService[] {
    const hasInternet = this.getPlanInternetSpeed(plan) !== null;
    const hasTelevision = this.getPlanTelevisionName(plan) !== null || this.getPlanTelevisionChannels(plan) !== null;
    const hasTelefono = this.getPlanPhoneDescription(plan) !== null || this.getPlanPhoneMinutes(plan) !== null;

    if (type === 'ONE_PLAY') return ['internet'];
    if (type === 'THREE_PLAY') return ['internet', 'television', 'telefono'];
    if (type === 'TWO_PLAY') {
      return ['internet', ...(hasTelevision ? ['television' as PlanService] : hasTelefono ? ['telefono' as PlanService] : [])];
    }

    return [
      ...(hasInternet ? ['internet' as PlanService] : []),
      ...(hasTelevision ? ['television' as PlanService] : []),
      ...(hasTelefono ? ['telefono' as PlanService] : [])
    ];
  }

  private normalizeText(value: unknown): string {
    return String(value ?? '').trim().toUpperCase();
  }

  setAccessMode(mode: CommunityAccessMode): void {
    this.accessMode.set(mode);
  }

  async initialize(mode: CommunityPageMode = 'mantenimiento'): Promise<void> {
    this.currentMode.set(mode);

    if (mode === 'finanzas') {
      if (!this.canUseFinanceExpenses()) {
        return;
      }
      await this.refreshCampaigns();
      if (this.canDisplayOperationalData()) {
        void this.loadAll();
      }
      await this.loadFinanceDashboard();
      return;
    }

    if (mode === 'mantenimiento') {
      await this.loadAll();
    }
  }

  isSectionAvailable(section: CommunitySection): boolean {
    return !this.isProviderScoped() || PROVIDER_SCOPED_SECTIONS.includes(section);
  }

  setSection(section: CommunitySection): void {
    if (!this.isSectionAvailable(section)) {
      section = PROVIDER_SCOPED_SECTIONS[0];
    }
    this.section.set(section);
    this.clearMessages();
    if (section === 'plataformas-digitales') {
      void this.loadDigitalPlatforms();
    }
  }

  async loadAll(): Promise<void> {
    if (!this.canDisplayOperationalData() || this.catalogLoadInFlight) {
      return;
    }

    this.catalogLoadInFlight = true;
    this.isLoading.set(true);
    this.clearMessages();
    try {
      const proveedores = await firstValueFrom(this.leadService.listarProveedores());
      this.proveedores.set(proveedores);
      this.applyProviderLock();

      // Rol acotado: solo los catálogos de Planes/Promociones (no tiene permisos sobre cuentas ni campañas).
      const scopedLoads = this.isProviderScoped()
        ? []
        : [
            this.loadList('cuentas', () => firstValueFrom(this.leadService.listarCuentas())),
            this.loadList('cuentas activas', () => firstValueFrom(this.leadService.listarCuentasActivas())),
            this.refreshCampaigns()
          ];
      const results = await Promise.allSettled([
        ...scopedLoads,
        this.loadList('adicionales', () => this.loadAdditionalsByProviders(proveedores)),
        this.loadList('planes', () => firstValueFrom(this.leadService.listarPlanes())),
        this.loadList('campañas de plan', () => firstValueFrom(this.leadService.listarPlanCampanas())),
        this.loadList('promociones', () => firstValueFrom(this.leadService.listarPromociones({}))),
        this.loadList('zonas', () => firstValueFrom(this.leadService.listarZonas()))
      ]);

      const failed = results
        .filter((result): result is PromiseRejectedResult => result.status === 'rejected')
        .map((result) => result.reason)
        .filter(Boolean);

      if (failed.length) {
        this.errorMessage.set(`Algunos catalogos no cargaron: ${failed.join(', ')}.`);
      }
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cargar la informacion de COMMUNITY.'));
    } finally {
      this.catalogLoadInFlight = false;
      this.isLoading.set(false);
    }
    if (this.currentMode() === 'mantenimiento') {
      this.restorePlanDraft();
    }
  }

  async loadFinanceDashboard(): Promise<void> {
    if (!this.canUseFinanceExpenses()) {
      this.errorMessage.set(this.operationalGateMessage());
      return;
    }
    this.isLoadingFinance.set(true);
    this.clearMessages();
    try {
      const [daily, monthly] = await Promise.all([
        firstValueFrom(this.leadService.obtenerResumenGastosDiario(this.financeDate())),
        firstValueFrom(this.leadService.obtenerResumenGastosMensual(financeMonthYear(this.financeMonth()), financeMonthMonth(this.financeMonth())))
      ]);
      this.dailyExpenseSummary.set(daily);
      this.monthlyExpenseSummary.set(monthly);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cargar finanzas de campañas.'));
    } finally {
      this.isLoadingFinance.set(false);
    }
  }

  openExpenseDialog(): void {
    if (!this.canUseFinanceExpenses()) {
      this.errorMessage.set(this.operationalGateMessage());
      return;
    }
    this.expenseEditingId.set(null);
    this.expenseForm.reset({ idCampana: 0, leadsReportados: '', reportedAt: financeCurrentDateTimeValue(), costoTotal: '' });
    this.clearExpenseRegistrationStatus();
    this.expenseDialogOpen.set(true);
    this.clearMessages();
  }

  closeExpenseDialog(): void {
    this.expenseDialogOpen.set(false);
    this.expenseEditingId.set(null);
    this.clearExpenseRegistrationStatus();
  }

  async onExpenseCampaignChanged(idCampana: number | null): Promise<void> {
    const checkId = ++this.expenseRegistrationCheckId;
    this.expenseRegistrationStatus.set(null);
    this.expenseRegistrationCheckError.set(null);

    if (!idCampana) {
      return;
    }

    try {
      const status = await firstValueFrom(this.leadService.obtenerEstadoRegistroGastoCampana(idCampana));
      if (checkId === this.expenseRegistrationCheckId) {
        this.expenseRegistrationStatus.set(status);
      }
    } catch (error) {
      if (checkId === this.expenseRegistrationCheckId) {
        this.expenseRegistrationCheckError.set(
          this.getErrorMessage(error, 'No se pudo verificar la fecha del registro. Al guardar, el sistema la definirá.')
        );
      }
    }
  }

  async submitExpense(): Promise<void> {
    if (!this.canUseFinanceExpenses()) {
      this.errorMessage.set(this.operationalGateMessage());
      return;
    }
    if (this.expenseForm.invalid) {
      this.errorMessage.set('Selecciona una campaña e indica leads y costo acumulado.');
      return;
    }

    const raw = this.expenseForm.getRawValue();
    const leadsReportados = this.parseIntegerInput(raw.leadsReportados);
    const costoTotal = this.parseDecimalInput(raw.costoTotal);

    if (leadsReportados === null || costoTotal === null || !raw.reportedAt) {
      this.errorMessage.set('Ingresa leads y costo acumulado con un formato valido.');
      return;
    }

    this.isSaving.set(true);
    this.clearMessages();
    try {
      const saved = this.expenseEditingId()
        ? await firstValueFrom(this.leadService.actualizarGastoCampana(raw.idCampana, this.expenseEditingId()!, {
            leadsReportados,
            costoTotal
          }))
        : await firstValueFrom(this.leadService.registrarGastoCampana(raw.idCampana, {
            leadsReportados,
            costoTotal,
            reportedAt: raw.reportedAt
          }));
      this.closeExpenseDialog();
      await this.loadFinanceDashboard();
      this.successMessage.set('Gasto de campaña guardado.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo registrar el gasto de la campaña.'));
    } finally {
      this.isSaving.set(false);
    }
  }

  editExpense(row: SnapshotFinanceRow): void {
    if (!row.id || !row.reportedAt) {
      return;
    }
    this.expenseEditingId.set(row.id);
    this.expenseForm.reset({
      idCampana: row.idCampana,
      leadsReportados: String(row.leadsReportados),
      costoTotal: String(row.costoTotal),
      reportedAt: row.reportedAt.slice(0, 16)
    });
    this.expenseSnapshotsOpen.set(false);
    this.expenseDialogOpen.set(true);
    this.clearMessages();
  }

  async openExpenseSnapshots(row: FinanceRow): Promise<void> {
    this.selectedExpenseCampaign.set(row);
    this.campaignExpenseSnapshots.set([]);
    this.expenseSnapshotsOpen.set(true);
    this.isLoadingFinanceSnapshots.set(true);
    this.clearMessages();
    try {
      const snapshots = await firstValueFrom(this.leadService.listarGastosCampanaDia(row.idCampana, this.financeDate()));
      this.campaignExpenseSnapshots.set(snapshots);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cargar el detalle de gastos de la campaña.'));
    } finally {
      this.isLoadingFinanceSnapshots.set(false);
    }
  }

  closeExpenseSnapshots(): void {
    this.expenseSnapshotsOpen.set(false);
    this.selectedExpenseCampaign.set(null);
    this.campaignExpenseSnapshots.set([]);
  }

  private clearExpenseRegistrationStatus(): void {
    this.expenseRegistrationCheckId++;
    this.expenseRegistrationStatus.set(null);
    this.expenseRegistrationCheckError.set(null);
  }

  async onFinanceDateChanged(value: string): Promise<void> {
    this.financeDate.set(value || financeCurrentDateValue());
    await this.loadFinanceDashboard();
  }

  async onFinanceMonthChanged(value: string): Promise<void> {
    this.financeMonth.set(value || financeCurrentMonthValue());
    await this.loadFinanceDashboard();
  }

  addBillingCut(): void {
    const day = this.billingCutForm.controls.day.value;
    if (!Number.isInteger(day) || day < 1 || day > 31) {
      this.errorMessage.set('Selecciona un dia valido entre 1 y 31.');
      return;
    }

    this.selectedBillingCuts.update((cuts) => [...new Set([...cuts, day])].sort((a, b) => a - b));
    this.clearMessages();
  }

  removeBillingCut(day: number): void {
    this.selectedBillingCuts.update((cuts) => cuts.filter((cut) => cut !== day));
  }

  async submitProvider(): Promise<void> {
    if (this.providerForm.invalid || !this.selectedBillingCuts().length) {
      this.errorMessage.set('Completa los datos del proveedor y agrega al menos un corte.');
      return;
    }

    await this.saveAction(
      () =>
        this.leadService.registrarProveedor({
          ...this.providerForm.getRawValue(),
          cortesFacturacion: this.selectedBillingCuts()
        }),
      'Proveedor registrado.',
      () => this.refreshProviders()
    );
  }

  async toggleProvider(idProveedor: number): Promise<void> {
    await this.saveAction(() => this.leadService.alternarProveedor(idProveedor), 'Estado del proveedor actualizado.', () =>
      this.refreshProviders()
    );
  }

  async submitAccount(): Promise<void> {
    if (this.accountForm.invalid) {
      this.errorMessage.set('Completa los datos de la cuenta publicitaria.');
      return;
    }

    await this.saveAction(() => this.leadService.registrarCuenta(this.accountForm.getRawValue()), 'Cuenta registrada.', () =>
      this.refreshAccounts()
    );
  }

  async toggleAccount(idCuenta: number): Promise<void> {
    await this.saveAction(() => this.leadService.alternarCuenta(idCuenta), 'Estado de cuenta actualizado.', () => this.refreshAccounts());
  }

  async submitCampaign(): Promise<void> {
    if (this.campaignForm.invalid) {
      this.errorMessage.set('Completa los datos de la campaña.');
      return;
    }

    await this.saveAction(() => this.leadService.registrarCampana(this.campaignForm.getRawValue()), 'Campaña registrada.', () =>
      this.refreshCampaigns()
    );
  }

  openEditAccountDialog(cuenta: CuentaPublicitariaResponse): void {
    if (!this.ensureCanMutate()) {
      return;
    }

    this.selectedAccountId.set(cuenta.id);
    this.editAccountForm.reset({ nombreCuenta: cuenta.nombreCuenta as string });
    this.editAccountDialogOpen.set(true);
  }

  closeEditAccountDialog(): void {
    this.editAccountDialogOpen.set(false);
    this.selectedAccountId.set(null);
    this.editAccountForm.reset();
  }

  async saveEditAccount(): Promise<void> {
    const id = this.selectedAccountId();
    if (!id || this.editAccountForm.invalid) {
      this.errorMessage.set('El nombre de la cuenta es obligatorio.');
      return;
    }
    const raw = this.editAccountForm.getRawValue();
    this.isSaving.set(true);
    try {
      await firstValueFrom(
        this.leadService.actualizarNombreCuenta(id, { nombreCuenta: raw.nombreCuenta })
      );
      await this.loadList('cuentas', () => firstValueFrom(this.leadService.listarCuentas()));
      this.clearMessages();
      this.successMessage.set('Nombre de cuenta actualizado.');
      this.closeEditAccountDialog();
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo actualizar el nombre de la cuenta.'));
    } finally {
      this.isSaving.set(false);
    }
  }

  openWhatsappDialog(campana: CampanaResponse): void {
    if (!this.ensureCanMutate()) {
      return;
    }

    this.selectedCampaign.set(campana);
    this.campaignWhatsappForm.reset({
      prefijo: campana.prefijo ?? '+51',
      numeroWhatsApp: campana.numeroWhatsApp ?? campana.numeroWhatsappEmpresa ?? ''
    });
    this.whatsappDialogOpen.set(true);
    this.clearMessages();
  }

  closeWhatsappDialog(): void {
    this.whatsappDialogOpen.set(false);
    this.selectedCampaign.set(null);
  }

  async saveCampaignWhatsapp(): Promise<void> {
    const campana = this.selectedCampaign();
    if (!campana || this.campaignWhatsappForm.invalid) {
      this.errorMessage.set('Indica la campaña y el nuevo WhatsApp.');
      return;
    }

    const raw = this.campaignWhatsappForm.getRawValue();
    await this.saveAction(
      () => this.leadService.actualizarWhatsappCampana(campana.id, raw),
      'WhatsApp de campaña actualizado.',
      async () => {
        await this.refreshCampaigns();
        this.closeWhatsappDialog();
      }
    );
  }

  campaignWhatsappLabel(campana: CampanaResponse): string {
    const number = campana.numeroWhatsApp ?? campana.numeroWhatsappEmpresa;
    if (!number) {
      return '-';
    }

    return campana.prefijo ? `${campana.prefijo} ${number}` : number;
  }

  money(value: unknown): string {
    return formatFinanceMoney(Number(value ?? 0).toFixed(2));
  }

  percentage(numerator: number | null | undefined, denominator: number | null | undefined): string {
    if (!denominator) {
      return '-';
    }
    return `${(((numerator ?? 0) / denominator) * 100).toFixed(1)}%`;
  }

  costPerResult(costoTotal: number | null | undefined, denominator: number | null | undefined): string {
    if (!denominator) {
      return '-';
    }
    return this.money((costoTotal ?? 0) / denominator);
  }

  deltaBadge(value: number | null | undefined): string | null {
    if (value === null || value === undefined || value === 0) {
      return null;
    }
    return value > 0 ? `+${value}` : String(value);
  }

  dateTime(value: string | null | undefined): string {
    return formatFinanceDateTime(value);
  }

  async toggleCampaign(idCampana: number): Promise<void> {
    await this.saveAction(() => this.leadService.alternarCampana(idCampana), 'Estado de campaña actualizado.', () =>
      this.refreshCampaigns()
    );
  }

  async setShowInactiveCampaigns(value: boolean): Promise<void> {
    if (this.mostrarCampanasInactivas() === value) {
      return;
    }

    this.mostrarCampanasInactivas.set(value);
    await this.refreshCampaigns();
  }

  selectPlanCatalogProvider(idProveedor: number): void {
    this.selectedPlanCatalogProviderId.set(idProveedor);
    this.selectedPlanCatalogCampaign.set(PLAN_CAMPAIGN_ALL);
  }

  selectPlanCatalogSort(sort: PlanCatalogSort): void {
    this.selectedPlanCatalogSort.set(sort);
  }

  selectPlanCatalogComposition(composition: PlanCatalogComposition): void {
    this.selectedPlanCatalogComposition.set(composition);
  }

  planCatalogTagClass(idProveedor: number, tone: 'info' | 'success' | 'danger'): string {
    const selected = this.selectedPlanCatalogProviderId() === idProveedor ? ' plan-catalog-tag--selected' : '';
    return `plan-catalog-tag plan-catalog-tag--${tone}${selected}`;
  }

  planCatalogCompositionLabel(plan: PlanResponse): string {
    return this.resolvePlanCatalogCompositionLabel(this.resolvePlanCatalogComposition(plan));
  }

  planCatalogCompositionSeverity(plan: PlanResponse): 'contrast' | 'info' | 'warn' | 'success' | 'danger' {
    switch (this.resolvePlanCatalogComposition(plan)) {
      case 'SOLO_INTERNET':
        return 'info';
      case 'INTERNET_TV':
      case 'INTERNET_TELEFONIA':
      case 'TV_TELEFONIA':
        return 'warn';
      case 'TRIPLE_PACK':
        return 'success';
      case 'SOLO_TV':
      case 'SOLO_TELEFONIA':
        return 'contrast';
      default:
        return 'contrast';
    }
  }

  planInternetLabel(plan: PlanResponse): string {
    const speed = this.getPlanInternetSpeed(plan);
    return speed ? `${speed} ${this.formatSpeedUnit(this.getPlanInternetUnit(plan))}` : '';
  }

  /** Valor por el que se ordena cada columna de la tabla de planes (null = sin dato, va al final). */
  planSortValue(plan: PlanResponse, field: string): string | number | null {
    switch (field) {
      case 'nombre':
        return this.toOptionalText(plan.nombre);
      case 'proveedor':
        return this.toOptionalText(plan.nombreProveedor);
      case 'zona':
        return this.toOptionalText(plan.nombreZona);
      case 'precio':
        return this.toOptionalNumber(plan.precio);
      case 'precioPromocional':
        return this.toOptionalNumber(plan.precioPromocional);
      case 'internet':
        return this.getPlanInternetSpeed(plan);
      case 'velocidadPromocional':
        return this.toOptionalPositiveInteger(plan.velocidadPromocional);
      default:
        return null;
    }
  }

  private toOptionalNumber(value: unknown): number | null {
    if (value === null || value === undefined || value === '') {
      return null;
    }
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : null;
  }

  planPromoSpeedLabel(plan: PlanResponse): string {
    const speed = this.toOptionalPositiveInteger(plan.velocidadPromocional);
    return speed ? `${speed} ${this.formatSpeedUnit(this.getPlanInternetUnit(plan))}` : '';
  }

  private formatSpeedUnit(unit: string | null | undefined): string {
    const normalized = String(unit ?? 'MBPS').toUpperCase();
    return normalized === 'GBPS' ? 'Gbps' : normalized === 'KBPS' ? 'Kbps' : 'Mbps';
  }

  planTelevisionLabel(plan: PlanResponse): string {
    return this.getPlanTelevisionName(plan) ?? (this.getPlanTelevisionChannels(plan) ? `${this.getPlanTelevisionChannels(plan)} ch` : '');
  }

  planPhoneLabel(plan: PlanResponse): string {
    return this.getPlanPhoneDescription(plan) ?? (this.getPlanPhoneMinutes(plan) ? `${this.getPlanPhoneMinutes(plan)} min` : '');
  }

  async submitAdditional(): Promise<void> {
    if (this.additionalForm.invalid) {
      this.errorMessage.set('Completa los datos del adicional.');
      return;
    }

    await this.saveAction(() => this.leadService.registrarAdicional(this.additionalForm.getRawValue()), 'Adicional registrado.', async () => {
      await this.refreshPlansData();
      this.closeAdditionalDialog();
    });
  }

  openAdditionalDialog(): void {
    if (!this.ensureCanMutate()) {
      return;
    }

    this.additionalForm.reset({ idProveedor: 0, nombre: '', precioUnitario: 0 });
    this.additionalDialogOpen.set(true);
    this.clearMessages();
  }

  closeAdditionalDialog(): void {
    this.additionalDialogOpen.set(false);
  }

  planTypeLabel(value: PlanType | null): string {
    return this.planTypeOptions.find((option) => option.value === value)?.label ?? '';
  }

  isPlanServiceSelected(service: PlanService): boolean {
    return this.selectedPlanServices().includes(service);
  }

  isPlanServiceDisabled(service: PlanService): boolean {
    const type = this.selectedPlanType();
    if (service === 'internet') {
      return true;
    }

    return !type || type === 'ONE_PLAY' || type === 'THREE_PLAY';
  }

  isPlanProviderClaro(mode: PlanDialogMode): boolean {
    const providerName = mode === 'edit' ? this.activePlanProviderName() : this.selectedPlanProviderName();
    return this.normalizeText(providerName).includes('CLARO');
  }

  changePlanType(mode: PlanDialogMode, value: PlanType | null): void {
    this.selectedPlanType.set(value);

    if (!value) {
      this.selectedPlanServices.set([]);
      this.syncPlanFormBehavior(mode);
      return;
    }

    const currentServices = this.selectedPlanServices();
    const nextServices: PlanService[] = ['internet'];
    if (value === 'THREE_PLAY') {
      nextServices.push('television', 'telefono');
    } else if (value === 'TWO_PLAY') {
      if (currentServices.includes('television')) {
        nextServices.push('television');
      } else if (currentServices.includes('telefono')) {
        nextServices.push('telefono');
      }
    }

    this.applyPlanServices(mode, nextServices);
  }

  togglePlanService(mode: PlanDialogMode, service: PlanService, checked: boolean): void {
    if (service === 'internet' || this.isPlanServiceDisabled(service) || this.selectedPlanType() !== 'TWO_PLAY') {
      return;
    }

    const nextServices: PlanService[] = ['internet'];
    if (checked) {
      nextServices.push(service);
    }

    this.applyPlanServices(mode, nextServices);
  }

  togglePlanPricePromotional(mode: PlanDialogMode, enabled: boolean): void {
    this.planPricePromotional.set(enabled);
    if (!enabled) {
      this.planPromoOptions.set([]);
    } else if (!this.planPromoOptions().length) {
      this.addPlanPromoOption();
    }
    this.syncPlanPromotionValidators(mode);
  }

  setPlanCampaignInput(value: string): void {
    this.planCampaignInput.set(value ?? '');
  }

  addPlanPromoOption(): void {
    this.planPromoOptions.update((options) => [
      ...options,
      { key: this.nextPlanPromoKey(), id: null, precio: '', meses: '', precioInicial: '', mesesInicial: '' }
    ]);
  }

  removePlanPromoOption(key: number): void {
    this.planPromoOptions.update((options) => options.filter((option) => option.key !== key));
  }

  updatePlanPromoOption(key: number, field: 'precio' | 'meses', value: string): void {
    this.planPromoOptions.update((options) =>
      options.map((option) => (option.key === key ? { ...option, [field]: value ?? '' } : option))
    );
  }

  private nextPlanPromoKey(): number {
    this.planPromoKeySeq += 1;
    return this.planPromoKeySeq;
  }

  /** Opciones de precio promocional de un plan; si el backend aún no las envía, usa el par legado. */
  planPromoOptionsOf(plan: PlanResponse): { id: number | null; precio: number; meses: number }[] {
    if (plan.preciosPromocionales?.length) {
      return plan.preciosPromocionales.map((option: PlanPrecioPromocionalResponse) => ({
        id: option.id,
        precio: Number(option.precio),
        meses: Number(option.meses)
      }));
    }
    const precio = this.toOptionalPositiveNumber(plan.precioPromocional);
    const meses = this.toOptionalPositiveInteger(plan.mesesPromocionPrecio);
    return precio !== null && meses !== null ? [{ id: null, precio, meses }] : [];
  }

  private normalizePlanCampaignName(value: unknown): string {
    return String(value ?? '').trim().replace(/\s+/g, ' ').toUpperCase();
  }

  togglePlanSpeedPromotional(mode: PlanDialogMode, enabled: boolean): void {
    this.planSpeedPromotional.set(enabled);
    const form = this.getPlanForm(mode);
    if (!enabled) {
      form.get('velocidadPromocional')?.reset(null, { emitEvent: false });
      form.get('mesesPromocionVelocidad')?.reset(null, { emitEvent: false });
    }
    this.syncPlanPromotionValidators(mode);
  }

  openCreatePlanDialog(): void {
    if (!this.ensureCanMutate()) {
      return;
    }

    this.createPlanForm.reset({
      idProveedor: 0,
      precio: null,
      vigenciaDesde: '',
      vigenciaHasta: '',
      internetVelocidad: null,
      internetUnidad: 'MBPS',
      internetTecnologia: 'FTTH',
      televisionNombre: '',
      televisionCanales: null,
      telefonoMinutos: null,
      telefonoDescripcion: '',
      velocidadPromocional: null,
      mesesPromocionVelocidad: null,
      idZona: 0
    });
    this.activePlanOriginalName.set('');
    this.activePlanProviderName.set('');
    this.selectedPlanProviderId.set(0);
    this.selectedPlanAdditionals.set([]);
    this.selectedPlanType.set(null);
    this.selectedPlanServices.set([]);
    this.planPricePromotional.set(false);
    this.planPromoOptions.set([]);
    this.planCampaignInput.set('');
    this.planSpeedPromotional.set(false);
    this.syncPlanFormBehavior('create');
    // Rol acotado con un único proveedor: el plan nace siempre en ese proveedor.
    const lockedProviderId = this.lockedProviderId();
    if (lockedProviderId) {
      this.createPlanForm.controls.idProveedor.setValue(lockedProviderId);
      this.onCreatePlanProviderChanged();
    }
    this.createPlanDialogOpen.set(true);
    this.markPlanDraftBaseline('create');
    this.clearMessages();
  }

  closeCreatePlanDialog(): void {
    this.resetPlanDraft();
    this.createPlanDialogOpen.set(false);
    this.selectedPlanProviderId.set(0);
    this.selectedPlanAdditionals.set([]);
    this.selectedPlanType.set(null);
    this.selectedPlanServices.set([]);
    this.planPricePromotional.set(false);
    this.planPromoOptions.set([]);
    this.planCampaignInput.set('');
    this.planSpeedPromotional.set(false);
  }

  openEditPlanDialog(plan: PlanResponse): void {
    if (!this.ensureCanMutate()) {
      return;
    }

    this.activePlanId.set(plan.id);
    this.activePlanProviderName.set(plan.nombreProveedor ?? '');
    this.activePlanOriginalName.set(plan.nombre ?? '');
    this.selectedPlanProviderId.set(plan.idProveedor ?? 0);
    const planType = this.resolvePlanType(plan);
    this.editPlanForm.reset({
      precio: this.toOptionalPositiveNumber(plan.precio),
      vigenciaDesde: this.toDateInputValue(plan.vigenciaDesde),
      vigenciaHasta: this.toDateInputValue(plan.vigenciaHasta),
      internetVelocidad: this.getPlanInternetSpeed(plan),
      internetUnidad: this.getPlanInternetUnit(plan) ?? 'MBPS',
      internetTecnologia: this.isClaroProviderId(plan.idProveedor) ? 'HIBRIDA' : this.getPlanInternetTechnology(plan) ?? 'FTTH',
      televisionNombre: this.getPlanTelevisionName(plan) ?? '',
      televisionCanales: this.getPlanTelevisionChannels(plan),
      telefonoMinutos: this.getPlanPhoneMinutes(plan),
      telefonoDescripcion: this.getPlanPhoneDescription(plan) ?? '',
      velocidadPromocional: this.toOptionalPositiveInteger(plan.velocidadPromocional),
      mesesPromocionVelocidad: this.toOptionalPositiveInteger(plan.mesesPromocionVelocidad),
      idZona: plan.idZona ?? 0
    });
    this.refreshPlanPromotionalMonthControls();
    this.selectedPlanAdditionals.set(
      (plan.adicionales ?? []).map((adicional) => ({
        idAdicional: adicional.idAdicional,
        nombre: adicional.nombreAdicional ?? `Adicional ${adicional.idAdicional}`,
        cantidadIncluida: adicional.cantidadIncluida ?? 0,
        permiteCompraAdicional: adicional.permiteCompraAdicional ?? false,
        cantidadMaximaAdicional: adicional.cantidadMaximaAdicional ?? 0
      }))
    );
    this.selectedPlanType.set(planType);
    this.selectedPlanServices.set(this.resolvePlanServices(plan, planType));
    const promoOptions = this.planPromoOptionsOf(plan);
    this.planPromoOptions.set(promoOptions.map((option) => ({
      key: this.nextPlanPromoKey(),
      id: option.id ?? null,
      precio: option.precio.toFixed(2),
      meses: String(option.meses),
      precioInicial: option.precio.toFixed(2),
      mesesInicial: String(option.meses)
    })));
    this.planPricePromotional.set(promoOptions.length > 0);
    this.planCampaignInput.set(plan.nombreCampana ?? '');
    this.planSpeedPromotional.set(this.toOptionalPositiveInteger(plan.velocidadPromocional) !== null);
    this.syncPlanFormBehavior('edit');
    this.editPlanDialogOpen.set(true);
    this.markPlanDraftBaseline('edit');
    this.clearMessages();
  }

  closeEditPlanDialog(): void {
    this.resetPlanDraft();
    this.editPlanDialogOpen.set(false);
    this.activePlanId.set(null);
    this.activePlanProviderName.set('');
    this.activePlanOriginalName.set('');
    this.selectedPlanProviderId.set(0);
    this.selectedPlanAdditionals.set([]);
    this.selectedPlanType.set(null);
    this.selectedPlanServices.set([]);
    this.planPricePromotional.set(false);
    this.planPromoOptions.set([]);
    this.planCampaignInput.set('');
    this.planSpeedPromotional.set(false);
  }

  onCreatePlanProviderChanged(): void {
    this.selectedPlanProviderId.set(this.createPlanForm.controls.idProveedor.value);
    this.planCampaignInput.set('');
    this.createPlanForm.controls.idZona.setValue(0);
    this.selectedPlanAdditionals.set([]);
    this.syncPlanTechnology('create');
    this.syncPlanZoneControl('create');
  }

  addPlanAdditional(idAdicional: number): void {
    if (!idAdicional) {
      return;
    }

    if (this.selectedPlanAdditionals().some((adicional) => adicional.idAdicional === idAdicional)) {
      this.errorMessage.set('Este adicional ya fue agregado al plan.');
      return;
    }

    const adicional = this.availablePlanAdditionals().find((item) => item.id === idAdicional);
    if (!adicional) {
      this.errorMessage.set('Selecciona un adicional disponible para el proveedor.');
      return;
    }

    this.selectedPlanAdditionals.update((items) => [
      ...items,
      {
        idAdicional,
        nombre: adicional.nombre ?? `Adicional ${idAdicional}`,
        cantidadIncluida: 1,
        permiteCompraAdicional: true,
        cantidadMaximaAdicional: 0
      }
    ]);
    this.clearMessages();
  }

  removePlanAdditional(idAdicional: number): void {
    this.selectedPlanAdditionals.update((items) => items.filter((item) => item.idAdicional !== idAdicional));
  }

  updatePlanAdditionalQuantity(idAdicional: number, field: 'cantidadIncluida' | 'cantidadMaximaAdicional', value: string): void {
    const numericValue = Math.max(0, Number(value) || 0);
    this.selectedPlanAdditionals.update((items) =>
      items.map((item) => (item.idAdicional === idAdicional ? { ...item, [field]: numericValue } : item))
    );
  }

  updatePlanAdditionalPurchase(idAdicional: number, checked: boolean): void {
    this.selectedPlanAdditionals.update((items) =>
      items.map((item) => (item.idAdicional === idAdicional ? { ...item, permiteCompraAdicional: checked } : item))
    );
  }

  async submitPlan(): Promise<void> {
    if (!this.validatePlanForm('create')) {
      return;
    }

    await this.saveAction(() => this.leadService.registrarPlan(this.buildPlanRequest()), 'Plan registrado.', async () => {
      await this.refreshPlansData();
      this.closeCreatePlanDialog();
    });
  }

  async updatePlan(): Promise<void> {
    const idPlan = this.activePlanId();
    if (!idPlan || !this.validatePlanForm('edit')) {
      return;
    }

    await this.saveAction(() => this.leadService.actualizarPlan(idPlan, this.buildPlanUpdateRequest()), 'Plan actualizado.', async () => {
      await this.refreshPlansData();
      this.closeEditPlanDialog();
    });
  }

  async deactivatePlan(idPlan: number): Promise<void> {
    await this.saveAction(() => this.leadService.desactivarPlan(idPlan), 'Plan desactivado.', () => this.refreshPlansData());
  }

  async loadProviderServices(): Promise<void> {
    if (this.providerServicesForm.invalid) {
      this.errorMessage.set('Indica un proveedor para consultar servicios.');
      return;
    }

    this.clearMessages();
    try {
      const servicios = await firstValueFrom(
        this.leadService.listarServiciosProveedor(this.providerServicesForm.controls.idProveedor.value)
      );
      this.serviciosProveedor.set(servicios);
      this.successMessage.set('Servicios del proveedor cargados.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron cargar los servicios del proveedor.'));
    }
  }

  openPromotionDialog(): void {
    if (!this.ensureCanMutate()) return;
    this.resetPromotionForm();
    this.promotionDialogOpen.set(true);
  }

  closePromotionDialog(): void {
    this.promotionDialogOpen.set(false);
    this.editingPromotionId.set(null);
    this.resetPromotionForm();
  }

  async submitPromotion(): Promise<void> {
    if (this.promotionForm.invalid) {
      this.errorMessage.set('Completa los datos de la promocion.');
      return;
    }

    const editId = this.editingPromotionId();
    if (editId) {
      await this.saveAction(
        () => this.leadService.editarPromocion(editId, this.buildPromotionRequest()),
        'Promocion actualizada.',
        async () => {
          this.closePromotionDialog();
          await this.refreshPromotions();
        }
      );
    } else {
      await this.saveAction(
        () => this.leadService.registrarPromocion(this.buildPromotionRequest()),
        'Promocion registrada.',
        async () => {
          this.closePromotionDialog();
          await this.refreshPromotions();
        }
      );
    }
  }

  startPromotionEdit(promo: PromocionComercialResponse): void {
    this.editingPromotionId.set(promo.id);

    const scopes: PromotionScope[] = [];
    if (promo.idProveedor) scopes.push('proveedor');
    if (promo.idsZonas?.length) scopes.push('zona');
    if (promo.idsPlanes?.length) scopes.push('planes');

    this.promotionForm.patchValue({
      reglaComercial: promo.reglaComercial ?? '',
      etapa: promo.etapa ?? 'PREVENTA',
      scopes,
      idProveedor: promo.idProveedor ?? 0,
      idsZonas: promo.idsZonas ?? [],
      idsPlanes: promo.idsPlanes ?? []
    });
    this.selectedPromotionProviderId.set(promo.idProveedor ?? 0);
    this.promotionCashbackPeriodos.set(promo.cashbackPeriodos ?? []);
    this.promotionDialogOpen.set(true);
  }

  cancelPromotionEdit(): void {
    this.closePromotionDialog();
  }

  addCashbackPeriodo(): void {
    const periodos = this.promotionCashbackPeriodos();
    const max = this.maxCashbackPeriodo();
    let nextPeriodo = periodos.length ? Math.max(...periodos.map((p) => p.numeroPeriodo)) + 1 : 1;
    if (max !== null && nextPeriodo > max) nextPeriodo = max;
    this.promotionCashbackPeriodos.set([...periodos, { numeroPeriodo: nextPeriodo, monto: 0 }]);
  }

  removeCashbackPeriodo(index: number): void {
    this.promotionCashbackPeriodos.update((periodos) => periodos.filter((_, i) => i !== index));
  }

  updateCashbackPeriodo(index: number, field: 'numeroPeriodo' | 'monto', value: number): void {
    this.promotionCashbackPeriodos.update((periodos) =>
      periodos.map((p, i) => (i === index ? { ...p, [field]: value } : p))
    );
  }

  private resetPromotionForm(): void {
    const lockedProviderId = this.lockedProviderId();
    this.promotionForm.reset({
      reglaComercial: '',
      etapa: 'PREVENTA',
      scopes: lockedProviderId ? ['proveedor'] : [],
      idProveedor: lockedProviderId,
      idsZonas: [],
      idsPlanes: []
    });
    this.selectedPromotionProviderId.set(lockedProviderId);
    this.promotionCashbackPeriodos.set([]);
  }

  /**
   * Fija el proveedor del usuario acotado en filtros y formularios. El backend rechaza cualquier
   * otro proveedor; esto solo evita que la UI ofrezca opciones que no puede usar.
   */
  private applyProviderLock(): void {
    const lockedProviderId = this.lockedProviderId();
    const control = this.promotionForm.controls.idProveedor;
    const filterControl = this.promotionFiltersForm.controls.idProveedor;
    if (!lockedProviderId) {
      control.enable({ emitEvent: false });
      filterControl.enable({ emitEvent: false });
      return;
    }
    this.selectedPlanCatalogProviderId.set(lockedProviderId);
    filterControl.setValue(lockedProviderId, { emitEvent: false });
    filterControl.disable({ emitEvent: false });
    this.selectedFilterProviderId.set(lockedProviderId);
    control.disable({ emitEvent: false });
  }

  hasPromotionScope(scope: PromotionScope): boolean {
    return this.promotionForm.controls.scopes.value.includes(scope);
  }

  onPromotionScopesChanged(scopes: PromotionScope[]): void {
    let selectedScopes = scopes ?? [];
    // Rol acotado: la promoción siempre lleva su proveedor (el backend exige idProveedor).
    if (this.isProviderScoped() && !selectedScopes.includes('proveedor')) {
      selectedScopes = ['proveedor', ...selectedScopes];
      this.promotionForm.controls.scopes.setValue(selectedScopes);
    }
    if (!selectedScopes.includes('proveedor')) {
      this.promotionForm.patchValue({ idProveedor: 0 });
      this.selectedPromotionProviderId.set(0);
    }
    if (!selectedScopes.includes('zona')) {
      this.promotionForm.patchValue({ idsZonas: [] });
    }
    if (!selectedScopes.includes('planes')) {
      this.promotionForm.patchValue({ idsPlanes: [] });
    }
    this.syncPromotionPlansWithProvider();
  }

  onPromotionProviderChanged(): void {
    this.selectedPromotionProviderId.set(this.promotionForm.controls.idProveedor.value);
    this.syncPromotionPlansWithProvider();
    this.clampCashbackPeriodos();
  }

  private clampCashbackPeriodos(): void {
    const max = this.maxCashbackPeriodo();
    if (max === null) return;
    this.promotionCashbackPeriodos.update((periodos) =>
      periodos
        .map((p) => (p.numeroPeriodo > max ? { ...p, numeroPeriodo: max } : p))
        .filter((p, i, arr) => arr.findIndex((x) => x.numeroPeriodo === p.numeroPeriodo) === i)
    );
  }

  onFilterProviderChanged(): void {
    const idProveedor = this.promotionFiltersForm.controls.idProveedor.value;
    this.selectedFilterProviderId.set(idProveedor ?? 0);
    this.promotionFiltersForm.patchValue({ idZona: 0 });
  }

  async filterPromotions(): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      return;
    }

    const raw = this.promotionFiltersForm.getRawValue();
    this.clearMessages();
    try {
      const promociones = await firstValueFrom(
        this.leadService.listarPromociones({
          idProveedor: raw.idProveedor || undefined,
          idZona: raw.idZona || undefined,
          idPlan: raw.idPlan || undefined,
          etapa: raw.etapa || undefined
        })
      );
      this.promociones.set(promociones);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron filtrar promociones.'));
    }
  }

  async deactivatePromotion(idPromocion: number): Promise<void> {
    await this.saveAction(() => this.leadService.desactivarPromocion(idPromocion), 'Promocion desactivada.', () =>
      this.refreshPromotions()
    );
  }

  async submitDigitalPlatform(): Promise<void> {
    if (this.digitalPlatformForm.invalid) {
      this.errorMessage.set('Indica el nombre de la plataforma digital.');
      return;
    }

    await this.saveAction(
      () => this.leadService.registrarPlataformaDigital(this.digitalPlatformForm.getRawValue()),
      'Plataforma digital registrada.',
      async () => {
        this.digitalPlatformForm.reset({ nombre: '' });
        await this.refreshDigitalPlatforms();
      }
    );
  }

  async submitPlatformPackage(): Promise<void> {
    if (this.platformPackageForm.invalid) {
      this.errorMessage.set('Completa plataforma, nombre, meses y usuarios del paquete.');
      return;
    }

    await this.saveAction(
      () => this.leadService.registrarPaquetePlataforma(this.buildPlatformPackageRequest()),
      'Paquete registrado.',
      async () => {
        const idPlataforma = this.platformPackageForm.controls.idPlataforma.value;
        this.platformPackageForm.patchValue({
          nombre: '',
          cantidadMeses: 1,
          cantidadUsuarios: 1,
          consumeCreditos: false,
          cantidadCreditosConsumidos: 0,
          precioVenta: 0
        });
        await this.selectDigitalPlatform(idPlataforma);
      }
    );
  }

  async submitPlatformCredential(): Promise<void> {
    if (this.platformCredentialForm.invalid) {
      this.errorMessage.set('Completa paquete, usuario, password y fecha de creacion.');
      return;
    }

    await this.saveAction(
      () => this.leadService.registrarCredencialPlataforma(this.buildPlatformCredentialRequest()),
      'Credencial registrada.',
      async () => {
        const idPaquete = this.platformCredentialForm.controls.idPaquete.value;
        this.platformCredentialForm.patchValue({
          usuario: '',
          password: '',
          fechaCreacion: this.currentDateInputValue(),
          observacion: ''
        });
        await this.selectCredentialPackage(idPaquete);
      }
    );
  }

  async selectDigitalPlatform(idPlataforma: number | null): Promise<void> {
    const nextId = idPlataforma ?? 0;
    this.selectedDigitalPlatformId.set(nextId);
    this.platformPackageForm.patchValue({ idPlataforma: nextId });
    this.paquetesPlataforma.set([]);
    this.credencialesPlataforma.set([]);
    this.selectedCredentialPackageId.set(0);
    this.platformCredentialForm.patchValue({ idPaquete: 0 });
    if (!nextId) {
      return;
    }
    await this.refreshDigitalPackages(nextId);
  }

  async selectCredentialPackage(idPaquete: number | null): Promise<void> {
    const nextId = idPaquete ?? 0;
    this.selectedCredentialPackageId.set(nextId);
    this.platformCredentialForm.patchValue({ idPaquete: nextId });
    this.credencialesPlataforma.set([]);
    if (!nextId) {
      return;
    }
    await this.refreshDigitalCredentials(nextId);
  }

  async setShowHistoricalCredentials(value: boolean): Promise<void> {
    if (this.mostrarCredencialesHistoricas() === value) {
      return;
    }
    this.mostrarCredencialesHistoricas.set(value);
    const idPaquete = this.selectedCredentialPackageId();
    if (idPaquete) {
      await this.refreshDigitalCredentials(idPaquete);
    }
  }

  async openCreateZone(): Promise<void> {
    if (!this.ensureCanMutate()) {
      return;
    }

    this.clearMessages();
    this.zoneDialogMode.set('create');
    this.activeZoneId.set(null);
    this.zoneForm.reset({ nombre: '', idProveedor: null, esGeografica: false });
    this.zoneRules.set([]);
    this.resetZoneRuleForm();
    this.zoneDialogOpen.set(true);
    void this.ensureDepartamentosLoaded();
  }

  async openEditZone(zona: ZonaResponse): Promise<void> {
    if (!this.ensureCanMutate()) {
      return;
    }

    this.clearMessages();
    this.zoneDialogMode.set('edit');
    this.activeZoneId.set(zona.id);
    this.zoneForm.reset({ nombre: zona.nombre ?? '', idProveedor: zona.idProveedor ?? null, esGeografica: !!zona.esGeografica });
    this.zoneRules.set((zona.reglas ?? []).map((regla) => ({ ...regla, label: this.zoneRuleLabel(regla) })));
    this.zoneDialogOpen.set(true);
    this.resetZoneRuleForm();
    void this.ensureDepartamentosLoaded();
  }

  closeZoneDialog(): void {
    this.zoneDialogOpen.set(false);
    this.activeZoneId.set(null);
  }

  setZoneCriterion(criterion: CriterioZona): void {
    this.selectedZoneCriterion.set(criterion);
  }

  async onZoneLevelChanged(): Promise<void> {
    this.resetZoneRuleForm(this.zoneRuleForm.controls.nivelGeografico.value);
    await this.ensureDepartamentosLoaded();
  }

  async onZoneDepartmentChanged(): Promise<void> {
    const idDepartamento = this.zoneRuleForm.controls.idDepartamento.value;
    this.zoneRuleForm.patchValue({ idProvincia: 0, geoId: 0 });
    this.distritos.set([]);
    if (this.zoneRuleForm.controls.nivelGeografico.value === 'DEPARTAMENTO') {
      this.zoneRuleForm.patchValue({ geoId: idDepartamento });
      return;
    }
    await this.loadProvincias(idDepartamento);
  }

  async onZoneProvinceChanged(): Promise<void> {
    const idProvincia = this.zoneRuleForm.controls.idProvincia.value;
    this.zoneRuleForm.patchValue({ geoId: 0 });
    if (this.zoneRuleForm.controls.nivelGeografico.value === 'PROVINCIA') {
      this.zoneRuleForm.patchValue({ geoId: idProvincia });
      return;
    }
    await this.loadDistritos(idProvincia);
  }

  addZoneRule(): void {
    const raw = this.zoneRuleForm.getRawValue();
    const nivelGeografico = raw.nivelGeografico;
    const geoId = raw.geoId;

    if (!geoId) {
      this.errorMessage.set('Selecciona una ubicacion para la regla.');
      return;
    }

    const criterio = this.selectedZoneCriterion();
    const exists = this.zoneRules().some(
      (rule) => rule.nivelGeografico === nivelGeografico && rule.geoId === geoId && rule.criterio === criterio
    );
    if (exists) {
      this.errorMessage.set('Esta regla ya fue agregada.');
      return;
    }

    const rule = { nivelGeografico, geoId, criterio };
    this.zoneRules.update((rules) => [...rules, { ...rule, label: this.zoneRuleLabel(rule) }]);
    this.clearMessages();
  }

  removeZoneRule(index: number): void {
    this.zoneRules.update((rules) => rules.filter((_, ruleIndex) => ruleIndex !== index));
  }

  async saveZone(): Promise<void> {
    if (this.zoneForm.invalid || !this.zoneRules().length) {
      this.errorMessage.set('Indica el nombre de la zona y agrega al menos una regla.');
      return;
    }

    const idZona = this.activeZoneId();
    if (this.zoneDialogMode() === 'edit' && idZona) {
      await this.saveAction(() => this.leadService.actualizarZona(idZona, this.buildZoneRequest()), 'Zona actualizada.', async () => {
        await this.refreshZones();
        this.closeZoneDialog();
      });
      return;
    }

    await this.saveAction(() => this.leadService.registrarZona(this.buildZoneRequest()), 'Zona registrada.', async () => {
      await this.refreshZones();
      this.closeZoneDialog();
    });
  }

  async toggleZone(idZona: number): Promise<void> {
    await this.saveAction(() => this.leadService.alternarZona(idZona), 'Estado de zona actualizado.', () => this.refreshZones());
  }

  private async refreshProviders(): Promise<void> {
    this.proveedores.set(await firstValueFrom(this.leadService.listarProveedores()));
  }

  private async refreshAccounts(): Promise<void> {
    const [cuentas, cuentasActivas] = await Promise.all([
      firstValueFrom(this.leadService.listarCuentas()),
      firstValueFrom(this.leadService.listarCuentasActivas())
    ]);
    this.cuentas.set(cuentas);
    this.cuentasActivas.set(cuentasActivas);
  }

  private async refreshCampaigns(): Promise<void> {
    const activeFilter = this.mostrarCampanasInactivas() ? undefined : true;
    this.campanas.set(await firstValueFrom(this.leadService.listarCampanas(activeFilter)));
  }

  private async refreshPlansData(): Promise<void> {
    const [adicionales, planes, campanas] = await Promise.all([
      this.loadAdditionalsByProviders(this.proveedores()),
      firstValueFrom(this.leadService.listarPlanes()),
      firstValueFrom(this.leadService.listarPlanCampanas())
    ]);
    this.adicionales.set(adicionales);
    this.planes.set(planes);
    this.planCampanas.set(campanas);
  }

  private async loadAdditionalsByProviders(proveedores: ProveedorResponse[]): Promise<AdicionalResponse[]> {
    const proveedoresActivos = proveedores.filter((proveedor) => proveedor.activo === true);
    if (!proveedoresActivos.length) {
      return [];
    }

    const adicionalesPorProveedor = await Promise.all(
      proveedoresActivos.map((proveedor) => firstValueFrom(this.leadService.listarAdicionales(proveedor.id)))
    );
    const adicionales = adicionalesPorProveedor.flat();
    return [...new Map(adicionales.map((adicional) => [adicional.id, adicional])).values()];
  }

  private async loadDigitalPlatforms(): Promise<void> {
    if (this.plataformasDigitales().length) {
      return;
    }

    try {
      await this.refreshDigitalPlatforms();
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron cargar las plataformas digitales.'));
    }
  }

  private async loadList<T>(label: string, loader: () => Promise<T[]>): Promise<void> {
    try {
      const value = await loader();
      if (label === 'cuentas') this.cuentas.set(value as CuentaPublicitariaResponse[]);
      if (label === 'cuentas activas') this.cuentasActivas.set(value as CuentaPublicitariaResponse[]);
      if (label === 'campanas') this.campanas.set(value as CampanaResponse[]);
      if (label === 'adicionales') this.adicionales.set(value as AdicionalResponse[]);
      if (label === 'planes') this.planes.set(value as PlanResponse[]);
      if (label === 'campañas de plan') this.planCampanas.set(value as PlanCampanaResponse[]);
      if (label === 'promociones') this.promociones.set(value as PromocionComercialResponse[]);
      if (label === 'zonas') this.zonas.set(value as ZonaResponse[]);
    } catch {
      throw label;
    }
  }

  private async refreshPromotions(): Promise<void> {
    this.promociones.set(await firstValueFrom(this.leadService.listarPromociones({})));
  }

  private async refreshDigitalPlatforms(): Promise<void> {
    const plataformas = await firstValueFrom(this.leadService.listarPlataformasDigitales());
    this.plataformasDigitales.set(plataformas);
    const selectedId = this.selectedDigitalPlatformId() || plataformas.find((plataforma) => plataforma.activo !== false)?.id || 0;
    if (selectedId) {
      await this.selectDigitalPlatform(selectedId);
    }
  }

  private async refreshDigitalPackages(idPlataforma: number): Promise<void> {
    const paquetes = await firstValueFrom(this.leadService.listarPaquetesPlataforma(idPlataforma));
    this.paquetesPlataforma.set(paquetes);
    const selectedId = this.selectedCredentialPackageId() || paquetes[0]?.id || 0;
    if (selectedId) {
      await this.selectCredentialPackage(selectedId);
    }
  }

  private async refreshDigitalCredentials(idPaquete: number): Promise<void> {
    this.credencialesPlataforma.set(
      await firstValueFrom(
        this.leadService.listarCredencialesPlataformaDisponibles(idPaquete, this.mostrarCredencialesHistoricas())
      )
    );
  }

  private async refreshZones(): Promise<void> {
    this.zonas.set(await firstValueFrom(this.leadService.listarZonas()));
  }

  private async ensureDepartamentosLoaded(): Promise<void> {
    if (this.departamentos().length) {
      return;
    }

    this.isLoadingUbigeo.set(true);
    try {
      const departamentos = await firstValueFrom(this.leadService.listarDepartamentos());
      departamentos.forEach((departamento) => this.cacheUbigeoLabel('DEPARTAMENTO', departamento));
      this.departamentos.set(departamentos);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cargar ubigeo.'));
    } finally {
      this.isLoadingUbigeo.set(false);
    }
  }

  private async loadProvincias(idDepartamento: number): Promise<void> {
    if (!idDepartamento) {
      this.provincias.set([]);
      return;
    }

    const provincias = await firstValueFrom(this.leadService.listarProvincias(idDepartamento));
    provincias.forEach((provincia) => this.cacheUbigeoLabel('PROVINCIA', provincia));
    this.provincias.set(provincias);
  }

  private async loadDistritos(idProvincia: number): Promise<void> {
    if (!idProvincia) {
      this.distritos.set([]);
      return;
    }

    const distritos = await firstValueFrom(this.leadService.listarDistritos(idProvincia));
    distritos.forEach((distrito) => this.cacheUbigeoLabel('DISTRITO', distrito));
    this.distritos.set(distritos);
  }

  private async ensureUbigeoDirectoryLoaded(): Promise<void> {
    if (this.ubigeoDirectoryLoaded) {
      return;
    }

    this.isLoadingUbigeo.set(true);
    try {
      await this.ensureDepartamentosLoaded();
      for (const departamento of this.departamentos()) {
        const provincias = await firstValueFrom(this.leadService.listarProvincias(departamento.id));
        provincias.forEach((provincia) => this.cacheUbigeoLabel('PROVINCIA', provincia));
        for (const provincia of provincias) {
          const distritos = await firstValueFrom(this.leadService.listarDistritos(provincia.id));
          distritos.forEach((distrito) => this.cacheUbigeoLabel('DISTRITO', distrito));
        }
      }
      this.ubigeoDirectoryLoaded = true;
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron resolver los nombres de ubigeo.'));
    } finally {
      this.isLoadingUbigeo.set(false);
    }
  }

  private cacheUbigeoLabel(level: NivelGeografico, item: UbigeoItem): void {
    this.ubigeoLabels.set(`${level}:${item.id}`, item.nombre);
  }

  private resetZoneRuleForm(level: NivelGeografico = 'DEPARTAMENTO'): void {
    this.zoneRuleForm.reset({ nivelGeografico: level, idDepartamento: 0, idProvincia: 0, geoId: 0 });
    this.provincias.set([]);
    this.distritos.set([]);
  }

  private zoneRuleLabel(rule: Pick<ZonaReglaResponse, 'nivelGeografico' | 'geoId'>): string {
    if ('geoNombre' in rule && typeof rule.geoNombre === 'string' && rule.geoNombre.trim()) {
      return rule.geoNombre;
    }
    return this.ubigeoLabels.get(`${rule.nivelGeografico}:${rule.geoId}`) ?? `${rule.nivelGeografico} #${rule.geoId}`;
  }

  private toOptionalText(value: unknown): string | null {
    return typeof value === 'string' && value.trim() ? value.trim() : null;
  }

  private toOptionalPositiveNumber(value: unknown): number | null {
    if (value === null || value === undefined || value === '') {
      return null;
    }

    const numericValue = Number(value);
    return Number.isFinite(numericValue) && numericValue > 0 ? numericValue : null;
  }

  private toOptionalPositiveInteger(value: unknown): number | null {
    const numericValue = this.toOptionalPositiveNumber(value);
    if (numericValue === null || !Number.isInteger(numericValue)) {
      return null;
    }

    return numericValue;
  }

  private toOptionalNonNegativeInteger(value: unknown): number | null {
    if (value === null || value === undefined || value === '') {
      return null;
    }

    const numericValue = Number(value);
    if (!Number.isInteger(numericValue) || numericValue < 0) {
      return null;
    }

    return numericValue;
  }

  private toOptionalNonNegativeNumber(value: unknown): number | null {
    if (value === null || value === undefined || value === '') {
      return null;
    }

    const numericValue = Number(value);
    return Number.isFinite(numericValue) && numericValue >= 0 ? numericValue : null;
  }

  private currentDateInputValue(): string {
    const now = new Date();
    const offsetMs = now.getTimezoneOffset() * 60_000;
    return new Date(now.getTime() - offsetMs).toISOString().slice(0, 10);
  }

  private buildPlanRequest(): Record<string, unknown> {
    const raw = this.createPlanForm.getRawValue();

    return this.cleanObject({
      idProveedor: raw.idProveedor,
      ...this.buildPlanCampaignPayload(raw.idProveedor),
      precio: this.toOptionalPositiveNumber(raw.precio),
      preciosPromocionales: this.buildPlanPromoOptionsPayload(),
      vigenciaDesde: raw.vigenciaDesde || null,
      vigenciaHasta: raw.vigenciaHasta || null,
      internet: this.selectedPlanServices().includes('internet') && this.toOptionalPositiveInteger(raw.internetVelocidad)
        ? {
            velocidad: this.toOptionalPositiveInteger(raw.internetVelocidad),
            unidad: raw.internetUnidad,
            tecnologia: this.isClaroProviderId(raw.idProveedor) ? 'HIBRIDA' : raw.internetTecnologia
          }
        : null,
      television: this.selectedPlanServices().includes('television') && raw.televisionNombre
        ? {
            nombre: raw.televisionNombre,
            cantidadCanales: this.toOptionalNonNegativeInteger(raw.televisionCanales) ?? 0
          }
        : null,
      telefono: this.selectedPlanServices().includes('telefono') && raw.telefonoDescripcion
        ? {
            minutos: this.toOptionalNonNegativeInteger(raw.telefonoMinutos) ?? 0,
            descripcion: raw.telefonoDescripcion
          }
        : null,
      velocidadPromocional: this.planSpeedPromotional() ? this.toOptionalPositiveInteger(raw.velocidadPromocional) : null,
      mesesPromocionVelocidad: this.planSpeedPromotional() ? this.toOptionalPositiveInteger(raw.mesesPromocionVelocidad) : null,
      idZona: raw.idZona || null,
      adicionales: this.selectedPlanAdditionals().length
        ? this.selectedPlanAdditionals().map((adicional) => ({
            idAdicional: adicional.idAdicional,
            cantidadIncluida: adicional.cantidadIncluida,
            permiteCompraAdicional: adicional.permiteCompraAdicional,
            cantidadMaximaAdicional: adicional.cantidadMaximaAdicional || null
          }))
        : null
    });
  }

  private buildPlanUpdateRequest(): Record<string, unknown> {
    const raw = this.editPlanForm.getRawValue();

    return this.cleanObject({
      ...this.buildPlanCampaignPayload(this.selectedPlanProviderId()),
      precio: this.toOptionalPositiveNumber(raw.precio),
      preciosPromocionales: this.buildPlanPromoOptionsPayload(),
      vigenciaDesde: raw.vigenciaDesde || null,
      vigenciaHasta: raw.vigenciaHasta || null,
      internet: this.selectedPlanServices().includes('internet') && this.toOptionalPositiveInteger(raw.internetVelocidad)
        ? {
            velocidad: this.toOptionalPositiveInteger(raw.internetVelocidad),
            unidad: raw.internetUnidad,
            tecnologia: this.isClaroProviderId(this.selectedPlanProviderId()) ? 'HIBRIDA' : raw.internetTecnologia
          }
        : null,
      television: this.selectedPlanServices().includes('television') && raw.televisionNombre
        ? {
            nombre: raw.televisionNombre,
            cantidadCanales: this.toOptionalNonNegativeInteger(raw.televisionCanales) ?? 0
          }
        : null,
      telefono: this.selectedPlanServices().includes('telefono') && raw.telefonoDescripcion
        ? {
            minutos: this.toOptionalNonNegativeInteger(raw.telefonoMinutos) ?? 0,
            descripcion: raw.telefonoDescripcion
          }
        : null,
      velocidadPromocional: this.planSpeedPromotional() ? this.toOptionalPositiveInteger(raw.velocidadPromocional) : null,
      mesesPromocionVelocidad: this.planSpeedPromotional() ? this.toOptionalPositiveInteger(raw.mesesPromocionVelocidad) : null,
      idZona: raw.idZona || null,
      adicionales: this.selectedPlanAdditionals().length
        ? this.selectedPlanAdditionals().map((adicional) => ({
            idAdicional: adicional.idAdicional,
            cantidadIncluida: adicional.cantidadIncluida,
            permiteCompraAdicional: adicional.permiteCompraAdicional,
            cantidadMaximaAdicional: adicional.cantidadMaximaAdicional || null
          }))
        : null
    });
  }

  private buildPromotionRequest(): Record<string, unknown> {
    const raw = this.promotionForm.getRawValue();
    const scopes = raw.scopes;
    const cashback = this.promotionCashbackPeriodos().filter((p) => p.numeroPeriodo > 0 && p.monto > 0);
    return {
      reglaComercial: raw.reglaComercial,
      etapa: raw.etapa,
      idProveedor: scopes.includes('proveedor') ? raw.idProveedor || null : null,
      idsZonas: scopes.includes('zona') && raw.idsZonas.length ? raw.idsZonas : null,
      idsPlanes: scopes.includes('planes') && raw.idsPlanes.length ? raw.idsPlanes : null,
      cashbackPeriodos: cashback.length ? cashback : null
    };
  }

  private buildPlatformPackageRequest(): Record<string, unknown> {
    const raw = this.platformPackageForm.getRawValue();
    return this.cleanObject({
      idPlataforma: raw.idPlataforma,
      nombre: raw.nombre,
      cantidadMeses: raw.cantidadMeses,
      cantidadUsuarios: raw.cantidadUsuarios,
      consumeCreditos: raw.consumeCreditos,
      cantidadCreditosConsumidos: raw.consumeCreditos ? raw.cantidadCreditosConsumidos : 0,
      precioVenta: this.toOptionalNonNegativeNumber(raw.precioVenta) ?? 0
    });
  }

  private buildPlatformCredentialRequest(): Record<string, unknown> {
    const raw = this.platformCredentialForm.getRawValue();
    return this.cleanObject({
      idPaquete: raw.idPaquete,
      usuario: raw.usuario,
      password: raw.password,
      fechaCreacion: raw.fechaCreacion,
      observacion: this.toOptionalText(raw.observacion)
    });
  }

  private buildZoneRequest(): Record<string, unknown> {
    const raw = this.zoneForm.getRawValue();
    return {
      nombre: raw.nombre,
      idProveedor: raw.idProveedor,
      esGeografica: raw.esGeografica,
      reglas: this.zoneRules().map((rule) => ({
        nivelGeografico: rule.nivelGeografico,
        geoId: rule.geoId,
        criterio: rule.criterio
      }))
    };
  }

  /** Campaña existente por id; texto nuevo crea la campaña; vacío o "Regular" = sin campaña. */
  private buildPlanCampaignPayload(idProveedor: number | null | undefined): Record<string, unknown> {
    const nombre = this.normalizePlanCampaignName(this.planCampaignInput());
    if (!nombre || nombre === 'REGULAR') {
      return { idPlanCampana: null, nombreCampanaNueva: null };
    }
    const existente = this.planCampanas().find(
      (campana) => campana.idProveedor === idProveedor && this.normalizePlanCampaignName(campana.nombre) === nombre
    );
    return existente
      ? { idPlanCampana: existente.id, nombreCampanaNueva: null }
      : { idPlanCampana: null, nombreCampanaNueva: nombre };
  }

  private buildPlanPromoOptionsPayload(): { id: number | null; precio: number; meses: number }[] {
    if (!this.planPricePromotional()) {
      return [];
    }
    return this.planPromoOptions().map((option) => ({
      id: option.id,
      precio: this.toOptionalPositiveNumber(option.precio) ?? 0,
      meses: this.toOptionalPositiveInteger(option.meses) ?? 0
    }));
  }

  private cleanObject<T extends Record<string, unknown>>(value: T): T {
    return Object.fromEntries(Object.entries(value).filter(([, entryValue]) => entryValue !== undefined)) as T;
  }

  private syncPromotionPlansWithProvider(): void {
    const raw = this.promotionForm.getRawValue();
    if (!raw.scopes.includes('proveedor') || !raw.idProveedor || !raw.scopes.includes('planes') || !raw.idsPlanes.length) {
      return;
    }

    const allowedPlanIds = new Set(this.availablePromotionPlans().map((plan) => plan.id));
    const selectedPlanIds = raw.idsPlanes.filter((idPlan) => allowedPlanIds.has(idPlan));
    if (selectedPlanIds.length !== raw.idsPlanes.length) {
      this.promotionForm.patchValue({ idsPlanes: selectedPlanIds });
    }
  }

  private getPlanInternetSpeed(plan: PlanResponse): number | null {
    return this.toOptionalPositiveInteger(plan.internetVelocidad ?? plan.internet?.velocidad);
  }

  private getPlanInternetUnit(plan: PlanResponse): string | null {
    return plan.internetUnidad ?? plan.internet?.unidad ?? null;
  }

  private getPlanInternetTechnology(plan: PlanResponse): string | null {
    return plan.internetTecnologia ?? plan.internet?.tecnologia ?? null;
  }

  private getPlanTelevisionName(plan: PlanResponse): string | null {
    return this.toOptionalText(plan.televisionNombre) ?? this.toOptionalText(plan.television?.nombre);
  }

  private getPlanTelevisionChannels(plan: PlanResponse): number | null {
    return this.toOptionalPositiveInteger(plan.televisionCanales ?? plan.television?.cantidadCanales);
  }

  private getPlanPhoneMinutes(plan: PlanResponse): number | null {
    return this.toOptionalPositiveInteger(plan.telefonoMinutos ?? plan.telefono?.minutos);
  }

  private getPlanPhoneDescription(plan: PlanResponse): string | null {
    return this.toOptionalText(plan.telefonoDescripcion) ?? this.toOptionalText(plan.telefono?.descripcion);
  }

  private buildPromotionPlanLabel(plan: PlanResponse): string {
    const details = [
      this.getPlanInternetSpeed(plan) ? `${this.getPlanInternetSpeed(plan)} ${this.getPlanInternetUnit(plan) ?? 'MBPS'}` : null,
      plan.precioPromocional ? `Promo S/ ${plan.precioPromocional}` : plan.precio ? `S/ ${plan.precio}` : null
    ].filter(Boolean);

    return details.length ? `${plan.nombre} - ${details.join(' - ')}` : String(plan.nombre);
  }

  private toDateInputValue(value: string | undefined): string {
    return value ? value.slice(0, 10) : '';
  }

  private comparePlanCatalogItems(left: PlanResponse, right: PlanResponse, sort: PlanCatalogSort): number {
    switch (sort) {
      case 'price_asc':
        return (left.precio ?? Number.MAX_SAFE_INTEGER) - (right.precio ?? Number.MAX_SAFE_INTEGER) || this.compareText(left.nombre, right.nombre);
      case 'price_desc':
        return (right.precio ?? Number.MIN_SAFE_INTEGER) - (left.precio ?? Number.MIN_SAFE_INTEGER) || this.compareText(left.nombre, right.nombre);
      case 'name_asc':
        return this.compareText(left.nombre, right.nombre);
      case 'name_desc':
        return this.compareText(right.nombre, left.nombre);
      case 'provider_name':
      default:
        return (
          this.compareText(left.nombreProveedor, right.nombreProveedor) ||
          this.compareText(left.nombre, right.nombre) ||
          (left.precio ?? 0) - (right.precio ?? 0)
        );
    }
  }

  private matchesPlanCatalogComposition(plan: PlanResponse, composition: PlanCatalogComposition): boolean {
    if (composition === 'ALL') {
      return true;
    }

    return this.resolvePlanCatalogComposition(plan) === composition;
  }

  private resolvePlanCatalogComposition(plan: PlanResponse): PlanCatalogComposition {
    const hasInternet = this.getPlanInternetSpeed(plan) !== null;
    const hasTelevision = this.getPlanTelevisionName(plan) !== null || this.getPlanTelevisionChannels(plan) !== null;
    const hasTelefono = this.getPlanPhoneDescription(plan) !== null || this.getPlanPhoneMinutes(plan) !== null;

    if (hasInternet && hasTelevision && hasTelefono) {
      return 'TRIPLE_PACK';
    }
    if (hasInternet && hasTelevision) {
      return 'INTERNET_TV';
    }
    if (hasInternet && hasTelefono) {
      return 'INTERNET_TELEFONIA';
    }
    if (hasTelevision && hasTelefono) {
      return 'TV_TELEFONIA';
    }
    if (hasInternet) {
      return 'SOLO_INTERNET';
    }
    if (hasTelevision) {
      return 'SOLO_TV';
    }
    if (hasTelefono) {
      return 'SOLO_TELEFONIA';
    }
    return 'ALL';
  }

  private resolvePlanCatalogCompositionLabel(composition: PlanCatalogComposition): string {
    switch (composition) {
      case 'SOLO_INTERNET':
        return 'Solo Internet';
      case 'INTERNET_TV':
        return 'Internet + TV';
      case 'INTERNET_TELEFONIA':
        return 'Internet + Telefonia';
      case 'TRIPLE_PACK':
        return 'Triple pack';
      case 'SOLO_TV':
        return 'Solo TV';
      case 'SOLO_TELEFONIA':
        return 'Solo Telefonia';
      case 'TV_TELEFONIA':
        return 'TV + Telefonia';
      case 'ALL':
      default:
        return 'Sin servicios';
    }
  }

  private compareText(left: unknown, right: unknown): number {
    return String(left ?? '').localeCompare(String(right ?? ''), 'es', { sensitivity: 'base' });
  }

  private parseIntegerInput(value: string): number | null {
    if (!/^\d+$/.test(value)) {
      return null;
    }

    const parsed = Number(value);
    return Number.isSafeInteger(parsed) ? parsed : null;
  }

  private parseDecimalInput(value: string): number | null {
    const normalized = value.replace(',', '.');
    if (!/^\d+(?:\.\d+)?$/.test(normalized)) {
      return null;
    }

    const parsed = Number(normalized);
    return Number.isFinite(parsed) ? parsed : null;
  }

  private async saveAction<T>(
    action: () => import('rxjs').Observable<T>,
    successMessage: string,
    afterSuccess?: () => Promise<void>
  ): Promise<T | null> {
    if (!this.ensureCanMutate()) {
      return null;
    }

    this.isSaving.set(true);
    this.clearMessages();
    try {
      const result = await firstValueFrom(action());
      if (afterSuccess) {
        await afterSuccess();
      }
      if (successMessage) {
        this.successMessage.set(successMessage);
      }
      return result;
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo completar la operacion.'));
    } finally {
      this.isSaving.set(false);
    }
    return null;
  }

  private clearMessages(): void {
    this.successMessage.set(null);
    this.errorMessage.set(null);
  }

  private ensureCanMutate(): boolean {
    if (this.canMutateOperationalData()) {
      return true;
    }

    this.errorMessage.set('Marca tu asistencia para continuar.');
    return false;
  }

  private getErrorMessage(error: unknown, fallback: string): string {
    if (typeof error === 'object' && error !== null && 'error' in error) {
      const responseError = (error as { error?: { message?: string; error?: string } }).error;
      return responseError?.message ?? responseError?.error ?? fallback;
    }

    return fallback;
  }
}
