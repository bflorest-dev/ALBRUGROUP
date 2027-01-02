import { ChangeDetectionStrategy, Component, effect, inject, input, output, signal, untracked } from '@angular/core';
import { firstValueFrom, timeout } from 'rxjs';
import { ReporteEmpleado } from '../../../../shared/models/rrhh/reporte-empleado';
import { PersonalReportsService } from '../../services/personal-reports.service';

@Component({
  selector: 'app-employee-report-drawer',
  templateUrl: './employee-report-drawer.component.html',
  styleUrls: ['../employee-seniority-report-drawer/employee-seniority-report-drawer.component.scss', './employee-report-drawer.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class EmployeeReportDrawerComponent {
  private readonly reports = inject(PersonalReportsService);
  private requestId = 0;
  readonly visible = input(false);
  readonly theme = input<'light' | 'dark'>('light');
  readonly closed = output<void>();
  protected readonly loading = signal(false);
  protected readonly exporting = signal(false);
  protected readonly error = signal('');
  protected readonly rows = signal<ReporteEmpleado[]>([]);
  protected readonly columns = [
    ['nombreAgencia', 'Nombre de la Agencia'], ['nombres', 'Nombres'],
    ['apellidoPaterno', 'Apellido Paterno'], ['apellidoMaterno', 'Apellido Materno'],
    ['correoPersonal', 'Correo Personal (Email)'], ['celularPersonal', 'Celular Personal (Teléfono)'],
    ['tipoDocumento', 'Tipo de Documento'], ['numeroDocumento', 'Número Documento'],
    ['direccion', 'Dirección'], ['fechaNacimiento', 'Fecha de Nacimiento']
  ] as const;

  constructor() {
    effect(() => {
      const visible = this.visible();
      untracked(() => {
        if (visible) void this.load();
        else { this.requestId++; this.rows.set([]); this.error.set(''); }
      });
    });
  }

  protected async load(): Promise<void> {
    const id = ++this.requestId;
    this.loading.set(true);
    this.error.set('');
    try {
      const rows = await firstValueFrom(this.reports.getEmpleados().pipe(timeout(60000)));
      if (id === this.requestId) this.rows.set(rows);
    } catch {
      if (id === this.requestId) this.error.set('No se pudo cargar el reporte de empleados.');
    } finally {
      if (id === this.requestId) this.loading.set(false);
    }
  }

  protected value(row: ReporteEmpleado, key: typeof this.columns[number][0]): string {
    const value = row[key];
    if (!value) return '—';
    if (key === 'fechaNacimiento') {
      const [year, month, day] = value.split('-');
      return `${day}/${month}/${year}`;
    }
    return value;
  }

  protected async download(): Promise<void> {
    if (this.exporting() || this.loading()) return;
    this.exporting.set(true);
    this.error.set('');
    try {
      const blob = await firstValueFrom(this.reports.exportEmpleados().pipe(timeout(60000)));
      this.reports.downloadBlob(blob, `reporte-empleados-${new Date().toLocaleDateString('sv-SE')}.xlsx`);
    } catch {
      this.error.set('No se pudo descargar el Excel. Intenta nuevamente.');
    } finally { this.exporting.set(false); }
  }
}
