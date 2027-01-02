import { DatePipe } from '@angular/common';
import { InputTextModule } from 'primeng/inputtext';
import { PostventaBoardComponent } from '../../components/postventa-board/postventa-board.component';
import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService, MessageService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { SelectModule } from 'primeng/select';
import { ToastModule } from 'primeng/toast';
import { MetricsPeriodo, PeriodSelectorComponent } from '../../../../shared/components/period-selector/period-selector.component';
import { TreeSelectComponent, TreeSelectSelection } from '../../../../shared/components/tree-select/tree-select.component';
import { MetricsRango } from '../../../../shared/utils/metrics-period';
import { PostventaGestionDrawerComponent } from '../../components/postventa-gestion-drawer/postventa-gestion-drawer.component';
import { PostventaWorkspaceFacade } from '../../facades/postventa-workspace.facade';
import { VisualLeadPostventa } from '../../models/postventa.vm';

@Component({
  selector: 'app-postventa-workspace-page',
  imports: [
    FormsModule, DatePipe, InputTextModule, PostventaBoardComponent,
    ButtonModule,
    ConfirmDialogModule,
    SelectModule,
    ToastModule,
    PeriodSelectorComponent,
    TreeSelectComponent,
    PostventaGestionDrawerComponent
  ],
  providers: [PostventaWorkspaceFacade, MessageService, ConfirmationService],
  templateUrl: './postventa-workspace-page.component.html',
  styleUrl: './postventa-workspace-page.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PostventaWorkspacePageComponent implements OnInit {
  protected readonly facade = inject(PostventaWorkspaceFacade);

  ngOnInit(): void {
    void this.facade.initialize();
  }

  protected onSearchInput(event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.facade.onSearchInput(value);
  }

  protected async onSearchKeydown(event: KeyboardEvent): Promise<void> {
    if (event.key === 'Enter') {
      event.preventDefault();
      await this.facade.buscar();
    }
  }

  protected async onPeriodoChange(periodo: MetricsPeriodo): Promise<void> {
    await this.facade.onPeriodoChange(periodo);
  }

  protected async onRangoChange(rango: MetricsRango): Promise<void> {
    await this.facade.onRangoChange(rango);
  }

  protected async onSemaforoSelectionChange(selection: TreeSelectSelection): Promise<void> {
    await this.facade.onSemaforoSelectionChange(selection);
  }

  protected async onRowClick(row: VisualLeadPostventa): Promise<void> {
    await this.facade.gestionar(row);
  }

}
