import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { PageResponse } from '../../../shared/models/common/page-response';
import { AltaMetaPostulacionRequest } from '../../../shared/models/recruitment/alta-meta-postulacion-request';
import { ActualizarDatosPostulanteRequest } from '../../../shared/models/recruitment/actualizar-datos-postulante-request';
import { OfertaLaboralResponse } from '../../../shared/models/recruitment/oferta-laboral-response';
import { PostulacionHistorialResponse } from '../../../shared/models/recruitment/postulacion-historial-response';
import { PostulacionRequest } from '../../../shared/models/recruitment/postulacion-request';
import { PostulacionResponse } from '../../../shared/models/recruitment/postulacion-response';
import { PostulanteHistorialResponse } from '../../../shared/models/recruitment/postulante-historial-response';
import { ResumenSupervisorResponse } from '../../../shared/models/recruitment/resumen-supervisor-response';
import { EmpleadoIdentidadResponse } from '../../../shared/models/rrhh/empleado-identidad-response';
import { RecruitmentNegocio } from '../../../core/services/current-user-recruitment-negocio-scope.service';
import { RecruitmentPostulacionService } from '../../../core/services/recruitment-postulacion.service';

export type SupervisorListFilters = {
  etapa?: string;
  estado?: string;
  estadoBandeja?: string;
  soloListaNegra?: boolean;
  buscar?: string;
  negocio?: RecruitmentNegocio;
  pageNumber?: number;
  pageSize?: number;
  sortBy?: string;
  direction?: string;
};

@Injectable({ providedIn: 'root' })
export class RecruitmentSupervisorService {
  private readonly http = inject(HttpClient);
  private readonly registrationService = inject(RecruitmentPostulacionService);
  private readonly recruitmentUrl = `${API_CONSTANTS.gatewayBaseUrl}/recruitment`;
  private readonly postulacionesUrl = `${this.recruitmentUrl}/postulaciones`;

  listarPostulaciones(filters: SupervisorListFilters = {}): Observable<PageResponse<PostulacionResponse>> {
    let params = new HttpParams()
      .set('pageNumber', filters.pageNumber ?? 0)
      .set('pageSize', filters.pageSize ?? 12)
      .set('sortBy', filters.sortBy ?? 'createdAt')
      .set('direction', filters.direction ?? 'desc');

    if (filters.etapa) params = params.set('etapa', filters.etapa);
    if (filters.estado) params = params.set('estado', filters.estado);
    if (filters.estadoBandeja) params = params.set('estadoBandeja', filters.estadoBandeja);
    if (filters.soloListaNegra) params = params.set('soloListaNegra', 'true');
    if (filters.buscar) params = params.set('buscar', filters.buscar);
    if (filters.negocio) params = params.set('negocio', filters.negocio);

    return this.http.get<PageResponse<PostulacionResponse>>(
      `${this.postulacionesUrl}/bandeja/supervisor`,
      { params }
    );
  }

  obtenerResumenSupervisor(negocio: RecruitmentNegocio): Observable<ResumenSupervisorResponse> {
    const params = new HttpParams().set('negocio', negocio);

    return this.http.get<ResumenSupervisorResponse>(
      `${this.postulacionesUrl}/resumen-supervisor`,
      { params }
    );
  }

  registrarPostulacion(request: PostulacionRequest): Observable<PostulacionResponse> {
    return this.registrationService.registrarPostulacion(request);
  }

  registrarPostulacionRapidaMeta(request: AltaMetaPostulacionRequest): Observable<PostulacionResponse> {
    return this.registrationService.registrarPostulacionRapidaMeta(request);
  }

  actualizarDatosPostulante(
    idPostulacion: number,
    request: ActualizarDatosPostulanteRequest
  ): Observable<PostulacionResponse> {
    return this.http.put<PostulacionResponse>(`${this.postulacionesUrl}/${idPostulacion}/datos-postulante`, request);
  }

  actualizarPostulacion(
    idPostulacion: number,
    request: PostulacionRequest
  ): Observable<PostulacionResponse> {
    return this.http.put<PostulacionResponse>(`${this.postulacionesUrl}/${idPostulacion}`, request);
  }

  obtenerHistorial(idPostulante: number): Observable<PostulanteHistorialResponse> {
    return this.http.get<PostulanteHistorialResponse>(
      `${this.recruitmentUrl}/postulantes/${idPostulante}/historial`
    );
  }

  listarOfertasActivas(negocio: RecruitmentNegocio): Observable<OfertaLaboralResponse[]> {
    return this.registrationService.listarOfertasActivas(negocio);
  }

  listarIdentidadEmpleados(empleadoIds: number[]): Observable<EmpleadoIdentidadResponse[]> {
    let params = new HttpParams();
    empleadoIds.forEach(id => params = params.append('empleadoIds', id));
    return this.http.get<EmpleadoIdentidadResponse[]>(
      `${API_CONSTANTS.gatewayBaseUrl}/rrhh/empleados/identidad`,
      { params }
    );
  }

  asignarOferta(idPostulacion: number, idOfertaLaboral: number): Observable<PostulacionResponse> {
    return this.http.patch<PostulacionResponse>(
      `${this.postulacionesUrl}/${idPostulacion}/oferta`,
      { idOfertaLaboral }
    );
  }

}
