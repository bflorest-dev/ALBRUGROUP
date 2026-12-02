import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import {
  EventoResponse,
  LeadDetalleResponse,
  LeadInstalacionCorreccionRequest,
  LeadInstalacionCorreccionResponse,
  LeadPage,
  PlanResponse,
  PageQuery,
  UbigeoItem
} from '../../../shared/models/preventa/preventa.models';
import {
  BitacoraAccion,
  BitacoraBusquedaResponse,
  BitacoraContactoCluster,
  BitacoraCorreccionRequest,
  BitacoraMoverResultado
} from '../models/bitacora.models';

/**
 * Cliente HTTP de la Bitácora (tab ADMIN de corrección de leads). Pega contra el prefijo
 * `/leads/correcciones-admin`, protegido por el permiso `CORREGIR_LEAD_ADMIN` en el backend.
 */
@Injectable({ providedIn: 'root' })
export class BitacoraService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${API_CONSTANTS.gatewayBaseUrl}/leads/correcciones-admin`;
  private readonly leadUrl = `${API_CONSTANTS.gatewayBaseUrl}/leads`;

  buscar(termino: string): Observable<BitacoraBusquedaResponse[]> {
    return this.http.get<BitacoraBusquedaResponse[]>(`${this.baseUrl}/buscar`, {
      params: new HttpParams().set('buscar', termino)
    });
  }

  obtenerDetalle(idLead: number): Observable<LeadDetalleResponse> {
    return this.http.get<LeadDetalleResponse>(`${this.baseUrl}/${idLead}/detalle`);
  }

  listarPlanes(): Observable<PlanResponse[]> {
    return this.http.get<PlanResponse[]>(`${this.leadUrl}/planes`, {
      params: new HttpParams().set('soloVigentes', true)
    });
  }

  listarHistorial(
    idLead: number,
    query: PageQuery,
    accion?: BitacoraAccion | null
  ): Observable<LeadPage<EventoResponse>> {
    let params = new HttpParams()
      .set('pageNumber', query.pageNumber)
      .set('pageSize', query.pageSize)
      .set('sortBy', query.sortBy)
      .set('direction', query.direction);
    if (accion) {
      params = params.set('accion', accion);
    }
    return this.http.get<LeadPage<EventoResponse>>(`${this.baseUrl}/${idLead}/historial`, { params });
  }

  aplicarCorreccion(idLead: number, request: BitacoraCorreccionRequest): Observable<LeadDetalleResponse> {
    return this.http.post<LeadDetalleResponse>(`${this.baseUrl}/${idLead}/aplicar`, request);
  }

  obtenerContacto(idLead: number): Observable<BitacoraContactoCluster> {
    return this.http.get<BitacoraContactoCluster>(`${this.baseUrl}/${idLead}/contacto`);
  }

  intercambiarTelefono(idContactoA: number, idContactoB: number): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/contactos/intercambiar-telefono`, { idContactoA, idContactoB });
  }

  moverLead(idLead: number, idContactoDestino: number): Observable<BitacoraMoverResultado> {
    return this.http.post<BitacoraMoverResultado>(`${this.baseUrl}/${idLead}/mover-contacto`, { idContactoDestino });
  }

  limpiarDatos(idLead: number): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/${idLead}/limpiar-datos`, {});
  }

  eliminarLeadIntegral(idLead: number): Observable<void> {
    return this.http.delete<void>(`${this.leadUrl}/preventa/${idLead}`);
  }

  corregirInstalacion(idLead: number, request: LeadInstalacionCorreccionRequest): Observable<LeadInstalacionCorreccionResponse> {
    return this.http.patch<LeadInstalacionCorreccionResponse>(
      `${API_CONSTANTS.gatewayBaseUrl}/leads/venta/${idLead}/corregir-instalacion`,
      request
    );
  }

  recalcularResumenes(idLead: number): Observable<void> {
    return this.http.post<void>(`${API_CONSTANTS.gatewayBaseUrl}/leads/lead-etapa-resumen-backfill/${idLead}`, {});
  }

  listarDepartamentos(): Observable<UbigeoItem[]> {
    return this.http.get<UbigeoItem[]>(`${this.leadUrl}/ubigeo/departamentos`);
  }

  listarProvincias(idDepartamento: number): Observable<UbigeoItem[]> {
    return this.http.get<UbigeoItem[]>(`${this.leadUrl}/ubigeo/departamentos/${idDepartamento}/provincias`);
  }

  listarDistritos(idProvincia: number): Observable<UbigeoItem[]> {
    return this.http.get<UbigeoItem[]>(`${this.leadUrl}/ubigeo/provincias/${idProvincia}/distritos`);
  }
}
