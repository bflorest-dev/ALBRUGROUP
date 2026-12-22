import { Injectable, computed, inject, signal } from '@angular/core';
import { forkJoin, of } from 'rxjs';
import { map, switchMap } from 'rxjs/operators';
import {
  AdminComisionVentaService,
  ComisionVentaAuditEstado,
  ComisionVentaCorte,
  ComisionVentaDetalleLead,
  ComisionVentaDetalleResponse,
  ComisionVentaResponse,
  ModalidadMesResponse,
  ModalidadTramo
} from '../services/admin-comision-venta.service';
import { FaltasTardanzas, resumirFaltasTardanzas } from '../../../shared/utils/asistencia-faltas-tardanzas';
import { formatLocalDate, localToday } from '../../../shared/utils/metrics-period';

// ── Tipos de modalidad ──
export type Modalidad = 'PART_TIME' | 'FULL_TIME' | 'SEMI_FULL' | 'SUPER_FULL';

// ── Configuración editable de la matriz de comisiones ──
export interface TierFactor { desde: number; hasta: number | null; factor: number; }
export interface ModalidadConfig { cuota: number; tiers: TierFactor[]; }
export interface PenalidadFaltasConfig { faltas: number; descuento: number; }
export interface PenalidadTardanzasConfig { desdeMin: number; hastaMin: number | null; descuento: number; }

export interface ComisionConfig {
  modalidades: Record<Modalidad, ModalidadConfig>;
  penalidadFaltas: PenalidadFaltasConfig[];
  penalidadTardanzas: PenalidadTardanzasConfig[];
}

// ── View Models ──
export interface AsesorCorteVM {
  idAsesor: number;
  nombreAsesor: string;
  ventasTotales: number;
  ventasValidas: number;
  /** Modalidad con más días en el mes (solo para mostrar/ordenar; el cálculo usa todos los tramos). */
  modalidad: Modalidad | null;
  /** Tramos de contrato del mes de asistencia del corte (historial de contratos). */
  tramos: ModalidadTramo[];
  diasMes: number;
  diasConContrato: number;
  /** true si la meta se prorrateó: cambio de modalidad, ingreso o cese dentro del mes. */
  prorrateado: boolean;
  /** Cuota prorrateada exacta (puede tener decimales); null si no hubo contrato en el mes. */
  cuotaEfectiva: number | null;
  factor: number;
  comisionBruta: number;
  faltas: number;
  pctDsctoFaltas: number;
  /** Minutos de retraso del mes, SIN tolerancia (en la web se llama "Tardanza"). */
  minutosTardanza: number;
  pctDsctoTardanzas: number;
  comisionFinal: number;
  cumpleCuota: boolean;
}

export interface CorteVM {
  mesCorteBase: string;
  numeroCorteBase: number;
  etiqueta: string;
  mesAsistencia: number;
  anioAsistencia: number;
  asesoresWin: AsesorCorteVM[];
  asesoresClaro: AsesorCorteVM[];
}

export interface ComisionVentaAuditContext {
  proveedor: 'WIN' | 'CLARO';
  mesCorteBase: string;
  numeroCorte: number;
  etiqueta: string;
  idAsesor: number;
  nombreAsesor: string;
  fechaLimiteMorosidad: string | null;
}

/** Asesor con ventas en los cortes pero dado de baja antes de empezar el mes de comisión. */
export interface AsesorExcluidoVM {
  idAsesor: number;
  nombreAsesor: string;
  /** Último día con contrato visto en los meses de los cortes; null si no se pudo determinar. */
  fechaBaja: string | null;
}

export interface TotalAsesorVM {
  idAsesor: number;
  nombreAsesor: string;
  comisionBruta: number;
  comisionFinal: number;
}

// ── Config por defecto (de reworks/MatrizComicionesMensuales.txt) ──
function configPorDefecto(): ComisionConfig {
  return {
    modalidades: {
      PART_TIME:  { cuota: 30, tiers: [{ desde: 30, hasta: 40, factor: 5 }, { desde: 41, hasta: 50, factor: 7 }, { desde: 51, hasta: 60, factor: 10 }, { desde: 61, hasta: null, factor: 15 }] },
      SEMI_FULL:  { cuota: 40, tiers: [{ desde: 40, hasta: 50, factor: 5 }, { desde: 51, hasta: 60, factor: 7 }, { desde: 61, hasta: 70, factor: 10 }, { desde: 71, hasta: null, factor: 15 }] },
      FULL_TIME:  { cuota: 60, tiers: [{ desde: 60, hasta: 70, factor: 5 }, { desde: 71, hasta: 80, factor: 7 }, { desde: 81, hasta: 90, factor: 10 }, { desde: 91, hasta: null, factor: 15 }] },
      SUPER_FULL: { cuota: 80, tiers: [{ desde: 80, hasta: 90, factor: 5 }, { desde: 91, hasta: 100, factor: 7 }, { desde: 101, hasta: 110, factor: 10 }, { desde: 111, hasta: null, factor: 15 }] }
    },
    penalidadFaltas: [
      { faltas: 1, descuento: 10 },
      { faltas: 2, descuento: 25 },
      { faltas: 3, descuento: 50 },
      { faltas: 4, descuento: 100 }
    ],
    penalidadTardanzas: [
      { desdeMin: 60,  hastaMin: 80,  descuento: 5  },
      { desdeMin: 80,  hastaMin: 100, descuento: 10 },
      { desdeMin: 100, hastaMin: 120, descuento: 15 },
      { desdeMin: 120, hastaMin: 140, descuento: 20 },
      { desdeMin: 140, hastaMin: 160, descuento: 25 },
      { desdeMin: 160, hastaMin: 180, descuento: 30 },
      { desdeMin: 180, hastaMin: 200, descuento: 35 },
      { desdeMin: 200, hastaMin: null, descuento: 50 }
    ]
  };
}

const MESES = [
  'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
  'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'
];

@Injectable()
export class AdminComisionVentaFacade {
  private readonly service = inject(AdminComisionVentaService);

  private readonly _mes = signal<{ anio: number; mes: number } | null>(null);
  private readonly _response = signal<ComisionVentaResponse | null>(null);
  private readonly _responseClaro = signal<ComisionVentaResponse | null>(null);
  /** Faltas y tardanzas por `${idEmpleado}_${anio}_${mes}`, calculadas en vivo del detalle diario. */
  private readonly _asistenciaMap = signal<Map<string, FaltasTardanzas>>(new Map());
  private readonly _modalidadMap = signal<Map<string, ModalidadMesResponse>>(new Map());
  /** Contratos de cada asesor en el MES DE COMISIÓN (solo para conocer la fecha de baja). */
  private readonly _contratoMesComision = signal<Map<number, ModalidadMesResponse>>(new Map());
  /** Contratos en el mes SIGUIENTE al de comisión: sin contrato el día 1 = dado de baja a más tardar en el mes de comisión. */
  private readonly _contratoMesSiguiente = signal<Map<number, ModalidadMesResponse>>(new Map());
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

  readonly fechaLimiteMorosidad = signal<string | null>(null);
  readonly config = signal<ComisionConfig>(configPorDefecto());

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

  /**
   * Bajas: quien no sigue con contrato al terminar el mes de comisión (sin contrato el día 1 del mes
   * siguiente) no aparece ese mes, se haya dado de baja en meses anteriores o dentro del mismo mes.
   * Se basa en el historial de contratos: una recontratación que sigue vigente lo vuelve a incluir.
   * Los meses anteriores a la baja siguen mostrándolo (para ver qué comisión se le pagó).
   */
  readonly excluidosPorBaja = computed<AsesorExcluidoVM[]>(() => {
    const respWin = this._response();
    if (!respWin) return [];
    const mesSiguiente = this._contratoMesSiguiente();
    const mesComision = this._contratoMesComision();
    const m = this._mes();
    if (!m) return [];
    const dia1Siguiente = paramDe(desplazar(m, 1));
    const modalidades = this._modalidadMap();
    const nombres = new Map<number, string>();
    for (const c of [...respWin.cortes, ...(this._responseClaro()?.cortes ?? [])]) {
      for (const a of c.asesores) nombres.set(a.idAsesor, a.nombreAsesor);
    }
    const result: AsesorExcluidoVM[] = [];
    for (const [id, nombre] of nombres) {
      const siguiente = mesSiguiente.get(id);
      if (!siguiente || siguiente.tramos.some(t => t.desde === dia1Siguiente)) continue;
      let fechaBaja: string | null = null;
      const tramos = [
        ...(mesComision.get(id)?.tramos ?? []),
        ...[...modalidades].filter(([key]) => key.startsWith(`${id}_`)).flatMap(([, mod]) => mod.tramos)
      ];
      for (const t of tramos) if (!fechaBaja || t.hasta > fechaBaja) fechaBaja = t.hasta;
      result.push({ idAsesor: id, nombreAsesor: nombre, fechaBaja });
    }
    return result.sort((a, b) => (a.fechaBaja ?? '').localeCompare(b.fechaBaja ?? ''));
  });

  readonly cortes = computed<CorteVM[]>(() => {
    const respWin = this._response();
    if (!respWin) return [];
    const excluidos = new Set(this.excluidosPorBaja().map(e => e.idAsesor));
    const vigente = (a: { idAsesor: number }) => !excluidos.has(a.idAsesor);
    const respClaro = this._responseClaro();
    const asistencia = this._asistenciaMap();
    const modalidades = this._modalidadMap();
    const cfg = this.config();

    const mapAsesor = (
      a: { idAsesor: number; nombreAsesor: string; ventasTotales: number; ventasCorte: number; ventasLima: number },
      anioAsistencia: number,
      mesAsistencia: number,
      proveedor: 'WIN' | 'CLARO'
    ): AsesorCorteVM => {
      const key = `${a.idAsesor}_${anioAsistencia}_${mesAsistencia}`;
      return calcularComisionAsesor(a, modalidades.get(key) ?? null, asistencia.get(key) ?? null, cfg, proveedor);
    };

    return respWin.cortes.map(corteWin => {
      const corteClaro = respClaro?.cortes.find(c =>
        c.mesCorteBase === corteWin.mesCorteBase && c.numeroCorteBase === corteWin.numeroCorteBase
      );
      return {
        mesCorteBase: corteWin.mesCorteBase,
        numeroCorteBase: corteWin.numeroCorteBase,
        etiqueta: corteWin.etiqueta,
        mesAsistencia: corteWin.mesAsistencia,
        anioAsistencia: corteWin.anioAsistencia,
        asesoresWin: corteWin.asesores.filter(vigente)
          .map(a => mapAsesor(a, corteWin.anioAsistencia, corteWin.mesAsistencia, 'WIN')),
        asesoresClaro: (corteClaro?.asesores ?? []).filter(vigente)
          .map(a => mapAsesor(a, corteWin.anioAsistencia, corteWin.mesAsistencia, 'CLARO')),
      };
    });
  });

  readonly totales = computed<TotalAsesorVM[]>(() => {
    const cortesVM = this.cortes();
    const map = new Map<number, TotalAsesorVM>();
    const acumular = (a: AsesorCorteVM) => {
      const existing = map.get(a.idAsesor);
      if (existing) {
        existing.comisionBruta += a.comisionBruta;
        existing.comisionFinal += a.comisionFinal;
      } else {
        map.set(a.idAsesor, {
          idAsesor: a.idAsesor,
          nombreAsesor: a.nombreAsesor,
          comisionBruta: a.comisionBruta,
          comisionFinal: a.comisionFinal
        });
      }
    };
    for (const corte of cortesVM) {
      for (const a of corte.asesoresWin) acumular(a);
      for (const a of corte.asesoresClaro) acumular(a);
    }
    return [...map.values()].sort((a, b) => b.comisionFinal - a.comisionFinal);
  });

  setFechaLimiteMorosidad(fecha: string | null): void {
    this.invalidarAuditoria();
    this.fechaLimiteMorosidad.set(fecha);
  }

  resetConfig(): void {
    this.config.set(configPorDefecto());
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
    this._loading.set(true);
    this._error.set(null);
    const fechaLimite = this.fechaLimiteMorosidad();

    forkJoin({
      win:   this.service.obtenerVentasPorCorte(mesComision, 'WIN',   fechaLimite),
      claro: this.service.obtenerVentasPorCorte(mesComision, 'CLARO', fechaLimite),
    }).pipe(
      switchMap(({ win, claro }) => {
        this._response.set(win);
        this._responseClaro.set(claro);
        this._mes.set(parseMes(win.mesComision));

        const allIds = uniqueIdsFromBoth(win.cortes, claro.cortes);
        if (allIds.length === 0) return of(null);

        const mesesAsistencia = [...new Map(win.cortes.map(c =>
          [`${c.anioAsistencia}_${c.mesAsistencia}`, { anio: c.anioAsistencia, mes: c.mesAsistencia }]
        )).values()];

        // Faltas y tardanzas EN VIVO desde el detalle diario: la misma fuente y reglas que el tab
        // Asistencia de /app/personal. No se usa el resumen mensual guardado porque queda desactualizado
        // cuando se registran permisos o se corrigen marcaciones después del cierre del mes.
        // Si falla, se propaga el error (no se calcula sin descuentos en silencio).
        const asistencia$ = mesesAsistencia.map(m => {
          const desde = formatLocalDate(new Date(m.anio, m.mes - 1, 1));
          const hasta = formatLocalDate(new Date(m.anio, m.mes, 0));
          return this.service.obtenerDetalleAsistencia(allIds, desde, hasta).pipe(
            map(detalle => ({ ...m, detalle }))
          );
        });

        // Modalidad desde el HISTORIAL DE CONTRATOS: una llamada bulk por mes de asistencia.
        // Si falla, se propaga el error (no se calcula con modalidad vacía en silencio).
        const modalidades$ = mesesAsistencia.map(m =>
          this.service.obtenerModalidadesMes(allIds, m.anio, m.mes).pipe(
            map(resp => ({ ...m, resp }))
          )
        );

        // Bajas: contratos del mes de comisión (fecha de baja) y del mes siguiente (¿sigue el día 1?).
        const mesComision = parseMes(win.mesComision);
        const mesSiguiente = desplazar(mesComision, 1);
        const contratoMes$ = this.service.obtenerModalidadesMes(allIds, mesComision.anio, mesComision.mes);
        const contratoSiguiente$ = this.service.obtenerModalidadesMes(allIds, mesSiguiente.anio, mesSiguiente.mes);

        return forkJoin([forkJoin(asistencia$), forkJoin(modalidades$), contratoMes$, contratoSiguiente$]).pipe(
          map(([asistResults, modalidadResults, contratoMesResp, contratoSigResp]) => {
            const hoy = localToday();
            const asistMap = new Map<string, FaltasTardanzas>();
            for (const { anio, mes, detalle } of asistResults) {
              for (const e of detalle.empleados) {
                asistMap.set(`${e.idEmpleado}_${anio}_${mes}`, resumirFaltasTardanzas(e.dias, hoy));
              }
            }
            const modMap = new Map<string, ModalidadMesResponse>();
            for (const { anio, mes, resp } of modalidadResults) {
              for (const r of resp) {
                modMap.set(`${r.idEmpleado}_${anio}_${mes}`, r);
              }
            }
            const porId = (resp: ModalidadMesResponse[]) =>
              new Map<number, ModalidadMesResponse>(resp.map(r => [r.idEmpleado, r]));
            return { asistMap, modMap, contratoMes: porId(contratoMesResp), contratoSig: porId(contratoSigResp) };
          })
        );
      })
    ).subscribe({
      next: (result) => {
        this._asistenciaMap.set(result?.asistMap ?? new Map());
        this._modalidadMap.set(result?.modMap ?? new Map());
        this._contratoMesComision.set(result?.contratoMes ?? new Map());
        this._contratoMesSiguiente.set(result?.contratoSig ?? new Map());
        this._loading.set(false);
      },
      error: () => {
        this._error.set('No pudimos cargar las comisiones. Intenta actualizar.');
        this._loading.set(false);
      }
    });
  }
}

// ── Cálculos puros ──

function calcularComisionAsesor(
  a: { idAsesor: number; nombreAsesor: string; ventasTotales: number; ventasCorte: number; ventasLima: number },
  modMes: ModalidadMesResponse | null,
  asistencia: FaltasTardanzas | null,
  cfg: ComisionConfig,
  proveedor: 'WIN' | 'CLARO'
): AsesorCorteVM {
  const faltas = asistencia?.faltas ?? 0;
  // En comisiones la "tardanza" es el RETRASO crudo, sin tolerancia (decisión del negocio).
  const minutosTardanza = asistencia?.minutosRetraso ?? 0;
  // WIN: solo ventas Lima del corte; CLARO: todas las zonas del corte
  const ventasValidas = proveedor === 'WIN' ? a.ventasLima : a.ventasCorte;
  const tramos = modMes?.tramos ?? [];
  const diasMes = modMes?.diasMes ?? 0;
  const diasConContrato = modMes?.diasConContrato ?? 0;
  const modalidad = modalidadPredominante(tramos);
  const meta = modMes ? metaProrrateada(modMes, cfg) : null;

  if (!modalidad || !meta) {
    return {
      ...a, ventasValidas, modalidad: null, tramos, diasMes, diasConContrato,
      prorrateado: false, cuotaEfectiva: null, factor: 0, comisionBruta: 0,
      faltas, pctDsctoFaltas: 0, minutosTardanza, pctDsctoTardanzas: 0,
      comisionFinal: 0, cumpleCuota: false
    };
  }

  const prorrateado = tramos.length > 1 || diasConContrato < diasMes;
  const cumpleCuota = a.ventasTotales >= meta.cuota;
  const factor = cumpleCuota ? resolverFactor(a.ventasTotales, meta.tiers) : 0;
  const comisionBruta = ventasValidas * factor;

  const pctDsctoFaltas = resolverDescuentoFaltas(faltas, cfg.penalidadFaltas);
  const pctDsctoTardanzas = resolverDescuentoTardanzas(minutosTardanza, cfg.penalidadTardanzas);

  const descuento = comisionBruta * (pctDsctoFaltas + pctDsctoTardanzas) / 100;
  const comisionFinal = Math.max(comisionBruta - descuento, 0);

  return {
    ...a, ventasValidas, modalidad, tramos, diasMes, diasConContrato,
    prorrateado, cuotaEfectiva: meta.cuota, factor, comisionBruta,
    faltas, pctDsctoFaltas, minutosTardanza, pctDsctoTardanzas,
    comisionFinal, cumpleCuota
  };
}

interface TierEfectivo { desde: number; factor: number; }
interface MetaEfectiva { cuota: number; tiers: TierEfectivo[]; }

/**
 * Prorrateo por días calendario: cada umbral (cuota y "desde" de cada tramo) se pondera por
 * los días que estuvo vigente cada modalidad en el mes ÷ días del mes. Los días sin contrato
 * (ingreso o cese a mitad de mes) pesan 0, así que bajan la meta. Las ventas NO se prorratean.
 * El factor (S/ por venta) se promedia solo entre los días con contrato: no se diluye por días sin contrato.
 * Los tramos se emparejan por posición; si una modalidad tiene menos tramos, el faltante es inalcanzable.
 */
function metaProrrateada(modMes: ModalidadMesResponse, cfg: ComisionConfig): MetaEfectiva | null {
  if (modMes.diasMes <= 0 || modMes.diasConContrato <= 0) return null;
  const pesos = new Map<Modalidad, number>();
  for (const t of modMes.tramos) {
    pesos.set(t.modalidad, (pesos.get(t.modalidad) ?? 0) + t.dias / modMes.diasMes);
  }
  const pesoTotal = modMes.diasConContrato / modMes.diasMes;
  const redondear = (n: number) => Math.round(n * 1e6) / 1e6;

  let cuota = 0;
  let nTiers = 0;
  for (const [mod, peso] of pesos) {
    cuota += cfg.modalidades[mod].cuota * peso;
    nTiers = Math.max(nTiers, cfg.modalidades[mod].tiers.length);
  }

  const tiers: TierEfectivo[] = [];
  for (let i = 0; i < nTiers; i++) {
    let desde = 0;
    let factor = 0;
    for (const [mod, peso] of pesos) {
      const tier = ordenarTiers(cfg.modalidades[mod].tiers)[i];
      desde += (tier ? tier.desde : Number.POSITIVE_INFINITY) * peso;
      factor += (tier ? tier.factor : 0) * (peso / pesoTotal);
    }
    tiers.push({ desde: redondear(desde), factor: redondear(factor) });
  }
  return { cuota: redondear(cuota), tiers };
}

function ordenarTiers(tiers: TierFactor[]): TierFactor[] {
  return [...tiers].sort((x, y) => x.desde - y.desde);
}

function modalidadPredominante(tramos: ModalidadTramo[]): Modalidad | null {
  const dias = new Map<Modalidad, number>();
  for (const t of tramos) dias.set(t.modalidad, (dias.get(t.modalidad) ?? 0) + t.dias);
  let mejor: Modalidad | null = null;
  for (const [mod, d] of dias) {
    if (mejor === null || d > (dias.get(mejor) ?? 0)) mejor = mod;
  }
  return mejor;
}

/** Tramo alcanzado = el de umbral de entrada más alto que las ventas cubren (sin huecos entre tramos). */
function resolverFactor(ventas: number, tiers: TierEfectivo[]): number {
  let factor = 0;
  for (const t of tiers) {
    if (ventas >= t.desde) factor = t.factor;
  }
  return factor;
}

function resolverDescuentoFaltas(faltas: number, config: PenalidadFaltasConfig[]): number {
  if (faltas <= 0) return 0;
  const sorted = [...config].sort((a, b) => b.faltas - a.faltas);
  for (const p of sorted) {
    if (faltas >= p.faltas) return p.descuento;
  }
  return 0;
}

function resolverDescuentoTardanzas(minutos: number, config: PenalidadTardanzasConfig[]): number {
  if (minutos <= 0) return 0;
  for (const t of config) {
    if (minutos >= t.desdeMin && (t.hastaMin === null || minutos < t.hastaMin)) {
      return t.descuento;
    }
  }
  return 0;
}

function uniqueIdsFromBoth(cortesWin: ComisionVentaCorte[], cortesClaro: ComisionVentaCorte[]): number[] {
  const set = new Set<number>();
  for (const c of [...cortesWin, ...cortesClaro]) {
    for (const a of c.asesores) set.add(a.idAsesor);
  }
  return [...set];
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
