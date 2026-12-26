import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { DialogModule } from 'primeng/dialog';
import { ModalidadContrato } from '../../services/admin-comision-venta.service';
import {
  AsesorSemanaVM,
  PreventaInstalacionFacade,
  ProveedorSemanal
} from '../../facades/preventa-instalacion.facade';

const MODALIDAD_LABELS: Record<ModalidadContrato, string> = {
  PART_TIME: 'Part Time',
  SEMI_FULL: 'Semi Full',
  FULL_TIME: 'Full Time',
  SUPER_FULL: 'Super Full'
};

const MODALIDAD_CORTA: Record<ModalidadContrato, string> = {
  PART_TIME: 'Part',
  SEMI_FULL: 'Semi',
  FULL_TIME: 'Full',
  SUPER_FULL: 'Super'
};

const DIAS = ['Dom', 'Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb'];

@Component({
  selector: 'app-preventa-instalacion-panel',
  imports: [DecimalPipe, DialogModule],
  providers: [PreventaInstalacionFacade],
  templateUrl: './preventa-instalacion-panel.component.html',
  styleUrl: './preventa-instalacion-panel.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PreventaInstalacionPanelComponent {
  protected readonly facade = inject(PreventaInstalacionFacade);
  protected readonly pagoPorVenta = this.facade.pagoPorVenta;
  /** Regla de cuotas tal como la aplica el backend, en el orden de las modalidades. */
  protected readonly reglaCuotas = computed(() => {
    const cuotas = this.facade.cuotasPorModalidad();
    if (!cuotas) return '';
    return (Object.keys(MODALIDAD_LABELS) as ModalidadContrato[])
      .filter(m => cuotas[m] !== undefined)
      .map(m => `${MODALIDAD_LABELS[m]}: ${cuotas[m]}`)
      .join(' · ');
  });

  protected seleccionarProveedor(regla: ProveedorSemanal): void {
    this.facade.seleccionarProveedor(regla);
  }

  /** "Sáb 12/12" */
  protected diaCorto(iso: string): string {
    const [y, m, d] = iso.split('-').map(Number);
    return `${DIAS[new Date(y, m - 1, d).getDay()]} ${String(d).padStart(2, '0')}/${String(m).padStart(2, '0')}`;
  }

  protected fecha(value: string | null): string {
    if (!value) return '—';
    const [year, month, day] = value.split('-');
    return `${day}/${month}/${year}`;
  }

  protected texto(value: string | null | undefined): string {
    return value?.trim() || '—';
  }

  /** "Semi Full", "Part → Semi" o "Sin contrato". */
  protected modalidadResumen(a: AsesorSemanaVM): string {
    if (a.tramos.length === 0) return 'Sin contrato';
    if (a.tramos.length === 1) return MODALIDAD_LABELS[a.tramos[0].modalidad];
    const secuencia: ModalidadContrato[] = [];
    for (const t of a.tramos) {
      if (secuencia[secuencia.length - 1] !== t.modalidad) secuencia.push(t.modalidad);
    }
    return secuencia.map(m => MODALIDAD_CORTA[m]).join(' → ');
  }

  /** "3 + 4 d" (cambio de modalidad) o "5 de 7 d" (ingreso/cese). */
  protected diasProrrateo(a: AsesorSemanaVM): string {
    const dias = a.tramos.map(t => t.dias).join(' + ');
    return a.diasConContrato < 7 ? `${dias} de 7 d` : `${dias} d`;
  }

  protected detalleModalidad(a: AsesorSemanaVM): string | null {
    if (a.tramos.length === 0) return 'Sin contrato vigente en esta semana';
    if (!a.prorrateado) return null;
    const lineas = a.tramos.map(t =>
      `${MODALIDAD_LABELS[t.modalidad]}: ${this.diaCorto(t.desde)} – ${this.diaCorto(t.hasta)} (${t.dias} d)`
    );
    if (a.diasConContrato < 7) lineas.push(`Sin contrato: ${7 - a.diasConContrato} d`);
    return lineas.join('\n');
  }

  /** Ventas mínimas para cumplir (las ventas son enteras). */
  protected cuotaMinima(cuota: number): number {
    return Math.ceil(cuota - 1e-9);
  }
}
