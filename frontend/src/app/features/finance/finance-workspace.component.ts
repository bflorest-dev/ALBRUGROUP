import { ChangeDetectionStrategy, Component, OnInit, inject, input } from '@angular/core';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DatePickerModule } from 'primeng/datepicker';
import { DialogModule } from 'primeng/dialog';
import { DrawerModule } from 'primeng/drawer';
import { InputTextModule } from 'primeng/inputtext';
import { MessageModule } from 'primeng/message';
import { SelectButtonModule } from 'primeng/selectbutton';
import { SelectModule } from 'primeng/select';
import { TableModule } from 'primeng/table';
import { TooltipModule } from 'primeng/tooltip';
import {
  MetricsPeriodo,
  PeriodSelectorComponent
} from '../../shared/components/period-selector/period-selector.component';
import { MetricsRango } from '../../shared/utils/metrics-period';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header.component';
import { SectionHeaderComponent } from '../../shared/components/section-header/section-header.component';
import { FinanceWorkspaceFacade } from './finance-workspace.facade';
import { CampanaGastoResumenMensualResponse, CampanaGastoResumenPeriodoResponse } from '../community/services/community-lead.service';
import { FinanceRow, SnapshotFinanceRow, formatFinanceDisplay } from '../../shared/utils/campaign-finance.utils';

/** Límites [azul, amarillo] del semáforo de costos; desde el segundo es rojo. */
const COST_TONE_LIMITS = { lead: [8, 12], conversion: [40, 60] } as const;

@Component({
  selector: 'app-finance-workspace',
  imports: [
    FormsModule,
    ReactiveFormsModule,
    ButtonModule,
    DatePickerModule,
    DialogModule,
    DrawerModule,
    InputTextModule,
    MessageModule,
    SelectButtonModule,
    SelectModule,
    TableModule,
    TooltipModule,
    PageHeaderComponent,
    SectionHeaderComponent,
    PeriodSelectorComponent
  ],
  providers: [FinanceWorkspaceFacade],
  templateUrl: './finance-workspace.component.html',
  styleUrl: './finance-workspace.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class FinanceWorkspaceComponent implements OnInit {
  protected readonly facade = inject(FinanceWorkspaceFacade);
  readonly eyebrow = input('Administrador');
  readonly allowExpenseRegistration = input(true);

  ngOnInit(): void {
    void this.facade.initialize();
  }

  protected readonly display = formatFinanceDisplay;

  /** Definiciones de las métricas reales (plan reworks/63, D2/D4/D7). */
  protected readonly hints = {
    contactos:
      'Cada ingreso de un lead por WhatsApp o Messenger con campaña (registro o reingreso). ' +
      'Un mismo lead que vuelve a escribir cuenta otra vez.',
    leadsUnicos:
      'Leads distintos detrás de esos contactos: un lead que escribió varias veces cuenta una sola vez. ' +
      'En el total, un lead que entró por dos campañas también cuenta una vez.',
    preventas:
      'Leads que llegaron al menos a INGRESADO (o PROGRAMADO / INSTALADO), aunque luego se rechacen. ' +
      'Cuentan en la campaña y el día de su último contacto antes de la preventa.',
    ventas:
      'Leads que llegaron a INSTALADO. Cuentan en la campaña y el día de su último contacto antes de la preventa.',
    real:
      'Datos del sistema calculados en vivo: contactos de campaña, y preventas y ventas atribuidas al último contacto.',
    gastoCampanas: 'Suma de los cierres diarios de gasto de las campañas (Meta) en el periodo.',
    gastoCashback:
      'Cashback de promociones de preventa de los leads instalados en el periodo (por fecha de instalación). ' +
      'Mismo cálculo que la fila "Cashback promocional · Preventa" del dashboard financiero, en vivo.',
    gastoTotal: 'Gasto real: gasto de campañas + gasto de cashback.',
    costoVenta: 'Gasto total (campañas + cashback) entre ventas.'
  } as const;

  protected periodTitle(summary: CampanaGastoResumenPeriodoResponse | null): string {
    if (!summary) return 'Periodo seleccionado';
    const range = this.facade.periodRange();
    const formatShort = (value: string): string => {
      const [, month, day] = value.split('-');
      return `${day}/${month}`;
    };
    const label = range.desde === range.hasta
      ? formatShort(range.desde)
      : `${formatShort(range.desde)} – ${formatShort(range.hasta)}`;
    return `Periodo · ${label}`;
  }

  protected monthlyTitle(summary: CampanaGastoResumenMensualResponse | null): string {
    if (!summary) return 'Mes actual';
    return `Mes actual · ${String(summary.mes).padStart(2, '0')}/${summary.anio}`;
  }

  protected count(value: number | null | undefined): string {
    return value === null || value === undefined ? '—' : String(value);
  }

  protected percent(numerator: number | null | undefined, denominator: number | null | undefined): string {
    if (numerator === null || numerator === undefined || denominator === null || denominator === undefined || denominator <= 0) {
      return '—';
    }
    return `${((numerator / denominator) * 100).toLocaleString('es-PE', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}%`;
  }

  /** Monto que puede no llegar (el cashback solo viene con permiso del dashboard financiero). */
  protected optionalMoney(value: number | null | undefined): string {
    return value === null || value === undefined ? '—' : this.facade.money(value);
  }

  /**
   * Semáforo de costos unitarios (sobre el valor redondeado que se muestra):
   * lead/contacto: azul < S/ 8, amarillo < S/ 12, rojo desde 12;
   * preventa/venta: azul < S/ 40, amarillo < S/ 60, rojo desde 60.
   */
  protected costToneClass(
    total: number | null | undefined,
    quantity: number | null | undefined,
    kind: 'lead' | 'conversion'
  ): string {
    if (total === null || total === undefined || quantity === null || quantity === undefined || quantity <= 0) {
      return '';
    }
    const cost = Math.round((total / quantity) * 100) / 100;
    const [ok, warn] = COST_TONE_LIMITS[kind];
    const tone = cost < ok ? 'ok' : cost < warn ? 'warn' : 'bad';
    return `finance-tone finance-tone--${tone}`;
  }

  protected moneyPer(total: number | null | undefined, quantity: number | null | undefined): string {
    if (total === null || total === undefined || quantity === null || quantity === undefined || quantity <= 0) {
      return '—';
    }
    return this.facade.money(total / quantity);
  }

  protected reportConversion(row: FinanceRow, type: 'preventa' | 'venta'): string {
    return type === 'preventa' ? row.conversionPreventas : row.conversionVentas;
  }

  protected realConversion(row: FinanceRow, type: 'preventa' | 'venta'): string {
    return type === 'preventa' ? row.conversionPreventasReales : row.conversionVentasReales;
  }

  protected allowIntegerInput(event: KeyboardEvent): void {
    if (['Backspace', 'Delete', 'Tab', 'Enter', 'ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key) || event.ctrlKey || event.metaKey || /^\d$/.test(event.key)) return;
    event.preventDefault();
  }

  protected allowDecimalInput(event: KeyboardEvent): void {
    if (['Backspace', 'Delete', 'Tab', 'Enter', 'ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key) || event.ctrlKey || event.metaKey || /^\d$/.test(event.key)) return;
    if ((event.key === ',' || event.key === '.') && !/[,.]/.test((event.target as HTMLInputElement)?.value ?? '')) return;
    event.preventDefault();
  }

  protected onPeriodChange(value: MetricsPeriodo): void {
    void this.facade.onPeriodChange(value);
  }

  protected onRangeChange(value: MetricsRango): void {
    void this.facade.onRangeChange(value);
  }

  protected onProviderChange(value: number | null): void {
    void this.facade.onProviderChange(value);
  }

  protected onExpensePeriodChange(value: MetricsPeriodo): void {
    void this.facade.onExpensePeriodChange(value);
  }

  protected onExpenseRangeChange(value: MetricsRango): void {
    void this.facade.onExpenseRangeChange(value);
  }

  protected onExpenseProviderChange(value: number | null): void {
    void this.facade.onExpenseProviderChange(value);
  }

  protected onExpenseCampaignChange(value: number | null): void {
    this.facade.onExpenseCampaignChange(value);
  }

  protected onRechargePeriodChange(value: MetricsPeriodo): void {
    void this.facade.onRechargePeriodChange(value);
  }

  protected onRechargeRangeChange(value: MetricsRango): void {
    void this.facade.onRechargeRangeChange(value);
  }

  protected onRechargeProviderChange(value: number | null): void {
    void this.facade.onRechargeProviderChange(value);
  }

  protected onRechargeAccountChange(value: number | null): void {
    this.facade.onRechargeAccountChange(value);
  }

  protected isEditableSnapshot(row: SnapshotFinanceRow, last: boolean): boolean {
    return row.id !== null && row.id !== undefined && (last || this.facade.historyRowsAreDailyClosures());
  }
}
