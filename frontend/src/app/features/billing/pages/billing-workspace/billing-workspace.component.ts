import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from 'primeng/button';
import { DrawerModule } from 'primeng/drawer';
import { MessageModule } from 'primeng/message';
import { TableModule } from 'primeng/table';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';
import { PageHeaderComponent } from '../../../../shared/components/page-header/page-header.component';
import { SectionHeaderComponent } from '../../../../shared/components/section-header/section-header.component';
import { BillingModalidad, PlanillaEmpleadoResponse } from '../../services/billing.service';
import { BillingWorkspaceFacade } from './billing-workspace.facade';

type BillingSortColumn = 'nombres' | 'apellidos' | 'modalidad';
type BillingSortDirection = 'ascending' | 'descending';

const MODALITY_SORT_ORDER: Record<BillingModalidad, number> = {
  PARTTIME: 0,
  SEMIFULLTIME: 1,
  FULLTIME: 2,
  SUPERFULLTIME: 3
};

const TEXT_SORT_COLLATOR = new Intl.Collator('es', {
  numeric: true,
  sensitivity: 'base'
});

@Component({
  selector: 'app-billing-workspace',
  imports: [
    FormsModule,
    ButtonModule,
    DrawerModule,
    MessageModule,
    TableModule,
    TagModule,
    TooltipModule,
    PageHeaderComponent,
    SectionHeaderComponent
  ],
  providers: [BillingWorkspaceFacade],
  templateUrl: './billing-workspace.component.html',
  styleUrl: './billing-workspace.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class BillingWorkspaceComponent implements OnInit {
  protected readonly facade = inject(BillingWorkspaceFacade);
  protected readonly sortColumn = signal<BillingSortColumn | null>(null);
  protected readonly sortDirection = signal<BillingSortDirection>('ascending');
  protected readonly sortedRows = computed(() => {
    const column = this.sortColumn();
    const rows = [...this.facade.filteredRows()];

    if (!column) {
      return rows;
    }

    const factor = this.sortDirection() === 'ascending' ? 1 : -1;
    return rows.sort((left, right) => factor * this.compareRows(left, right, column));
  });
  protected readonly sortAnnouncement = computed(() => {
    const column = this.sortColumn();
    if (!column) {
      return '';
    }

    const columnLabel = column === 'nombres' ? 'Nombres' : column === 'apellidos' ? 'Apellidos' : 'Modalidad';
    const directionLabel = column === 'modalidad'
      ? this.sortDirection() === 'ascending' ? 'de menos horas a más horas' : 'de más horas a menos horas'
      : this.sortDirection() === 'ascending' ? 'de A a Z' : 'de Z a A';

    return `Filas ordenadas por ${columnLabel}, ${directionLabel}. ${this.facade.filteredRows().length} filas.`;
  });

  ngOnInit(): void {
    void this.facade.initialize();
  }

  protected onMonthChange(value: string): void {
    void this.facade.onMonthChange(value);
  }

  protected calculate(): void {
    void this.facade.calcular();
  }

  protected approve(): void {
    void this.facade.aprobar();
  }

  protected fullName(row: PlanillaEmpleadoResponse): string {
    return `${row.nombres} ${row.apellidos}`.trim();
  }

  protected toggleSort(column: BillingSortColumn): void {
    if (this.sortColumn() === column) {
      this.sortDirection.update(direction => direction === 'ascending' ? 'descending' : 'ascending');
      return;
    }

    this.sortColumn.set(column);
    this.sortDirection.set('ascending');
  }

  private compareRows(
    left: PlanillaEmpleadoResponse,
    right: PlanillaEmpleadoResponse,
    column: BillingSortColumn
  ): number {
    if (column === 'modalidad') {
      return MODALITY_SORT_ORDER[left.modalidad] - MODALITY_SORT_ORDER[right.modalidad];
    }

    return TEXT_SORT_COLLATOR.compare(left[column], right[column]);
  }

  protected statusSeverity(status: string): 'success' | 'secondary' | 'warn' | 'danger' | 'info' | 'contrast' {
    if (status === 'APROBADO' || status === 'PAGADO') return 'success';
    return 'warn';
  }
}
