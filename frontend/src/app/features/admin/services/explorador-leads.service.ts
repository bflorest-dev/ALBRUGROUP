import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { OrigenResponse } from '../../../shared/models/common/origen.models';
import { CampoTipificacion } from '../../../shared/models/preventa/preventa.models';

/** "Etapa" del explorador. INSTALADAS lista todo lead con fecha de instalacion, sin mirar su etapa. */
export type VistaExplorador = 'PREVENTA' | 'VENTA' | 'POSTVENTA' | 'COBRANZA' | 'INSTALADAS';

export type FechaExplorador =
  | 'INGRESO_ETAPA'
  | 'ULTIMA_GESTION'
  | 'REGISTRO_CRM'
  | 'GRABACION'
  | 'PROGRAMACION'
  | 'RECHAZO'
  | 'INSTALACION';

export type EstadoSeguimiento = 'NUEVO' | 'ASIGNADO' | 'EN_GESTION' | 'GESTIONADO';
export type EstadoClientePostventa = 'ACTIVO' | 'SUSPENDIDO' | 'BAJA';
export type EstadoPagoExplorador = 'POR_EMITIR' | 'PENDIENTE_PAGO' | 'VENCIDA' | 'PAGADA';
export type EstadoServicioExplorador = 'SIN_CALIFICAR' | 'INSATISFECHO' | 'SATISFECHO' | 'MUY_SATISFECHO';
export type EstadoCredencialesExplorador = 'ENTREGADAS' | 'PENDIENTES' | 'NO_REQUIERE';
export type TipoColumna = 'TEXTO' | 'NUMERO' | 'FECHA' | 'FECHA_HORA' | 'ENUM' | 'CORTE';

export interface CorteRef {
  mesCorteBase: string;
  numeroCorteBase: number;
}

export interface ExploradorLeadsFilter {
  vista: VistaExplorador;
  idProveedor: number;
  fechaTipo?: FechaExplorador;
  desde?: string;
  hasta?: string;
  estados?: EstadoSeguimiento[];
  rangoTipificacion?: CampoTipificacion;
  codigosTipificacion?: string[];
  codigosSubtipificacion?: string[];
  cortes?: CorteRef[];
  sinCorte?: boolean;
  estadosCliente?: EstadoClientePostventa[];
  estadosPago?: EstadoPagoExplorador[];
  estadosServicio?: EstadoServicioExplorador[];
  estadosCredenciales?: EstadoCredencialesExplorador[];
  /** Restringe a estos leads (seleccion para copiar). Max 1000 en el backend. */
  ids?: number[];
}

export interface ExploradorLeadsRequest {
  filter: ExploradorLeadsFilter;
  columnas: string[];
  ordenarPor?: string | null;
  direccion?: 'ASC' | 'DESC' | null;
  agruparPor?: string | null;
  page: number;
  size: number;
}

export type ExploradorRow = Record<string, string | number | boolean | null> & { id: number };

export interface ExploradorGrupo {
  valor: string | null;
  cantidad: number;
}

export interface ExploradorLeadsPage {
  content: ExploradorRow[];
  totalElements: number;
  page: number;
  size: number;
  grupos: ExploradorGrupo[];
}

export interface ExploradorColumna {
  key: string;
  label: string;
  tipo: TipoColumna;
  agrupable: boolean;
}

export interface ExploradorGrupoColumnas {
  grupo: string;
  label: string;
  columnas: ExploradorColumna[];
}

export interface ExploradorColumnasResponse {
  grupos: ExploradorGrupoColumnas[];
  porDefecto: string[];
  ordenPorDefecto: string;
}

export interface ExploradorCorte {
  mesCorteBase: string;
  numeroCorteBase: number;
  cantidad: number;
}

export interface ExploradorCortesResponse {
  cortes: ExploradorCorte[];
  sinCorte: number;
}

@Injectable({ providedIn: 'root' })
export class ExploradorLeadsService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_CONSTANTS.gatewayBaseUrl}/leads/admin/explorador-leads`;
  private readonly origenesUrl = `${API_CONSTANTS.gatewayBaseUrl}/leads/origenes`;

  /** Origenes para el .alb (catalogo general de lead-service). */
  listarOrigenes(): Observable<OrigenResponse[]> {
    return this.http.get<OrigenResponse[]>(this.origenesUrl);
  }

  columnas(vista: VistaExplorador): Observable<ExploradorColumnasResponse> {
    return this.http.get<ExploradorColumnasResponse>(`${this.url}/columnas`, {
      params: new HttpParams().set('vista', vista)
    });
  }

  cortes(vista: VistaExplorador, idProveedor: number): Observable<ExploradorCortesResponse> {
    return this.http.get<ExploradorCortesResponse>(`${this.url}/cortes`, {
      params: new HttpParams().set('vista', vista).set('idProveedor', idProveedor)
    });
  }

  buscar(request: ExploradorLeadsRequest): Observable<ExploradorLeadsPage> {
    return this.http.post<ExploradorLeadsPage>(`${this.url}/buscar`, request);
  }

  exportExcel(request: ExploradorLeadsRequest): Observable<Blob> {
    return this.http.post(`${this.url}/export-excel`, request, { responseType: 'blob' });
  }

  exportAlb(filter: ExploradorLeadsFilter, origenCodigo: string, maxLeadsPorArchivo: number): Observable<Blob> {
    return this.http.post(`${this.url}/export-alb`, { filter, origenCodigo, maxLeadsPorArchivo }, { responseType: 'blob' });
  }
}
