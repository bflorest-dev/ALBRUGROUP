import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { PersonalReportsService } from '../../services/personal-reports.service';
import { ReporteConversionVentasFila, ReporteConversionVentasResponse } from '../../../../shared/models/preventa/reporte-conversion-ventas-response';

interface ProviderOption {
  key: string;
  id: number | null;
  label: string;
}

type ConversionSortField =
  | 'name'
  | 'gestionados'
  | 'preventas'
  | 'ventas'
  | 'comisionados'
  | 'gestionadosAPreventas'
  | 'preventasAVentas'
  | 'ventasAComisionados';

@Component({
  selector: 'app-sales-conversion-report-drawer',
  templateUrl: './sales-conversion-report-drawer.component.html',
  styleUrl: './sales-conversion-report-drawer.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class SalesConversionReportDrawerComponent {
  private readonly reportsService = inject(PersonalReportsService);
  private lastVisible = false;

  readonly visible = input(false);
  readonly theme = input<'light' | 'dark'>('light');
  readonly closed = output<void>();

  protected readonly loading = signal(false);
  protected readonly exporting = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly report = signal<ReporteConversionVentasResponse | null>(null);
  protected readonly year = signal(new Date().getFullYear());
  protected readonly month = signal(new Date().getMonth() + 1);
  protected readonly providerFilter = signal('ALL');
  protected readonly sortField = signal<ConversionSortField>('name');
  protected readonly sortDirection = signal<'ASC' | 'DESC'>('ASC');
  protected readonly years = Array.from({ length: 7 }, (_, index) => new Date().getFullYear() - index);
  protected readonly months = [
    'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
    'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'
  ];

  protected readonly providerOptions = computed<ProviderOption[]>(() => {
    const map = new Map<string, ProviderOption>();
    for (const row of this.report()?.filas ?? []) {
      const key = this.providerKey(row);
      if (!map.has(key)) map.set(key, { key, id: row.idProveedor, label: this.providerLabel(row.nombreProveedor) });
    }
    return [...map.values()].sort((left, right) => left.label.localeCompare(right.label, 'es'));
  });

  protected readonly filteredRows = computed(() => {
    const filter = this.providerFilter();
    const rows = this.report()?.filas ?? [];
    const filtered = filter === 'ALL' ? rows : rows.filter(row => this.providerKey(row) === filter);
    return [...filtered].sort((left, right) => this.compareRows(left, right));
  });

  protected readonly filteredSummary = computed(() => {
    const rows = this.filteredRows();
    const gestionados = rows.reduce((total, row) => total + row.gestionados, 0);
    const preventas = rows.reduce((total, row) => total + row.preventas, 0);
    const ventas = rows.reduce((total, row) => total + row.ventas, 0);
    const comisionados = rows.reduce((total, row) => total + row.comisionados, 0);
    return {
      gestionados,
      preventas,
      ventas,
      comisionados,
      porcentajeGestionadosAPreventas: this.ratio(preventas, gestionados),
      porcentajePreventasAVentas: this.ratio(ventas, preventas),
      porcentajeVentasAComisionados: this.ratio(comisionados, ventas)
    };
  });

  protected readonly visibleRows = computed(() => this.filteredRows().length);

  constructor() {
    effect(() => {
      const visible = this.visible();
      if (visible && !this.lastVisible) void this.loadReport();
      this.lastVisible = visible;
    });
  }

  protected async loadReport(): Promise<void> {
    this.loading.set(true);
    this.errorMessage.set('');
    try {
      this.report.set(await firstValueFrom(this.reportsService.getConversionVentas(this.year(), this.month())));
    } catch (error: any) {
      this.report.set(null);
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
      const idProveedor = this.selectedProviderId();
      const blob = await firstValueFrom(this.reportsService.exportConversionVentas(this.year(), this.month(), idProveedor));
      this.reportsService.downloadBlob(blob, `reporte-conversion-ventas-${this.year()}-${String(this.month()).padStart(2, '0')}.xlsx`);
    } catch (error: any) {
      this.errorMessage.set(error?.status === 403
        ? 'No tienes permisos para descargar este reporte.'
        : 'No se pudo descargar el Excel. Intenta nuevamente.');
    } finally {
      this.exporting.set(false);
    }
  }

  protected async changePeriod(): Promise<void> {
    await this.loadReport();
  }

  protected requestClose(): void { this.closed.emit(); }
  protected providerLabel(value: string | null | undefined): string { return value?.trim() || 'Sin proveedor'; }
  protected providerFilterLabel(): string {
    if (this.providerFilter() === 'ALL') return 'Todos';
    return this.providerOptions().find(option => option.key === this.providerFilter())?.label ?? 'Todos';
  }
  protected providerKey(row: ReporteConversionVentasFila): string { return row.idProveedor === null ? 'NULL' : String(row.idProveedor); }
  protected selectProviderFilter(value: string, menu: HTMLDetailsElement): void {
    this.providerFilter.set(value);
    menu.open = false;
  }
  protected selectYear(value: number, menu: HTMLDetailsElement): void {
    this.year.set(value);
    menu.open = false;
    void this.changePeriod();
  }
  protected selectMonth(value: number, menu: HTMLDetailsElement): void {
    this.month.set(value);
    menu.open = false;
    void this.changePeriod();
  }
  protected toggleSort(field: ConversionSortField): void {
    if (this.sortField() === field) {
      this.sortDirection.update(direction => direction === 'ASC' ? 'DESC' : 'ASC');
      return;
    }
    this.sortField.set(field);
    this.sortDirection.set(field === 'name' ? 'ASC' : 'DESC');
  }
  protected sortState(field: ConversionSortField): 'ascending' | 'descending' | 'none' {
    if (this.sortField() !== field) return 'none';
    return this.sortDirection() === 'ASC' ? 'ascending' : 'descending';
  }
  protected sortIcon(field: ConversionSortField): string {
    if (this.sortField() !== field) return 'ti ti-arrows-sort';
    return this.sortDirection() === 'ASC' ? 'ti ti-arrow-up' : 'ti ti-arrow-down';
  }
  protected sortHeaderLabel(field: ConversionSortField): string {
    const labels: Record<ConversionSortField, string> = {
      name: 'asesor',
      gestionados: 'leads gestionados',
      preventas: 'preventas válidas',
      ventas: 'ventas',
      comisionados: 'comisionados',
      gestionadosAPreventas: 'conversión de gestión a preventa',
      preventasAVentas: 'conversión de preventa a venta',
      ventasAComisionados: 'conversión de venta a comisión'
    };
    const label = labels[field];
    if (this.sortField() !== field) return `Ordenar por ${label}`;
    return `${this.sortDirection() === 'ASC' ? 'Orden ascendente' : 'Orden descendente'} por ${label}`;
  }
  protected selectedProviderId(): number | null {
    const selected = this.providerFilter();
    if (selected === 'ALL' || selected === 'NULL') return null;
    const option = this.providerOptions().find(item => item.key === selected);
    return option?.id ?? null;
  }
  protected display(value: string | null | undefined): string { return value?.trim() || 'Sin dato'; }
  protected percent(value: number | null | undefined): string { return value === null || value === undefined ? '—' : `${value.toFixed(2)}%`; }
  protected ratio(numerator: number, denominator: number): number | null { return denominator === 0 ? null : Number(((numerator / denominator) * 100).toFixed(2)); }
  protected monthLabel(): string { return this.months[this.month() - 1] ?? 'Mes'; }
  protected rowKey(row: ReporteConversionVentasFila): string { return `${row.idAsesor ?? 'sin-asesor'}-${row.idProveedor ?? 'sin-proveedor'}`; }
  protected totalLabel(): string { return `${this.visibleRows()} resultados`; }
  protected sortDescription(): string {
    const labels: Record<ConversionSortField, string> = {
      name: 'Nombre del asesor',
      gestionados: 'Más gestionados primero',
      preventas: 'Más preventas primero',
      ventas: 'Más ventas primero',
      comisionados: 'Más comisionados primero',
      gestionadosAPreventas: 'Mejor gestión → preventa',
      preventasAVentas: 'Mejor preventa → venta',
      ventasAComisionados: 'Mejor venta → comisión'
    };
    if (this.sortField() === 'name') return 'Nombre del asesor';
    const label = labels[this.sortField()];
    return this.sortDirection() === 'ASC' ? label.replace('Más ', 'Menos ') : label;
  }

  private compareRows(left: ReporteConversionVentasFila, right: ReporteConversionVentasFila): number {
    const field = this.sortField();
    if (field === 'name') {
      const nameComparison = this.display(left.nombreAsesor).localeCompare(this.display(right.nombreAsesor), 'es');
      if (nameComparison !== 0) return nameComparison;
      return this.providerLabel(left.nombreProveedor).localeCompare(this.providerLabel(right.nombreProveedor), 'es');
    }

    const leftValue = this.sortValue(left, field);
    const rightValue = this.sortValue(right, field);
    if (leftValue === null && rightValue === null) return 0;
    if (leftValue === null) return 1;
    if (rightValue === null) return -1;
    const comparison = leftValue - rightValue;
    if (comparison !== 0) return this.sortDirection() === 'ASC' ? comparison : -comparison;
    return this.display(left.nombreAsesor).localeCompare(this.display(right.nombreAsesor), 'es');
  }

  private sortValue(row: ReporteConversionVentasFila, field: Exclude<ConversionSortField, 'name'>): number | null {
    switch (field) {
      case 'gestionados': return row.gestionados;
      case 'preventas': return row.preventas;
      case 'ventas': return row.ventas;
      case 'comisionados': return row.comisionados;
      case 'gestionadosAPreventas': return row.porcentajeGestionadosAPreventas;
      case 'preventasAVentas': return row.porcentajePreventasAVentas;
      case 'ventasAComisionados': return row.porcentajeVentasAComisionados;
    }
  }
}
