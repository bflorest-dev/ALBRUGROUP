import { Injectable, computed, inject, signal } from '@angular/core';
import { catchError, of } from 'rxjs';
import { LeadDetalleResponse } from '../../../shared/models/preventa/preventa.models';
import { formatLocalDate, localToday } from '../../../shared/utils/metrics-period';
import { SessionService } from '../../../core/services/session.service';
import { DashboardVentaService, ProveedorRef } from '../services/dashboard-venta.service';
import { LeadPreventaInstalacionRow, PreventaInstalacionService } from '../services/preventa-instalacion.service';
import {
  AdminComisionVentaService,
  ComisionExcluido,
  ComisionSemanalAdminResponse,
  ComisionSemanalAsesor
} from '../services/admin-comision-venta.service';

// El cálculo de la comisión semanal vive SOLO en el backend (lead-service ComisionCalculadora), el mismo que
// usa "Mi comisión" del asesor. Este facade solo navega semanas, carga y muestra.

export type ProveedorSemanal = 'WIN' | 'CLARO';

/** Día en que empieza la semana operativa de cada proveedor (Date.getDay: 5 = viernes, 6 = sábado). Solo navegación. */
const INICIO_SEMANA: Record<ProveedorSemanal, number> = { WIN: 6, CLARO: 5 };

const DIAS_SEMANA = 7;

export type AsesorSemanaVM = ComisionSemanalAsesor;
export type AsesorExcluidoSemanaVM = ComisionExcluido;

export interface SemanaVM {
  inicio: string;
  fin: string;
}

@Injectable()
export class PreventaInstalacionFacade {
  private readonly service = inject(PreventaInstalacionService);
  private readonly comisionService = inject(AdminComisionVentaService);
  private readonly dashboardVentaService = inject(DashboardVentaService);
  private readonly sessionService = inject(SessionService);

  readonly proveedores = signal<(ProveedorRef & { regla: ProveedorSemanal })[]>([]);
  readonly proveedor = signal<ProveedorSemanal>('WIN');
  /** Inicio (ISO) de la semana consultada; null hasta conocer el proveedor. */
  private readonly _inicioSemana = signal<string | null>(null);
  private readonly _response = signal<ComisionSemanalAdminResponse | null>(null);
  readonly isLoading = signal(false);
  readonly errorMessage = signal('');

  // Detalle de leads por asesor (fila expandida)
  readonly asesorAbierto = signal<number | null>(null);
  readonly leadsAsesor = signal<LeadPreventaInstalacionRow[]>([]);
  readonly leadsLoading = signal(false);
  readonly leadsError = signal('');
  private leadsRequestId = 0;
  private cargaRequestId = 0;

  // Detalle de un lead (diálogo)
  readonly detalle = signal<LeadDetalleResponse | null>(null);
  readonly detalleLoading = signal(false);
  readonly detalleError = signal('');

  readonly esAdmin = computed(() => this.sessionService.getActiveRole() === 'ADMINISTRADOR');

  readonly proveedorRef = computed(() => this.proveedores().find(p => p.regla === this.proveedor()) ?? null);

  readonly semana = computed<SemanaVM | null>(() => {
    const inicio = this._inicioSemana();
    return inicio ? { inicio, fin: sumarDias(inicio, DIAS_SEMANA - 1) } : null;
  });

  readonly enCurso = computed(() => {
    const s = this.semana();
    return !!s && localToday() <= s.fin;
  });

  readonly canGoNext = computed(() => {
    const s = this.semana();
    return !!s && sumarDias(s.fin, 1) <= localToday();
  });

  readonly excluidosPorBaja = computed<AsesorExcluidoSemanaVM[]>(() => this._response()?.excluidosPorBaja ?? []);
  readonly asesores = computed<AsesorSemanaVM[]>(() => this._response()?.asesores ?? []);
  readonly ventasSinAsesor = computed(() => this._response()?.ventasSinAsesor ?? 0);
  readonly totalPago = computed(() => this._response()?.totalPago ?? 0);
  readonly totalVentas = computed(() => this._response()?.totalVentas ?? 0);
  readonly asesoresQueCumplen = computed(() => this._response()?.asesoresQueCumplen ?? 0);
  readonly pagoPorVenta = computed(() => this._response()?.pagoPorVenta ?? null);
  readonly cuotasPorModalidad = computed(() => this._response()?.cuotasPorModalidad ?? null);

  constructor() {
    this.dashboardVentaService.obtenerProveedores()
      .pipe(catchError(() => of([] as ProveedorRef[])))
      .subscribe(proveedores => {
        const conRegla = proveedores
          .map(p => ({ ...p, regla: reglaDe(p.nombre) }))
          .filter((p): p is ProveedorRef & { regla: ProveedorSemanal } => p.regla !== null);
        this.proveedores.set(conRegla);
        if (conRegla.length === 0) {
          this.errorMessage.set('No hay proveedores con semana operativa (WIN o CLARO) para tu usuario.');
          return;
        }
        const inicial = conRegla.find(p => p.regla === this.proveedor()) ?? conRegla[0];
        this.proveedor.set(inicial.regla);
        this._inicioSemana.set(ultimaSemanaCerrada(inicial.regla));
        this.cargar();
      });
  }

  seleccionarProveedor(regla: ProveedorSemanal): void {
    if (regla === this.proveedor() || !this.proveedores().some(p => p.regla === regla)) return;
    // Semana "equivalente": la del otro proveedor que contiene el día central de la vista (comparten 6 de 7 días,
    // en ambos sentidos: WIN sáb 12 – vie 18 ↔ CLARO vie 11 – jue 17).
    const s = this.semana();
    const centro = s ? sumarDias(s.inicio, 3) : localToday();
    this.proveedor.set(regla);
    this._inicioSemana.set(inicioSemana(centro, regla));
    this.cargar();
  }

  semanaAnterior(): void {
    const s = this.semana();
    if (!s) return;
    this._inicioSemana.set(sumarDias(s.inicio, -DIAS_SEMANA));
    this.cargar();
  }

  semanaSiguiente(): void {
    const s = this.semana();
    if (!s || !this.canGoNext()) return;
    this._inicioSemana.set(sumarDias(s.inicio, DIAS_SEMANA));
    this.cargar();
  }

  irASemanaActual(): void {
    this._inicioSemana.set(inicioSemana(localToday(), this.proveedor()));
    this.cargar();
  }

  recargar(): void {
    this.cargar();
  }

  cargar(): void {
    const s = this.semana();
    const prov = this.proveedorRef();
    if (!s || !prov) return;
    const requestId = ++this.cargaRequestId;
    this.cerrarAsesor();
    this.isLoading.set(true);
    this.errorMessage.set('');

    this.comisionService.obtenerComisionSemanal(s.inicio, prov.id).subscribe({
      next: response => {
        if (requestId !== this.cargaRequestId) return;
        this._response.set(response);
        this.isLoading.set(false);
      },
      error: () => {
        if (requestId !== this.cargaRequestId) return;
        this._response.set(null);
        this.errorMessage.set('No se pudo cargar Comisión Semanal.');
        this.isLoading.set(false);
      }
    });
  }

  /** Abre/cierra la lista de leads "misma semana" de un asesor. */
  alternarAsesor(idAsesor: number): void {
    if (this.asesorAbierto() === idAsesor) {
      this.cerrarAsesor();
      return;
    }
    const s = this.semana();
    const prov = this.proveedorRef();
    if (!s || !prov) return;
    const requestId = ++this.leadsRequestId;
    this.asesorAbierto.set(idAsesor);
    this.leadsAsesor.set([]);
    this.leadsError.set('');
    this.leadsLoading.set(true);
    this.service.listar({
      ...this.filtroSemana(s, prov.id),
      idAsesorPreventa: idAsesor,
      pageNumber: 0,
      pageSize: 100
    }).subscribe({
      next: report => {
        if (requestId !== this.leadsRequestId) return;
        this.leadsAsesor.set(report.detalle.content);
        this.leadsLoading.set(false);
      },
      error: () => {
        if (requestId !== this.leadsRequestId) return;
        this.leadsError.set('No se pudieron cargar los leads del asesor.');
        this.leadsLoading.set(false);
      }
    });
  }

  cerrarAsesor(): void {
    this.leadsRequestId++;
    this.asesorAbierto.set(null);
    this.leadsAsesor.set([]);
    this.leadsError.set('');
    this.leadsLoading.set(false);
  }

  abrirDetalle(idLead: number): void {
    this.detalleLoading.set(true);
    this.detalleError.set('');
    this.detalle.set(null);
    this.service.obtenerDetalle(idLead).subscribe({
      next: detalle => {
        this.detalle.set(detalle);
        this.detalleLoading.set(false);
      },
      error: () => {
        this.detalleError.set(`No se pudo cargar el detalle del lead ${idLead}.`);
        this.detalleLoading.set(false);
      }
    });
  }

  cerrarDetalle(): void {
    this.detalle.set(null);
    this.detalleError.set('');
  }

  private filtroSemana(s: SemanaVM, idProveedor: number) {
    return {
      fechaPreventaDesde: s.inicio,
      fechaPreventaHasta: s.fin,
      fechaInstalacionDesde: s.inicio,
      fechaInstalacionHasta: s.fin,
      idProveedor,
      estadoPostventa: null,
      sinEstadoPostventa: false,
      cumpleMismaSemana: true,
      estadoCumplimientoSemana: null,
      sortBy: 'fechaPreventa',
      direction: 'desc' as const
    };
  }
}

function reglaDe(nombre: string): ProveedorSemanal | null {
  const n = nombre.trim().toUpperCase();
  return n === 'WIN' || n === 'CLARO' ? n : null;
}

function parseLocal(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}

function sumarDias(iso: string, dias: number): string {
  const d = parseLocal(iso);
  d.setDate(d.getDate() + dias);
  return formatLocalDate(d);
}

/** Inicio de la semana operativa del proveedor que contiene la fecha. */
function inicioSemana(fecha: string, regla: ProveedorSemanal): string {
  const dow = parseLocal(fecha).getDay();
  return sumarDias(fecha, -((dow - INICIO_SEMANA[regla] + 7) % 7));
}

/** Semana a pagar por defecto: la última que ya cerró. */
function ultimaSemanaCerrada(regla: ProveedorSemanal): string {
  return sumarDias(inicioSemana(localToday(), regla), -DIAS_SEMANA);
}
