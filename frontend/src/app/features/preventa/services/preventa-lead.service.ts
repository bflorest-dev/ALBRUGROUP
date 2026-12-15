import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { PageResponse } from '../../../shared/models/common/page-response';
import { UsuarioResponse } from '../../../shared/models/auth/usuario-response';
import { OrigenResponse } from '../../../shared/models/common/origen.models';
import { VentaDetallePage } from '../../admin/services/dashboard-venta.service';
import {
  AdicionalResponse,
  AgendadosGtrResumenResponse,
  CampanaResponse,
  CampoConfigItem,
  CatalogoResponse,
  CatalogoProveedorResponse,
  LeadAsignacionMasivaRequest,
  LeadAsignacionMasivaResponse,
  LeadAsignacionRequest,
  LeadEquipoAsignacionMasivaRequest,
  LeadEquipoAsignacionMasivaResponse,
  LeadAgendadoGtrResponse,
  LeadAsesorVentasResponse,
  LeadDatosPreventaRequest,
  LeadDetalleResponse,
  LeadDireccionRequest,
  EventoResponse,
  LeadGtrResponse,
  LeadGtrGroupFilter,
  LeadGtrGroupsResponse,
  LeadGtrLookupResponse,
  LeadGtrMetricasResponse,
  AsesorLeadsPendientesResponse,
  AsesorSinLeadsResponse,
  SupervisorVentasResumenResponse,
  GtrRankingAsesorResponse,
  GtrTipificacionCampanaResponse,
  GtrTipificacionRankingResponse,
  GtrSubtipificacionRankingResponse,
  LeadIntakeRequest,
  LeadIntakeRetroactivoRequest,
  LeadIntakeMasivoExcelResponse,
  LeadMeritoAdminCorreccionRequest,
  LeadMeritoCorreccionCandidatoResponse,
  LeadMeritoCorreccionRequest,
  LeadMeritoCorreccionResponse,
  LeadIdentidadRequest,
  LeadNumeroParaLlamarRequest,
  MasivoLeadFilters,
  SupervisorHistoricosEquipoMasivoRequest,
  SupervisorHistoricosEquipoMasivoResponse,
  MisPreventaResponse,
  MisPreventasCuadranteResponse,
  MisPreventasResumenResponse,
  MisPreventasV2Response,
  NumeroLlamadaResponse,
  OportunidadHermana,
  LeadSnapshotsRequest,
  LeadOfertaComercialRequest,
  LeadPage,
  LeadTipificacionRequest,
  LeadTomaGestionGtrRequest,
  PageQuery,
  PlanOfertaFilters,
  PlanResponse,
  PreventaGestionV2Response,
  PlataformaDigitalResponse,
  PromocionComercialResponse,
  UbigeoItem,
  ZonaResponse
} from '../../../shared/models/preventa/preventa.models';

export interface EquipoOperativoResponse {
  id: number;
  nombre: string;
  descripcion?: string | null;
  color?: string | null;
  activo: boolean;
}

export interface ProveedorSimpleResponse {
  id: number;
  nombre: string;
  activo: boolean;
}

export interface LeadSupervisorSinEquipoResponse {
  id: number;
  lastEntryAt: string;
  prefijo: string | null;
  lead: string;
  usermeta: string | null;
  nombreCampana: string | null;
  nombreProveedorCampana: string | null;
  nombreCuentaPublicitaria: string | null;
  origen: string | null;
  estadoSeguimiento: string;
}

@Injectable({ providedIn: 'root' })
export class PreventaLeadService {
  private readonly http = inject(HttpClient);
  private readonly leadUrl = `${API_CONSTANTS.gatewayBaseUrl}/leads`;
  private readonly authUrl = `${API_CONSTANTS.gatewayBaseUrl}${API_CONSTANTS.authBasePath}`;
  private readonly equiposUrl = `${API_CONSTANTS.gatewayBaseUrl}/auth/equipos`;

  listarNumerosLlamada(idLead: number): Observable<NumeroLlamadaResponse[]> {
    return this.http.get<NumeroLlamadaResponse[]>(`${this.leadUrl}/${idLead}/numeros-llamada`);
  }

  actualizarNumeroParaLlamar(idLead: number, request: LeadNumeroParaLlamarRequest): Observable<void> {
    return this.http.patch<void>(`${this.leadUrl}/${idLead}/numero-para-llamar`, request);
  }

  // Multi-titular: crea otra oportunidad para el mismo contacto (devuelve el id de la nueva).
  crearOportunidadAdicional(idLead: number): Observable<number> {
    return this.http.post<number>(`${this.leadUrl}/preventa/${idLead}/oportunidad-adicional`, {});
  }

  // GTR: crea otra oportunidad y libera la actual dentro de la misma transacción.
  crearOportunidadAdicionalGtr(idLead: number): Observable<number> {
    return this.http.post<number>(`${this.leadUrl}/preventa/gtr/${idLead}/oportunidad-adicional`, {});
  }

  // Multi-titular: oportunidades del contacto (para el selector del asesor y la lupa del GTR).
  listarOportunidadesContacto(idLead: number): Observable<OportunidadHermana[]> {
    return this.http.get<OportunidadHermana[]>(`${this.leadUrl}/preventa/${idLead}/oportunidades-contacto`);
  }

  // Multi-titular: descartar (eliminar) una oportunidad creada por error, solo si está vacía.
  descartarOportunidad(idLead: number): Observable<void> {
    return this.http.delete<void>(`${this.leadUrl}/preventa/${idLead}/oportunidad`);
  }

  // Atención GTR: cerrar la atención de un lead en otra etapa sin tipificarlo (libera al asesor).
  cerrarAtencion(idLead: number): Observable<void> {
    return this.http.patch<void>(`${this.leadUrl}/preventa/${idLead}/atencion/cerrar`, {});
  }

  listarBandejaGtr(
    fecha: string,
    query: PageQuery,
    filters: LeadGtrGroupFilter = {},
    idEquipo?: number | null
  ): Observable<LeadPage<LeadGtrResponse>> {
    let params = this.pageParams(query).set('fecha', fecha);
    if (filters.tipoGrupo) {
      params = params.set('tipoGrupo', filters.tipoGrupo);
    }
    if (filters.idGrupo !== undefined) {
      params = params.set('idGrupo', filters.idGrupo);
    }
    if (filters.estado) {
      params = params.set('estado', filters.estado);
    }
    if (filters.codigoTipificacion) {
      params = params.set('codigoTipificacion', filters.codigoTipificacion);
    }
    if (filters.codigoSubtipificacion) {
      params = params.set('codigoSubtipificacion', filters.codigoSubtipificacion);
    }
    if (filters.sinValor) {
      params = params.set('sinValor', true);
    }
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.get<LeadPage<LeadGtrResponse>>(`${this.leadUrl}/preventa/gtr`, {
      params
    });
  }

  listarAgrupacionesBandejaGtr(fecha: string, idEquipo?: number | null): Observable<LeadGtrGroupsResponse> {
    let params = new HttpParams().set('fecha', fecha);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.get<LeadGtrGroupsResponse>(`${this.leadUrl}/preventa/gtr/agrupaciones`, { params });
  }

  listarLeadsPendientesPorAsesor(idEquipo?: number | null): Observable<AsesorLeadsPendientesResponse[]> {
    let params = new HttpParams();
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.get<AsesorLeadsPendientesResponse[]>(`${this.leadUrl}/preventa/gtr/leads-pendientes-asesor`, {
      params
    });
  }

  obtenerResumenSupervisor(idEquipo: number): Observable<SupervisorVentasResumenResponse[]> {
    const params = new HttpParams().set('idEquipo', idEquipo);
    return this.http.get<SupervisorVentasResumenResponse[]>(`${this.leadUrl}/preventa/supervisor-ventas/resumen`, {
      params
    });
  }

  listarSinLeadsDesde(idsAsesor: number[], idEquipo: number): Observable<AsesorSinLeadsResponse[]> {
    const params = new HttpParams()
      .set('idsAsesor', idsAsesor.join(','))
      .set('idEquipo', idEquipo);
    return this.http.get<AsesorSinLeadsResponse[]>(`${this.leadUrl}/preventa/supervisor-ventas/sin-leads-desde`, {
      params
    });
  }

  buscarLeadGtr(lead: string, query: PageQuery, idEquipo?: number | null): Observable<LeadPage<LeadGtrResponse>> {
    let params = this.pageParams(query).set('lead', lead);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.get<LeadPage<LeadGtrResponse>>(`${this.leadUrl}/preventa/gtr`, {
      params
    });
  }

  buscarContextoLeadGtr(lead: string, idEquipo?: number | null): Observable<LeadGtrLookupResponse> {
    let params = new HttpParams().set('lead', lead);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.get<LeadGtrLookupResponse>(`${this.leadUrl}/preventa/gtr/lookup`, {
      params
    });
  }

  eliminarLeadIntegral(idLead: number): Observable<void> {
    return this.http.delete<void>(`${this.leadUrl}/preventa/${idLead}`);
  }

  listarRankingGtr(
    desde: string,
    hasta?: string,
    soloActivos = true,
    idEquipo?: number | null,
    modo: 'GESTIONADOS' | 'INGRESADOS' = 'GESTIONADOS',
    ordenarPor: 'PREVENTAS_PERIODO' | 'PREVENTAS_MES' = 'PREVENTAS_PERIODO'
  ): Observable<GtrRankingAsesorResponse[]> {
    let params = new HttpParams()
      .set('desde', desde)
      .set('soloActivos', soloActivos)
      .set('modo', modo)
      .set('ordenarPor', ordenarPor);
    if (hasta) params = params.set('hasta', hasta);
    if (idEquipo !== null && idEquipo !== undefined) params = params.set('idEquipo', idEquipo);
    return this.http.get<GtrRankingAsesorResponse[]>(`${this.leadUrl}/preventa/gtr/ranking`, { params });
  }

  listarTipificacionesCampanaGtr(desde: string, hasta?: string, soloActivos = true): Observable<GtrTipificacionCampanaResponse[]> {
    let params = new HttpParams().set('desde', desde).set('soloActivos', soloActivos);
    if (hasta) params = params.set('hasta', hasta);
    return this.http.get<GtrTipificacionCampanaResponse[]>(`${this.leadUrl}/preventa/gtr/tipificaciones-campana`, { params });
  }

  listarTipificacionesRankingGtr(
    desde: string,
    hasta?: string,
    soloActivos = true,
    idEquipo?: number | null,
    modo?: string,
    campo?: string
  ): Observable<GtrTipificacionRankingResponse[]> {
    let params = new HttpParams().set('desde', desde).set('soloActivos', soloActivos);
    if (hasta) params = params.set('hasta', hasta);
    if (idEquipo !== null && idEquipo !== undefined) params = params.set('idEquipo', idEquipo);
    if (modo) params = params.set('modo', modo);
    if (campo) params = params.set('campo', campo);
    return this.http.get<GtrTipificacionRankingResponse[]>(`${this.leadUrl}/preventa/gtr/tipificaciones`, { params });
  }

  listarSubtipificacionesRankingGtr(
    codigoTipificacion: string,
    desde: string,
    hasta?: string,
    soloActivos = true,
    idEquipo?: number | null,
    modo?: string,
    campo?: string
  ): Observable<GtrSubtipificacionRankingResponse[]> {
    let params = new HttpParams().set('desde', desde).set('soloActivos', soloActivos);
    if (hasta) params = params.set('hasta', hasta);
    if (idEquipo !== null && idEquipo !== undefined) params = params.set('idEquipo', idEquipo);
    if (modo) params = params.set('modo', modo);
    if (campo) params = params.set('campo', campo);
    return this.http.get<GtrSubtipificacionRankingResponse[]>(
      `${this.leadUrl}/preventa/gtr/tipificaciones/${encodeURIComponent(codigoTipificacion)}/subtipificaciones`,
      { params }
    );
  }

  obtenerMetricasGtr(fecha: string, idEquipo?: number | null): Observable<LeadGtrMetricasResponse> {
    let params = new HttpParams().set('fecha', fecha);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.get<LeadGtrMetricasResponse>(`${this.leadUrl}/preventa/gtr/metricas`, { params });
  }

  listarAgendadosGtr(query: PageQuery, idEquipo?: number | null): Observable<LeadPage<LeadAgendadoGtrResponse>> {
    let params = this.pageParams(query);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.get<LeadPage<LeadAgendadoGtrResponse>>(`${this.leadUrl}/preventa/gtr/agendados`, { params });
  }

  obtenerResumenAgendadosGtr(idEquipo?: number | null): Observable<AgendadosGtrResumenResponse> {
    let params = new HttpParams();
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.get<AgendadosGtrResumenResponse>(`${this.leadUrl}/preventa/gtr/agendados/resumen`, { params });
  }

  listarEventosLead(idLead: number, fecha: string, query: PageQuery): Observable<LeadPage<EventoResponse>> {
    return this.http.get<LeadPage<EventoResponse>>(`${this.leadUrl}/eventos/lead/${idLead}`, {
      params: this.pageParams(query).set('fechaDesde', fecha).set('fechaHasta', fecha)
    });
  }

  listarEventosEmpleado(idEmpleado: number, fecha: string, query: PageQuery): Observable<LeadPage<EventoResponse>> {
    return this.http.get<LeadPage<EventoResponse>>(`${this.leadUrl}/eventos/empleado/${idEmpleado}`, {
      params: this.pageParams(query).set('fechaDesde', fecha).set('fechaHasta', fecha)
    });
  }

  listarEventosLeadFiltrados(
    idLead: number,
    query: PageQuery,
    filters: { accion?: string; fechaDesde?: string; fechaHasta?: string } = {}
  ): Observable<LeadPage<EventoResponse>> {
    let params = this.pageParams(query);
    if (filters.accion) {
      params = params.set('accion', filters.accion);
    }
    if (filters.fechaDesde) {
      params = params.set('fechaDesde', filters.fechaDesde);
    }
    if (filters.fechaHasta) {
      params = params.set('fechaHasta', filters.fechaHasta);
    }
    return this.http.get<LeadPage<EventoResponse>>(`${this.leadUrl}/eventos/lead/${idLead}`, { params });
  }

  listarTipificacionesLeadPorFecha(
    idLead: number,
    fecha: string,
    query: PageQuery
  ): Observable<LeadPage<EventoResponse>> {
    return this.listarEventosLeadFiltrados(idLead, query, {
      accion: 'TIPIFICACION',
      fechaDesde: fecha,
      fechaHasta: fecha
    });
  }

  listarLeadsMasivo(filters: MasivoLeadFilters, query: PageQuery): Observable<LeadPage<LeadGtrResponse>> {
    return this.http.get<LeadPage<LeadGtrResponse>>(`${this.leadUrl}/masivo/leads`, {
      params: this.masivoParams(filters, query)
    });
  }

  listarAgrupacionesLeadsMasivo(filters: MasivoLeadFilters): Observable<LeadGtrGroupsResponse> {
    return this.http.get<LeadGtrGroupsResponse>(`${this.leadUrl}/masivo/leads/agrupaciones`, {
      params: this.masivoFilterParams(filters)
    });
  }

  listarLeadsHistoricosSupervisor(
    filters: MasivoLeadFilters,
    query: PageQuery
  ): Observable<LeadPage<LeadGtrResponse>> {
    return this.http.get<LeadPage<LeadGtrResponse>>(`${this.leadUrl}/preventa/supervisor/historicos/leads`, {
      params: this.supervisorHistoricosParams(filters, query)
    });
  }

  listarAgrupacionesHistoricosSupervisor(filters: MasivoLeadFilters): Observable<LeadGtrGroupsResponse> {
    return this.http.get<LeadGtrGroupsResponse>(`${this.leadUrl}/preventa/supervisor/historicos/leads/agrupaciones`, {
      params: this.supervisorHistoricosFilterParams(filters)
    });
  }

  moverLeadsHistoricosSupervisor(
    request: SupervisorHistoricosEquipoMasivoRequest
  ): Observable<SupervisorHistoricosEquipoMasivoResponse> {
    return this.http.patch<SupervisorHistoricosEquipoMasivoResponse>(
      `${this.leadUrl}/preventa/supervisor/historicos/equipo-masivo`,
      request
    );
  }

  registrarIngresoLead(request: LeadIntakeRequest, idEquipo?: number | null): Observable<void> {
    let params = new HttpParams();
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.post<void>(`${this.leadUrl}/preventa/intake`, request, { params });
  }

  registrarIngresoLeadRetroactivo(request: LeadIntakeRetroactivoRequest, idEquipo?: number | null): Observable<void> {
    let params = new HttpParams();
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    return this.http.post<void>(`${this.leadUrl}/preventa/intake/retroactivo`, request, { params });
  }

  registrarIngresoLeadAdmin(idEquipo: number, request: LeadIntakeRequest): Observable<void> {
    return this.http.post<void>(`${this.leadUrl}/preventa/admin/equipos/${idEquipo}/gtr/intake`, request);
  }

  registrarIngresoLeadAdminRetroactivo(idEquipo: number, request: LeadIntakeRetroactivoRequest): Observable<void> {
    return this.http.post<void>(`${this.leadUrl}/preventa/admin/equipos/${idEquipo}/gtr/intake/retroactivo`, request);
  }

  // ── Supervisor GTR ──────────────────────────────────────────────────────

  registrarIngresoLeadSupervisor(request: LeadIntakeRequest): Observable<void> {
    return this.http.post<void>(`${this.leadUrl}/preventa/supervisor/intake`, request);
  }

  registrarIngresoLeadSupervisorRetroactivo(request: LeadIntakeRetroactivoRequest): Observable<void> {
    return this.http.post<void>(`${this.leadUrl}/preventa/supervisor/intake/retroactivo`, request);
  }

  listarLeadsSinEquipo(params?: {
    fecha?: string;
    lead?: string;
    page?: number;
    size?: number;
  }): Observable<PageResponse<LeadSupervisorSinEquipoResponse>> {
    let httpParams = new HttpParams();
    if (params?.fecha) httpParams = httpParams.set('fecha', params.fecha);
    if (params?.lead) httpParams = httpParams.set('lead', params.lead);
    if (params?.page !== undefined) httpParams = httpParams.set('pageNumber', params.page);
    if (params?.size !== undefined) httpParams = httpParams.set('pageSize', params.size);
    httpParams = httpParams.set('sortBy', 'lastEntryAt').set('direction', 'desc');
    return this.http.get<PageResponse<LeadSupervisorSinEquipoResponse>>(
      `${this.leadUrl}/preventa/supervisor/sin-equipo`,
      { params: httpParams }
    );
  }

  asignarEquipoLead(idLead: number, idEquipo: number): Observable<void> {
    return this.http.patch<void>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/equipo`,
      { idEquipo }
    );
  }

  asignarEquiposLeadsSupervisor(
    request: LeadEquipoAsignacionMasivaRequest
  ): Observable<LeadEquipoAsignacionMasivaResponse> {
    return this.http.patch<LeadEquipoAsignacionMasivaResponse>(
      `${this.leadUrl}/preventa/supervisor/equipo-masivo`,
      request
    );
  }

  obtenerDetalleGestionSupervisorGtr(idLead: number): Observable<LeadDetalleResponse> {
    return this.http.get<LeadDetalleResponse>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/detalle-gestion`
    );
  }

  completarIdentidadLeadSupervisorGtr(idLead: number, request: LeadIdentidadRequest): Observable<void> {
    return this.http.patch<void>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/identidad`,
      request
    );
  }

  actualizarSnapshotsLeadSupervisorGtr(idLead: number, request: LeadSnapshotsRequest): Observable<void> {
    return this.http.patch<void>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/snapshots`,
      request
    );
  }

  actualizarDatosPreventaSupervisorGtr(idLead: number, request: LeadDatosPreventaRequest): Observable<void> {
    return this.http.patch<void>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/datos-preventa`,
      request
    );
  }

  actualizarDireccionSupervisorGtr(idLead: number, request: LeadDireccionRequest): Observable<void> {
    return this.http.patch<void>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/direccion`,
      request
    );
  }

  actualizarOfertaComercialSupervisorGtr(idLead: number, request: LeadOfertaComercialRequest): Observable<void> {
    return this.http.patch<void>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/oferta-comercial`,
      request
    );
  }

  tipificarLeadSupervisorGtr(idLead: number, request: LeadTipificacionRequest): Observable<void> {
    return this.http.post<void>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/tipificacion`,
      request
    );
  }

  listarNumerosLlamadaSupervisorGtr(idLead: number): Observable<NumeroLlamadaResponse[]> {
    return this.http.get<NumeroLlamadaResponse[]>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/numeros-llamada`
    );
  }

  actualizarNumeroParaLlamarSupervisorGtr(
    idLead: number,
    request: LeadNumeroParaLlamarRequest
  ): Observable<void> {
    return this.http.patch<void>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/numero-para-llamar`,
      request
    );
  }

  registrarContactoSupervisorGtr(idLead: number): Observable<void> {
    return this.http.post<void>(
      `${this.leadUrl}/preventa/supervisor/${idLead}/contacto`,
      {}
    );
  }

  registrarIngresoLeadsAlb(file: File, idEquipo: number): Observable<LeadIntakeMasivoExcelResponse> {
    const formData = new FormData();
    formData.append('file', file);
    const params = new HttpParams().set('idEquipo', idEquipo);
    return this.http.post<LeadIntakeMasivoExcelResponse>(
      `${this.leadUrl}/preventa/intake-masivo/alb`,
      formData,
      { params }
    );
  }

  actualizarSnapshotsLead(idLead: number, request: LeadSnapshotsRequest): Observable<void> {
    return this.http.patch<void>(`${this.leadUrl}/preventa/${idLead}/snapshots`, request);
  }

  completarIdentidadLead(idLead: number, request: LeadIdentidadRequest): Observable<void> {
    return this.http.patch<void>(`${this.leadUrl}/preventa/${idLead}/identidad`, request);
  }

  asignarLead(idLead: number, request: LeadAsignacionRequest): Observable<void> {
    return this.http.patch<void>(`${this.leadUrl}/preventa/${idLead}/asignacion`, request);
  }

  asignarLeads(request: LeadAsignacionMasivaRequest): Observable<LeadAsignacionMasivaResponse> {
    return this.http.patch<LeadAsignacionMasivaResponse>(`${this.leadUrl}/preventa/asignacion-masiva`, request);
  }

  tomarGestionGtr(idLead: number, request: LeadTomaGestionGtrRequest = {}): Observable<void> {
    return this.http.post<void>(`${this.leadUrl}/preventa/gtr/${idLead}/tomar-gestion`, request);
  }

  listarBandejaAsesorVentas(query: PageQuery): Observable<LeadPage<LeadAsesorVentasResponse>> {
    return this.http.get<LeadPage<LeadAsesorVentasResponse>>(`${this.leadUrl}/preventa/asesor-ventas`, {
      params: this.pageParams(query)
    });
  }

  obtenerDetalleAsesor(idLead: number): Observable<LeadDetalleResponse> {
    return this.http.get<LeadDetalleResponse>(`${this.leadUrl}/preventa/${idLead}/detalle-asesor`);
  }

  listarMisPreventas(query: PageQuery, fechaDesde?: string, fechaHasta?: string): Observable<LeadPage<MisPreventaResponse>> {
    let params = this.pageParams(query);
    if (fechaDesde) {
      params = params.set('fechaDesde', fechaDesde);
    }
    if (fechaHasta) {
      params = params.set('fechaHasta', fechaHasta);
    }
    return this.http.get<LeadPage<MisPreventaResponse>>(`${this.leadUrl}/preventa/asesor-ventas/mis-preventas`, {
      params
    });
  }

  obtenerResumenMisPreventas(fechaDesde?: string, fechaHasta?: string): Observable<MisPreventasResumenResponse> {
    let params = new HttpParams();
    if (fechaDesde) {
      params = params.set('fechaDesde', fechaDesde);
    }
    if (fechaHasta) {
      params = params.set('fechaHasta', fechaHasta);
    }
    return this.http.get<MisPreventasResumenResponse>(`${this.leadUrl}/preventa/asesor-ventas/mis-preventas/resumen`, {
      params
    });
  }

  listarMisPreventasPorResumen(query: PageQuery, fechaDesde?: string, fechaHasta?: string): Observable<LeadPage<MisPreventaResponse>> {
    let params = this.pageParams(query);
    if (fechaDesde) {
      params = params.set('fechaDesde', fechaDesde);
    }
    if (fechaHasta) {
      params = params.set('fechaHasta', fechaHasta);
    }
    return this.http.get<LeadPage<MisPreventaResponse>>(`${this.leadUrl}/preventa/asesor-ventas/mis-preventas/por-resumen`, {
      params
    });
  }

  obtenerResumenMisPreventasPorResumen(fechaDesde?: string, fechaHasta?: string): Observable<MisPreventasResumenResponse> {
    let params = new HttpParams();
    if (fechaDesde) {
      params = params.set('fechaDesde', fechaDesde);
    }
    if (fechaHasta) {
      params = params.set('fechaHasta', fechaHasta);
    }
    return this.http.get<MisPreventasResumenResponse>(`${this.leadUrl}/preventa/asesor-ventas/mis-preventas/por-resumen/resumen`, {
      params
    });
  }

  obtenerCuadranteMisPreventas(fechaDesde?: string, fechaHasta?: string): Observable<MisPreventasCuadranteResponse> {
    let params = new HttpParams();
    if (fechaDesde) params = params.set('fechaDesde', fechaDesde);
    if (fechaHasta) params = params.set('fechaHasta', fechaHasta);
    return this.http.get<MisPreventasCuadranteResponse>(
      `${this.leadUrl}/preventa/asesor-ventas/mis-preventas/cuadrante`, { params });
  }

  obtenerDetalleMiPreventa(idLead: number): Observable<LeadDetalleResponse> {
    return this.http.get<LeadDetalleResponse>(`${this.leadUrl}/preventa/${idLead}/detalle-mi-preventa`);
  }

  iniciarGestionLead(idLead: number): Observable<void> {
    return this.http.patch<void>(`${this.leadUrl}/preventa/${idLead}/gestion`, {});
  }

  registrarContacto(idLead: number): Observable<void> {
    return this.http.post<void>(`${this.leadUrl}/preventa/${idLead}/contacto`, {});
  }

  actualizarDatosPreventa(idLead: number, request: LeadDatosPreventaRequest): Observable<void> {
    return this.http.patch<void>(`${this.leadUrl}/preventa/${idLead}/datos-preventa`, request);
  }

  actualizarDireccion(idLead: number, request: LeadDireccionRequest): Observable<void> {
    return this.http.patch<void>(`${this.leadUrl}/preventa/${idLead}/direccion`, request);
  }

  actualizarOfertaComercial(idLead: number, request: LeadOfertaComercialRequest): Observable<void> {
    return this.http.patch<void>(`${this.leadUrl}/preventa/${idLead}/oferta-comercial`, request);
  }

  tipificarLead(idLead: number, request: LeadTipificacionRequest): Observable<void> {
    return this.http.post<void>(`${this.leadUrl}/preventa/${idLead}/tipificacion`, request);
  }

  /** V2: tipifica y, si corresponde, crea la siguiente oportunidad dentro de una misma transacción. */
  tipificarLeadV2(idLead: number, request: LeadTipificacionRequest & { crearNuevaOportunidad: boolean }): Observable<PreventaGestionV2Response> {
    return this.http.post<PreventaGestionV2Response>(`${this.leadUrl}/preventa/v2/${idLead}/tipificacion`, request);
  }

  /** V2: desde una atención de otra etapa libera el original y abre una oportunidad PREVENTA vacía. */
  crearOportunidadV2(idLead: number): Observable<PreventaGestionV2Response> {
    return this.http.post<PreventaGestionV2Response>(`${this.leadUrl}/preventa/v2/${idLead}/oportunidad`, {});
  }

  // Catálogo para tipificar un lead concreto: el backend resuelve el proveedor efectivo.
  getCatalogoTipificaciones(idLead: number, etapa: string, idProveedor?: number | null): Observable<CatalogoResponse> {
    const params = idProveedor ? new HttpParams().set('idProveedor', idProveedor) : undefined;
    return this.http.get<CatalogoResponse>(`${this.leadUrl}/tipificaciones/lead/${idLead}/${etapa}/catalogo`, {
      params
    });
  }

  // Catálogo AGREGADO cross-equipo (unión por código) para vistas de supervisor/ranking: colores y filtros.
  getCatalogoAgregado(etapa: string): Observable<CatalogoResponse> {
    return this.http.get<CatalogoResponse>(`${this.leadUrl}/tipificaciones/${etapa}/catalogo-agregado`);
  }

  getCatalogoPorProveedor(etapa: string, idProveedor?: number | null): Observable<CatalogoProveedorResponse[]> {
    let params = new HttpParams();
    if (idProveedor != null) params = params.set('idProveedor', idProveedor);
    return this.http.get<CatalogoProveedorResponse[]>(`${this.leadUrl}/tipificaciones/${etapa}/catalogo-por-proveedor`, { params });
  }

  listarCampanasActivas(
    idEquipo?: number | null,
    idProveedor?: number | null
  ): Observable<CampanaResponse[]> {
    let params = new HttpParams().set('activo', true);
    if (idEquipo !== null && idEquipo !== undefined) {
      params = params.set('idEquipo', idEquipo);
    }
    if (idProveedor !== null && idProveedor !== undefined) {
      params = params.set('idProveedor', idProveedor);
    }
    return this.http.get<CampanaResponse[]>(`${this.leadUrl}/campanas`, {
      params
    });
  }

  listarPlanes(idProveedor?: number, soloVigentes = true): Observable<PlanResponse[]> {
    let params = new HttpParams().set('soloVigentes', soloVigentes);
    if (idProveedor) {
      params = params.set('idProveedor', idProveedor);
    }
    return this.http.get<PlanResponse[]>(`${this.leadUrl}/planes`, { params });
  }

  listarPlanesOferta(filters: PlanOfertaFilters): Observable<PlanResponse[]> {
    let params = new HttpParams().set('idProveedor', filters.idProveedor);
    if (filters.idZona !== null && filters.idZona !== undefined) {
      params = params.set('idZona', filters.idZona);
    }
    if (filters.ignorarZona !== null && filters.ignorarZona !== undefined) {
      params = params.set('ignorarZona', filters.ignorarZona);
    }
    if (filters.tienePrecioPromocional !== null && filters.tienePrecioPromocional !== undefined) {
      params = params.set('tienePrecioPromocional', filters.tienePrecioPromocional);
    }
    if (filters.tieneVelocidadPromocional !== null && filters.tieneVelocidadPromocional !== undefined) {
      params = params.set('tieneVelocidadPromocional', filters.tieneVelocidadPromocional);
    }
    if (filters.tienePromocionInterna !== null && filters.tienePromocionInterna !== undefined) {
      params = params.set('tienePromocionInterna', filters.tienePromocionInterna);
    }
    if (filters.tipoServicio) {
      params = params.set('tipoServicio', filters.tipoServicio);
    }
    return this.http.get<PlanResponse[]>(`${this.leadUrl}/planes/oferta`, { params });
  }

  listarCamposCapturaProveedor(idProveedor: number): Observable<CampoConfigItem[]> {
    return this.http.get<CampoConfigItem[]>(`${this.leadUrl}/proveedores/${idProveedor}/campos-captura`);
  }

  listarPromociones(filters: { idProveedor?: number; idZona?: number; idPlan?: number }): Observable<PromocionComercialResponse[]> {
    let params = new HttpParams().set('etapa', 'PREVENTA');
    if (filters.idProveedor) {
      params = params.set('idProveedor', filters.idProveedor);
    }
    if (filters.idZona) {
      params = params.set('idZona', filters.idZona);
    }
    if (filters.idPlan) {
      params = params.set('idPlan', filters.idPlan);
    }
    return this.http.get<PromocionComercialResponse[]>(`${this.leadUrl}/promociones`, { params });
  }

  listarAdicionales(idProveedor: number): Observable<AdicionalResponse[]> {
    return this.http.get<AdicionalResponse[]>(`${this.leadUrl}/planes/adicionales`, {
      params: new HttpParams().set('idProveedor', idProveedor)
    });
  }

  listarZonasActivas(): Observable<ZonaResponse[]> {
    return this.http.get<ZonaResponse[]>(`${this.leadUrl}/zonas`, {
      params: new HttpParams().set('activo', true)
    });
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

  listarUsuariosActivosPorRol(puestoTrabajo: string): Observable<UsuarioResponse[]> {
    return this.http.get<UsuarioResponse[]>(`${this.authUrl}/roles/${puestoTrabajo}/usuarios`);
  }

  listarMisEquipos(): Observable<EquipoOperativoResponse[]> {
    return this.http.get<EquipoOperativoResponse[]>(`${this.equiposUrl}/mis-equipos`);
  }

  listarAsesoresPreventaPorEquipo(idEquipo: number): Observable<UsuarioResponse[]> {
    return this.http.get<UsuarioResponse[]>(`${this.equiposUrl}/${idEquipo}/asesores-preventa`);
  }

  listarAsesoresVentasMeritoPorEquipo(idEquipo: number): Observable<UsuarioResponse[]> {
    return this.http.get<UsuarioResponse[]>(`${this.equiposUrl}/${idEquipo}/asesores-ventas-merito`);
  }

  listarEmpleadosMeritoAdmin(idEquipo: number, etapa: string): Observable<UsuarioResponse[]> {
    const params = new HttpParams().set('etapa', etapa);
    return this.http.get<UsuarioResponse[]>(`${this.equiposUrl}/${idEquipo}/asesores-merito-admin`, { params });
  }

  corregirMeritoAdmin(
    idLead: number,
    request: LeadMeritoAdminCorreccionRequest
  ): Observable<LeadMeritoCorreccionResponse> {
    return this.http.patch<LeadMeritoCorreccionResponse>(
      `${this.leadUrl}/preventa/admin/correcciones/merito/${idLead}`,
      request
    );
  }

  buscarCorreccionMeritoPreventa(buscar: string): Observable<LeadMeritoCorreccionCandidatoResponse[]> {
    const params = new HttpParams().set('buscar', buscar);
    return this.http.get<LeadMeritoCorreccionCandidatoResponse[]>(
      `${this.leadUrl}/preventa/correcciones/merito-preventa`,
      { params }
    );
  }

  corregirMeritoPreventa(
    idLead: number,
    request: LeadMeritoCorreccionRequest
  ): Observable<LeadMeritoCorreccionResponse> {
    return this.http.patch<LeadMeritoCorreccionResponse>(
      `${this.leadUrl}/preventa/correcciones/merito-preventa/${idLead}`,
      request
    );
  }

  private pageParams(query: PageQuery): HttpParams {
    return new HttpParams()
      .set('pageNumber', query.pageNumber)
      .set('pageSize', query.pageSize)
      .set('sortBy', query.sortBy)
      .set('direction', query.direction);
  }

  private masivoParams(filters: MasivoLeadFilters, query: PageQuery): HttpParams {
    let params = this.masivoFilterParams(filters);
    params = params
      .set('pageNumber', query.pageNumber)
      .set('pageSize', query.pageSize)
      .set('sortBy', query.sortBy)
      .set('direction', query.direction);
    if (filters.tipoGrupo) {
      params = params.set('tipoGrupo', filters.tipoGrupo);
    }
    if (filters.estado) {
      params = params.set('estado', filters.estado);
    }
    if (filters.codigoTipificacion) {
      params = params.set('codigoTipificacion', filters.codigoTipificacion);
    }
    if (filters.codigoSubtipificacion) {
      params = params.set('codigoSubtipificacion', filters.codigoSubtipificacion);
    }
    if (filters.fechaIngreso) {
      params = params.set('fechaIngreso', filters.fechaIngreso);
    }
    if (filters.sinValor) {
      params = params.set('sinValor', true);
    }
    return params;
  }

  private masivoFilterParams(filters: MasivoLeadFilters): HttpParams {
    let params = new HttpParams();
    if (filters.idProveedor) {
      params = params.set('idProveedor', filters.idProveedor);
    }
    if (filters.idEquipo) {
      params = params.set('idEquipo', filters.idEquipo);
    }
    if (filters.etapa) {
      params = params.set('etapa', filters.etapa);
    }
    for (const codigo of filters.codigosTipificacion ?? []) {
      params = params.append('codigosTipificacion', codigo);
    }
    for (const codigo of filters.codigosSubtipificacion ?? []) {
      params = params.append('codigosSubtipificacion', codigo);
    }
    if (filters.campoTipificacion) {
      params = params.set('campoTipificacion', filters.campoTipificacion);
    }
    if (filters.modoFecha) {
      params = params.set('modoFecha', filters.modoFecha);
    }
    if (filters.fechaDesde) {
      params = params.set('fechaDesde', filters.fechaDesde);
    }
    if (filters.fechaHasta) {
      params = params.set('fechaHasta', filters.fechaHasta);
    }
    return params;
  }

  private supervisorHistoricosParams(filters: MasivoLeadFilters, query: PageQuery): HttpParams {
    let params = this.supervisorHistoricosFilterParams(filters)
      .set('pageNumber', query.pageNumber)
      .set('pageSize', query.pageSize)
      .set('sortBy', query.sortBy)
      .set('direction', query.direction);
    if (filters.tipoGrupo) params = params.set('tipoGrupo', filters.tipoGrupo);
    if (filters.estado) params = params.set('estado', filters.estado);
    if (filters.codigoTipificacion) params = params.set('codigoTipificacion', filters.codigoTipificacion);
    if (filters.codigoSubtipificacion) params = params.set('codigoSubtipificacion', filters.codigoSubtipificacion);
    if (filters.fechaIngreso) params = params.set('fechaIngreso', filters.fechaIngreso);
    if (filters.sinValor) params = params.set('sinValor', true);
    return params;
  }

  private supervisorHistoricosFilterParams(filters: MasivoLeadFilters): HttpParams {
    let params = new HttpParams();
    if (filters.idEquipo != null) params = params.set('idEquipo', filters.idEquipo);
    for (const codigo of filters.codigosTipificacion ?? []) {
      params = params.append('codigosTipificacion', codigo);
    }
    for (const codigo of filters.codigosSubtipificacion ?? []) {
      params = params.append('codigosSubtipificacion', codigo);
    }
    if (filters.campoTipificacion) params = params.set('campoTipificacion', filters.campoTipificacion);
    if (filters.modoFecha) params = params.set('modoFecha', filters.modoFecha);
    if (filters.fechaDesde) params = params.set('fechaDesde', filters.fechaDesde);
    if (filters.fechaHasta) params = params.set('fechaHasta', filters.fechaHasta);
    return params;
  }

  listarPlataformasDigitales(): Observable<PlataformaDigitalResponse[]> {
    return this.http.get<PlataformaDigitalResponse[]>(`${this.leadUrl}/postventa/plataformas-digitales/plataformas`);
  }

  // ── MIS PREVENTAS V2 ────────────────────────────────────────────────────────

  listarProveedoresMisPreventasV2(): Observable<{ id: number; nombre: string }[]> {
    return this.http.get<{ id: number; nombre: string }[]>(
      `${this.leadUrl}/preventa/asesor-ventas/mis-preventas/v2/proveedores`
    );
  }

  obtenerCuadranteMisPreventasV2(idProveedor?: number | null, mes?: string | null): Observable<MisPreventasV2Response> {
    let params = new HttpParams();
    if (idProveedor != null) params = params.set('idProveedor', idProveedor);
    if (mes) params = params.set('mes', mes);
    return this.http.get<MisPreventasV2Response>(
      `${this.leadUrl}/preventa/asesor-ventas/mis-preventas/v2/cuadrante`, { params }
    );
  }

  obtenerDetalleMisPreventasV2(opts: {
    idProveedor?: number | null;
    mes?: string | null;
    search?: string | null;
    groupBy?: string | null;
    sortBy?: string;
    direction?: string;
    page?: number;
    size?: number;
  }): Observable<VentaDetallePage> {
    let params = new HttpParams();
    if (opts.idProveedor != null) params = params.set('idProveedor', opts.idProveedor);
    if (opts.mes) params = params.set('mes', opts.mes);
    if (opts.search) params = params.set('search', opts.search);
    if (opts.groupBy) params = params.set('groupBy', opts.groupBy);
    if (opts.sortBy) params = params.set('sortBy', opts.sortBy);
    if (opts.direction) params = params.set('direction', opts.direction);
    if (opts.page != null) params = params.set('pageNumber', opts.page);
    if (opts.size != null) params = params.set('pageSize', opts.size);
    return this.http.get<VentaDetallePage>(
      `${this.leadUrl}/preventa/asesor-ventas/mis-preventas/v2/detalle`, { params }
    );
  }

  registrarContactoMisPreventasV2(idLead: number): Observable<void> {
    return this.http.post<void>(
      `${this.leadUrl}/preventa/asesor-ventas/mis-preventas/v2/${idLead}/contacto`, {}
    );
  }

  listarOrigenes(): Observable<OrigenResponse[]> {
    return this.http.get<OrigenResponse[]>(`${this.leadUrl}/origenes`);
  }

  listarProveedores(activo = true): Observable<ProveedorSimpleResponse[]> {
    return this.http.get<ProveedorSimpleResponse[]>(`${this.leadUrl}/proveedores`, {
      params: new HttpParams().set('activo', activo)
    });
  }
}
