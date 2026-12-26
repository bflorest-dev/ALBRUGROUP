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

// ── Comisión calculada por el backend (misma fuente que "Mi comisión" del asesor) ──

export interface ComisionMensualAsesor {
  idAsesor: number;
  nombreAsesor: string;
  ventasTotales: number;
  ventasValidas: number;
  /** Modalidad con más días en el mes; null sin contrato. */
  modalidad: ModalidadContrato | null;
  tramos: ModalidadTramo[];
  diasMes: number;
  diasConContrato: number;
  prorrateado: boolean;
  /** Cuota prorrateada exacta; null si no hubo contrato en el mes. */
  cuotaEfectiva: number | null;
  cumpleCuota: boolean;
  factor: number;
  comisionBruta: number;
  faltas: number;
  pctDsctoFaltas: number;
  /** Minutos de retraso del mes, SIN tolerancia (en la web se llama "Tardanza"). */
  minutosTardanza: number;
  pctDsctoTardanzas: number;
  comisionFinal: number;
}

export interface ComisionMensualCorte {
  mesCorteBase: string;
  numeroCorteBase: number;
  etiqueta: string;
  mesAsistencia: number;
  anioAsistencia: number;
  asesoresWin: ComisionMensualAsesor[];
  asesoresClaro: ComisionMensualAsesor[];
}

export interface ComisionExcluido {
  idAsesor: number;
  nombreAsesor: string;
  fechaBaja: string | null;
}

export interface ComisionMensualTotal {
  idAsesor: number;
  nombreAsesor: string;
  comisionBruta: number;
  comisionFinal: number;
}

export interface ComisionMensualAdminResponse {
  mesComision: string;
  cortes: ComisionMensualCorte[];
  excluidosPorBaja: ComisionExcluido[];
  totalesWin: ComisionMensualTotal[];
  totalesClaro: ComisionMensualTotal[];
}

export interface ComisionSemanalAsesor {
  idAsesor: number;
  nombreAsesor: string;
  ventas: number;
  tramos: ModalidadTramo[];
  diasConContrato: number;
  prorrateado: boolean;
  cuota: number | null;
  cumpleCuota: boolean;
  pago: number;
}

export interface ComisionSemanalAdminResponse {
  proveedor: { id: number; nombre: string };
  semanaInicio: string;
  semanaFin: string;
  enCurso: boolean;
  cuotasPorModalidad: Record<ModalidadContrato, number>;
  pagoPorVenta: number;
  asesores: ComisionSemanalAsesor[];
  excluidosPorBaja: ComisionExcluido[];
  ventasSinAsesor: number;
  totalVentas: number;
  totalPago: number;
  asesoresQueCumplen: number;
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

  /** Comisión Mensual de todos los asesores, ya calculada por el backend. */
  obtenerComisionMensual(mesComision?: string, fechaLimiteMorosidad?: string | null): Observable<ComisionMensualAdminResponse> {
    let params = new HttpParams();
    if (mesComision) params = params.set('mesComision', mesComision);
    if (fechaLimiteMorosidad) params = params.set('fechaLimiteMorosidad', fechaLimiteMorosidad);
    return this.http.get<ComisionMensualAdminResponse>(`${this.leadsUrl}/comisiones/mensual`, { params });
  }

  /** Comisión Semanal de los asesores del proveedor, ya calculada por el backend. fecha: cualquier día de la semana. */
  obtenerComisionSemanal(fecha: string, idProveedor: number): Observable<ComisionSemanalAdminResponse> {
    const params = new HttpParams().set('fecha', fecha).set('idProveedor', idProveedor);
    return this.http.get<ComisionSemanalAdminResponse>(`${this.leadsUrl}/comisiones/semanal`, { params });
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
