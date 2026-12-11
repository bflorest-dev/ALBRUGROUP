import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';
import { EmpleadoAntiguedadResponse } from '../../../shared/models/rrhh/empleado-antiguedad-response';

@Injectable({ providedIn: 'root' })
export class PersonalReportsService {
  private readonly http = inject(HttpClient);
  private readonly seniorityUrl = `${API_CONSTANTS.gatewayBaseUrl}/rrhh/empleados/reportes/antiguedad`;

  getAntiguedad(): Observable<EmpleadoAntiguedadResponse[]> {
    return this.http.get<EmpleadoAntiguedadResponse[]>(this.seniorityUrl);
  }

  exportAntiguedad(): Observable<Blob> {
    return this.http.get(this.seniorityUrl + '/export-excel', { responseType: 'blob' });
  }

  downloadBlob(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = filename;
    anchor.click();
    URL.revokeObjectURL(url);
  }
}
