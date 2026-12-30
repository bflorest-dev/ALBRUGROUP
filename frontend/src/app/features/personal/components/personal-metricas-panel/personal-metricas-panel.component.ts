import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, computed, effect, inject, input, untracked } from '@angular/core';
import type { Chart, ChartData, ChartOptions, TooltipModel } from 'chart.js';
import { ChartModule } from 'primeng/chart';
import { PersonalMetricasFacade } from '../../facades/personal-metricas.facade';
import type { MetricaLead } from '../../services/personal-metricas.service';

const MONTH_NAMES = [
  'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
  'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'
];

@Component({
  selector: 'app-personal-metricas-panel',
  standalone: true,
  imports: [ChartModule],
  templateUrl: './personal-metricas-panel.component.html',
  styleUrl: './personal-metricas-panel.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PersonalMetricasPanelComponent {
  readonly employeeId = input(0);
  protected readonly facade = inject(PersonalMetricasFacade);
  private readonly hostElement = inject(ElementRef<HTMLElement>);
  private readonly componentScopeAttribute = this.findComponentScopeAttribute();
  private tooltipElement?: HTMLDivElement;
  private tooltipRow?: ReturnType<PersonalMetricasFacade['rows']>[number];
  private pinnedTooltipIndex: number | null = null;
  private tooltipCanvas?: HTMLCanvasElement;
  private hideTooltipTimer?: ReturnType<typeof setTimeout>;
  private tooltipDocument?: Document;

  protected readonly chartData = computed<ChartData<'line'>>(() => {
    const rows = this.facade.rows();
    return {
      labels: rows.map(row => String(row.day)),
      datasets: [
        {
          label: 'Preventas',
          data: rows.map(row => row.preventas),
          borderColor: '#5b5ce2',
          backgroundColor: '#5b5ce2',
          pointBackgroundColor: '#5b5ce2',
          pointBorderColor: '#ffffff',
          pointBorderWidth: 2,
          borderWidth: 2.5,
          pointRadius: 3,
          pointHoverRadius: 6,
          tension: 0.32,
          fill: false
        },
        {
          label: 'Instaladas',
          data: rows.map(row => row.instaladas),
          borderColor: '#1ca35c',
          backgroundColor: '#1ca35c',
          pointBackgroundColor: '#1ca35c',
          pointBorderColor: '#ffffff',
          pointBorderWidth: 2,
          borderWidth: 2.5,
          pointRadius: 3,
          pointHoverRadius: 6,
          tension: 0.32,
          fill: false
        }
      ]
    };
  });

  protected readonly chartOptions: ChartOptions<'line'> = {
    responsive: true,
    maintainAspectRatio: false,
    interaction: { mode: 'index', intersect: false },
    onClick: (_event, active, chart) => {
      const index = active[0]?.index;
      if (index === undefined) return;
      if (this.pinnedTooltipIndex === index) {
        this.hideTooltip();
        return;
      }
      this.pinnedTooltipIndex = index;
      queueMicrotask(() => {
        if (chart.tooltip && this.pinnedTooltipIndex === index) {
          this.renderExternalTooltip({ chart, tooltip: chart.tooltip as unknown as TooltipModel<'line'> });
        }
      });
    },
    animation: { duration: 220 },
    layout: { padding: { top: 6, right: 8, bottom: 0, left: 0 } },
    plugins: {
      legend: { display: false },
      tooltip: {
        enabled: false,
        external: context => this.renderExternalTooltip(context)
      }
    },
    scales: {
      x: {
        grid: { color: 'rgba(123, 133, 148, 0.16)' },
        border: { display: false },
        ticks: { color: '#7b8594', font: { size: 10 }, maxTicksLimit: 10 }
      },
      y: {
        beginAtZero: true,
        ticks: { color: '#7b8594', font: { size: 10 }, precision: 0, stepSize: 1 },
        grid: { color: 'rgba(123, 133, 148, 0.16)' },
        border: { display: false }
      }
    }
  };

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.hideTooltip();
      this.tooltipDocument?.removeEventListener('scroll', this.onDocumentScroll, true);
      this.tooltipDocument?.removeEventListener('pointerdown', this.onDocumentPointerDown, true);
      this.tooltipDocument?.removeEventListener('keydown', this.onDocumentKeyDown, true);
      this.tooltipDocument?.defaultView?.removeEventListener('resize', this.onWindowResize);
      this.tooltipElement?.remove();
    });
    effect(() => {
      const employeeId = this.employeeId();
      untracked(() => {
        if (employeeId) this.facade.initialize(employeeId);
        else this.facade.reset();
      });
    });
  }

  protected get monthLabel(): string {
    const [year, month] = this.facade.selectedMonth().split('-').map(Number);
    return `${MONTH_NAMES[month - 1]} ${year}`;
  }

  protected prevMonth(): void {
    this.facade.setMonth(this.offsetMonth(-1));
  }

  protected nextMonth(): void {
    this.facade.setMonth(this.offsetMonth(1));
  }

  protected retry(): void {
    this.facade.retry();
  }

  protected barPercent(value: number): number {
    return Math.max(0, Math.min(100, (value / this.facade.maxDailyValue()) * 100));
  }

  private renderExternalTooltip(context: { chart: Chart; tooltip: TooltipModel<'line'> }): void {
    const { chart, tooltip } = context;
    const documentRef = chart.canvas.ownerDocument;
    if (tooltip.opacity === 0) {
      if (this.pinnedTooltipIndex === null) this.scheduleTooltipHide();
      return;
    }

    const index = tooltip.dataPoints[0]?.dataIndex ?? -1;
    if (this.pinnedTooltipIndex !== null && this.pinnedTooltipIndex !== index) return;
    const row = this.facade.rows()[index];
    if (!row) return;
    this.cancelTooltipHide();
    const tooltipElement = this.getTooltipElement(documentRef);
    this.tooltipCanvas = chart.canvas;
    if (this.tooltipRow !== row) {
      tooltipElement.replaceChildren(
        this.createTooltipSummary(documentRef, row),
        this.createTooltipLeadList(documentRef, row)
      );
      tooltipElement.scrollTop = 0;
      this.tooltipRow = row;
    }
    tooltipElement.style.visibility = 'visible';
    tooltipElement.setAttribute('aria-hidden', 'false');

    const canvasRect = chart.canvas.getBoundingClientRect();
    const caretX = tooltip.caretX + canvasRect.left;
    const caretY = tooltip.caretY + canvasRect.top;
    const viewportWidth = documentRef.documentElement.clientWidth;
    const viewportHeight = documentRef.documentElement.clientHeight;
    const margin = 12;
    const width = tooltipElement.offsetWidth;
    const height = tooltipElement.offsetHeight;
    const left = Math.max(margin, Math.min(caretX - width / 2, viewportWidth - width - margin));
    const above = caretY - height - 14;
    const below = caretY + 14;
    const preferredTop = above >= margin ? above : below;
    const top = Math.max(margin, Math.min(preferredTop, viewportHeight - height - margin));
    tooltipElement.style.left = `${left}px`;
    tooltipElement.style.top = `${top}px`;
  }

  private getTooltipElement(documentRef: Document): HTMLDivElement {
    if (this.tooltipElement) return this.tooltipElement;
    const element = this.createTooltipElement(documentRef, 'div', 'metricas-chart-tooltip') as HTMLDivElement;
    element.setAttribute('role', 'region');
    element.setAttribute('aria-label', 'Detalle del día');
    element.setAttribute('aria-hidden', 'true');
    element.tabIndex = 0;
    element.addEventListener('mouseenter', () => this.cancelTooltipHide());
    element.addEventListener('mouseleave', () => this.scheduleTooltipHide());
    element.addEventListener('focusin', () => this.cancelTooltipHide());
    element.addEventListener('focusout', () => this.scheduleTooltipHide());
    element.addEventListener('keydown', event => {
      if (event.key === 'Escape') this.hideTooltip();
    });
    documentRef.body.appendChild(element);
    this.tooltipElement = element;
    this.tooltipDocument = documentRef;
    documentRef.addEventListener('scroll', this.onDocumentScroll, true);
    documentRef.addEventListener('pointerdown', this.onDocumentPointerDown, true);
    documentRef.addEventListener('keydown', this.onDocumentKeyDown, true);
    documentRef.defaultView?.addEventListener('resize', this.onWindowResize);
    return element;
  }

  private readonly onDocumentScroll = (event: Event): void => {
    if (event.target !== this.tooltipElement) this.hideTooltip();
  };

  private readonly onWindowResize = (): void => this.hideTooltip();

  private readonly onDocumentPointerDown = (event: Event): void => {
    const target = event.target as Node | null;
    if (this.pinnedTooltipIndex !== null && target && target !== this.tooltipCanvas && !this.tooltipElement?.contains(target)) {
      this.hideTooltip();
    }
  };

  private readonly onDocumentKeyDown = (event: KeyboardEvent): void => {
    if (event.key === 'Escape') this.hideTooltip();
  };

  private cancelTooltipHide(): void {
    if (this.hideTooltipTimer !== undefined) clearTimeout(this.hideTooltipTimer);
    this.hideTooltipTimer = undefined;
  }

  private scheduleTooltipHide(): void {
    if (this.pinnedTooltipIndex !== null) return;
    this.cancelTooltipHide();
    this.hideTooltipTimer = setTimeout(() => {
      const element = this.tooltipElement;
      if (element?.matches(':hover') || element?.contains(element.ownerDocument.activeElement)) return;
      this.hideTooltip();
    }, 250);
  }

  private hideTooltip(): void {
    this.cancelTooltipHide();
    this.pinnedTooltipIndex = null;
    if (this.tooltipElement) {
      this.tooltipElement.style.visibility = 'hidden';
      this.tooltipElement.setAttribute('aria-hidden', 'true');
    }
    this.tooltipRow = undefined;
  }

  private createTooltipSummary(documentRef: Document, row: ReturnType<PersonalMetricasFacade['rows']>[number]): HTMLDivElement {
    const summary = this.createTooltipElement(documentRef, 'div', 'metricas-tooltip-summary') as HTMLDivElement;
    summary.append(
      this.createTooltipMetric(documentRef, 'preventa', 'Preventas', row.preventas),
      this.createTooltipDay(documentRef, row),
      this.createTooltipMetric(documentRef, 'instalada', 'Instaladas', row.instaladas)
    );
    return summary;
  }

  private createTooltipMetric(documentRef: Document, kind: 'preventa' | 'instalada', label: string, value: number): HTMLDivElement {
    const metric = this.createTooltipElement(documentRef, 'div', 'metricas-tooltip-metric') as HTMLDivElement;

    const indicator = this.createTooltipElement(
      documentRef,
      'span',
      `metricas-tooltip-indicator metricas-tooltip-indicator--${kind}`
    );
    indicator.setAttribute('aria-hidden', 'true');

    const text = this.createTooltipElement(documentRef, 'span', '');
    text.textContent = `${label}: ${value}`;
    metric.append(indicator, text);
    return metric;
  }

  private createTooltipDay(documentRef: Document, row: ReturnType<PersonalMetricasFacade['rows']>[number]): HTMLDivElement {
    const day = this.createTooltipElement(documentRef, 'div', 'metricas-tooltip-day') as HTMLDivElement;
    day.textContent = `Día ${row.day} · ${this.capitalize(row.weekday)}`;
    return day;
  }

  private createTooltipLeadList(documentRef: Document, row: ReturnType<PersonalMetricasFacade['rows']>[number]): HTMLDivElement {
    const list = this.createTooltipElement(documentRef, 'div', 'metricas-tooltip-leads') as HTMLDivElement;
    const preventasSection = this.createTooltipLeadSection(
      documentRef,
      'Detalle de preventas',
      row.leads,
      'Sin preventas en este punto'
    );
    const ventasSection = this.createTooltipLeadSection(
      documentRef,
      'Detalle de ventas',
      row.leads.filter(lead => lead.instalada),
      'Sin ventas en este punto'
    );

    list.append(preventasSection, ventasSection);
    return list;
  }

  private createTooltipLeadSection(
    documentRef: Document,
    title: string,
    leads: MetricaLead[],
    emptyLabel: string
  ): HTMLDivElement {
    const section = this.createTooltipElement(documentRef, 'section', 'metricas-tooltip-section') as HTMLDivElement;
    const heading = this.createTooltipElement(documentRef, 'div', 'metricas-tooltip-section-title');
    heading.textContent = title;
    section.appendChild(heading);

    if (!leads.length) {
      const empty = this.createTooltipElement(
        documentRef,
        'div',
        'metricas-tooltip-lead metricas-tooltip-lead--empty'
      );
      empty.textContent = emptyLabel;
      section.appendChild(empty);
      return section;
    }

    leads.forEach(lead => {
      const detail = this.createTooltipElement(documentRef, 'div', 'metricas-tooltip-lead');
      detail.textContent = [
        lead.numeroDocumento || 'Sin documento',
        lead.nombreCliente || 'Cliente sin nombre',
        lead.plan || 'Plan sin registrar',
        this.formatMoney(lead.cargoFijo),
        lead.zona || 'Zona sin registrar'
      ].join(' · ');
      section.appendChild(detail);
    });

    return section;
  }

  private createTooltipElement(documentRef: Document, tagName: 'div' | 'span' | 'section', className: string): HTMLElement {
    const element = documentRef.createElement(tagName);
    if (className) element.className = className;
    if (this.componentScopeAttribute) element.setAttribute(this.componentScopeAttribute, '');
    return element;
  }

  private findComponentScopeAttribute(): string {
    const hostAttribute = Array.from(this.hostElement.nativeElement.attributes as Attr[])
      .find(attribute => attribute.name.startsWith('_nghost-'))?.name;
    return hostAttribute?.replace('_nghost-', '_ngcontent-') ?? '';
  }

  private capitalize(value: string): string {
    return value ? value[0].toUpperCase() + value.slice(1) : value;
  }

  private formatMoney(value: number | null): string {
    return value == null ? 'CF sin registro' : `S/ ${value.toFixed(2)}`;
  }

  private offsetMonth(delta: number): string {
    const [year, month] = this.facade.selectedMonth().split('-').map(Number);
    const d = new Date(year, month - 1 + delta, 1);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  }
}
