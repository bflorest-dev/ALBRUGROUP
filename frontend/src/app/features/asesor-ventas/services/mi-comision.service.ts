import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';

export type ModalidadContrato = 'PART_TIME' | 'FULL_TIME' | 'SEMI_FULL' | 'SUPER_FULL';
export type EstadoCumplimientoSemana = 'CUMPLE' | 'NO_CUMPLE' | 'PENDIENTE_INSTALACION' | 'NO_EVALUABLE';

export interface TramoContrato {
  modalidad: ModalidadContrato;
  desde: string;
  hasta: string;
  dias: number;
}

export interface TramoFactor {
  desde: number;
  factor: number;
}

export interface MiComisionCorte {
  mesCorteBase: string;
  numeroCorte: number;
  etiqueta: string;
  proveedor: string;
  criterioVentasValidas: string;
  anioAsistencia: number;
  mesAsistencia: number;
  ventasTotales: number;
  ventasValidas: number;
  modalidad: ModalidadContrato | null;
  tramos: TramoContrato[];
  diasMes: number;
  diasConContrato: number;
  prorrateado: boolean;
  cuota: number | null;
  cumpleCuota: boolean;
  ventasParaCuota: number;
  factor: number;
  tramosFactor: TramoFactor[];
  siguienteTramo: TramoFactor | null;
  ventasParaSiguienteTramo: number | null;
  comisionBruta: number;
  faltas: number;
  pctDsctoFaltas: number;
  minutosTardanza: number;
  pctDsctoTardanzas: number;
  montoDescuento: number;
  comisionFinal: number;
}

/** GET /leads/comisiones/mi-comision/mensual — mismo cálculo que Comisión Mensual del admin, solo el asesor. */
export interface MiComisionMensual {
  mesComision: string;
  etiqueta: string;
  estimado: boolean;
  excluidoPorBaja: boolean;
  fechaBaja: string | null;
  comisionBruta: number;
  comisionFinal: number;
  cortes: MiComisionCorte[];
}

export interface MiComisionSemanaLead {
  idLead: number;
  nombreCliente: string | null;
  fechaPreventa: string | null;
  fechaInstalacion: string | null;
  estado: EstadoCumplimientoSemana;
}

/** GET /leads/comisiones/mi-comision/semanal — mismo cálculo que Comisión Semanal del admin, solo el asesor. */
export interface MiComisionSemanal {
  proveedor: { id: number; nombre: string };
  semanaInicio: string;
  semanaFin: string;
  enCurso: boolean;
  excluidoPorBaja: boolean;
  fechaBaja: string | null;
  ventas: number;
  pendientesInstalacion: number;
  noCumplen: number;
  totalPreventas: number;
  tramos: TramoContrato[];
  diasConContrato: number;
  prorrateado: boolean;
  cuota: number | null;
  cumpleCuota: boolean;
  ventasParaCuota: number;
  pagoPorVenta: number;
  pago: number;
  leads: MiComisionSemanaLead[];
}

@Injectable({ providedIn: 'root' })
export class MiComisionService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_CONSTANTS.gatewayBaseUrl}/leads/comisiones/mi-comision`;

  /** mesComision: 'YYYY-MM-01'; sin valor, el mes actual. */
  obtenerMensual(mesComision?: string): Observable<MiComisionMensual> {
    const params = mesComision ? new HttpParams().set('mesComision', mesComision) : undefined;
    return this.http.get<MiComisionMensual>(`${this.url}/mensual`, { params });
  }

  /** fecha: cualquier día de la semana operativa; sin valor, la semana en curso. */
  obtenerSemanal(fecha?: string): Observable<MiComisionSemanal> {
    const params = fecha ? new HttpParams().set('fecha', fecha) : undefined;
    return this.http.get<MiComisionSemanal>(`${this.url}/semanal`, { params });
  }
}
