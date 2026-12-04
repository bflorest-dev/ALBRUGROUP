import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { RecruitmentNegocio } from '../../../core/services/current-user-recruitment-negocio-scope.service';
import { PageResponse } from '../../../shared/models/common/page-response';
import { CatalogoTipificacionResponse } from '../../../shared/models/recruitment/catalogo-tipificacion-response';
import { EventoResponse } from '../../../shared/models/recruitment/evento-response';
import { GrupoCapacitacionResponse } from '../../../shared/models/recruitment/grupo-capacitacion-response';
import { PostulacionResponse } from '../../../shared/models/recruitment/postulacion-response';
import { ActualizarDatosPostulanteRequest } from '../../../shared/models/recruitment/actualizar-datos-postulante-request';
import { ActualizarDatosOperativosPostulacionRequest } from '../../../shared/models/recruitment/actualizar-datos-operativos-postulacion-request';
import { RegistrarContactoPostulacionRequest } from '../../../shared/models/recruitment/registrar-contacto-postulacion-request';
import { TipificarPostulacionRequest } from '../../../shared/models/recruitment/tipificar-postulacion-request';
import { GestionReclutamiento, GestionRequest, HorarioMeet } from '../../../shared/models/recruitment/gestion-reclutamiento';
import { ContactoPostulacionResponse } from '../../../shared/models/recruitment/contacto-postulacion-response';
import { SesionMeetResponse } from '../../../shared/models/recruitment/sesion-meet-response';
import { ResumenReclutadorResponse } from '../../../shared/models/recruitment/resumen-reclutador-response';
import {
  MeetAsistenciaBatchRequest,
  MeetBatchResponse,
  MeetEvaluacionBatchRequest,
  MeetGestionBatchRequest
} from '../../../shared/models/recruitment/meet-batch';
import { EmpleadoRolResponse } from '../../../shared/models/rrhh/empleado-rol-response';
import { DarBajaPostulacionRequest } from '../../../shared/models/recruitment/dar-baja-postulacion-request';

export interface EmpleadoAccesoResponse {
  empleadoId: number;
  nombreCompleto: string;
  roles: string[];
  rolPrincipal: string | null;
}

@Injectable({
  providedIn: 'root'
})
export class RecruiterPostulantesService {
  private readonly recruitmentUrl = `${API_CONSTANTS.gatewayBaseUrl}/recruitment`;
  private readonly postulacionesUrl = `${this.recruitmentUrl}/postulaciones`;
  private readonly empleadosUrl = `${API_CONSTANTS.gatewayBaseUrl}/rrhh/empleados`;
  private readonly authUrl = `${API_CONSTANTS.gatewayBaseUrl}${API_CONSTANTS.authBasePath}`;

  constructor(private readonly http: HttpClient) {}

  obtenerGestion(id:number): Observable<GestionReclutamiento> {
    return this.http.get<GestionReclutamiento>(`${this.postulacionesUrl}/${id}/gestion-reclutamiento`);
  }
  registrarGestion(id:number, request:GestionRequest): Observable<GestionReclutamiento> {
    return this.http.post<GestionReclutamiento>(`${this.postulacionesUrl}/${id}/gestion-reclutamiento`,request);
  }
  listarHorariosMeet(negocio:string): Observable<HorarioMeet[]> {
    return this.http.get<HorarioMeet[]>(`${this.recruitmentUrl}/reclutamiento/meet/horarios`, { params: { negocio } });
  }
  listarSesionesMeet(fecha: string, negocio: RecruitmentNegocio): Observable<SesionMeetResponse[]> {
    const params = new HttpParams().set('fecha', fecha).set('negocio', negocio);
    return this.http.get<SesionMeetResponse[]>(`${this.recruitmentUrl}/reclutamiento/meet/sesiones`, { params });
  }

  listarSesionesMeetRango(
    desde: string,
    hasta: string,
    negocio: RecruitmentNegocio,
    estado?: string
  ): Observable<SesionMeetResponse[]> {
    let params = new HttpParams().set('desde', desde).set('hasta', hasta).set('negocio', negocio);
    if (estado) params = params.set('estado', estado);
    return this.http.get<SesionMeetResponse[]>(`${this.recruitmentUrl}/reclutamiento/meet/sesiones`, { params });
  }

  registrarAsistenciaMeetBatch(
    idSesion: number,
    negocio: RecruitmentNegocio,
    request: MeetAsistenciaBatchRequest
  ): Observable<MeetBatchResponse> {
    const payload = {
      items: request.items.map(item => ({
        idPostulacion: item.idPostulacion,
        resultado: item.asistencia,
        observacion: item.observacion ?? null,
        revisionEsperada: item.revisionEsperada
      }))
    };
    return this.http.post<MeetBatchResponse>(
      `${this.recruitmentUrl}/reclutamiento/meet/sesiones/${idSesion}/asistencia:batch`,
      payload,
      { params: new HttpParams().set('negocio', negocio) }
    );
  }

  registrarEvaluacionMeetBatch(
    idSesion: number,
    negocio: RecruitmentNegocio,
    request: MeetEvaluacionBatchRequest
  ): Observable<MeetBatchResponse> {
    return this.http.post<MeetBatchResponse>(
      `${this.recruitmentUrl}/reclutamiento/meet/sesiones/${idSesion}/evaluacion:batch`,
      request,
      { params: new HttpParams().set('negocio', negocio) }
    );
  }

  registrarGestionMeetBatch(
    idSesion: number,
    negocio: RecruitmentNegocio,
    request: MeetGestionBatchRequest
  ): Observable<MeetBatchResponse> {
    return this.http.post<MeetBatchResponse>(
      `${this.recruitmentUrl}/reclutamiento/meet/sesiones/${idSesion}/gestion:batch`,
      request,
      { params: new HttpParams().set('negocio', negocio) }
    );
  }

  listarEmpleadosLight(empleadoIds: number[]): Observable<EmpleadoRolResponse[]> {
    let params = new HttpParams();
    empleadoIds.forEach(id => params = params.append('empleadoIds', id));
    return this.http.get<EmpleadoRolResponse[]>(`${this.empleadosUrl}/light`, { params });
  }

  obtenerAccesoEmpleado(empleadoId: number): Observable<EmpleadoAccesoResponse> {
    return this.http.get<EmpleadoAccesoResponse>(`${this.authUrl}/${empleadoId}/empleado`);
  }

  listarBandejaReclutamiento(
    estadoBandeja: string,
    negocio: RecruitmentNegocio,
    pageNumber = 0,
    pageSize = 8,
    idTipificacion?: number,
    fechaDesde?: string | null,
    fechaHasta?: string | null,
    incluirHistoricos = false,
    sortBy = 'createdAt',
    direction = 'desc',
    soloListaNegra = false,
    buscar?: string
  ): Observable<PageResponse<PostulacionResponse>> {
    let params = new HttpParams()
      .set('estadoBandeja', estadoBandeja)
      .set('negocio', negocio)
      .set('pageNumber', pageNumber)
      .set('pageSize', pageSize)
      .set('sortBy', sortBy)
      .set('direction', direction);
    if (idTipificacion) params = params.set('idTipificacion', idTipificacion);
    if (fechaDesde) params = params.set('fechaDesde', fechaDesde);
    if (fechaHasta) params = params.set('fechaHasta', fechaHasta);
    if (incluirHistoricos) params = params.set('incluirHistoricos', 'true');
    if (soloListaNegra) params = params.set('soloListaNegra', 'true');
    if (buscar) params = params.set('buscar', buscar);

    return this.http.get<PageResponse<PostulacionResponse>>(
      `${this.postulacionesUrl}/bandeja/reclutamiento`,
      { params }
    );
  }

  obtenerResumenReclutador(negocio: RecruitmentNegocio): Observable<ResumenReclutadorResponse> {
    return this.http.get<ResumenReclutadorResponse>(
      `${this.postulacionesUrl}/resumen-reclutador`,
      { params: new HttpParams().set('negocio', negocio) }
    );
  }

  listarBandejaCapacitacion(
    negocio: RecruitmentNegocio,
    sinGrupo = true,
    pageNumber = 0,
    pageSize = 100
  ): Observable<PageResponse<PostulacionResponse>> {
    const params = new HttpParams()
      .set('sinGrupo', sinGrupo)
      .set('negocio', negocio)
      .set('pageNumber', pageNumber)
      .set('pageSize', pageSize)
      .set('sortBy', 'updatedAt')
      .set('direction', 'desc');

    return this.http.get<PageResponse<PostulacionResponse>>(
      `${this.postulacionesUrl}/bandeja/capacitacion`,
      { params }
    );
  }

  obtenerCatalogoReclutamiento(): Observable<CatalogoTipificacionResponse> {
    return this.http.get<CatalogoTipificacionResponse>(
      `${this.recruitmentUrl}/tipificaciones/RECLUTAMIENTO/catalogo`
    );
  }

  obtenerCatalogoCapacitacion(): Observable<CatalogoTipificacionResponse> {
    return this.http.get<CatalogoTipificacionResponse>(
      `${this.recruitmentUrl}/tipificaciones/CAPACITACION/catalogo`,
      { params: new HttpParams().set('puestoObjetivo', 'ASESOR_VENTAS') }
    );
  }

  listarGruposCapacitacionAbiertos(negocio: RecruitmentNegocio): Observable<PageResponse<GrupoCapacitacionResponse>> {
    const params = new HttpParams()
      .set('estado', 'ABIERTO')
      .set('negocio', negocio)
      .set('pageNumber', 0)
      .set('pageSize', 100)
      .set('sortBy', 'fechaInicio')
      .set('direction', 'asc');

    return this.http.get<PageResponse<GrupoCapacitacionResponse>>(
      `${this.recruitmentUrl}/grupos-capacitacion`,
      { params }
    );
  }

  listarEventos(idPostulacion: number, pageNumber = 0): Observable<PageResponse<EventoResponse>> {
    const params = new HttpParams()
      .set('pageNumber', pageNumber)
      .set('pageSize', 12)
      .set('sortBy', 'createdAt')
      .set('direction', 'desc');

    return this.http.get<PageResponse<EventoResponse>>(
      `${this.postulacionesUrl}/${idPostulacion}/eventos`,
      { params }
    );
  }

  tipificarPostulacion(
    idPostulacion: number,
    request: TipificarPostulacionRequest
  ): Observable<PostulacionResponse> {
    return this.http.post<PostulacionResponse>(
      `${this.postulacionesUrl}/${idPostulacion}/tipificacion`,
      request
    );
  }

  registrarContacto(
    idPostulacion: number,
    request: RegistrarContactoPostulacionRequest
  ): Observable<ContactoPostulacionResponse> {
    return this.http.post<ContactoPostulacionResponse>(`${this.postulacionesUrl}/${idPostulacion}/contactos`, request);
  }

  actualizarDatosPostulante(
    idPostulacion: number,
    request: ActualizarDatosPostulanteRequest
  ): Observable<PostulacionResponse> {
    return this.http.put<PostulacionResponse>(`${this.postulacionesUrl}/${idPostulacion}/datos-postulante`, request);
  }

  actualizarDatosOperativos(
    idPostulacion: number,
    request: ActualizarDatosOperativosPostulacionRequest
  ): Observable<PostulacionResponse> {
    return this.http.patch<PostulacionResponse>(`${this.postulacionesUrl}/${idPostulacion}/datos-operativos`, request);
  }

  darDeBajaPostulacion(
    idPostulacion: number,
    request: DarBajaPostulacionRequest
  ): Observable<PostulacionResponse> {
    return this.http.post<PostulacionResponse>(`${this.postulacionesUrl}/${idPostulacion}/baja`, request);
  }

}
