import { Injectable, computed, inject, signal } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import {
  CampanaGastoRegistroResponse,
  CampanaGastoResponse,
  CampanaGastoResumenMensualResponse,
  CampanaGastoResumenPeriodoResponse,
  CampanaResponse,
  CommunityLeadService,
  CuentaPublicitariaResponse,
  ProveedorResponse,
  RecargaCuentaPublicitariaResponse
} from '../community/services/community-lead.service';
import {
  FinanceRow,
  SnapshotFinanceRow,
  financeCurrentDateValue,
  financeCurrentMonthValue,
  financeMonthMonth,
  financeMonthYear,
  formatFinanceOperationalDate,
  formatFinanceOperationalTime,
  formatFinanceMoney,
  toFinanceRow,
  toSnapshotFinanceRows,
  toFinanceLocalDateTimeValue
} from '../../shared/utils/campaign-finance.utils';
import { MetricsPeriodo } from '../../shared/components/period-selector/period-selector.component';
import { MetricsRango, resolveMetricsRange } from '../../shared/utils/metrics-period';

@Injectable()
export class FinanceWorkspaceFacade {
  private readonly formBuilder = inject(FormBuilder);
  private readonly leadService = inject(CommunityLeadService);

  readonly isLoading = signal(false);
  readonly isLoadingSnapshots = signal(false);
  readonly isSaving = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  readonly providers = signal<ProveedorResponse[]>([]);
  readonly selectedProviderId = signal<number | null>(null);
  readonly campaigns = signal<CampanaResponse[]>([]);
  readonly period = signal<MetricsPeriodo>('dia');
  readonly day = signal(financeCurrentDateValue());
  readonly until = signal<string | null>(null);
  readonly periodSummary = signal<CampanaGastoResumenPeriodoResponse | null>(null);
  readonly monthlySummary = signal<CampanaGastoResumenMensualResponse | null>(null);
  readonly periodRechargeTotal = signal<number | null>(null);
  readonly monthlyRechargeTotal = signal<number | null>(null);
  readonly snapshots = signal<CampanaGastoResponse[]>([]);
  readonly selectedCampaign = signal<FinanceRow | null>(null);
  readonly snapshotsVisible = signal(false);
  readonly dialogVisible = signal(false);
  readonly editingId = signal<number | null>(null);

  readonly rechargeDialogVisible = signal(false);
  readonly rechargeDrawerVisible = signal(false);
  readonly isLoadingRecharges = signal(false);
  readonly isSavingRecharge = signal(false);
  readonly editingRechargeId = signal<number | null>(null);
  readonly recharges = signal<RecargaCuentaPublicitariaResponse[]>([]);
  readonly accounts = signal<CuentaPublicitariaResponse[]>([]);
  readonly rechargePeriod = signal<MetricsPeriodo>('dia');
  readonly rechargeDay = signal(financeCurrentDateValue());
  readonly rechargeUntil = signal<string | null>(null);
  readonly rechargeProviderId = signal<number | null>(null);
  readonly rechargeAccountId = signal<number | null>(null);

  readonly activeAccounts = computed(() => {
    const providerId = this.selectedProviderId();
    return this.accounts()
      .filter(a => a.activo !== false)
      .filter(a => providerId === null || a.idProveedor === providerId)
      .sort((a, b) => String(a.nombreCuenta ?? '').localeCompare(String(b.nombreCuenta ?? '')));
  });

  // ── Drawer "Ver gastos": registros tal como se cargaron, para revisar cierres del día ──
  readonly expenseDrawerVisible = signal(false);
  readonly isLoadingExpenses = signal(false);
  readonly expenses = signal<CampanaGastoRegistroResponse[]>([]);
  readonly expensePeriod = signal<MetricsPeriodo>('dia');
  readonly expenseDay = signal(financeCurrentDateValue());
  readonly expenseUntil = signal<string | null>(null);
  readonly expenseProviderId = signal<number | null>(null);
  readonly expenseCampaignId = signal<number | null>(null);

  readonly expenseRange = computed(() =>
    resolveMetricsRange('dia', this.expenseDay(), this.expenseUntil()) as Required<MetricsRango>
  );
  readonly expenseRangeLabel = computed(() => {
    const range = this.expenseRange();
    const fmt = (v: string) => { const [y, m, d] = v.split('-'); return `${d}/${m}/${y}`; };
    return range.desde === range.hasta ? fmt(range.desde) : `${fmt(range.desde)} – ${fmt(range.hasta)}`;
  });
  /** Campañas activas del proveedor más las que tienen gastos en el periodo (aunque ya estén inactivas). */
  readonly expenseCampaignOptions = computed(() => {
    const providerId = this.expenseProviderId();
    const byId = new Map<number, string>();
    this.campaigns()
      .filter((c) => c.activo !== false)
      .filter((c) => providerId === null || c.idProveedor === providerId)
      .forEach((c) => byId.set(c.id, String(c.nombre ?? '')));
    this.expenses().forEach((e) => byId.set(e.idCampana, e.nombreCampana));
    return [
      { label: 'Todas', value: null },
      ...Array.from(byId.entries())
        .sort((a, b) => a[1].localeCompare(b[1]))
        .map(([value, label]) => ({ label, value }))
    ];
  });
  readonly filteredExpenses = computed(() => {
    const campaignId = this.expenseCampaignId();
    return campaignId === null ? this.expenses() : this.expenses().filter((e) => e.idCampana === campaignId);
  });
  /** Solo el cierre (último registro) de cada campaña y día: es lo que cuenta para Finanzas. */
  readonly expenseClosures = computed(() => this.filteredExpenses().filter((e) => e.cierreDelDia));
  /** Registros de cada campaña y día, del primero al último, para el histórico de un cierre. */
  readonly expenseDayRecords = computed(() => {
    const byKey = new Map<string, CampanaGastoRegistroResponse[]>();
    for (const e of this.expenses()) {
      const key = this.expenseKey(e);
      byKey.set(key, [...(byKey.get(key) ?? []), e]);
    }
    byKey.forEach((rows) => rows.sort((a, b) => a.reportedAt.localeCompare(b.reportedAt) || a.id - b.id));
    return byKey;
  });
  readonly expandedExpenseKey = signal<string | null>(null);
  /** Cierres por día, para el encabezado que separa los días en el drawer de gastos. */
  readonly expenseClosuresPerDay = computed(() => {
    const byDay = new Map<string, number>();
    for (const e of this.expenseClosures()) {
      const day = e.reportedAt.slice(0, 10);
      byDay.set(day, (byDay.get(day) ?? 0) + 1);
    }
    return byDay;
  });

  readonly rechargeProviderOptions = computed(() => [
    { label: 'Todos', value: null },
    ...this.providers()
      .filter(p => p.activo !== false)
      .sort((a, b) => String(a.nombre ?? '').localeCompare(String(b.nombre ?? '')))
      .map(p => ({ label: String(p.nombre ?? 'Sin nombre'), value: p.id }))
  ]);

  readonly rechargeAccountOptions = computed(() => {
    const providerId = this.rechargeProviderId();
    return [
      { label: 'Todas', value: null },
      ...this.accounts()
        .filter(a => a.activo !== false)
        .filter(a => providerId === null || a.idProveedor === providerId)
        .sort((a, b) => String(a.nombreCuenta ?? '').localeCompare(String(b.nombreCuenta ?? '')))
        .map(a => ({ label: String(a.nombreCuenta ?? ''), value: a.id }))
    ];
  });

  readonly filteredRecharges = computed(() => {
    const accountId = this.rechargeAccountId();
    if (accountId === null) return this.recharges();
    return this.recharges().filter(r => r.idCuentaPublicitaria === accountId);
  });

  readonly rechargeForm = this.formBuilder.group({
    idCuentaPublicitaria: [0, [Validators.required, Validators.min(1)]],
    monto: ['', [Validators.required, Validators.pattern(/^\d+(?:[,.]\d+)?$/)]],
    fecha: [new Date(), [Validators.required]],
    observacion: ['']
  });

  readonly expenseForm = this.formBuilder.group({
    idCampana: [0, [Validators.required, Validators.min(1)]],
    leadsReportados: ['', [Validators.required, Validators.pattern(/^\d+$/)]],
    costoTotal: ['', [Validators.required, Validators.pattern(/^\d+(?:[,.]\d+)?$/)]],
    reportedAt: [new Date(), [Validators.required]]
  });

  readonly providerOptions = computed(() => [
    { label: 'Todos', value: null },
    ...this.providers()
      .filter((provider) => provider.activo !== false)
      .sort((a, b) => String(a.nombre ?? '').localeCompare(String(b.nombre ?? '')))
      .map((provider) => ({ label: String(provider.nombre ?? 'Sin nombre'), value: provider.id }))
  ]);

  readonly periodRange = computed(() =>
    resolveMetricsRange('dia', this.day(), this.until()) as Required<MetricsRango>
  );
  readonly historyRowsAreDailyClosures = computed(() => {
    const range = this.periodRange();
    return range.desde !== range.hasta;
  });

  readonly rechargeRange = computed(() =>
    resolveMetricsRange('dia', this.rechargeDay(), this.rechargeUntil()) as Required<MetricsRango>
  );
  readonly rechargeIsRange = computed(() => {
    const range = this.rechargeRange();
    return range.desde !== range.hasta;
  });
  readonly rechargeRangeLabel = computed(() => {
    const range = this.rechargeRange();
    const fmt = (v: string) => { const [y, m, d] = v.split('-'); return `${d}/${m}/${y}`; };
    return range.desde === range.hasta ? fmt(range.desde) : `${fmt(range.desde)} – ${fmt(range.hasta)}`;
  });
  readonly rechargeDailyRows = computed<{ fecha: string; total: number; cantidad: number }[]>(() => {
    if (!this.rechargeIsRange()) return [];
    const byDay = new Map<string, { total: number; cantidad: number }>();
    for (const r of this.filteredRecharges()) {
      const day = String(r.fecha ?? '').slice(0, 10);
      const entry = byDay.get(day) ?? { total: 0, cantidad: 0 };
      entry.total += r.monto ?? 0;
      entry.cantidad += 1;
      byDay.set(day, entry);
    }
    return Array.from(byDay.entries())
      .map(([fecha, v]) => ({ fecha, ...v }))
      .sort((a, b) => b.fecha.localeCompare(a.fecha));
  });

  readonly activeCampaigns = computed(() => {
    const providerId = this.selectedProviderId();
    return this.campaigns()
      .filter((campaign) => campaign.activo !== false)
      .filter((campaign) => providerId === null || campaign.idProveedor === providerId)
      .sort((a, b) => {
        const providerOrder = String(a.nombreProveedor ?? '').localeCompare(String(b.nombreProveedor ?? ''));
        return providerOrder || String(a.nombre ?? '').localeCompare(String(b.nombre ?? ''));
      });
  });

  readonly rows = computed(() =>
    (this.periodSummary()?.campanas ?? []).map((campaign) => toFinanceRow(campaign))
  );

  readonly snapshotRows = computed<SnapshotFinanceRow[]>(() => toSnapshotFinanceRows(this.snapshots()));
  readonly rangeLabel = computed(() => {
    const range = this.periodRange();
    const format = (value: string) => {
      const [year, month, day] = value.split('-');
      return `${day}/${month}/${year}`;
    };
    return range.desde === range.hasta ? format(range.desde) : `${format(range.desde)} – ${format(range.hasta)}`;
  });

  readonly money = formatFinanceMoney;
  readonly reportDate = formatFinanceOperationalDate;
  readonly reportTime = formatFinanceOperationalTime;

  async initialize(): Promise<void> {
    this.isLoading.set(true);
    this.errorMessage.set(null);
    try {
      const [providers, campaigns, accounts] = await Promise.all([
        firstValueFrom(this.leadService.listarProveedores(true)),
        firstValueFrom(this.leadService.listarCampanas(true)),
        firstValueFrom(this.leadService.listarCuentasActivas())
      ]);
      this.providers.set(providers ?? []);
      this.campaigns.set(campaigns ?? []);
      this.accounts.set(accounts ?? []);
      await this.loadDashboard();
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cargar Finanzas.'));
    } finally {
      this.isLoading.set(false);
    }
  }

  async loadDashboard(): Promise<void> {
    this.isLoading.set(true);
    this.errorMessage.set(null);
    const range = this.periodRange();
    const providerId = this.selectedProviderId();
    const currentMonth = financeCurrentMonthValue();
    const currentMonthRange = this.currentMonthRange(currentMonth);
    try {
      const [period, monthly, periodRecharges, monthlyRecharges] = await Promise.all([
        firstValueFrom(this.leadService.obtenerResumenGastosPeriodo(range.desde, range.hasta, providerId)),
        firstValueFrom(
          this.leadService.obtenerResumenGastosMensual(
            financeMonthYear(currentMonth),
            financeMonthMonth(currentMonth),
            providerId
          )
        ),
        firstValueFrom(this.leadService.listarRecargas(range.desde, range.hasta, providerId)),
        firstValueFrom(this.leadService.listarRecargas(currentMonthRange.desde, currentMonthRange.hasta, providerId))
      ]);
      this.periodSummary.set(period);
      this.monthlySummary.set(monthly);
      this.periodRechargeTotal.set(this.sumRechargeAmounts(periodRecharges));
      this.monthlyRechargeTotal.set(this.sumRechargeAmounts(monthlyRecharges));
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron cargar las métricas financieras.'));
      this.periodSummary.set(null);
      this.monthlySummary.set(null);
      this.periodRechargeTotal.set(null);
      this.monthlyRechargeTotal.set(null);
    } finally {
      this.isLoading.set(false);
    }
  }

  async onProviderChange(idProveedor: number | null): Promise<void> {
    if (idProveedor === this.selectedProviderId()) {
      return;
    }
    this.selectedProviderId.set(idProveedor);
    this.expenseForm.controls.idCampana.reset(0);
    await this.loadDashboard();
  }

  async onPeriodChange(periodo: MetricsPeriodo): Promise<void> {
    this.period.set(periodo);
    await this.loadDashboard();
  }

  async onRangeChange(range: MetricsRango): Promise<void> {
    this.period.set('dia');
    this.day.set(range.desde);
    this.until.set(range.hasta === range.desde ? null : range.hasta);
    await this.loadDashboard();
  }

  openExpenseDialog(): void {
    this.editingId.set(null);
    this.expenseForm.reset({
      idCampana: 0,
      leadsReportados: '',
      costoTotal: '',
      reportedAt: new Date()
    });
    this.errorMessage.set(null);
    this.successMessage.set(null);
    this.dialogVisible.set(true);
  }

  closeExpenseDialog(): void {
    this.dialogVisible.set(false);
    this.editingId.set(null);
  }

  setExpenseTimeToNow(): void {
    if (this.editingId() !== null) return;
    this.expenseForm.controls.reportedAt.setValue(new Date());
  }

  async submitExpense(): Promise<void> {
    if (this.expenseForm.invalid) {
      this.expenseForm.markAllAsTouched();
      this.errorMessage.set('Selecciona una campaña e indica leads, costo y fecha del reporte.');
      return;
    }

    const raw = this.expenseForm.getRawValue();
    const leads = this.parseInteger(String(raw.leadsReportados ?? ''));
    const cost = this.parseDecimal(String(raw.costoTotal ?? ''));
    const reportedAt = raw.reportedAt instanceof Date && !Number.isNaN(raw.reportedAt.getTime())
      ? toFinanceLocalDateTimeValue(raw.reportedAt)
      : null;
    if (!raw.idCampana || leads === null || cost === null || !reportedAt) {
      this.errorMessage.set('Revisa los valores ingresados antes de guardar.');
      return;
    }

    this.isSaving.set(true);
    this.errorMessage.set(null);
    try {
      if (this.editingId()) {
        await firstValueFrom(this.leadService.actualizarGastoCampana(raw.idCampana, this.editingId()!, {
          leadsReportados: leads,
          costoTotal: cost
        }));
      } else {
        await firstValueFrom(this.leadService.registrarGastoCampana(raw.idCampana, {
          leadsReportados: leads,
          costoTotal: cost,
          reportedAt
        }));
      }
      this.closeExpenseDialog();
      await this.loadDashboard();
      this.successMessage.set('Gasto de campaña guardado.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo guardar el gasto de campaña.'));
    } finally {
      this.isSaving.set(false);
    }
  }

  async openSnapshots(row: FinanceRow): Promise<void> {
    this.selectedCampaign.set(row);
    this.snapshots.set([]);
    this.snapshotsVisible.set(true);
    this.isLoadingSnapshots.set(true);
    try {
      const range = this.periodRange();
      const snapshots = range.desde === range.hasta
        ? await firstValueFrom(this.leadService.listarGastosCampanaDia(row.idCampana, range.desde))
        : await firstValueFrom(this.leadService.listarCierresDiariosCampanaPeriodo(row.idCampana, range.desde, range.hasta));
      this.snapshots.set(snapshots ?? []);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cargar el histórico de la campaña.'));
    } finally {
      this.isLoadingSnapshots.set(false);
    }
  }

  closeSnapshots(): void {
    this.snapshotsVisible.set(false);
    this.selectedCampaign.set(null);
    this.snapshots.set([]);
  }

  editSnapshot(row: SnapshotFinanceRow): void {
    if (!row.id || !row.reportedAt) {
      return;
    }
    this.editingId.set(row.id);
    this.expenseForm.reset({
      idCampana: row.idCampana,
      leadsReportados: String(row.leadsReportados),
      costoTotal: String(row.costoTotal),
      reportedAt: new Date(row.reportedAt)
    });
    this.closeSnapshots();
    this.errorMessage.set(null);
    this.dialogVisible.set(true);
  }

  openRechargeDialog(): void {
    this.editingRechargeId.set(null);
    this.rechargeForm.reset({
      idCuentaPublicitaria: 0,
      monto: '',
      fecha: new Date(),
      observacion: ''
    });
    this.errorMessage.set(null);
    this.successMessage.set(null);
    this.rechargeDialogVisible.set(true);
  }

  editRecharge(row: RecargaCuentaPublicitariaResponse): void {
    this.editingRechargeId.set(row.id);
    this.rechargeForm.reset({
      idCuentaPublicitaria: row.idCuentaPublicitaria,
      monto: String(row.monto),
      fecha: new Date(row.fecha),
      observacion: row.observacion ?? ''
    });
    this.errorMessage.set(null);
    this.successMessage.set(null);
    this.rechargeDialogVisible.set(true);
  }

  closeRechargeDialog(): void {
    this.rechargeDialogVisible.set(false);
    this.editingRechargeId.set(null);
  }

  setRechargeTimeToNow(): void {
    if (this.editingRechargeId() !== null) return;
    this.rechargeForm.controls.fecha.setValue(new Date());
  }

  async submitRecharge(): Promise<void> {
    if (this.rechargeForm.invalid) {
      this.rechargeForm.markAllAsTouched();
      this.errorMessage.set('Selecciona una cuenta e indica monto y fecha.');
      return;
    }

    const raw = this.rechargeForm.getRawValue();
    const monto = this.parseDecimal(String(raw.monto ?? ''));
    const fecha = raw.fecha instanceof Date && !Number.isNaN(raw.fecha.getTime())
      ? toFinanceLocalDateTimeValue(raw.fecha)
      : null;
    if (!raw.idCuentaPublicitaria || monto === null || !fecha) {
      this.errorMessage.set('Revisa los valores ingresados.');
      return;
    }

    this.isSavingRecharge.set(true);
    this.errorMessage.set(null);
    const payload = {
      idCuentaPublicitaria: raw.idCuentaPublicitaria,
      monto,
      fecha,
      observacion: raw.observacion || null
    };
    try {
      const editId = this.editingRechargeId();
      if (editId) {
        await firstValueFrom(this.leadService.actualizarRecarga(editId, payload));
        this.successMessage.set('Recarga actualizada.');
      } else {
        await firstValueFrom(this.leadService.registrarRecarga(payload));
        this.successMessage.set('Recarga registrada.');
      }
      this.closeRechargeDialog();
      await Promise.all([this.loadRecharges(), this.loadDashboard()]);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo guardar la recarga.'));
    } finally {
      this.isSavingRecharge.set(false);
    }
  }

  async openExpenseDrawer(): Promise<void> {
    // Abre con el mismo rango y proveedor que se está mirando en la pantalla.
    this.expenseDay.set(this.day());
    this.expenseUntil.set(this.until());
    this.expenseProviderId.set(this.selectedProviderId());
    this.expenseCampaignId.set(null);
    this.expenseDrawerVisible.set(true);
    await this.loadExpenses();
  }

  closeExpenseDrawer(): void {
    this.expenseDrawerVisible.set(false);
    this.expenses.set([]);
    this.expandedExpenseKey.set(null);
  }

  expenseKey(row: CampanaGastoRegistroResponse): string {
    return `${row.idCampana}|${row.reportedAt.slice(0, 10)}`;
  }

  /** true si la fila abre un día nuevo (la lista viene ordenada del más reciente al más antiguo). */
  startsExpenseDay(index: number): boolean {
    const rows = this.expenseClosures();
    return index === 0 || rows[index - 1]?.reportedAt.slice(0, 10) !== rows[index]?.reportedAt.slice(0, 10);
  }

  expenseDayLabel(row: CampanaGastoRegistroResponse): string {
    const day = row.reportedAt.slice(0, 10);
    const [y, m, d] = day.split('-').map(Number);
    const weekday = new Date(y, m - 1, d).toLocaleDateString('es-PE', { weekday: 'long' });
    const total = this.expenseClosuresPerDay().get(day) ?? 0;
    return `${weekday.charAt(0).toUpperCase()}${weekday.slice(1)} ${this.reportDate(row.reportedAt)} · ${total} ${total === 1 ? 'campaña' : 'campañas'}`;
  }

  toggleExpenseHistory(row: CampanaGastoRegistroResponse): void {
    const key = this.expenseKey(row);
    this.expandedExpenseKey.update((current) => (current === key ? null : key));
  }

  async onExpensePeriodChange(periodo: MetricsPeriodo): Promise<void> {
    this.expensePeriod.set(periodo);
    await this.loadExpenses();
  }

  async onExpenseRangeChange(range: MetricsRango): Promise<void> {
    this.expensePeriod.set('dia');
    this.expenseDay.set(range.desde);
    this.expenseUntil.set(range.hasta === range.desde ? null : range.hasta);
    await this.loadExpenses();
  }

  async onExpenseProviderChange(idProveedor: number | null): Promise<void> {
    this.expenseProviderId.set(idProveedor);
    this.expenseCampaignId.set(null);
    await this.loadExpenses();
  }

  onExpenseCampaignChange(idCampana: number | null): void {
    this.expenseCampaignId.set(idCampana);
  }

  async loadExpenses(): Promise<void> {
    this.isLoadingExpenses.set(true);
    try {
      const range = this.expenseRange();
      const expenses = await firstValueFrom(
        this.leadService.listarRegistrosGastoPeriodo(range.desde, range.hasta, this.expenseProviderId())
      );
      this.expenses.set(expenses ?? []);
      this.expandedExpenseKey.set(null);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron cargar los gastos.'));
    } finally {
      this.isLoadingExpenses.set(false);
    }
  }

  async openRechargeDrawer(): Promise<void> {
    this.rechargeDrawerVisible.set(true);
    await this.loadRecharges();
  }

  closeRechargeDrawer(): void {
    this.rechargeDrawerVisible.set(false);
    this.recharges.set([]);
  }

  async onRechargePeriodChange(periodo: MetricsPeriodo): Promise<void> {
    this.rechargePeriod.set(periodo);
    await this.loadRecharges();
  }

  async onRechargeRangeChange(range: MetricsRango): Promise<void> {
    this.rechargePeriod.set('dia');
    this.rechargeDay.set(range.desde);
    this.rechargeUntil.set(range.hasta === range.desde ? null : range.hasta);
    await this.loadRecharges();
  }

  async onRechargeProviderChange(idProveedor: number | null): Promise<void> {
    this.rechargeProviderId.set(idProveedor);
    this.rechargeAccountId.set(null);
    await this.loadRecharges();
  }

  onRechargeAccountChange(idCuenta: number | null): void {
    this.rechargeAccountId.set(idCuenta);
  }

  async loadRecharges(): Promise<void> {
    this.isLoadingRecharges.set(true);
    try {
      const range = this.rechargeRange();
      const recharges = await firstValueFrom(
        this.leadService.listarRecargas(range.desde, range.hasta, this.rechargeProviderId())
      );
      this.recharges.set(recharges ?? []);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron cargar las recargas.'));
    } finally {
      this.isLoadingRecharges.set(false);
    }
  }

  sanitizeRechargeDecimal(): void {
    const control = this.rechargeForm.controls.monto;
    const cleaned = String(control.value ?? '').replace(/[^\d,.]/g, '');
    const separator = cleaned.search(/[,.]/);
    const next = separator < 0
      ? cleaned
      : `${cleaned.slice(0, separator).replace(/[,.]/g, '') || '0'}${cleaned[separator]}${cleaned.slice(separator + 1).replace(/[,.]/g, '')}`;
    if (next !== control.value) control.setValue(next);
  }

  rechargeTotal(): number {
    return this.filteredRecharges().reduce((sum, r) => sum + (r.monto ?? 0), 0);
  }

  sanitizeInteger(): void {
    const control = this.expenseForm.controls.leadsReportados;
    const next = String(control.value ?? '').replace(/\D/g, '');
    if (next !== control.value) control.setValue(next);
  }

  sanitizeDecimal(): void {
    const control = this.expenseForm.controls.costoTotal;
    const cleaned = String(control.value ?? '').replace(/[^\d,.]/g, '');
    const separator = cleaned.search(/[,.]/);
    const next = separator < 0
      ? cleaned
      : `${cleaned.slice(0, separator).replace(/[,.]/g, '') || '0'}${cleaned[separator]}${cleaned.slice(separator + 1).replace(/[,.]/g, '')}`;
    if (next !== control.value) control.setValue(next);
  }

  private currentMonthRange(monthValue: string): { desde: string; hasta: string } {
    const year = financeMonthYear(monthValue);
    const month = financeMonthMonth(monthValue);
    const monthText = String(month).padStart(2, '0');
    const lastDay = new Date(year, month, 0).getDate();
    return {
      desde: `${year}-${monthText}-01`,
      hasta: `${year}-${monthText}-${String(lastDay).padStart(2, '0')}`
    };
  }

  private sumRechargeAmounts(recharges: RecargaCuentaPublicitariaResponse[]): number {
    return recharges.reduce((total, recharge) => total + (recharge.monto ?? 0), 0);
  }

  private parseInteger(value: string): number | null {
    if (!/^\d+$/.test(value)) return null;
    const parsed = Number(value);
    return Number.isSafeInteger(parsed) ? parsed : null;
  }

  private parseDecimal(value: string): number | null {
    const normalized = value.replace(',', '.');
    if (!/^\d+(?:\.\d+)?$/.test(normalized)) return null;
    const parsed = Number(normalized);
    return Number.isFinite(parsed) ? parsed : null;
  }

  private getErrorMessage(error: unknown, fallback: string): string {
    if (typeof error === 'object' && error !== null && 'error' in error) {
      const responseError = (error as { error?: { message?: string; error?: string } }).error;
      return responseError?.message ?? responseError?.error ?? fallback;
    }
    return fallback;
  }
}
