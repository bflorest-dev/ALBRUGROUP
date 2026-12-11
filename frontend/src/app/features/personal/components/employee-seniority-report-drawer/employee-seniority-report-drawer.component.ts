import { ChangeDetectionStrategy, Component, effect, inject, input, output, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { EmpleadoAntiguedadResponse } from '../../../../shared/models/rrhh/empleado-antiguedad-response';
import { PersonalReportsService } from '../../services/personal-reports.service';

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
  readonly closed = output<void>();

  protected readonly loading = signal(false);
  protected readonly exporting = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly report = signal<EmpleadoAntiguedadResponse[]>([]);

  constructor() {
    effect(() => {
      const isVisible = this.visible();
      if (isVisible && !this.lastVisible) {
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
      const rows = await firstValueFrom(this.reportsService.getAntiguedad());
      this.report.set(rows);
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
      const blob = await firstValueFrom(this.reportsService.exportAntiguedad());
      this.reportsService.downloadBlob(blob, `reporte-antiguedad-${this.today()}.xlsx`);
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

  protected display(value: string | null): string {
    return value?.trim() || 'Sin dato';
  }

  private today(): string {
    return new Date().toISOString().slice(0, 10);
  }
}
