import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { PageResponse } from '../../../shared/models/common/page-response';
import { ContratoResponse } from '../../../shared/models/rrhh/contrato-response';
import { EmpleadoResponse } from '../../../shared/models/rrhh/empleado-response';
import { EmpleadoRolResponse } from '../../../shared/models/rrhh/empleado-rol-response';
import { EmpresaContratistaResponse } from '../../../shared/models/rrhh/empresa-contratista-response';
import { PersonaResponse } from '../../../shared/models/rrhh/persona-response';
import { RegistrarContratoRequest } from '../../../shared/models/rrhh/registrar-contrato-request';
import { ActualizarDatosPersonalesRequest } from '../../../shared/models/rrhh/actualizar-datos-personales-request';
import { DatosContactoCorporativoRequest } from '../../../shared/models/rrhh/datos-contacto-corporativo-request';
import { DatosContactoUbicacionRequest } from '../../../shared/models/rrhh/datos-contacto-ubicacion-request';
import { DatosFinancierosRequest } from '../../../shared/models/rrhh/datos-financieros-request';
import { EstadoMonitorResponse } from '../../../shared/models/schedule/cumplimiento-response';
import { RegistrarEmpleadoRequest } from '../../../shared/models/rrhh/registrar-empleado-request';
import { HorarioResponse } from '../../../shared/models/schedule/horario-response';
import { RegistrarHorarioRequest } from '../../../shared/models/schedule/registrar-horario-request';
import { ReemplazarHorarioRequest } from '../../../shared/models/schedule/reemplazar-horario-request';
import { CorregirHorarioRequest } from '../../../shared/models/schedule/corregir-horario-request';
import { RegistrarExcepcionHorarioRequest } from '../../../shared/models/schedule/registrar-excepcion-horario-request';
import { ExcepcionHorarioResponse } from '../../../shared/models/schedule/excepcion-horario-response';
import { CerrarContratoRequest } from '../../../shared/models/rrhh/cerrar-contrato-request';
import { ActualizarContratoVigenteRequest } from '../../../shared/models/rrhh/actualizar-contrato-vigente-request';

@Injectable({
  providedIn: 'root'
})
export class AdminRrhhService {
  private readonly empleadosUrl = `${API_CONSTANTS.gatewayBaseUrl}/rrhh/empleados`;
  private readonly contratosUrl = `${API_CONSTANTS.gatewayBaseUrl}/rrhh/contratos`;
  private readonly empresasContratistasUrl = `${API_CONSTANTS.gatewayBaseUrl}/rrhh/empresas-contratistas`;
  private readonly horariosUrl = `${API_CONSTANTS.gatewayBaseUrl}/schedule/horarios`;
  private readonly monitorUrl = `${API_CONSTANTS.gatewayBaseUrl}/schedule/revision/asistencia/monitor`;

  constructor(private readonly http: HttpClient) {}

  registrarEmpleado(request: RegistrarEmpleadoRequest): Observable<EmpleadoResponse> {
    return this.http.post<EmpleadoResponse>(this.empleadosUrl, request);
  }

  /** Persona registrada con ese documento y sus empleos; 404 si es una persona nueva. */
  getPersonaPorDocumento(documento: string): Observable<PersonaResponse> {
    return this.http.get<PersonaResponse>(
      `${API_CONSTANTS.gatewayBaseUrl}/rrhh/personas/por-documento/${encodeURIComponent(documento)}`
    );
  }

  /**
   * Detalle del EMPLEO por id (con sus otros empleos). Preferir sobre getEmpleadoPorDocumento: una persona
   * puede tener varios empleos activos y por documento solo se obtiene uno.
   */
  getEmpleado(idEmpleado: number): Observable<EmpleadoResponse> {
    return this.http.get<EmpleadoResponse>(`${this.empleadosUrl}/${idEmpleado}`);
  }

  getEmpleadoPorDocumento(documento: string): Observable<EmpleadoResponse> {
    return this.http.get<EmpleadoResponse>(`${this.empleadosUrl}/${documento}/numero-documento`);
  }

  actualizarDatosPersonales(
    empleadoId: number,
    request: ActualizarDatosPersonalesRequest
  ): Observable<EmpleadoResponse> {
    return this.http.patch<EmpleadoResponse>(`${this.empleadosUrl}/${empleadoId}/datos-personales`, request);
  }

  actualizarDatosContactoUbicacion(
    empleadoId: number,
    request: DatosContactoUbicacionRequest
  ): Observable<EmpleadoResponse> {
    return this.http.patch<EmpleadoResponse>(
      `${this.empleadosUrl}/${empleadoId}/datos-contacto-ubicacion`,
      request
    );
  }

  actualizarDatosFinancieros(
    empleadoId: number,
    request: DatosFinancierosRequest
  ): Observable<EmpleadoResponse> {
    return this.http.patch<EmpleadoResponse>(`${this.empleadosUrl}/${empleadoId}/datos-financieros`, request);
  }

  actualizarDatosCorporativos(
    empleadoId: number,
    request: DatosContactoCorporativoRequest
  ): Observable<EmpleadoResponse> {
    return this.http.patch<EmpleadoResponse>(`${this.empleadosUrl}/${empleadoId}/datos-corporativos`, request);
  }

  registrarContrato(
    empleadoId: number,
    request: RegistrarContratoRequest
  ): Observable<ContratoResponse> {
    return this.http.post<ContratoResponse>(`${this.contratosUrl}/${empleadoId}/registrar`, request);
  }

  getContratoVigente(empleadoId: number): Observable<ContratoResponse> {
    return this.http.get<ContratoResponse>(`${this.contratosUrl}/${empleadoId}/vigente`);
  }

  actualizarContratoVigente(
    empleadoId: number,
    request: ActualizarContratoVigenteRequest
  ): Observable<ContratoResponse> {
    return this.http.put<ContratoResponse>(`${this.contratosUrl}/${empleadoId}/vigente`, request);
  }

  actualizarContrato(
    contratoId: number,
    request: ActualizarContratoVigenteRequest
  ): Observable<ContratoResponse> {
    return this.http.put<ContratoResponse>(`${this.contratosUrl}/${contratoId}`, request);
  }

  listarContratos(empleadoId: number, pageNumber = 0, pageSize = 20): Observable<PageResponse<ContratoResponse>> {
    const params = new HttpParams()
      .set('pageNumber', pageNumber)
      .set('pageSize', pageSize)
      .set('sortBy', 'fechaInicio')
      .set('direction', 'desc');
    return this.http.get<PageResponse<ContratoResponse>>(`${this.contratosUrl}/${empleadoId}/historico`, { params });
  }

  registrarHorario(request: RegistrarHorarioRequest): Observable<HorarioResponse> {
    return this.http.post<HorarioResponse>(this.horariosUrl, request);
  }

  reemplazarHorario(idHorario: number, request: ReemplazarHorarioRequest): Observable<HorarioResponse> {
    return this.http.put<HorarioResponse>(`${this.horariosUrl}/${idHorario}`, request);
  }

  corregirHorario(idHorario: number, request: CorregirHorarioRequest): Observable<HorarioResponse> {
    return this.http.patch<HorarioResponse>(`${this.horariosUrl}/${idHorario}`, request);
  }

  eliminarHorario(idHorario: number): Observable<void> {
    return this.http.delete<void>(`${this.horariosUrl}/${idHorario}`);
  }

  registrarExcepcionHorario(
    idHorario: number,
    request: RegistrarExcepcionHorarioRequest
  ): Observable<ExcepcionHorarioResponse> {
    return this.http.post<ExcepcionHorarioResponse>(
      `${this.horariosUrl}/${idHorario}/excepciones`,
      request
    );
  }

  actualizarExcepcionHorario(
    idHorario: number,
    idExcepcion: number,
    request: RegistrarExcepcionHorarioRequest
  ): Observable<ExcepcionHorarioResponse> {
    return this.http.put<ExcepcionHorarioResponse>(
      `${this.horariosUrl}/${idHorario}/excepciones/${idExcepcion}`,
      request
    );
  }

  getHorarioVigente(empleadoId: number, fecha?: string): Observable<HorarioResponse> {
    let params = new HttpParams();
    if (fecha) {
      params = params.set('fecha', fecha);
    }
    return this.http.get<HorarioResponse>(`${this.horariosUrl}/empleados/${empleadoId}/vigente`, { params });
  }

  listarHistoricoHorarios(empleadoId: number, pageSize = 50): Observable<PageResponse<HorarioResponse>> {
    const params = new HttpParams()
      .set('pageNumber', 0)
      .set('pageSize', pageSize)
      .set('sortBy', 'fechaInicio')
      .set('direction', 'desc');
    return this.http.get<PageResponse<HorarioResponse>>(
      `${this.horariosUrl}/empleados/${empleadoId}/historico`,
      { params }
    );
  }

  getEmpleados(pageNumber = 0, pageSize = 8, estado?: string): Observable<PageResponse<EmpleadoResponse>> {
    const params = new HttpParams()
      .set('pageNumber', pageNumber)
      .set('pageSize', pageSize)
      .set('sortBy', 'createdAt')
      .set('direction', 'desc');

    return this.http.get<PageResponse<EmpleadoResponse>>(this.empleadosUrl, {
      params: estado ? params.set('estado', estado) : params
    });
  }

  listarEmpleadosLight(empleadoIds?: number[]): Observable<EmpleadoRolResponse[]> {
    let params = new HttpParams();
    if (empleadoIds?.length) {
      for (const id of empleadoIds) {
        params = params.append('empleadoIds', id);
      }
    }
    return this.http.get<EmpleadoRolResponse[]>(`${this.empleadosUrl}/light`, { params });
  }

  getEstadosMonitorEmpleados(empleadoIds: number[], fecha: string): Observable<EstadoMonitorResponse[]> {
    return this.http.post<EstadoMonitorResponse[]>(`${this.monitorUrl}/estados`, { empleadoIds, fecha });
  }

  listarEmpresasContratistas(activo = true): Observable<EmpresaContratistaResponse[]> {
    const params = new HttpParams().set('activo', activo);
    return this.http.get<EmpresaContratistaResponse[]>(this.empresasContratistasUrl, { params });
  }

  listarAsignacionesEmpresaContratista(idEmpleado: number): Observable<EmpresaContratistaResponse[]> {
    const params = new HttpParams().set('idEmpleado', idEmpleado);
    return this.http.get<EmpresaContratistaResponse[]>(`${this.empresasContratistasUrl}/asignaciones`, { params });
  }

  asignarEmpresasContratistas(idEmpleado: number, idEmpresasContratistas: number[]): Observable<void> {
    return this.http.post<void>(`${this.empresasContratistasUrl}/asignaciones`, {
      idEmpleado,
      idEmpresasContratistas
    });
  }

  desasignarEmpresaContratista(idEmpleado: number, idEmpresaContratista: number): Observable<void> {
    const params = new HttpParams()
      .set('idEmpleado', idEmpleado)
      .set('idEmpresaContratista', idEmpresaContratista);
    return this.http.delete<void>(`${this.empresasContratistasUrl}/asignaciones`, { params });
  }

  darDeBaja(empleadoId: number, request: CerrarContratoRequest): Observable<EmpleadoResponse> {
    return this.http.post<EmpleadoResponse>(`${this.empleadosUrl}/${empleadoId}/baja`, request);
  }
}
