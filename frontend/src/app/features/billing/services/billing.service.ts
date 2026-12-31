import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';

export type BillingEstado = 'REVISION' | 'APROBADO' | 'PAGADO';
export type BillingModalidad = 'PARTTIME' | 'SEMIFULLTIME' | 'FULLTIME' | 'SUPERFULLTIME';
export type BillingTipoDocumento = 'DNI' | 'CE' | 'RUC10' | 'RUC20';
export type BillingConcepto =
  | 'SUELDO_AFECTO'
  | 'BONO_PRODUCTIVIDAD'
  | 'BONO_PUNTUALIDAD'
  | 'BONO_MOVILIDAD'
  | 'BONO_LIDERAZGO'
  | 'BONO_CAPACITACION'
  | 'BONO_ADICIONAL'
  | 'HORAS_EXTRA'
  | 'HORAS_ADICIONALES'
  | 'DESCUENTO_DEFICIT_HORAS'
  | 'DESCUENTO_TARDANZAS'
  | 'DESCUENTO_FALTAS'
  | 'ADELANTO_SUELDO'
  | 'VENTAS_VALIDAS'
  | 'TARDANZA_REGISTRADA'
  | 'FALTA_REGISTRADA';

export type BillingTipoBono =
  | 'PUNTUALIDAD'
  | 'MOVILIDAD'
  | 'PRODUCTIVIDAD'
  | 'LIDERAZGO'
  | 'CAPACITACION'
  | 'ADICIONAL';

export type BonoResponse = {
  id: number;
  tipoBono: BillingTipoBono;
  nombre: string;
  activo: boolean;
};

export type EmpleadoBonoResponse = {
  tipoBono: BillingTipoBono;
  nombre: string;
  asignado: boolean;
};

export type BonoManualResponse = {
  id: number;
  idEmpleado: number;
  anio: number;
  mes: number;
  tipoBono: BillingTipoBono;
  monto: number;
  registradoPor: string | null;
  registradoAt: string | null;
};

export type PagoResponse = {
  idEmpleado: number;
  anio: number;
  mes: number;
  montoCalculado: number;
  montoReal: number;
  comentario: string | null;
  fechaPago: string | null;
  registradoPor: string | null;
};
export type BillingTipoMovimiento = 'INGRESO' | 'DESCUENTO' | 'INFORMATIVO';

export type DetallePlanillaResponse = {
  id: number;
  idTramoPlanillaEmpleado: number | null;
  concepto: BillingConcepto;
  tipoMovimiento: BillingTipoMovimiento;
  descripcion: string;
  fechaReferencia: string | null;
  cantidad: number | null;
  tarifa: number | null;
  monto: number;
  fuente: string;
};

export type TramoPlanillaEmpleadoResponse = {
  id: number;
  idContrato: number;
  fechaInicioContrato: string;
  fechaFinContrato: string | null;
  fechaDesdeTramo: string;
  fechaHastaTramo: string;
  modalidadTrabajo: BillingModalidad;
  sueldoBasico: number;
  horasDia: number;
  diasValidos: number;
  pagoDiaHabil: number;
  sueldoAfecto: number;
  tardanzas: number;
  faltasInjustificadas: number;
  descuentoTardanzas: number;
  descuentoFaltas: number;
  minutosExtras: number;
  pagoExtras: number;
  // Rework 70: liquidacion de horas del mes.
  minutosObjetivoMes: number;
  minutosCumplidosMes: number;
  minutosCumplidosMarcacional: number;
  minutosCumplidosOperativo: number;
  minutosBalanceHoras: number;
  valorHora: number;
  pagoHorasAdicionales: number;
  descuentoDeficitHoras: number;
};

/** Rework 70: con que horas se liquida el mes del empleado. */
export type BillingBaseHoras = 'OPERACIONAL' | 'ESTRUCTURAL' | 'NINGUNO';
/** Rework 70: interruptor de cada concepto de horas en la matriz. */
export type BillingModoLiquidacionHoras = 'DESACTIVADO' | 'INFORMATIVO' | 'APLICADO';

export type PlanillaEmpleadoResponse = {
  id: number;
  idEmpleado: number;
  nombres: string;
  apellidos: string;
  tipoDocumento: BillingTipoDocumento;
  numeroDocumento: string;
  modalidad: BillingModalidad;
  multipleTramos: boolean;
  sueldoBasico: number;
  diasMes: number;
  diasHabiles: number;
  pagoDiaHabil: number;
  fechaIngreso: string;
  fechaBaja: string | null;
  diasValidos: number;
  sueldoAfecto: number;
  tardanzas: number;
  faltasInjustificadas: number;
  descuentoTardanzas: number;
  descuentoFaltas: number;
  adelantoSueldo: number;
  totalDescuento: number;
  ventasValidas: number;
  bonoProductividad: number;
  bonoPuntualidad: number;
  bonoCapacitacion: number;
  bonoAdicional: number;
  minutosExtras: number;
  pagoExtras: number;
  totalBonificaciones: number;
  remuneracionNeta: number;
  tramos: TramoPlanillaEmpleadoResponse[];
  detalles: DetallePlanillaResponse[];
  // Rework 70: liquidacion de horas del mes.
  minutosObjetivoMes: number;
  minutosCumplidosMes: number;
  minutosCumplidosMarcacional: number;
  minutosCumplidosOperativo: number;
  minutosBalanceHoras: number;
  valorHora: number;
  pagoHorasAdicionales: number;
  descuentoDeficitHoras: number;
  baseHoras: BillingBaseHoras;
  baseHorasManual: boolean;
};

export type PlanillaGeneralResponse = {
  id: number;
  anio: number;
  mes: number;
  tipoPlanilla: string;
  /** Una planilla por empresa contratista. */
  idEmpresaContratista: number;
  empresaContratista: string | null;
  estado: BillingEstado;
  moneda: string;
  versionCalculo: number;
  totalGastoPlanilla: number;
  totalDescuentos: number;
  totalBonificaciones: number;
  cantidadEmpleados: number;
  approvedAt: string | null;
  approvedBy: string | null;
  matrizCalculo: MatrizPlanillaResponse;
  empleados: PlanillaEmpleadoResponse[];
};

export type MatrizModalidadResponse = {
  id: number;
  modalidad: BillingModalidad;
  horasDia: number;
  bonoPuntualidad: number;
  ventasMinimasProductividad: number;
  bonoProductividad: number;
};

export type MatrizTardanzaResponse = {
  id: number;
  minutosDesde: number;
  minutosHasta: number;
  montoDescuento: number;
};

export type MatrizPlanillaResponse = {
  id: number;
  version: number;
  activa: boolean;
  bonoCapacitacion: number;
  comentario: string | null;
  creadoPor: string | null;
  creadoAt: string | null;
  modalidades: MatrizModalidadResponse[];
  tardanzas: MatrizTardanzaResponse[];
  modoHorasAdicionales: BillingModoLiquidacionHoras;
  modoDeficitHoras: BillingModoLiquidacionHoras;
};

export type MatrizPlanillaRequest = {
  bonoCapacitacion: number;
  comentario: string | null;
  modalidades: Array<{
    modalidad: BillingModalidad;
    horasDia: number;
    bonoPuntualidad: number;
    ventasMinimasProductividad: number;
    bonoProductividad: number;
  }>;
  tardanzas: Array<{
    minutosDesde: number;
    minutosHasta: number;
    montoDescuento: number;
  }>;
  modoHorasAdicionales: BillingModoLiquidacionHoras;
  modoDeficitHoras: BillingModoLiquidacionHoras;
};

export type AdelantoSueldoResponse = {
  id: number;
  idEmpleado: number;
  anio: number;
  mes: number;
  monto: number;
  descripcion: string;
  registradoPor: string | null;
  registradoAt: string | null;
};

export type BonoAdicionalResponse = {
  id: number;
  idEmpleado: number;
  anio: number;
  mes: number;
  monto: number;
  comentario: string;
  registradoPor: string | null;
  registradoAt: string | null;
};

export type PlanillaAjustesResponse = {
  idPlanilla: number;
  anio: number;
  mes: number;
  adelantos: AdelantoSueldoResponse[];
  bonosAdicionales: BonoAdicionalResponse[];
  liquidacionesHoras: LiquidacionHorasResponse[];
};

export type LiquidacionHorasResponse = {
  id: number;
  idEmpleado: number;
  anio: number;
  mes: number;
  baseHoras: BillingBaseHoras;
  registradoPor: string | null;
  registradoAt: string | null;
};

export type ResumenPagoEmpleadoResponse = {
  idEmpleado: number;
  nombres: string;
  apellidos: string;
  tipoDocumento: BillingTipoDocumento;
  numeroDocumento: string;
  fechaIngreso: string;
  fechaBaja: string | null;
  sueldoBasico: number;
  sueldoAfecto: number;
  bonoProductividad: number;
  bonoPuntualidad: number;
  bonoCapacitacion: number;
  pagoExtras: number;
  bonoAdicional: number;
  descuentoTardanzas: number;
  descuentoFaltas: number;
  adelantoSueldo: number;
  totalDescuento: number;
  totalBonificaciones: number;
  remuneracionNeta: number;
  tardanzas: number;
  faltasInjustificadas: number;
  minutosExtras: number;
  banco: string | null;
  cuentaBancaria: string | null;
  cuentaInterbancaria: string | null;
  // Rework 70: liquidacion de horas del mes.
  minutosObjetivoMes: number;
  minutosCumplidosMes: number;
  minutosCumplidosMarcacional: number;
  minutosCumplidosOperativo: number;
  minutosBalanceHoras: number;
  valorHora: number;
  pagoHorasAdicionales: number;
  descuentoDeficitHoras: number;
  baseHoras: BillingBaseHoras;
  baseHorasManual: boolean;
  modoHorasAdicionales: BillingModoLiquidacionHoras;
  modoDeficitHoras: BillingModoLiquidacionHoras;
};

@Injectable({ providedIn: 'root' })
export class BillingService {
  private readonly http = inject(HttpClient);
  private readonly billingUrl = `${API_CONSTANTS.gatewayBaseUrl}/billing`;

  obtenerPlanilla(anio: number, mes: number, idEmpresaContratista: number): Observable<PlanillaGeneralResponse> {
    return this.http.get<PlanillaGeneralResponse>(`${this.billingUrl}/planillas`, {
      params: this.periodParams(anio, mes).set('idEmpresaContratista', idEmpresaContratista)
    });
  }

  /** Las planillas del periodo, una por empresa (para el estado de cada pestaña). */
  listarPlanillasPeriodo(anio: number, mes: number): Observable<PlanillaGeneralResponse[]> {
    return this.http.get<PlanillaGeneralResponse[]>(`${this.billingUrl}/planillas/periodo`, {
      params: this.periodParams(anio, mes)
    });
  }

  calcularPlanilla(anio: number, mes: number, idEmpresaContratista: number, proyeccion = false): Observable<PlanillaGeneralResponse> {
    let params = this.periodParams(anio, mes).set('idEmpresaContratista', idEmpresaContratista);
    if (proyeccion) params = params.set('proyeccion', 'true');
    return this.http.post<PlanillaGeneralResponse>(`${this.billingUrl}/planillas/calcular`, null, { params });
  }

  aprobarPlanilla(id: number): Observable<PlanillaGeneralResponse> {
    return this.http.post<PlanillaGeneralResponse>(`${this.billingUrl}/planillas/${id}/aprobar`, {});
  }

  obtenerMatrizActiva(): Observable<MatrizPlanillaResponse> {
    return this.http.get<MatrizPlanillaResponse>(`${this.billingUrl}/matriz-planilla/activa`);
  }

  guardarMatriz(request: MatrizPlanillaRequest): Observable<MatrizPlanillaResponse> {
    return this.http.post<MatrizPlanillaResponse>(`${this.billingUrl}/matriz-planilla`, request);
  }

  obtenerAjustes(idPlanilla: number): Observable<PlanillaAjustesResponse> {
    return this.http.get<PlanillaAjustesResponse>(`${this.billingUrl}/planillas/${idPlanilla}/ajustes`);
  }

  registrarAdelanto(request: { idEmpleado: number; anio: number; mes: number; monto: number; descripcion: string }): Observable<AdelantoSueldoResponse> {
    return this.http.post<AdelantoSueldoResponse>(`${this.billingUrl}/adelantos`, request);
  }

  registrarBonoAdicional(request: { idEmpleado: number; anio: number; mes: number; monto: number; comentario: string }): Observable<BonoAdicionalResponse> {
    return this.http.post<BonoAdicionalResponse>(`${this.billingUrl}/bonos-adicionales`, request);
  }

  /** Rework 70: elige la base de horas del empleado en el mes (solo planillas en revision). */
  elegirBaseHoras(request: { idEmpleado: number; anio: number; mes: number; baseHoras: BillingBaseHoras }): Observable<LiquidacionHorasResponse> {
    return this.http.put<LiquidacionHorasResponse>(`${this.billingUrl}/planillas/liquidacion-horas`, request);
  }

  obtenerResumenPago(idPlanilla: number, idEmpleado: number): Observable<ResumenPagoEmpleadoResponse> {
    return this.http.get<ResumenPagoEmpleadoResponse>(`${this.billingUrl}/planillas/${idPlanilla}/empleados/${idEmpleado}/resumen`);
  }

  listarCatalogoBonos(): Observable<BonoResponse[]> {
    return this.http.get<BonoResponse[]>(`${this.billingUrl}/bonos`);
  }

  listarAsignacionesBono(idEmpleado: number): Observable<EmpleadoBonoResponse[]> {
    return this.http.get<EmpleadoBonoResponse[]>(`${this.billingUrl}/empleados/${idEmpleado}/bonos`);
  }

  asignarBonos(idEmpleado: number, tipos: BillingTipoBono[]): Observable<EmpleadoBonoResponse[]> {
    return this.http.put<EmpleadoBonoResponse[]>(`${this.billingUrl}/empleados/${idEmpleado}/bonos`, { tipos });
  }

  registrarBonoManual(request: { idEmpleado: number; anio: number; mes: number; tipoBono: BillingTipoBono; monto: number }): Observable<BonoManualResponse> {
    return this.http.post<BonoManualResponse>(`${this.billingUrl}/bonos-manuales`, request);
  }

  listarPagos(anio: number, mes: number): Observable<PagoResponse[]> {
    return this.http.get<PagoResponse[]>(`${this.billingUrl}/pagos`, { params: this.periodParams(anio, mes) });
  }

  registrarPago(request: { idEmpleado: number; anio: number; mes: number; montoReal?: number; comentario?: string }): Observable<PagoResponse> {
    return this.http.post<PagoResponse>(`${this.billingUrl}/pagos`, request);
  }

  anularPago(idEmpleado: number, anio: number, mes: number): Observable<void> {
    return this.http.delete<void>(`${this.billingUrl}/pagos`, {
      params: this.periodParams(anio, mes).set('idEmpleado', idEmpleado)
    });
  }

  private periodParams(anio: number, mes: number): HttpParams {
    return new HttpParams().set('anio', anio).set('mes', mes);
  }
}
