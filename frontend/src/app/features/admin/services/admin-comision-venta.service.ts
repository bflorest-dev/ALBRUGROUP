import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { PageResponse } from '../../../shared/models/common/page-response';
import { CumplimientoDetalleResponse } from '../../../shared/models/schedule/cumplimiento-response';

export interface ComisionVentaAsesor {
  idAsesor: number;
  nombreAsesor: string;
  ventasTotales: number;
  ventasCorte: number;
  ventasLima: number;
}

export interface ComisionVentaCorte {
  mesCorteBase: string;
  numeroCorteBase: number;
  etiqueta: string;
  mesAsistencia: number;
  anioAsistencia: number;
  asesores: ComisionVentaAsesor[];
}

export interface ComisionVentaResponse {
  mesComision: string;
  cortes: ComisionVentaCorte[];
}

export type ComisionVentaAuditEstado = 'TODOS' | 'VALIDAS' | 'NO_VALIDAS';

export interface ComisionVentaDetalleLead {
  nombreCliente: string | null;
  fechaInstalacion: string | null;
  fechaVencimiento: string | null;
  fechaLimiteEfectiva: string | null;
  fechaPagoConsiderada: string | null;
  tipoVencimiento: 'CONFIRMADO' | 'ESTIMADO' | 'SIN_REGISTRO' | null;
  estadoPago: string | null;
  estadoValidacion: 'VALIDA' | 'NO_VALIDA';
  motivo: string;
}

export interface ComisionVentaDetalleResponse extends PageResponse<ComisionVentaDetalleLead> {
  totalLeads: number;
  totalValidas: number;
  totalNoValidas: number;
}

export interface ComisionVentaAuditQuery {
  mesCorteBase: string;
  numeroCorte: number;
  proveedor: 'WIN' | 'CLARO';
  idAsesor: number;
  fechaLimiteMorosidad?: string | null;
  estado: ComisionVentaAuditEstado;
  pageNumber: number;
  pageSize: number;
}

export type ModalidadContrato = 'PART_TIME' | 'FULL_TIME' | 'SEMI_FULL' | 'SUPER_FULL';

/** Tramo continuo de días del mes con la misma modalidad contractual (historial de contratos). */
export interface ModalidadTramo {
  modalidad: ModalidadContrato;
  desde: string;
  hasta: string;
  dias: number;
}

/** Modalidad contractual de un empleado en un mes. Días sin contrato no aparecen en ningún tramo. */
export interface ModalidadMesResponse {
  idEmpleado: number;
  diasMes: number;
  diasConContrato: number;
  tramos: ModalidadTramo[];
}

@Injectable({ providedIn: 'root' })
export class AdminComisionVentaService {
  private readonly http = inject(HttpClient);
  private readonly leadsUrl = `${API_CONSTANTS.gatewayBaseUrl}/leads`;
  private readonly scheduleUrl = `${API_CONSTANTS.gatewayBaseUrl}/schedule`;
  private readonly rrhhUrl = `${API_CONSTANTS.gatewayBaseUrl}/rrhh`;

  obtenerVentasPorCorte(mesComision?: string, proveedor = 'WIN', fechaLimiteMorosidad?: string | null): Observable<ComisionVentaResponse> {
    let params = new HttpParams().set('proveedor', proveedor);
    if (mesComision) {
      params = params.set('mesComision', mesComision);
    }
    if (fechaLimiteMorosidad) {
      params = params.set('fechaLimiteMorosidad', fechaLimiteMorosidad);
    }
    return this.http.get<ComisionVentaResponse>(
      `${this.leadsUrl}/comisiones/ventas-por-corte`,
      { params }
    );
  }

  obtenerDetalleVentasPorCorte(query: ComisionVentaAuditQuery): Observable<ComisionVentaDetalleResponse> {
    let params = new HttpParams()
      .set('mesCorteBase', query.mesCorteBase)
      .set('numeroCorte', query.numeroCorte)
      .set('proveedor', query.proveedor)
      .set('idAsesor', query.idAsesor)
      .set('estado', query.estado)
      .set('pageNumber', query.pageNumber)
      .set('pageSize', query.pageSize);
    if (query.fechaLimiteMorosidad) {
      params = params.set('fechaLimiteMorosidad', query.fechaLimiteMorosidad);
    }
    return this.http.get<ComisionVentaDetalleResponse>(
      `${this.leadsUrl}/comisiones/ventas-por-corte/detalle`,
      { params }
    );
  }

  /**
   * Detalle diario de cumplimiento (la misma fuente que el tab Asistencia de /app/personal), para
   * calcular faltas y tardanzas en vivo con las mismas reglas.
   */
  obtenerDetalleAsistencia(ids: number[], desde: string, hasta: string): Observable<CumplimientoDetalleResponse> {
    return this.http.post<CumplimientoDetalleResponse>(
      `${this.scheduleUrl}/revision/asistencia/cumplimiento/detalle`,
      { empleadoIds: ids, desde, hasta }
    );
  }

  /** Modalidad por tramos según el HISTORIAL DE CONTRATOS (fuente de verdad), no el horario. */
  obtenerModalidadesMes(ids: number[], anio: number, mes: number): Observable<ModalidadMesResponse[]> {
    const params = new HttpParams()
      .set('ids', ids.join(','))
      .set('anio', anio)
      .set('mes', mes);
    return this.http.get<ModalidadMesResponse[]>(
      `${this.rrhhUrl}/contratos/modalidades-mes`,
      { params }
    );
  }
}
