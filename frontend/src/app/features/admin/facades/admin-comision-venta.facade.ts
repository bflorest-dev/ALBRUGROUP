import { Injectable, computed, inject, signal } from '@angular/core';
import {
  AdminComisionVentaService,
  ComisionExcluido,
  ComisionMensualAdminResponse,
  ComisionMensualAsesor,
  ComisionMensualCorte,
  ComisionMensualTotal,
  ComisionVentaAuditEstado,
  ComisionVentaDetalleLead,
  ComisionVentaDetalleResponse,
  ModalidadContrato
} from '../services/admin-comision-venta.service';

// El cálculo de la comisión vive SOLO en el backend (lead-service ComisionCalculadora), el mismo que usa
// "Mi comisión" del asesor. Este facade solo carga, navega y arma la auditoría: no calcula montos.

export type Modalidad = ModalidadContrato;
export type AsesorCorteVM = ComisionMensualAsesor;
export type CorteVM = ComisionMensualCorte;
export type AsesorExcluidoVM = ComisionExcluido;
export type TotalAsesorVM = ComisionMensualTotal;

export interface ComisionVentaAuditContext {
  proveedor: 'WIN' | 'CLARO';
  mesCorteBase: string;
  numeroCorte: number;
  etiqueta: string;
  idAsesor: number;
  nombreAsesor: string;
  fechaLimiteMorosidad: string | null;
}

const MESES = [
  'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
  'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'
];

@Injectable()
export class AdminComisionVentaFacade {
  private readonly service = inject(AdminComisionVentaService);

  private readonly _mes = signal<{ anio: number; mes: number } | null>(null);
  private readonly _response = signal<ComisionMensualAdminResponse | null>(null);
  private readonly _loading = signal(false);
  private readonly _error = signal<string | null>(null);
  private readonly _auditContext = signal<ComisionVentaAuditContext | null>(null);
  private readonly _auditResponse = signal<ComisionVentaDetalleResponse | null>(null);
  private readonly _auditLoading = signal(false);
  private readonly _auditError = signal<string | null>(null);
  private readonly _auditEstado = signal<ComisionVentaAuditEstado>('TODOS');
  private readonly _auditPage = signal(0);
  private readonly _auditPageSize = signal(12);
  private auditRequestId = 0;
  private cargaRequestId = 0;

  readonly fechaLimiteMorosidad = signal<string | null>(null);

  readonly isLoading = this._loading.asReadonly();
  readonly errorMessage = this._error.asReadonly();
  readonly auditContext = this._auditContext.asReadonly();
  readonly auditResponse = this._auditResponse.asReadonly();
  readonly auditRows = computed<ComisionVentaDetalleLead[]>(() => this._auditResponse()?.content ?? []);
  readonly auditLoading = this._auditLoading.asReadonly();
  readonly auditError = this._auditError.asReadonly();
  readonly auditEstado = this._auditEstado.asReadonly();
  readonly auditPage = this._auditPage.asReadonly();
  readonly auditPageSize = this._auditPageSize.asReadonly();
  readonly auditTotalLeads = computed(() => this._auditResponse()?.totalLeads ?? 0);
  readonly auditTotalValidas = computed(() => this._auditResponse()?.totalValidas ?? 0);
  readonly auditTotalNoValidas = computed(() => this._auditResponse()?.totalNoValidas ?? 0);
  readonly auditTotalElements = computed(() => this._auditResponse()?.totalElements ?? 0);
  readonly auditTotalPages = computed(() => this._auditResponse()?.totalPages ?? 0);
  readonly auditDesde = computed(() => {
    const total = this.auditTotalElements();
    return total === 0 ? 0 : this._auditPage() * this._auditPageSize() + 1;
  });
  readonly auditHasta = computed(() => Math.min(
    (this._auditPage() + 1) * this._auditPageSize(),
    this.auditTotalElements()
  ));

  readonly mesLabel = computed(() => {
    const m = this._mes();
    return m ? `${MESES[m.mes - 1]} ${m.anio}` : '';
  });

  readonly canGoNext = computed(() => {
    const m = this._mes();
    if (!m) return false;
    const hoy = new Date();
    const actual = { anio: hoy.getFullYear(), mes: hoy.getMonth() + 1 };
    return orden(m) < orden(actual);
  });

  /** Sin contrato el día 1 del mes siguiente: no aparecen en los cortes (regla del backend). */
  readonly excluidosPorBaja = computed<AsesorExcluidoVM[]>(() => this._response()?.excluidosPorBaja ?? []);
  readonly cortes = computed<CorteVM[]>(() => this._response()?.cortes ?? []);
  readonly totalesWin = computed<TotalAsesorVM[]>(() => this._response()?.totalesWin ?? []);
  readonly totalesClaro = computed<TotalAsesorVM[]>(() => this._response()?.totalesClaro ?? []);

  setFechaLimiteMorosidad(fecha: string | null): void {
    this.invalidarAuditoria();
    this.fechaLimiteMorosidad.set(fecha);
  }

  start(): void {
    if (!this._response() && !this._loading()) {
      this.cargar(undefined);
    }
  }

  recargar(): void {
    this.invalidarAuditoria();
    this.cargar(this.paramMesActual());
  }

  mesAnterior(): void {
    const m = this._mes();
    if (m) {
      this.invalidarAuditoria();
      this.cargar(paramDe(desplazar(m, -1)));
    }
  }

  mesSiguiente(): void {
    const m = this._mes();
    if (m && this.canGoNext()) {
      this.invalidarAuditoria();
      this.cargar(paramDe(desplazar(m, 1)));
    }
  }

  abrirAuditoria(corte: CorteVM, asesor: AsesorCorteVM, proveedor: 'WIN' | 'CLARO'): void {
    this._auditContext.set({
      proveedor,
      mesCorteBase: corte.mesCorteBase,
      numeroCorte: corte.numeroCorteBase,
      etiqueta: corte.etiqueta,
      idAsesor: asesor.idAsesor,
      nombreAsesor: asesor.nombreAsesor,
      fechaLimiteMorosidad: this.fechaLimiteMorosidad()
    });
    this._auditEstado.set('TODOS');
    this._auditPage.set(0);
    this._auditResponse.set(null);
    this._auditError.set(null);
    this.cargarAuditoria();
  }

  cerrarAuditoria(): void {
    this.invalidarAuditoria();
  }

  reintentarAuditoria(): void {
    this.cargarAuditoria();
  }

  cambiarEstadoAuditoria(estado: ComisionVentaAuditEstado): void {
    this._auditEstado.set(estado);
    this._auditPage.set(0);
    this.cargarAuditoria();
  }

  cambiarPaginaAuditoria(delta: number): void {
    const destino = this._auditPage() + delta;
    if (destino < 0 || destino >= this.auditTotalPages() || this._auditLoading()) return;
    this._auditPage.set(destino);
    this.cargarAuditoria();
  }

  invalidarAuditoria(): void {
    this.auditRequestId++;
    this._auditContext.set(null);
    this._auditResponse.set(null);
    this._auditError.set(null);
    this._auditLoading.set(false);
  }

  private paramMesActual(): string | undefined {
    const m = this._mes();
    return m ? paramDe(m) : undefined;
  }

  private cargarAuditoria(): void {
    const contexto = this._auditContext();
    if (!contexto) return;
    const requestId = ++this.auditRequestId;
    this._auditLoading.set(true);
    this._auditError.set(null);
    this.service.obtenerDetalleVentasPorCorte({
      mesCorteBase: contexto.mesCorteBase,
      numeroCorte: contexto.numeroCorte,
      proveedor: contexto.proveedor,
      idAsesor: contexto.idAsesor,
      fechaLimiteMorosidad: contexto.fechaLimiteMorosidad,
      estado: this._auditEstado(),
      pageNumber: this._auditPage(),
      pageSize: this._auditPageSize()
    }).subscribe({
      next: (response) => {
        if (requestId !== this.auditRequestId || this._auditContext() !== contexto) return;
        this._auditResponse.set(response);
        this._auditLoading.set(false);
      },
      error: () => {
        if (requestId !== this.auditRequestId || this._auditContext() !== contexto) return;
        this._auditError.set('No pudimos cargar la auditoría de leads. Intenta nuevamente.');
        this._auditLoading.set(false);
      }
    });
  }

  private cargar(mesComision?: string): void {
    const requestId = ++this.cargaRequestId;
    this._loading.set(true);
    this._error.set(null);
    this.service.obtenerComisionMensual(mesComision, this.fechaLimiteMorosidad()).subscribe({
      next: (response) => {
        if (requestId !== this.cargaRequestId) return;
        this._response.set(response);
        this._mes.set(parseMes(response.mesComision));
        this._loading.set(false);
      },
      error: () => {
        if (requestId !== this.cargaRequestId) return;
        this._error.set('No pudimos cargar las comisiones. Intenta actualizar.');
        this._loading.set(false);
      }
    });
  }
}

function orden(m: { anio: number; mes: number }): number {
  return m.anio * 12 + m.mes;
}

function desplazar(m: { anio: number; mes: number }, meses: number): { anio: number; mes: number } {
  const total = m.anio * 12 + (m.mes - 1) + meses;
  return { anio: Math.floor(total / 12), mes: (total % 12) + 1 };
}

function paramDe(m: { anio: number; mes: number }): string {
  return `${m.anio}-${String(m.mes).padStart(2, '0')}-01`;
}

function parseMes(ymd: string): { anio: number; mes: number } {
  const [anio, mes] = ymd.split('-').map(Number);
  return { anio, mes };
}
