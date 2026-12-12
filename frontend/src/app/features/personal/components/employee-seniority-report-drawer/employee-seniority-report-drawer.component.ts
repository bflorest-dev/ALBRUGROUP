import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { EmpleadoAntiguedadResponse } from '../../../../shared/models/rrhh/empleado-antiguedad-response';
import { EmpleadoSueldoResponse } from '../../../../shared/models/rrhh/empleado-sueldo-response';
import { PersonalReportsService, SalaryReportFilters, SeniorityReportFilters } from '../../services/personal-reports.service';

type GroupingMode = 'NONE' | 'ROLE' | 'YEAR' | 'MONTH';
type ReportType = 'seniority' | 'salary';
type ReportRow = EmpleadoAntiguedadResponse | EmpleadoSueldoResponse;

interface ReportGroup {
  key: string;
  label: string;
  rows: ReportRow[];
}

const MONTH_LABELS = [
  'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
  'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'
];

@Component({
  selector: 'app-employee-seniority-report-drawer',
  templateUrl: './employee-seniority-report-drawer.component.html',
  styleUrl: './employee-seniority-report-drawer.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class EmployeeSeniorityReportDrawerComponent {
  private readonly reportsService = inject(PersonalReportsService);
  private lastVisible = false;

  readonly visible = input(false);
  readonly theme = input<'light' | 'dark'>('light');
  readonly reportType = input<ReportType>('seniority');
  readonly closed = output<void>();

  protected readonly loading = signal(false);
  protected readonly exporting = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly report = signal<ReportRow[]>([]);
  protected readonly roleFilter = signal('');
  protected readonly yearFilter = signal('');
  protected readonly monthFilter = signal('');
  protected readonly grouping = signal<GroupingMode>('NONE');
  protected readonly sortDirection = signal<'ASC' | 'DESC'>('ASC');

  protected readonly availableRoles = computed(() => {
    const roles = new Set(this.report().map((row) => row.rolPrincipal?.trim() || 'SIN_DATO'));
    return [...roles].sort((left, right) => this.roleLabel(left).localeCompare(this.roleLabel(right), 'es'));
  });

  protected readonly availableYears = computed(() => [...new Set(
    this.report().filter((row): row is EmpleadoAntiguedadResponse => this.isSeniorityRow(row))
      .map((row) => row.fechaPrimerContrato ? Number(row.fechaPrimerContrato.slice(0, 4)) : null)
      .filter((year): year is number => year !== null)
  )].sort((left, right) => left - right));

  protected readonly availableMonths = computed(() => [...new Set(
    this.report().filter((row): row is EmpleadoAntiguedadResponse => this.isSeniorityRow(row))
      .map((row) => row.fechaPrimerContrato ? Number(row.fechaPrimerContrato.slice(5, 7)) : null)
      .filter((month): month is number => month !== null)
  )].sort((left, right) => left - right));

  protected readonly filteredReport = computed(() => {
    const role = this.roleFilter();
    const year = this.yearFilter();
    const month = this.monthFilter();
    const filtered = this.report().filter((row) => {
      const rowRole = row.rolPrincipal?.trim() || 'SIN_DATO';
      if (role && rowRole !== role) return false;
      if (this.isSalaryReport()) return true;
      const seniorityRow = row as EmpleadoAntiguedadResponse;
      if (!seniorityRow.fechaPrimerContrato) return !year && !month;
      if (year && seniorityRow.fechaPrimerContrato.slice(0, 4) !== year) return false;
      return !month || seniorityRow.fechaPrimerContrato.slice(5, 7) === month.padStart(2, '0');
    });

    return filtered.sort((left, right) => this.compareRows(left, right));
  });

  protected readonly reportGroups = computed<ReportGroup[]>(() => {
    const rows = this.filteredReport();
    const mode = this.grouping();
    if (mode === 'NONE') return [{ key: 'all', label: '', rows }];

    const groups = new Map<string, ReportGroup>();
    for (const row of rows) {
      const key = this.groupKey(row, mode);
      const group = groups.get(key) ?? { key, label: this.groupLabel(row, mode), rows: [] };
      group.rows.push(row);
      groups.set(key, group);
    }

    return [...groups.values()].sort((left, right) => {
      if (mode === 'ROLE') return left.label.localeCompare(right.label, 'es');
      const leftDate = this.rowDate(left.rows[0]);
      const rightDate = this.rowDate(right.rows[0]);
      const comparison = leftDate?.localeCompare(rightDate ?? '') ?? 0;
      return this.sortDirection() === 'ASC' ? comparison : -comparison;
    });
  });

  protected readonly hasActiveFilters = computed(() =>
    Boolean(this.roleFilter() || this.yearFilter() || this.monthFilter())
  );

  constructor() {
    effect(() => {
      const isVisible = this.visible();
      if (isVisible && !this.lastVisible) {
        this.resetReportState();
        void this.loadReport();
      }
      this.lastVisible = isVisible;
    });
  }

  protected requestClose(): void {
    this.closed.emit();
  }

  protected async loadReport(): Promise<void> {
    this.loading.set(true);
    this.errorMessage.set('');
    try {
      const rows = this.isSalaryReport()
        ? await firstValueFrom(this.reportsService.getSueldos())
        : await firstValueFrom(this.reportsService.getAntiguedad());
      this.report.set(rows);
      this.clearFilters();
    } catch (error: any) {
      this.report.set([]);
      this.errorMessage.set(error?.status === 403
        ? 'No tienes permisos para consultar este reporte.'
        : 'No se pudo cargar el reporte. Intenta nuevamente.');
    } finally {
      this.loading.set(false);
    }
  }

  protected async downloadExcel(): Promise<void> {
    this.exporting.set(true);
    this.errorMessage.set('');
    try {
      const blob = this.isSalaryReport()
        ? await firstValueFrom(this.reportsService.exportSueldos(this.activeSalaryFilters()))
        : await firstValueFrom(this.reportsService.exportAntiguedad(this.activeFilters()));
      this.reportsService.downloadBlob(blob, `reporte-${this.isSalaryReport() ? 'sueldos' : 'antiguedad'}-${this.today()}.xlsx`);
    } catch (error: any) {
      this.errorMessage.set(error?.status === 403
        ? 'No tienes permisos para descargar este reporte.'
        : 'No se pudo descargar el Excel. Intenta nuevamente.');
    } finally {
      this.exporting.set(false);
    }
  }

  protected formatDate(value: string | null): string {
    if (!value) return 'Sin fecha';
    const [year, month, day] = value.split('-');
    return `${day}/${month}/${year}`;
  }

  protected formatMoney(value: number | null): string {
    return value === null || value === undefined
      ? 'Sin dato'
      : new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' }).format(value);
  }

  protected display(value: string | null): string {
    return value?.trim() || 'Sin dato';
  }

  protected roleLabel(role: string): string {
    return role === 'SIN_DATO' ? 'Sin dato' : this.display(role);
  }

  protected monthLabel(month: number): string {
    return MONTH_LABELS[month - 1] ?? 'Mes desconocido';
  }

  protected monthFilterLabel(): string {
    const month = Number(this.monthFilter());
    return this.monthFilter() ? this.monthLabel(month) : 'Todos';
  }

  protected sortDescription(): string {
    if (this.isSalaryReport()) {
      return this.sortDirection() === 'ASC' ? 'Menores sueldos primero' : 'Mayores sueldos primero';
    }
    return this.sortDirection() === 'ASC' ? 'Más antiguas primero' : 'Más recientes primero';
  }

  protected toggleSort(): void {
    this.sortDirection.update((direction) => direction === 'ASC' ? 'DESC' : 'ASC');
  }

  protected optionValue(value: number): string {
    return String(value);
  }

  protected selectRoleFilter(value: string, menu: HTMLDetailsElement): void {
    this.roleFilter.set(value);
    menu.open = false;
  }

  protected selectYearFilter(value: string, menu: HTMLDetailsElement): void {
    this.yearFilter.set(value);
    menu.open = false;
  }

  protected selectMonthFilter(value: string, menu: HTMLDetailsElement): void {
    this.monthFilter.set(value);
    menu.open = false;
  }

  protected setGrouping(mode: GroupingMode): void {
    this.grouping.set(mode);
  }

  protected clearFilters(): void {
    this.roleFilter.set('');
    this.yearFilter.set('');
    this.monthFilter.set('');
  }

  private activeFilters(): SeniorityReportFilters {
    return {
      ...(this.roleFilter() ? { rolPrincipal: this.roleFilter() } : {}),
      ...(this.yearFilter() ? { anio: Number(this.yearFilter()) } : {}),
      ...(this.monthFilter() ? { mes: Number(this.monthFilter()) } : {})
    };
  }

  private activeSalaryFilters(): SalaryReportFilters {
    return this.roleFilter() ? { rolPrincipal: this.roleFilter() } : {};
  }

  private compareRows(left: ReportRow, right: ReportRow): number {
    if (this.isSalaryReport()) {
      const leftSalary = this.salaryValue(left);
      const rightSalary = this.salaryValue(right);
      if (leftSalary === null && rightSalary === null) return 0;
      if (leftSalary === null) return 1;
      if (rightSalary === null) return -1;
      const comparison = leftSalary - rightSalary;
      return this.sortDirection() === 'ASC' ? comparison : -comparison;
    }

    return this.compareByContractDate(left as EmpleadoAntiguedadResponse, right as EmpleadoAntiguedadResponse);
  }

  private salaryValue(row: ReportRow): number | null {
    return this.isSalaryRow(row) ? row.sueldoContratoActual : null;
  }

  private compareByContractDate(left: EmpleadoAntiguedadResponse, right: EmpleadoAntiguedadResponse): number {
    if (!left.fechaPrimerContrato && !right.fechaPrimerContrato) return 0;
    if (!left.fechaPrimerContrato) return 1;
    if (!right.fechaPrimerContrato) return -1;

    const comparison = left.fechaPrimerContrato.localeCompare(right.fechaPrimerContrato);
    return this.sortDirection() === 'ASC' ? comparison : -comparison;
  }

  private groupKey(row: ReportRow, mode: GroupingMode): string {
    if (mode === 'ROLE' || this.isSalaryReport()) return row.rolPrincipal?.trim() || 'SIN_DATO';
    const date = this.rowDate(row);
    if (!date) return 'SIN_FECHA';
    return mode === 'YEAR'
      ? date.slice(0, 4)
      : date.slice(0, 7);
  }

  private groupLabel(row: ReportRow, mode: GroupingMode): string {
    if (mode === 'ROLE' || this.isSalaryReport()) return this.roleLabel(row.rolPrincipal?.trim() || 'SIN_DATO');
    const date = this.rowDate(row);
    if (!date) return 'Sin fecha';
    const year = Number(date.slice(0, 4));
    return mode === 'YEAR'
      ? String(year)
      : `${this.monthLabel(Number(date.slice(5, 7)))} ${year}`;
  }

  protected isSalaryReport(): boolean {
    return this.reportType() === 'salary';
  }

  protected reportTitle(): string {
    return this.isSalaryReport() ? 'Reporte de sueldos' : 'Reporte de antigüedad';
  }

  protected reportDescription(): string {
    return this.isSalaryReport()
      ? 'Empleados activos ordenados por el sueldo de su contrato actual.'
      : 'Empleados activos ordenados por su fecha de contratación.';
  }

  protected reportFilterLabel(): string {
    return this.isSalaryReport() ? 'Filtros del reporte de sueldos' : 'Filtros del reporte de antigüedad';
  }

  protected tableCaption(): string {
    return this.isSalaryReport()
      ? 'Empleados activos ordenados por sueldo de contrato actual'
      : 'Empleados activos ordenados por fecha de contratación';
  }

  protected sortHeaderLabel(): string {
    return this.isSalaryReport() ? 'Ordenar por sueldo actual' : 'Ordenar por fecha de contratación';
  }

  protected rowSalary(row: ReportRow): number | null {
    return this.isSalaryRow(row) ? row.sueldoContratoActual : null;
  }

  protected rowDate(row: ReportRow): string | null {
    return this.isSeniorityRow(row) ? row.fechaPrimerContrato : null;
  }

  private isSalaryRow(row: ReportRow): row is EmpleadoSueldoResponse {
    return 'sueldoContratoActual' in row;
  }

  private isSeniorityRow(row: ReportRow): row is EmpleadoAntiguedadResponse {
    return 'fechaPrimerContrato' in row;
  }

  private resetReportState(): void {
    this.grouping.set('NONE');
    this.sortDirection.set(this.isSalaryReport() ? 'DESC' : 'ASC');
  }

  private today(): string {
    return new Date().toISOString().slice(0, 10);
  }
}
