import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { EmpleadoAntiguedadResponse } from '../../../shared/models/rrhh/empleado-antiguedad-response';
import { EmpleadoSueldoResponse } from '../../../shared/models/rrhh/empleado-sueldo-response';
import { ReporteConversionVentasResponse } from '../../../shared/models/preventa/reporte-conversion-ventas-response';
import { ReporteEmpleado } from '../../../shared/models/rrhh/reporte-empleado';

export interface SeniorityReportFilters {
  rolPrincipal?: string;
  anio?: number;
  mes?: number;
}

export interface SalaryReportFilters {
  rolPrincipal?: string;
}

@Injectable({ providedIn: 'root' })
export class PersonalReportsService {
  private readonly http = inject(HttpClient);
  private readonly seniorityUrl = `${API_CONSTANTS.gatewayBaseUrl}/rrhh/empleados/reportes/antiguedad`;
  private readonly salaryUrl = `${API_CONSTANTS.gatewayBaseUrl}/rrhh/empleados/reportes/sueldos`;
  private readonly conversionUrl = `${API_CONSTANTS.gatewayBaseUrl}/leads/reportes/conversion-ventas`;
  private readonly employeesUrl = `${API_CONSTANTS.gatewayBaseUrl}/rrhh/empleados/reportes/empleados`;

  getEmpleados(): Observable<ReporteEmpleado[]> {
    return this.http.get<ReporteEmpleado[]>(this.employeesUrl);
  }

  exportEmpleados(): Observable<Blob> {
    return this.http.get(this.employeesUrl + '/export-excel', { responseType: 'blob' });
  }

  getAntiguedad(filters?: SeniorityReportFilters): Observable<EmpleadoAntiguedadResponse[]> {
    return this.http.get<EmpleadoAntiguedadResponse[]>(this.seniorityUrl, {
      params: this.buildParams(filters)
    });
  }

  exportAntiguedad(filters?: SeniorityReportFilters): Observable<Blob> {
    return this.http.get(this.seniorityUrl + '/export-excel', {
      params: this.buildParams(filters),
      responseType: 'blob'
    });
  }

  getSueldos(filters?: SalaryReportFilters): Observable<EmpleadoSueldoResponse[]> {
    return this.http.get<EmpleadoSueldoResponse[]>(this.salaryUrl, {
      params: this.buildParams(filters)
    });
  }

  exportSueldos(filters?: SalaryReportFilters): Observable<Blob> {
    return this.http.get(this.salaryUrl + '/export-excel', {
      params: this.buildParams(filters),
      responseType: 'blob'
    });
  }

  getConversionVentas(anio: number, mes: number): Observable<ReporteConversionVentasResponse> {
    return this.http.get<ReporteConversionVentasResponse>(this.conversionUrl, {
      params: new HttpParams().set('anio', anio).set('mes', mes)
    });
  }

  exportConversionVentas(anio: number, mes: number, idProveedor?: number | null): Observable<Blob> {
    let params = new HttpParams().set('anio', anio).set('mes', mes);
    if (idProveedor !== null && idProveedor !== undefined) params = params.set('idProveedor', idProveedor);
    return this.http.get(this.conversionUrl + '/export-excel', {
      params,
      responseType: 'blob'
    });
  }

  downloadBlob(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = filename;
    anchor.click();
    URL.revokeObjectURL(url);
  }

  private buildParams(filters?: SeniorityReportFilters | SalaryReportFilters): HttpParams {
    let params = new HttpParams();
    if (filters?.rolPrincipal) params = params.set('rolPrincipal', filters.rolPrincipal);
    if (filters && 'anio' in filters && filters.anio) params = params.set('anio', filters.anio);
    if (filters && 'mes' in filters && filters.mes) params = params.set('mes', filters.mes);
    return params;
  }
}
