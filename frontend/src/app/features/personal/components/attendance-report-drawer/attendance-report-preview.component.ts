import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TableModule } from 'primeng/table';
import { MetricasAsistencia } from '../../../../shared/models/schedule/cumplimiento-response';

export interface AttendanceReportPreviewRow {
  id: number;
  nombre: string;
  documento: string;
  metricas?: MetricasAsistencia;
}

@Component({
  selector: 'app-attendance-report-preview',
  imports: [TableModule],
  templateUrl: './attendance-report-preview.component.html',
  styleUrl: './attendance-report-preview.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AttendanceReportPreviewComponent {
  readonly rows = input.required<AttendanceReportPreviewRow[]>();

  protected readonly columns = [
    { key: 'presentes', label: 'Presentes', kind: 'count' },
    { key: 'faltas', label: 'Faltas', kind: 'count' },
    { key: 'tardanzas', label: 'Tardanzas', kind: 'count' },
    { key: 'objetivo', label: 'Horas objetivo', kind: 'time' },
    { key: 'programadas', label: 'Horas programadas', kind: 'time' },
    { key: 'marcacionales', label: 'Horas marcacionales', kind: 'time' },
    { key: 'operativas', label: 'Horas operativas', kind: 'time' },
    { key: 'balanceMarcacional', label: 'Balance marcacional', kind: 'balance' },
    { key: 'balanceOperacional', label: 'Balance operacional', kind: 'balance' }
  ] as const;

  protected formatDuration(value: number | undefined): string {
    if (value == null) return '—';
    const minutes = Math.abs(value);
    const hours = Math.floor(minutes / 60);
    const remainder = minutes % 60;
    const duration = hours === 0 && remainder > 0
      ? `${remainder} min`
      : `${hours} h${remainder ? ` ${remainder} min` : ''}`;
    return value < 0 ? `−${duration}` : duration;
  }
}
