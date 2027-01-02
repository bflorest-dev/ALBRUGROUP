import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { PaginatorModule } from 'primeng/paginator';
import { TableModule } from 'primeng/table';
import { TooltipModule } from 'primeng/tooltip';
import { LeadCommentsPopoverComponent } from '../../../../shared/components/lead-comments-popover/lead-comments-popover.component';
import { providerLogo } from '../../../../shared/utils/provider-logo';
import { VisualLeadPostventa, semColor, semAbrev, semLabel, shortName } from '../../models/postventa.vm';

/** Tabla presentacional: datos y eventos; la página/facade gobiernan consultas y filtros. */
@Component({
  selector: 'app-postventa-board',
  imports: [PaginatorModule, TableModule, TooltipModule, LeadCommentsPopoverComponent],
  templateUrl: './postventa-board.component.html',
  styleUrl: './postventa-board.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PostventaBoardComponent {
  readonly rows = input<VisualLeadPostventa[]>([]);
  readonly loading = input(false);
  readonly pageNumber = input(0);
  readonly pageSize = input(12);
  readonly totalRows = input(0);
  readonly sortBy = input('fechaInstalacion');
  readonly direction = input<'asc' | 'desc'>('desc');
  readonly mostrarExpediente = input(false);
  readonly usarCortesWin = input(false);
  readonly mostrarVencimientoGrupo = input(false);
  readonly gestionar = output<VisualLeadPostventa>();
  readonly pageChange = output<number>();
  readonly sortChange = output<string>();
  protected readonly semColor = semColor;
  protected readonly semAbrev = semAbrev;
  protected readonly semLabel = semLabel;
  protected readonly shortName = shortName;
  protected readonly providerLogo = providerLogo;
  protected isClaroProvider(provider?: string | null): boolean { return provider?.trim().toUpperCase() === 'CLARO'; }
  protected hasComments(row: VisualLeadPostventa): boolean {
    return [row.comentarioPreventa, row.comentarioValidaciones, row.comentarioSeguimiento, row.comentario]
      .some((value) => String(value ?? '').trim().length > 0);
  }
  protected sortIcon(field: string): string {
    return this.sortBy() !== field ? 'ti ti-arrows-sort' : this.direction() === 'desc' ? 'ti ti-sort-descending' : 'ti ti-sort-ascending';
  }
  protected gestionarConTeclado(event: Event, row: VisualLeadPostventa): void {
    if (event.target !== event.currentTarget) return;
    event.preventDefault();
    this.gestionar.emit(row);
  }
  protected formatDate(date?: string | null): string {
    if (!date) return '—';
    const d = date.slice(0, 10).split('-');
    if (d.length < 3) return date;
    return `${d[2]}/${d[1]}/${d[0].slice(2)}`;
  }

  protected formatCiclo(row: VisualLeadPostventa): string {
    if (this.usarCortesWin()) return row.numeroCorteBase == null ? 'Sin corte' : `Corte ${row.numeroCorteBase}`;
    return row.ciclo == null ? 'Sin ciclo' : `Ciclo ${row.ciclo}`;
  }

  protected pagoLabel(row: VisualLeadPostventa): string {
    return `Pago del recibo ${row.numeroPeriodoVigente ?? 'sin registrar'}: ${semLabel(row.estadoPago)}`;
  }

  protected formatMonto(value?: number | null): string {
    if (value == null) return '—';
    return `S/ ${value.toFixed(2)}`;
  }

  protected countAdicionales(adicionales?: string | null): number {
    if (!adicionales) return 0;
    return adicionales.split(',').length;
  }

  protected formatGestionDate(date?: string | null): string {
    if (!date) return 'Sin gestión';
    const d = new Date(date);
    const dd = String(d.getDate()).padStart(2, '0');
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const yy = String(d.getFullYear()).slice(2);
    const hh = String(d.getHours()).padStart(2, '0');
    const min = String(d.getMinutes()).padStart(2, '0');
    const ampm = d.getHours() >= 12 ? 'PM' : 'AM';
    const h12 = d.getHours() % 12 || 12;
    return `${dd}/${mm}/${yy} ${h12}:${min}${ampm}`;
  }
}
