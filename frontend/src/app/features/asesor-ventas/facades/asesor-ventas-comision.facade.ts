import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { formatLocalDate } from '../../../shared/utils/metrics-period';
import { MiComisionMensual, MiComisionSemanal, MiComisionService } from '../services/mi-comision.service';

/**
 * "Mi Comisión" del asesor: dos cobros independientes, cada uno con su navegación.
 * El cálculo vive en el backend (mismo que los tabs de admin); aquí solo se navega y se presenta.
 */
@Injectable()
export class AsesorVentasComisionFacade {
  private readonly service = inject(MiComisionService);

  readonly semanal = signal<MiComisionSemanal | null>(null);
  readonly semanalLoading = signal(false);
  readonly semanalError = signal('');
  private semanalRequest = 0;

  readonly mensual = signal<MiComisionMensual | null>(null);
  readonly mensualLoading = signal(false);
  readonly mensualError = signal('');
  private mensualRequest = 0;

  readonly totalEstimado = computed(() => {
    const s = this.semanal();
    const m = this.mensual();
    return (s?.pago ?? 0) + (m?.comisionFinal ?? 0);
  });

  start(): void {
    this.cargarSemanal();
    this.cargarMensual();
  }

  semanaAnterior(): void {
    const s = this.semanal();
    if (s) this.cargarSemanal(sumarDias(s.semanaInicio, -7));
  }

  semanaSiguiente(): void {
    const s = this.semanal();
    if (s && !s.enCurso) this.cargarSemanal(sumarDias(s.semanaInicio, 7));
  }

  semanaActual(): void {
    this.cargarSemanal();
  }

  mesAnterior(): void {
    const m = this.mensual();
    if (m) this.cargarMensual(desplazarMes(m.mesComision, -1));
  }

  mesSiguiente(): void {
    const m = this.mensual();
    if (m && !m.estimado) this.cargarMensual(desplazarMes(m.mesComision, 1));
  }

  mesActual(): void {
    this.cargarMensual();
  }

  cargarSemanal(fecha?: string): void {
    const id = ++this.semanalRequest;
    this.semanalLoading.set(true);
    this.semanalError.set('');
    this.service.obtenerSemanal(fecha).subscribe({
      next: resp => {
        if (id !== this.semanalRequest) return;
        this.semanal.set(resp);
        this.semanalLoading.set(false);
      },
      error: (err: unknown) => {
        if (id !== this.semanalRequest) return;
        this.semanalError.set(mensajeError(err, 'No pudimos calcular tu comisión semanal.'));
        this.semanalLoading.set(false);
      }
    });
  }

  cargarMensual(mesComision?: string): void {
    const id = ++this.mensualRequest;
    this.mensualLoading.set(true);
    this.mensualError.set('');
    this.service.obtenerMensual(mesComision).subscribe({
      next: resp => {
        if (id !== this.mensualRequest) return;
        this.mensual.set(resp);
        this.mensualLoading.set(false);
      },
      error: (err: unknown) => {
        if (id !== this.mensualRequest) return;
        this.mensualError.set(mensajeError(err, 'No pudimos calcular tu comisión mensual.'));
        this.mensualLoading.set(false);
      }
    });
  }
}

/** Los 403/400 del backend traen un mensaje para el asesor (sin equipo, sin proveedor, fecha futura). */
function mensajeError(err: unknown, porDefecto: string): string {
  if (err instanceof HttpErrorResponse && (err.status === 400 || err.status === 403)) {
    const msg = err.error?.message;
    if (typeof msg === 'string' && msg.trim()) return msg;
  }
  return `${porDefecto} Intenta nuevamente.`;
}

function sumarDias(iso: string, dias: number): string {
  const [y, m, d] = iso.split('-').map(Number);
  return formatLocalDate(new Date(y, m - 1, d + dias));
}

function desplazarMes(iso: string, meses: number): string {
  const [y, m] = iso.split('-').map(Number);
  return formatLocalDate(new Date(y, m - 1 + meses, 1));
}
