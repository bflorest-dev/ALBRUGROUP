import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { GtrTipificacionRankingResponse } from '../../../shared/models/preventa/preventa.models';
import { GestionCampoTipi, GestionModo } from './admin-gestion-campana.service';

/**
 * Tabla 1: cada cohorte conserva su total y separa PREVENTA en tipificación, subtipificación y
 * etapa actual. El porcentaje de válidas sobre el total lo calcula el frontend.
 */
export interface ResumenIngresosGestion {
  ingresosTotal: number;
  ingresosPreventas: number;
  ingresosCompletas: number;
  ingresosValidas: number;
  gestionTotal: number;
  gestionPreventas: number;
  gestionCompletas: number;
  gestionValidas: number;
}

/** Fila del ranking acotado (tabla 2). Los OJT llegan colapsados en una fila con idAsesor null. */
export interface ResumenAsesor {
  idAsesor: number | null;
  nombreAsesor: string;
  totalAsignaciones: number;
  validas: number;
}

/** Tabla 2: ranking + total de válidas del equipo. */
export interface ResumenRanking {
  totalValidas: number;
  asesores: ResumenAsesor[];
}

/**
 * Celda de la tabla 4: leads de una campaña cuya SUBtipificación (según el campo elegido) es
 * `codigoSubtipificacion`. Se conserva la tipificación y su orden para etiquetar "N - SUBTIP".
 */
export interface ResumenSubtipCampanaCelda {
  idEquipo: number | null;
  idCampana: number | null;
  nombreCampana: string | null;
  codigoTipificacion: string | null;
  ordenTipificacion: number | null;
  codigoSubtipificacion: string | null;
  cantidad: number;
}

/**
 * Una fila del detalle de preventas detrás de un card. `lead` y `usermeta` vienen por separado; el
 * modal los apila en una sola columna (lead con énfasis, usermeta debajo). En INGRESADOS `rolAsesor`
 * llega nulo.
 */
export interface PreventaDetalle {
  idLead: number;
  lead: string | null;
  usermeta: string | null;
  numeroDocumento: string | null;
  nombreCompleto: string | null;
  nombreAsesor: string | null;
  tipificadoAt: string | null;
  nombreCampana: string | null;
  estadoFinanciero: 'VALIDA' | 'DESAPROBADA' | 'PENDIENTE';
}

/** Detalle de una fila del ranking: unión de leads asignados y/o preventas del asesor. */
export interface RankingAsesorDetalle {
  idLead: number;
  fechaIngresoAt: string | null;
  fechaUltimaAsignacionAt: string | null;
  lead: string | null;
  usermeta: string | null;
  codigoTipificacionAsesor: string | null;
  codigoSubtipificacionAsesor: string | null;
  fechaGestionAsesorAt: string | null;
  asignado: boolean;
  preventa: boolean;
}

/** Detalle de una fila del bloque Estado Leads del día. */
export interface EstadoLeadDetalle {
  idLead: number;
  fechaIngresoAt: string | null;
  lead: string | null;
  usermeta: string | null;
  nombreCampana: string | null;
  nombreAsesorMayorTipificacion: string | null;
  subtipificacion: string | null;
  fechaMayorTipificacionAt: string | null;
  nombreAsesorUltimaTipificacion: string | null;
  fechaUltimaGestionAt: string | null;
}

/** Las 4 tablas del RESUMEN DIARIO en un solo payload (espejo del backend). */
export interface ResumenDiarioResponse {
  ingresosGestion: ResumenIngresosGestion;
  ranking: ResumenRanking;
  estadoLeads: GtrTipificacionRankingResponse[];
  gestionCampana: ResumenSubtipCampanaCelda[];
}

/** Fila del desglose horario: solo horas con al menos una tipificación válida. */
export interface TipificacionesPorHora {
  hora: number;
  total: number;
  tipificaciones: TipificacionPorHoraSegmento[];
}

/** Segmento de una fila horaria, agrupado por la última tipificación del lead en esa hora. */
export interface TipificacionPorHoraSegmento {
  codigoTipificacion: string;
  cantidad: number;
  porcentaje: number;
}

/**
 * Lo que se cachea de un resumen ya consultado: el payload + el equipo resuelto (nombre/color) para
 * poder pintar el header de inmediato. Vive en el servicio root, así sobrevive a la destrucción del
 * panel al cambiar de tab.
 */
export interface ResumenDiarioCacheEntry {
  resumen: ResumenDiarioResponse;
  equipoInfo: { idEquipo: number | null; nombre: string; color: string | null };
}

@Injectable({ providedIn: 'root' })
export class ResumenDiarioService {
  private readonly http = inject(HttpClient);
  private readonly leadsUrl = `${API_CONSTANTS.gatewayBaseUrl}/leads`;

  /** Caché en memoria del último resumen por combinación de filtros (persiste toda la sesión). */
  private readonly cache = new Map<string, ResumenDiarioCacheEntry>();

  leerCache(clave: string): ResumenDiarioCacheEntry | null {
    return this.cache.get(clave) ?? null;
  }

  guardarCache(clave: string, entrada: ResumenDiarioCacheEntry): void {
    this.cache.set(clave, entrada);
  }

  /**
   * RESUMEN DIARIO del DASHBOARD de PREVENTA para un equipo. Si se omiten `desde`/`hasta`, el backend
   * usa el día operativo de hoy (America/Lima). `modo`/`campo` con la misma semántica que el resto de
   * métricas del dashboard.
   */
  obtenerResumenDiario(
    idEquipo: number | null,
    modo: GestionModo,
    campo: GestionCampoTipi,
    desde?: string,
    hasta?: string
  ): Observable<ResumenDiarioResponse> {
    let params = new HttpParams().set('modo', modo).set('campo', campo);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    if (desde) {
      params = params.set('desde', desde);
    }
    if (hasta) {
      params = params.set('hasta', hasta);
    }
    return this.http.get<ResumenDiarioResponse>(`${this.leadsUrl}/preventa/resumen-diario`, { params });
  }

  /**
   * Desglose de tipificaciones por hora para un único día operativo. No depende de modo ni campo:
   * cada lead cuenta una vez por hora, usando su última tipificación de esa hora.
   */
  obtenerTipificacionesPorHora(
    idEquipo: number | null,
    dia: string
  ): Observable<TipificacionesPorHora[]> {
    let params = new HttpParams().set('dia', dia);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.get<TipificacionesPorHora[]>(
      `${this.leadsUrl}/preventa/resumen-diario/tipificaciones-por-hora`,
      { params }
    );
  }

  /** Detalle de todas las preventas de un card, con la misma cohorte del resumen diario. */
  obtenerPreventasDetalle(
    idEquipo: number | null,
    modo: GestionModo,
    campo: GestionCampoTipi,
    desde?: string,
    hasta?: string
  ): Observable<PreventaDetalle[]> {
    let params = new HttpParams().set('modo', modo).set('campo', campo);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    if (desde) {
      params = params.set('desde', desde);
    }
    if (hasta) {
      params = params.set('hasta', hasta);
    }
    return this.http.get<PreventaDetalle[]>(
      `${this.leadsUrl}/preventa/resumen-diario/preventas-detalle`,
      { params }
    );
  }

  /** Detalle de preventas que alcanzaron el hito financiero válido. */
  obtenerValidasDetalle(
    idEquipo: number | null,
    modo: GestionModo,
    campo: GestionCampoTipi,
    desde?: string,
    hasta?: string
  ): Observable<PreventaDetalle[]> {
    let params = new HttpParams().set('modo', modo).set('campo', campo);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    if (desde) {
      params = params.set('desde', desde);
    }
    if (hasta) {
      params = params.set('hasta', hasta);
    }
    return this.http.get<PreventaDetalle[]>(
      `${this.leadsUrl}/preventa/resumen-diario/validas-detalle`,
      { params }
    );
  }

  obtenerRankingAsesorDetalle(
    idEquipo: number | null,
    idAsesor: number | null,
    grupoOjt: boolean,
    modo: GestionModo,
    desde?: string,
    hasta?: string
  ): Observable<RankingAsesorDetalle[]> {
    let params = new HttpParams().set('modo', modo).set('grupoOjt', grupoOjt);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    if (idAsesor !== null && idAsesor !== undefined) {
      params = params.set('idAsesor', idAsesor);
    }
    if (desde) {
      params = params.set('desde', desde);
    }
    if (hasta) {
      params = params.set('hasta', hasta);
    }
    return this.http.get<RankingAsesorDetalle[]>(
      `${this.leadsUrl}/preventa/resumen-diario/ranking-asesor-detalle`,
      { params }
    );
  }

  obtenerEstadoLeadsDetalle(
    idEquipo: number | null,
    codigoTipificacion: string,
    modo: GestionModo,
    campo: GestionCampoTipi,
    desde?: string,
    hasta?: string
  ): Observable<EstadoLeadDetalle[]> {
    let params = new HttpParams()
      .set('codigoTipificacion', codigoTipificacion)
      .set('modo', modo)
      .set('campo', campo);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    if (desde) {
      params = params.set('desde', desde);
    }
    if (hasta) {
      params = params.set('hasta', hasta);
    }
    return this.http.get<EstadoLeadDetalle[]>(
      `${this.leadsUrl}/preventa/resumen-diario/estado-leads-detalle`,
      { params }
    );
  }
}
