import { ChangeDetectionStrategy, Component, OnInit, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { ButtonModule } from 'primeng/button';
import { CardModule } from 'primeng/card';
import { DialogModule } from 'primeng/dialog';
import { MessageModule } from 'primeng/message';
import { SelectButtonModule } from 'primeng/selectbutton';
import { TooltipModule } from 'primeng/tooltip';
import { PageHeaderComponent } from '../../../../shared/components/page-header/page-header.component';
import { MetricsPeriodo, PeriodSelectorComponent } from '../../../../shared/components/period-selector/period-selector.component';
import { SectionHeaderComponent } from '../../../../shared/components/section-header/section-header.component';
import { CurrentUserTeamScopeService } from '../../../../core/services/current-user-team-scope.service';
import { OperationalGateService } from '../../../../core/services/operational-gate.service';
import { SessionService } from '../../../../core/services/session.service';
import { etiquetaEquipoOperativo, esEquipoOperativo } from '../../../../shared/utils/equipos-operativos';
import { MetricsRango, resolveMetricsRange } from '../../../../shared/utils/metrics-period';
import { GestionCampoTipi } from '../../services/admin-gestion-campana.service';
import { AfluenciaHoraPanelComponent } from '../afluencia-hora-panel/afluencia-hora-panel.component';
import { GestionCampanaPanelComponent } from '../../components/gestion-campana-panel/gestion-campana-panel.component';
import { ResumenDiarioPanelComponent } from '../resumen-diario-panel/resumen-diario-panel.component';
import { VentaSeguimientoPanelComponent } from '../venta-seguimiento-panel/venta-seguimiento-panel.component';
import { AdvisorManagementSummaryPanelComponent } from '../advisor-management-summary-panel/advisor-management-summary-panel.component';
import { DashboardVentaService, ProveedorRef } from '../../services/dashboard-venta.service';
import { TeamMetricGaugesComponent } from '../../components/team-metric-gauges/team-metric-gauges.component';
import { DashboardGaugeCard, resolveGaugeColors } from '../../models/dashboard-gauge.model';
import {
  AdminDailyMetricsService,
  GestionModoMetricas,
  LeadsDiariosMetricasEquipo
} from '../../services/admin-daily-metrics.service';
import { AdminEquipoService } from '../../services/admin-equipo.service';

const SIN_EQUIPO = 'Sin equipo';
type PreventaDashboardView = 'resumen' | 'seguimiento' | 'rendimiento' | 'asesores' | 'campanas' | 'afluencia';

interface DashboardMetricRow {
  idEquipo: number | null;
  equipo: string;
  registros: number; // A
  leadsUnicos: number; // B
  repetidos: number; // C
  porcentaje: number; // E
  leadsRepetidos: number; // D
  tipificados: number; // F
  bloque1: number;
  bloque2: number;
  bloque3: number; // G
  ventaCerrada: number; // H
  cartera: number; // solo GESTIONADOS
  gestionados: number; // solo GESTIONADOS
}

/** DASHBOARD del ADMIN: métricas del día de "Leads del día" desglosadas por equipo. */
@Component({
  selector: 'app-dashboard-preventa-stage',
  imports: [
    FormsModule,
    ButtonModule,
    CardModule,
    DialogModule,
    MessageModule,
    SelectButtonModule,
    TooltipModule,
    PageHeaderComponent,
    PeriodSelectorComponent,
    SectionHeaderComponent,
    AfluenciaHoraPanelComponent,
    AdvisorManagementSummaryPanelComponent,
    GestionCampanaPanelComponent,
    ResumenDiarioPanelComponent,
    VentaSeguimientoPanelComponent,
    TeamMetricGaugesComponent
  ],
  templateUrl: './dashboard-preventa-stage.component.html',
  styleUrl: './dashboard-preventa-stage.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class DashboardPreventaStageComponent implements OnInit {
  private readonly metricsService = inject(AdminDailyMetricsService);
  private readonly equipoService = inject(AdminEquipoService);
  private readonly dashboardVentaService = inject(DashboardVentaService);
  private readonly teamScope = inject(CurrentUserTeamScopeService);
  private readonly operationalGateService = inject(OperationalGateService);
  private readonly sessionService = inject(SessionService);
  private readonly operationalGate = this.operationalGateService.createGate('dashboard-preventa-stage');

  protected readonly periodo = signal<MetricsPeriodo>('dia');
  /** Inicio del rango elegido en el segmento "Hoy" (`YYYY-MM-DD`). `null` = hoy. */
  protected readonly dia = signal<string | null>(null);
  /** Fin del rango. `null` o igual a `dia` = día suelto. */
  protected readonly hasta = signal<string | null>(null);
  protected readonly campo = signal<GestionCampoTipi>('ULTIMA');
  protected readonly modo = signal<GestionModoMetricas>('INGRESADOS');
  protected readonly isLoading = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly canDisplayOperationalData = this.operationalGate.canDisplayOperationalData;
  protected readonly canMutateOperationalData = this.operationalGate.canMutateOperationalData;
  protected readonly operationalGateMessage = this.operationalGate.blockedMessage;
  protected readonly activeView = signal<PreventaDashboardView>('resumen');
  protected readonly viewPickerOpen = signal(false);
  protected readonly mobileFiltersOpen = signal(false);
  private readonly raw = signal<LeadsDiariosMetricasEquipo[]>([]);
  private readonly equipos = signal<Array<{ id: number; nombre: string; color?: string | null; activo: boolean }>>([]);
  private readonly equipoNombreById = signal<Map<number, string>>(new Map());
  private readonly equipoColorById = signal<Map<number, string>>(new Map());
  protected readonly selectedEquipoId = signal<number | null>(null);
  protected readonly selectedEquipoIdCampanas = signal<number | null>(null);
  // Seguimiento (VENTA) tiene su propio estado de filtros: por defecto TODO (sin scope), a diferencia del
  // Resumen que fuerza un equipo. Equipo = equipo del lead; Proveedor = proveedor del plan.
  protected readonly selectedEquipoIdVenta = signal<number | null>(null);
  protected readonly selectedProveedorId = signal<number | null>(null);
  private readonly proveedores = signal<ProveedorRef[]>([]);
  protected readonly isTeamScopedDashboard = signal(false);
  private readonly lockedEquipoId = signal<number | null>(null);
  private readonly viewReady = signal(false);
  private loadedAfterGate = false;
  private lastLoadedTeamId: number | null = null;
  private loadRequestId = 0;

  /** "Todos" conserva la comparación lado a lado entre equipos, que es el valor de este bloque. */
  protected readonly equipoOptions = computed(() => [
    { label: 'Todos', value: null as number | null },
    ...this.equipos()
      .filter((equipo) => equipo.activo !== false)
      .filter((equipo) => esEquipoOperativo(equipo.nombre))
      .map((equipo) => ({ label: etiquetaEquipoOperativo(equipo.nombre), value: equipo.id }))
      .sort((left, right) => left.label.localeCompare(right.label))
  ]);
  protected readonly showEquipoSelector = computed(() => !this.isTeamScopedDashboard());
  protected readonly isAdminDashboard = computed(() => this.sessionService.getPrimaryRole() === 'ADMINISTRADOR');
  protected readonly equipoOptionsCampanas = computed(() =>
    this.isAdminDashboard() ? this.equipoOptions().filter((opcion) => opcion.value !== null) : this.equipoOptions()
  );

  protected readonly campoOptions: Array<{ label: string; value: GestionCampoTipi }> = [
    { label: 'Mayor', value: 'MAYOR' },
    { label: 'Primera', value: 'PRIMERA' },
    { label: 'Última', value: 'ULTIMA' }
  ];

  protected readonly modoOptions: Array<{ label: string; value: GestionModoMetricas }> = [
    { label: 'Ingresados', value: 'INGRESADOS' },
    { label: 'Gestionados', value: 'GESTIONADOS' }
  ];
  protected readonly dashboardViewOptions: Array<{ label: string; value: PreventaDashboardView }> = [
    { label: 'Resumen', value: 'resumen' },
    { label: 'Seguimiento', value: 'seguimiento' },
    { label: 'Rendimiento', value: 'rendimiento' },
    { label: 'Asesores', value: 'asesores' },
    { label: 'Campañas', value: 'campanas' },
    { label: 'Afluencia', value: 'afluencia' }
  ];
  protected readonly activeViewLabel = computed(
    () => this.dashboardViewOptions.find((option) => option.value === this.activeView())?.label ?? 'Resumen'
  );
  protected readonly viewPickerDialogStyle = {
    width: '100%',
    maxWidth: '100%',
    margin: '0'
  };
  protected readonly mobileFilterDialogStyle = {
    width: '100%',
    maxWidth: '100%',
    margin: '0'
  };
  protected readonly mobileFilterCount = computed(() => {
    let count = 1; // Período siempre está disponible.
    if (this.showEquipoSelector()) {
      count += 1;
    }
    if (this.activeView() === 'seguimiento') {
      if (this.showProveedorSelector()) {
        count += 1;
      }
    } else {
      count += 1; // Modo.
      if (this.activeView() !== 'afluencia') {
        count += 1; // Tipificación.
      }
    }
    return count;
  });
  protected readonly mobileFilterSummary = computed(() => {
    const now = new Date();
    const todayIso = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
    const periodLabel = this.periodo() === 'semana'
      ? 'Semanal'
      : this.periodo() === 'mes'
        ? 'Mensual'
        : !this.dia() || this.dia() === todayIso
          ? 'Hoy'
          : 'Día seleccionado';

    if (this.activeView() === 'seguimiento') {
      const equipo = this.equipoOptions().find((option) => option.value === this.selectedEquipoIdVenta())?.label ?? 'Todos';
      const proveedor = this.proveedorOptions().find((option) => option.value === this.selectedProveedorId())?.label;
      return [equipo, proveedor, periodLabel].filter(Boolean).join(' · ');
    }

    const equipoOptions = this.activeView() === 'resumen' ? this.equipoOptionsResumen() : this.equipoOptions();
    const equipoId = this.activeView() === 'campanas' && this.isAdminDashboard()
      ? this.selectedEquipoIdCampanas()
      : this.selectedEquipoId();
    const equipo = equipoOptions.find((option) => option.value === equipoId)?.label ?? 'Equipo actual';
    const parts = [equipo];
    if (this.activeView() !== 'afluencia') {
      parts.push(this.modo() === 'GESTIONADOS' ? 'Gestionados' : 'Ingresados');
    }
    if (this.activeView() !== 'afluencia') {
      parts.push(this.campo() === 'PRIMERA' ? 'Primera' : this.campo() === 'MAYOR' ? 'Mayor' : 'Última');
    }
    parts.push(periodLabel);
    return parts.join(' · ');
  });

  /** Opciones del filtro de proveedor (Seguimiento). Se oculta si el catálogo no está disponible. */
  protected readonly proveedorOptions = computed(() => [
    { label: 'Todos', value: null as number | null },
    ...this.proveedores()
      .map((proveedor) => ({ label: proveedor.nombre, value: proveedor.id }))
      .sort((left, right) => left.label.localeCompare(right.label))
  ]);
  protected readonly showProveedorSelector = computed(() => this.proveedores().length > 0);

  /** Equipo efectivo del Seguimiento: los roles con dashboard acotado quedan fijados a su equipo. */
  protected readonly equipoVenta = computed(() =>
    this.isTeamScopedDashboard() ? this.lockedEquipoId() : this.selectedEquipoIdVenta()
  );

  /**
   * El RESUMEN es un poster por equipo: no admite "Todos". Se muestran solo los equipos, y al entrar
   * a la vista se elige el primero si el ADMIN venía en "Todos".
   */
  protected readonly equipoOptionsResumen = computed(() =>
    this.equipoOptions().filter((opcion) => opcion.value !== null)
  );

  protected readonly rows = computed<DashboardMetricRow[]>(() => {
    const nombres = this.equipoNombreById();
    const selectedEquipoId = this.selectedEquipoId();
    if (this.isTeamScopedDashboard() && selectedEquipoId === null) {
      return [];
    }
    return this.raw()
      .filter((metrica) => selectedEquipoId === null || metrica.idEquipo === selectedEquipoId)
      .map((metrica) => this.toRow(metrica, nombres))
      .sort((left, right) => {
        if (left.equipo === SIN_EQUIPO) return 1;
        if (right.equipo === SIN_EQUIPO) return -1;
        return left.equipo.localeCompare(right.equipo);
      });
  });

  protected readonly total = computed<DashboardMetricRow | null>(() => {
    const rows = this.rows();
    if (!rows.length) {
      return null;
    }
    const acc = rows.reduce(
      (sum, row) => ({
        registros: sum.registros + row.registros,
        leadsUnicos: sum.leadsUnicos + row.leadsUnicos,
        repetidos: sum.repetidos + row.repetidos,
        leadsRepetidos: sum.leadsRepetidos + row.leadsRepetidos,
        tipificados: sum.tipificados + row.tipificados,
        bloque1: sum.bloque1 + row.bloque1,
        bloque2: sum.bloque2 + row.bloque2,
        bloque3: sum.bloque3 + row.bloque3,
        ventaCerrada: sum.ventaCerrada + row.ventaCerrada,
        cartera: sum.cartera + row.cartera,
        gestionados: sum.gestionados + row.gestionados
      }),
      {
        registros: 0, leadsUnicos: 0, repetidos: 0, leadsRepetidos: 0, tipificados: 0,
        bloque1: 0, bloque2: 0, bloque3: 0, ventaCerrada: 0, cartera: 0, gestionados: 0
      }
    );
    return {
      idEquipo: null,
      equipo: 'Total',
      ...acc,
      porcentaje: acc.registros > 0 ? (acc.leadsUnicos / acc.registros) * 100 : 0
    };
  });

  protected readonly gaugeCards = computed<DashboardGaugeCard[]>(() => {
    const rows = this.rows();
    const colorById = this.equipoColorById();
    const cards = rows.map((row) => this.toCard(row, row.idEquipo != null ? colorById.get(row.idEquipo) : null, false));
    const total = this.total();
    if (total && rows.length > 1) {
      cards.push(this.toCard(total, null, true));
    }
    return cards;
  });

  constructor() {
    // El RESUMEN es por equipo (no admite "Todos"): en cuanto la vista está activa y hay equipos,
    // se elige el primero si el ADMIN venía sin equipo. Reactivo, así cubre el default de entrada.
    effect(() => {
      if (this.activeView() !== 'resumen' || this.isTeamScopedDashboard() || this.selectedEquipoId() !== null) {
        return;
      }
      const primerEquipo = this.equipoOptionsResumen()[0]?.value ?? null;
      if (primerEquipo !== null) {
        untracked(() => this.selectedEquipoId.set(primerEquipo));
      }
    });

    effect(() => {
      if (!this.viewReady()) {
        return;
      }
      if (!this.canDisplayOperationalData()) {
        this.loadedAfterGate = false;
        this.clearOperationalData();
        return;
      }
      if (this.loadedAfterGate) {
        return;
      }
      this.loadedAfterGate = true;
      void this.load();
    });

    effect(() => {
      if (!this.viewReady() || !this.isTeamScopedDashboard() || !this.canDisplayOperationalData()) {
        return;
      }
      const activeTeamId = this.teamScope.activeId();
      if (activeTeamId === null || activeTeamId === this.lastLoadedTeamId) {
        return;
      }
      this.lastLoadedTeamId = activeTeamId;
      untracked(() => {
        this.raw.set([]);
        this.lockedEquipoId.set(null);
        this.selectedEquipoId.set(null);
        void this.load();
      });
    });
  }

  async ngOnInit(): Promise<void> {
    this.isTeamScopedDashboard.set(this.teamScope.isDashboardTeamScoped());
    if (this.isTeamScopedDashboard()) {
      await this.teamScope.load();
      this.lastLoadedTeamId = this.teamScope.activeId();
    }
    this.viewReady.set(true);
    void this.cargarProveedores();
  }

  /** Catálogo de proveedores para el filtro de Seguimiento. Si el rol no lo puede leer, se omite el filtro. */
  private async cargarProveedores(): Promise<void> {
    try {
      this.proveedores.set(await firstValueFrom(this.dashboardVentaService.obtenerProveedores()));
    } catch {
      this.proveedores.set([]);
    }
  }

  protected async onPeriodoChange(value: MetricsPeriodo): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      this.clearOperationalData();
      return;
    }
    if (this.periodo() === value) {
      return;
    }
    this.periodo.set(value);
    // Salir de "día" descarta el rango: al volver, el segmento arranca de nuevo en "Hoy".
    if (value !== 'dia') {
      this.dia.set(null);
      this.hasta.set(null);
    }
    await this.load();
  }

  protected async onRangoChange(rango: MetricsRango): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      this.clearOperationalData();
      return;
    }
    if (this.dia() === rango.desde && this.hasta() === rango.hasta && this.periodo() === 'dia') {
      return;
    }
    this.dia.set(rango.desde);
    this.hasta.set(rango.hasta);
    this.periodo.set('dia');
    await this.load();
  }

  protected async onCampoChange(value: GestionCampoTipi | null): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      this.clearOperationalData();
      return;
    }
    if (!value || this.campo() === value) {
      return;
    }
    this.campo.set(value);
    await this.load();
  }

  protected async onModoChange(value: GestionModoMetricas | null): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      this.clearOperationalData();
      return;
    }
    if (!value || this.modo() === value) {
      return;
    }
    this.modo.set(value);
    await this.load();
  }

  /** El equipo solo filtra las tarjetas ya cargadas: no vuelve a pegar al backend. */
  protected onEquipoChange(value: number | null): void {
    if (!this.canDisplayOperationalData()) {
      this.clearOperationalData();
      return;
    }
    if (this.isTeamScopedDashboard()) {
      this.selectedEquipoId.set(this.lockedEquipoId());
      return;
    }
    this.selectedEquipoId.set(value ?? null);
  }

  protected onCampanasEquipoChange(value: number | null): void {
    if (this.isAdminDashboard()) {
      this.selectedEquipoIdCampanas.set(value ?? null);
      return;
    }
    this.onEquipoChange(value);
  }

  protected onViewChange(value: PreventaDashboardView | null): void {
    if (value) {
      this.activeView.set(value);
    }
  }

  protected openViewPicker(): void {
    if (this.canDisplayOperationalData()) {
      this.viewPickerOpen.set(true);
    }
  }

  protected onViewPickerVisibilityChange(visible: boolean): void {
    this.viewPickerOpen.set(visible);
  }

  protected selectViewFromPicker(value: PreventaDashboardView): void {
    this.onViewChange(value);
    this.viewPickerOpen.set(false);
  }

  protected openMobileFilters(): void {
    if (this.canDisplayOperationalData()) {
      this.mobileFiltersOpen.set(true);
    }
  }

  protected onMobileFiltersVisibilityChange(visible: boolean): void {
    this.mobileFiltersOpen.set(visible);
  }

  /** Equipo del Seguimiento (VENTA): filtra el reporte por el equipo del lead. No aplica a roles acotados. */
  protected onEquipoVentaChange(value: number | null): void {
    if (this.isTeamScopedDashboard()) {
      return;
    }
    this.selectedEquipoIdVenta.set(value ?? null);
  }

  /** Proveedor del Seguimiento (VENTA): filtra por el proveedor del plan del lead. */
  protected onProveedorChange(value: number | null): void {
    this.selectedProveedorId.set(value ?? null);
  }

  protected async load(): Promise<void> {
    if (!this.canDisplayOperationalData()) {
      this.clearOperationalData();
      return;
    }
    this.loadedAfterGate = true;
    this.isLoading.set(true);
    this.errorMessage.set('');
    const requestId = ++this.loadRequestId;
    const requestedTeamId = this.isTeamScopedDashboard() ? this.teamScope.activeId() : null;
    try {
      const rango = resolveMetricsRange(this.periodo(), this.dia(), this.hasta());
      const [metricas, equipos] = await Promise.all([
        firstValueFrom(
          this.metricsService.obtenerPorEquipo(rango.desde, rango.hasta, this.campo(), this.modo())
        ),
        firstValueFrom(this.shouldUseVisibleTeamsCatalog() ? this.equipoService.listarMisEquipos() : this.equipoService.listarEquipos())
      ]);
      if (!this.isCurrentLoad(requestId, requestedTeamId)) {
        return;
      }
      this.equipos.set(equipos);
      this.equipoNombreById.set(new Map(equipos.map((equipo) => [equipo.id, etiquetaEquipoOperativo(equipo.nombre)])));
      this.equipoColorById.set(
        new Map(equipos.filter((equipo) => equipo.color).map((equipo) => [equipo.id, equipo.color as string]))
      );
      if (this.isTeamScopedDashboard()) {
        const equipoId = this.resolveLockedEquipoId(equipos);
        this.lockedEquipoId.set(equipoId);
        this.selectedEquipoId.set(equipoId);
      }
      this.raw.set(metricas);
    } catch {
      if (!this.isCurrentLoad(requestId, requestedTeamId)) {
        return;
      }
      this.errorMessage.set('No se pudieron cargar las métricas del día.');
      this.raw.set([]);
    } finally {
      if (requestId === this.loadRequestId) {
        this.isLoading.set(false);
      }
    }
  }

  private clearOperationalData(): void {
    this.raw.set([]);
    this.equipos.set([]);
    this.equipoNombreById.set(new Map());
    this.equipoColorById.set(new Map());
    this.errorMessage.set('');
    this.isLoading.set(false);
  }

  private shouldUseVisibleTeamsCatalog(): boolean {
    return this.isTeamScopedDashboard() || this.sessionService.getPrimaryRole() === 'COMMUNITY';
  }

  private resolveLockedEquipoId(equipos: Array<{ id: number; nombre: string; activo: boolean }>): number | null {
    const activeTeamId = this.teamScope.activeId();
    if (activeTeamId !== null && equipos.some((equipo) => equipo.id === activeTeamId && equipo.activo !== false)) {
      return activeTeamId;
    }

    const locked = this.lockedEquipoId();
    if (locked !== null && equipos.some((equipo) => equipo.id === locked)) {
      return locked;
    }

    return equipos.find((equipo) => equipo.activo !== false && esEquipoOperativo(equipo.nombre))?.id ?? equipos[0]?.id ?? null;
  }

  private isCurrentLoad(requestId: number, requestedTeamId: number | null): boolean {
    return requestId === this.loadRequestId
      && (!this.isTeamScopedDashboard() || requestedTeamId === this.teamScope.activeId());
  }

  private toRow(metrica: LeadsDiariosMetricasEquipo, nombres: Map<number, string>): DashboardMetricRow {
    const equipo =
      metrica.idEquipo == null ? SIN_EQUIPO : nombres.get(metrica.idEquipo) ?? `Equipo ${metrica.idEquipo}`;
    return {
      idEquipo: metrica.idEquipo,
      equipo,
      registros: metrica.registros,
      leadsUnicos: metrica.leadsUnicos,
      repetidos: Math.max(0, metrica.registros - metrica.leadsUnicos),
      porcentaje: metrica.registros > 0 ? (metrica.leadsUnicos / metrica.registros) * 100 : 0,
      leadsRepetidos: metrica.leadsRepetidos,
      tipificados: metrica.leadsTipificados,
      bloque1: metrica.bloqueOrden1,
      bloque2: metrica.bloqueOrden2,
      bloque3: metrica.bloqueOrden3,
      ventaCerrada: metrica.leadsVentaCerrada,
      cartera: metrica.cartera ?? 0,
      gestionados: metrica.gestionados ?? 0
    };
  }

  private toCard(row: DashboardMetricRow, color: string | null | undefined, isTotal: boolean): DashboardGaugeCard {
    const colors = resolveGaugeColors(isTotal ? null : color);
    return {
      key: isTotal ? 'total' : row.idEquipo == null ? 'sin-equipo' : String(row.idEquipo),
      equipo: row.equipo,
      registros: row.registros,
      leadsUnicos: row.leadsUnicos,
      repetidos: row.repetidos,
      leadsRepetidos: row.leadsRepetidos,
      tipificados: row.tipificados,
      bloque1: row.bloque1,
      bloque2: row.bloque2,
      bloque3: row.bloque3,
      ventaCerrada: row.ventaCerrada,
      // Calidad de la base siempre mide la ingesta: no depende del modo.
      pctValidos: row.porcentaje,
      ...this.resolverIndicadores(row),
      from: colors.from,
      to: colors.to,
      isTotal
    };
  }

  /**
   * Gestión y conversión cambian de cohorte según el modo:
   *  - INGRESADOS: sobre los leads que entraron en el período.
   *  - GESTIONADOS: gestión sobre la cartera del período, y conversión sobre lo efectivamente
   *    gestionado (mide efectividad, no cobertura).
   */
  private resolverIndicadores(row: DashboardMetricRow): Pick<
    DashboardGaugeCard,
    'pctGestion' | 'gestionNumerador' | 'gestionDenominador' | 'pctConversion' | 'conversionDenominador' | 'conversionDenominadorLabel'
  > {
    const esGestionados = this.modo() === 'GESTIONADOS';
    const gestionNumerador = esGestionados ? row.gestionados : row.tipificados;
    const gestionDenominador = esGestionados ? row.cartera : row.leadsUnicos;
    const conversionDenominador = esGestionados ? row.gestionados : row.leadsUnicos;
    return {
      gestionNumerador,
      gestionDenominador,
      pctGestion: gestionDenominador > 0 ? (gestionNumerador / gestionDenominador) * 100 : 0,
      conversionDenominador,
      conversionDenominadorLabel: esGestionados ? 'gestionados' : 'únicos',
      pctConversion: conversionDenominador > 0 ? (row.ventaCerrada / conversionDenominador) * 100 : 0
    };
  }

}
