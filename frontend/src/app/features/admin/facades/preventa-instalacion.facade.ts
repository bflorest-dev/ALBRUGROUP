import { Injectable, computed, inject, signal } from '@angular/core';
import { catchError, forkJoin, map, of, switchMap } from 'rxjs';
import { LeadDetalleResponse } from '../../../shared/models/preventa/preventa.models';
import { formatLocalDate, localToday } from '../../../shared/utils/metrics-period';
import { SessionService } from '../../../core/services/session.service';
import { DashboardVentaService, ProveedorRef } from '../services/dashboard-venta.service';
import {
  LeadPreventaInstalacionAsesor,
  LeadPreventaInstalacionRow,
  PreventaInstalacionService
} from '../services/preventa-instalacion.service';
import {
  AdminComisionVentaService,
  ModalidadContrato,
  ModalidadMesResponse
} from '../services/admin-comision-venta.service';

// ── Reglas de Comisión Semanal ──
export type ProveedorSemanal = 'WIN' | 'CLARO';

/** Día en que empieza la semana operativa de cada proveedor (Date.getDay: 5 = viernes, 6 = sábado). */
const INICIO_SEMANA: Record<ProveedorSemanal, number> = { WIN: 6, CLARO: 5 };

/** Ventas "misma semana" mínimas por modalidad para comisionar la semana. */
export const CUOTA_SEMANAL: Record<ModalidadContrato, number> = {
  PART_TIME: 14,
  SEMI_FULL: 16,
  FULL_TIME: 21,
  SUPER_FULL: 25
};

/** Pago fijo por cada venta "misma semana" cuando se llega a la cuota. */
export const PAGO_POR_VENTA = 7;

const DIAS_SEMANA = 7;

// ── View models ──
export interface TramoSemanaVM {
  modalidad: ModalidadContrato;
  desde: string;
  hasta: string;
  dias: number;
}

export interface AsesorSemanaVM {
  idAsesor: number;
  nombreAsesor: string;
  ventas: number;
  /** Tramos de contrato dentro de la semana (historial de contratos). */
  tramos: TramoSemanaVM[];
  diasConContrato: number;
  /** Cambio de modalidad, ingreso o cese dentro de la semana. */
  prorrateado: boolean;
  /** Cuota prorrateada exacta; null si no tuvo contrato en la semana. */
  cuota: number | null;
  cumpleCuota: boolean;
  pago: number;
}

export interface AsesorExcluidoSemanaVM {
  idAsesor: number;
  nombreAsesor: string;
  /** Último día con contrato visto entre el inicio de la semana y el día siguiente al cierre. */
  fechaBaja: string | null;
}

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
  private readonly _porAsesor = signal<LeadPreventaInstalacionAsesor[]>([]);
  private readonly _modalidades = signal<Map<string, ModalidadMesResponse>>(new Map());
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

  /** Asesores dados de baja a más tardar al cierre de la semana (sin contrato el día siguiente). */
  readonly excluidosPorBaja = computed<AsesorExcluidoSemanaVM[]>(() => {
    const s = this.semana();
    if (!s) return [];
    const modalidades = this._modalidades();
    const diaSiguiente = sumarDias(s.fin, 1);
    const result: AsesorExcluidoSemanaVM[] = [];
    for (const a of this._porAsesor()) {
      if (a.idAsesor === null) continue;
      if (modalidadEnDia(modalidades, a.idAsesor, diaSiguiente) !== null) continue;
      let fechaBaja: string | null = null;
      for (const dia of diasEntre(s.inicio, diaSiguiente)) {
        if (modalidadEnDia(modalidades, a.idAsesor, dia) !== null) fechaBaja = dia;
      }
      result.push({ idAsesor: a.idAsesor, nombreAsesor: a.nombreAsesor ?? '—', fechaBaja });
    }
    return result;
  });

  readonly asesores = computed<AsesorSemanaVM[]>(() => {
    const s = this.semana();
    if (!s) return [];
    const modalidades = this._modalidades();
    const excluidos = new Set(this.excluidosPorBaja().map(e => e.idAsesor));
    return this._porAsesor()
      .filter((a): a is LeadPreventaInstalacionAsesor & { idAsesor: number } =>
        a.idAsesor !== null && !excluidos.has(a.idAsesor) && a.cumplenMismaSemana > 0)
      .map(a => calcularAsesor(a, s, modalidades))
      .sort((x, y) => y.pago - x.pago || y.ventas - x.ventas || x.nombreAsesor.localeCompare(y.nombreAsesor));
  });

  /** Ventas misma semana sin asesor de mérito: no se pueden comisionar. */
  readonly ventasSinAsesor = computed(() =>
    this._porAsesor().filter(a => a.idAsesor === null).reduce((sum, a) => sum + a.cumplenMismaSemana, 0)
  );

  readonly totalPago = computed(() => this.asesores().reduce((sum, a) => sum + a.pago, 0));
  readonly totalVentas = computed(() => this.asesores().reduce((sum, a) => sum + a.ventas, 0));
  readonly asesoresQueCumplen = computed(() => this.asesores().filter(a => a.cumpleCuota).length);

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

    this.service.listar({
      ...this.filtroSemana(s, prov.id),
      idAsesorPreventa: null,
      pageNumber: 0,
      pageSize: 1
    }).pipe(
      switchMap(report => {
        const ids = report.porAsesor.map(a => a.idAsesor).filter((id): id is number => id !== null);
        if (ids.length === 0) return of({ porAsesor: report.porAsesor, modalidades: new Map<string, ModalidadMesResponse>() });
        // Meses que tocan la semana y el día siguiente al cierre (para detectar bajas).
        const meses = [...new Map(
          [s.inicio, s.fin, sumarDias(s.fin, 1)].map(d => {
            const [anio, mes] = d.split('-').map(Number);
            return [`${anio}_${mes}`, { anio, mes }] as const;
          })
        ).values()];
        return forkJoin(meses.map(m =>
          this.comisionService.obtenerModalidadesMes(ids, m.anio, m.mes).pipe(map(resp => ({ ...m, resp })))
        )).pipe(
          map(resultados => {
            const mapa = new Map<string, ModalidadMesResponse>();
            for (const { anio, mes, resp } of resultados) {
              for (const r of resp) mapa.set(`${r.idEmpleado}_${anio}_${mes}`, r);
            }
            return { porAsesor: report.porAsesor, modalidades: mapa };
          })
        );
      })
    ).subscribe({
      next: ({ porAsesor, modalidades }) => {
        if (requestId !== this.cargaRequestId) return;
        this._porAsesor.set(porAsesor);
        this._modalidades.set(modalidades);
        this.isLoading.set(false);
      },
      error: () => {
        if (requestId !== this.cargaRequestId) return;
        this._porAsesor.set([]);
        this._modalidades.set(new Map());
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

// ── Cálculo puro ──

/**
 * Cuota prorrateada por días calendario: Σ cuota(modalidad del día) / 7. Los días sin contrato (ingreso o
 * cese dentro de la semana) pesan 0. Las ventas no se prorratean. Si llega a la cuota: S/7 por venta.
 */
function calcularAsesor(
  a: LeadPreventaInstalacionAsesor & { idAsesor: number },
  s: SemanaVM,
  modalidades: Map<string, ModalidadMesResponse>
): AsesorSemanaVM {
  const tramos: TramoSemanaVM[] = [];
  let suma = 0;
  let diasConContrato = 0;
  for (const dia of diasEntre(s.inicio, s.fin)) {
    const mod = modalidadEnDia(modalidades, a.idAsesor, dia);
    if (mod === null) continue;
    diasConContrato++;
    suma += CUOTA_SEMANAL[mod];
    const ultimo = tramos[tramos.length - 1];
    if (ultimo && ultimo.modalidad === mod && sumarDias(ultimo.hasta, 1) === dia) {
      ultimo.hasta = dia;
      ultimo.dias++;
    } else {
      tramos.push({ modalidad: mod, desde: dia, hasta: dia, dias: 1 });
    }
  }
  const ventas = a.cumplenMismaSemana;
  const cuota = diasConContrato > 0 ? Math.round((suma / DIAS_SEMANA) * 1e6) / 1e6 : null;
  const cumpleCuota = cuota !== null && ventas >= cuota;
  return {
    idAsesor: a.idAsesor,
    nombreAsesor: a.nombreAsesor ?? '—',
    ventas,
    tramos,
    diasConContrato,
    prorrateado: tramos.length > 1 || (diasConContrato > 0 && diasConContrato < DIAS_SEMANA),
    cuota,
    cumpleCuota,
    pago: cumpleCuota ? ventas * PAGO_POR_VENTA : 0
  };
}

function modalidadEnDia(
  modalidades: Map<string, ModalidadMesResponse>,
  idEmpleado: number,
  dia: string
): ModalidadContrato | null {
  const [anio, mes] = dia.split('-').map(Number);
  const resp = modalidades.get(`${idEmpleado}_${anio}_${mes}`);
  return resp?.tramos.find(t => t.desde <= dia && dia <= t.hasta)?.modalidad ?? null;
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

function diasEntre(desde: string, hasta: string): string[] {
  const dias: string[] = [];
  for (let d = desde; d <= hasta; d = sumarDias(d, 1)) dias.push(d);
  return dias;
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
