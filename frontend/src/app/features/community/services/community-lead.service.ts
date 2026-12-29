import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_CONSTANTS } from '../../../core/constants/api.constants';

export type LeadEntity = Record<string, unknown> & {
  id: number;
  nombre?: string;
  activo?: boolean;
  createdAt?: string;
};

export type ProveedorResponse = LeadEntity & {
  cortesFacturacion?: number[];
  mesesPermanencia?: number;
};

export type CuentaPublicitariaResponse = LeadEntity & {
  numeroCuenta?: string;
  nombreCuenta?: string;
  idProveedor?: number;
  nombreProveedor?: string;
};

export type RecargaCuentaPublicitariaRequest = {
  idCuentaPublicitaria: number;
  monto: number;
  fecha: string;
  observacion?: string | null;
};

export type RecargaCuentaPublicitariaResponse = {
  id: number;
  idCuentaPublicitaria: number;
  nombreCuenta: string;
  monto: number;
  fecha: string;
  observacion?: string | null;
  createdAt?: string;
};

export type CampanaResponse = LeadEntity & {
  prefijo?: string;
  numeroWhatsappEmpresa?: string;
  numeroWhatsApp?: string;
  idCuentaPublicitaria?: number;
  numeroCuenta?: string;
  nombreCuenta?: string;
  idProveedor?: number;
  nombreProveedor?: string;
};

export type CampanaGastoRequest = {
  leadsReportados: number;
  costoTotal: number;
  reportedAt: string;
};

export type ActualizarGastoCampanaRequest = {
  leadsReportados: number;
  costoTotal: number;
};

export type CampanaGastoResponse = {
  id: number;
  idCampana: number;
  nombreCampana: string;
  leadsReportados: number;
  leadsReales: number;
  /** Leads distintos entre los contactos reales (en totales globales no es suma por campaña). */
  leadsUnicos?: number | null;
  cantidadPreventas: number;
  cantidadVentas: number | null;
  costoTotal: number;
  reportedAt: string;
  createdAt?: string;
  updatedAt?: string;
};

/** Registro de gasto tal como se cargó (drawer "Ver gastos"). `cierreDelDia`: último de la campaña ese día. */
export type CampanaGastoRegistroResponse = {
  id: number;
  idCampana: number;
  nombreCampana: string;
  reportedAt: string;
  leadsReportados: number;
  costoTotal: number;
  cierreDelDia: boolean;
};

export type CampanaGastoRegistroEstadoResponse = {
  esPrimerRegistroDelDia: boolean;
  fechaMinima?: string | null;
  fechaMaxima?: string | null;
  ultimoReportedAt?: string | null;
};

export type CampanaGastoCampanaResumenResponse = {
  idCampana: number;
  nombreCampana: string;
  leadsReportados: number;
  leadsReales: number;
  /** Leads distintos entre los contactos reales (en totales globales no es suma por campaña). */
  leadsUnicos?: number | null;
  cantidadPreventas: number;
  cantidadVentas: number | null;
  costoTotal: number;
  ultimoReportedAt?: string | null;
};

export type CampanaGastoResumenDiarioResponse = {
  idCampana?: number | null;
  nombreCampana?: string | null;
  fecha: string;
  leadsReportados: number;
  leadsReales: number;
  /** Leads distintos entre los contactos reales (en totales globales no es suma por campaña). */
  leadsUnicos?: number | null;
  cantidadPreventas: number;
  cantidadVentas: number | null;
  costoTotal: number;
  ultimoReportedAt?: string | null;
  campanas?: CampanaGastoCampanaResumenResponse[] | null;
};

export type CampanaGastoResumenMensualResponse = {
  idCampana?: number | null;
  nombreCampana?: string | null;
  anio: number;
  mes: number;
  leadsReportados: number;
  leadsReales: number;
  /** Leads distintos entre los contactos reales (en totales globales no es suma por campaña). */
  leadsUnicos?: number | null;
  cantidadPreventas: number;
  cantidadVentas: number | null;
  costoTotal: number;
  /** Cashback de promociones de PREVENTA (instalaciones del rango). Solo llega con READ_FINANZAS_CASHBACK. */
  cashbackPreventa?: number | null;
  /** Gasto campañas + cashback de preventa. Solo llega con READ_FINANZAS_CASHBACK. */
  gastoTotal?: number | null;
  ultimoReportedAt?: string | null;
  campanas?: CampanaGastoCampanaResumenResponse[] | null;
};

export type CampanaGastoResumenPeriodoResponse = {
  fechaDesde: string;
  fechaHasta: string;
  leadsReportados: number;
  leadsReales: number;
  /** Leads distintos entre los contactos reales (en totales globales no es suma por campaña). */
  leadsUnicos?: number | null;
  cantidadPreventas: number;
  cantidadVentas: number | null;
  costoTotal: number;
  /** Cashback de promociones de PREVENTA (instalaciones del rango). Solo llega con READ_FINANZAS_CASHBACK. */
  cashbackPreventa?: number | null;
  /** Gasto campañas + cashback de preventa. Solo llega con READ_FINANZAS_CASHBACK. */
  gastoTotal?: number | null;
  ultimoReportedAt?: string | null;
  campanas?: CampanaGastoCampanaResumenResponse[] | null;
};

export type LeadCampanaCorreccionCandidatoResponse = {
  idLead: number;
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  etapa?: string | null;
  estado?: string | null;
  idCampanaActual?: number | null;
  nombreCampanaActual?: string | null;
  idEquipo?: number | null;
  nombreAsesorAsignado?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
  cantidadEventos: number;
};

export type LeadCampanaCorreccionResponse = {
  idLead: number;
  lead?: string | null;
  idCampanaAnterior?: number | null;
  nombreCampanaAnterior?: string | null;
  idCampanaNueva?: number | null;
  nombreCampanaNueva?: string | null;
  idEquipoAnterior?: number | null;
  idEquipoNuevo?: number | null;
  eventosActualizados: number;
};

export type AdicionalResponse = LeadEntity & {
  precioUnitario?: number;
  idProveedor?: number;
  nombreProveedor?: string;
};

export type InternetResponse = {
  velocidad?: number;
  unidad?: string;
  tecnologia?: string;
};

export type TelevisionResponse = {
  nombre?: string;
  cantidadCanales?: number;
};

export type TelefonoResponse = {
  minutos?: number;
  descripcion?: string;
};

export type PlanAdicionalResponse = {
  idAdicional: number;
  nombreAdicional?: string;
  cantidadIncluida?: number;
  permiteCompraAdicional?: boolean;
  cantidadMaximaAdicional?: number;
};

export type PlanPrecioPromocionalResponse = {
  id: number;
  precio: number;
  meses: number;
};

export type PlanCampanaResponse = {
  id: number;
  idProveedor: number;
  nombreProveedor?: string;
  nombre: string;
  activo: boolean;
  planesActivos: number;
};

export type PlanResponse = LeadEntity & {
  /** null = Regular. */
  idPlanCampana?: number | null;
  nombreCampana?: string | null;
  /** 1/2/3 PLAY. */
  cantidadServicios?: number;
  precio?: number;
  /** Opciones de precio promocional activas, en orden. */
  preciosPromocionales?: PlanPrecioPromocionalResponse[];
  /** @deprecated primera opción de preciosPromocionales. */
  precioPromocional?: number;
  /** @deprecated primera opción de preciosPromocionales. */
  mesesPromocionPrecio?: number;
  vigenciaDesde?: string;
  vigenciaHasta?: string;
  idProveedor?: number;
  nombreProveedor?: string;
  internetVelocidad?: number;
  internetUnidad?: string;
  internetTecnologia?: string;
  internet?: InternetResponse;
  televisionNombre?: string;
  televisionCanales?: number;
  television?: TelevisionResponse;
  telefonoMinutos?: number;
  telefonoDescripcion?: string;
  telefono?: TelefonoResponse;
  velocidadPromocional?: number;
  mesesPromocionVelocidad?: number;
  idZona?: number;
  nombreZona?: string;
  adicionales?: PlanAdicionalResponse[];
};

export type CashbackPeriodoResponse = {
  numeroPeriodo: number;
  monto: number;
};

export type PromocionComercialResponse = LeadEntity & {
  reglaComercial?: string;
  etapa?: string;
  idProveedor?: number;
  nombreProveedor?: string;
  idsZonas?: number[];
  nombresZonas?: string[];
  idsPlanes?: number[];
  nombresPlanes?: string[];
  cashbackPeriodos?: CashbackPeriodoResponse[];
};

export type NivelGeografico = 'DEPARTAMENTO' | 'PROVINCIA' | 'DISTRITO';
export type CriterioZona = 'INCLUIR' | 'EXCLUIR';

export type ZonaReglaResponse = {
  id?: number;
  nivelGeografico: NivelGeografico;
  geoId: number;
  geoNombre?: string;
  criterio: CriterioZona;
};

export type ZonaResponse = LeadEntity & {
  idProveedor: number;
  nombreProveedor?: string;
  esGeografica: boolean;
  reglas?: ZonaReglaResponse[];
};

export type PlataformaDigitalResponse = LeadEntity;

export type PaquetePlataformaResponse = LeadEntity & {
  idPlataforma: number;
  plataforma?: string;
  cantidadMeses?: number;
  cantidadUsuarios?: number;
  consumeCreditos?: boolean;
  cantidadCreditosConsumidos?: number;
  precioVenta?: number;
};

export type CredencialPlataformaResponse = LeadEntity & {
  idPaquete: number;
  paquete?: string;
  idPlataforma?: number;
  plataforma?: string;
  usuario?: string;
  password?: string;
  fechaCreacion?: string;
  fechaExpiracion?: string;
  estado?: string;
  cuposTotales?: number;
  cuposUsados?: number;
  cuposDisponibles?: number;
  observacion?: string;
};

export type ServiciosProveedorResponse = {
  idProveedor: number;
  nombreProveedor: string;
  internets: unknown[];
  televisiones: unknown[];
  telefonos: unknown[];
};

export type UbigeoItem = {
  id: number;
  nombre: string;
  codigo?: string;
};

@Injectable({ providedIn: 'root' })
export class CommunityLeadService {
  private readonly http = inject(HttpClient);
  private readonly leadUrl = `${API_CONSTANTS.gatewayBaseUrl}/leads`;

  registrarProveedor(request: unknown): Observable<ProveedorResponse> {
    return this.http.post<ProveedorResponse>(`${this.leadUrl}/proveedores`, request);
  }

  listarProveedores(activo?: boolean): Observable<ProveedorResponse[]> {
    const params = this.optionalActivoParam(activo);
    return this.http.get<ProveedorResponse[]>(`${this.leadUrl}/proveedores`, { params });
  }

  alternarProveedor(idProveedor: number): Observable<ProveedorResponse> {
    return this.http.patch<ProveedorResponse>(`${this.leadUrl}/proveedores/${idProveedor}/estado`, {});
  }

  registrarCuenta(request: unknown): Observable<CuentaPublicitariaResponse> {
    return this.http.post<CuentaPublicitariaResponse>(`${this.leadUrl}/cuentas-publicitarias`, request);
  }

  listarCuentas(activo?: boolean): Observable<CuentaPublicitariaResponse[]> {
    const params = this.optionalActivoParam(activo);
    return this.http.get<CuentaPublicitariaResponse[]>(`${this.leadUrl}/cuentas-publicitarias`, { params });
  }

  listarCuentasActivas(): Observable<CuentaPublicitariaResponse[]> {
    return this.http.get<CuentaPublicitariaResponse[]>(`${this.leadUrl}/cuentas-publicitarias/activas`);
  }

  actualizarNombreCuenta(idCuenta: number, request: { nombreCuenta: string }): Observable<CuentaPublicitariaResponse> {
    return this.http.patch<CuentaPublicitariaResponse>(`${this.leadUrl}/cuentas-publicitarias/${idCuenta}`, request);
  }

  alternarCuenta(idCuenta: number): Observable<CuentaPublicitariaResponse> {
    return this.http.patch<CuentaPublicitariaResponse>(`${this.leadUrl}/cuentas-publicitarias/${idCuenta}/estado`, {});
  }

  registrarRecarga(request: RecargaCuentaPublicitariaRequest): Observable<RecargaCuentaPublicitariaResponse> {
    return this.http.post<RecargaCuentaPublicitariaResponse>(`${this.leadUrl}/cuentas-publicitarias/recargas`, request);
  }

  actualizarRecarga(id: number, request: RecargaCuentaPublicitariaRequest): Observable<RecargaCuentaPublicitariaResponse> {
    return this.http.put<RecargaCuentaPublicitariaResponse>(`${this.leadUrl}/cuentas-publicitarias/recargas/${id}`, request);
  }

  listarRecargas(desde: string, hasta: string, idProveedor?: number | null): Observable<RecargaCuentaPublicitariaResponse[]> {
    let params = new HttpParams().set('desde', desde).set('hasta', hasta);
    if (idProveedor != null) params = params.set('idProveedor', idProveedor);
    return this.http.get<RecargaCuentaPublicitariaResponse[]>(`${this.leadUrl}/cuentas-publicitarias/recargas`, { params });
  }

  registrarCampana(request: unknown): Observable<CampanaResponse> {
    return this.http.post<CampanaResponse>(`${this.leadUrl}/campanas`, request);
  }

  listarCampanas(activo?: boolean): Observable<CampanaResponse[]> {
    const params = this.optionalActivoParam(activo);
    return this.http.get<CampanaResponse[]>(`${this.leadUrl}/campanas`, { params });
  }

  buscarCorreccionCampanaLead(lead: string): Observable<LeadCampanaCorreccionCandidatoResponse[]> {
    return this.http.get<LeadCampanaCorreccionCandidatoResponse[]>(`${this.leadUrl}/preventa/correcciones/campana`, {
      params: new HttpParams().set('lead', lead)
    });
  }

  listarCampanasCorreccionLead(idLead: number): Observable<CampanaResponse[]> {
    return this.http.get<CampanaResponse[]>(`${this.leadUrl}/preventa/correcciones/campana/${idLead}/campanas`);
  }

  corregirCampanaLead(idLead: number, idCampana: number | null): Observable<LeadCampanaCorreccionResponse> {
    return this.http.patch<LeadCampanaCorreccionResponse>(
      `${this.leadUrl}/preventa/correcciones/campana/${idLead}`,
      { idCampana }
    );
  }

  actualizarWhatsappCampana(
    idCampana: number,
    request: { prefijo: string; numeroWhatsApp: string }
  ): Observable<CampanaResponse> {
    return this.http.put<CampanaResponse>(`${this.leadUrl}/campanas/${idCampana}`, request);
  }

  alternarCampana(idCampana: number): Observable<CampanaResponse> {
    return this.http.patch<CampanaResponse>(`${this.leadUrl}/campanas/${idCampana}/estado`, {});
  }

  registrarGastoCampana(idCampana: number, request: CampanaGastoRequest): Observable<CampanaGastoResponse> {
    return this.http.post<CampanaGastoResponse>(`${this.leadUrl}/campanas/${idCampana}/gastos`, request);
  }

  actualizarGastoCampana(
    idCampana: number,
    idGasto: number,
    request: ActualizarGastoCampanaRequest
  ): Observable<CampanaGastoResponse> {
    return this.http.put<CampanaGastoResponse>(`${this.leadUrl}/campanas/${idCampana}/gastos/${idGasto}`, request);
  }

  obtenerEstadoRegistroGastoCampana(idCampana: number, fecha?: string): Observable<CampanaGastoRegistroEstadoResponse> {
    return this.http.get<CampanaGastoRegistroEstadoResponse>(`${this.leadUrl}/campanas/${idCampana}/gastos/estado-registro`, {
      params: this.optionalDateParam('fecha', fecha)
    });
  }

  listarGastosCampanaDia(idCampana: number, fecha?: string): Observable<CampanaGastoResponse[]> {
    return this.http.get<CampanaGastoResponse[]>(`${this.leadUrl}/campanas/${idCampana}/gastos`, {
      params: this.optionalDateParam('fecha', fecha)
    });
  }

  listarRegistrosGastoPeriodo(
    fechaDesde: string,
    fechaHasta: string,
    idProveedor?: number | null
  ): Observable<CampanaGastoRegistroResponse[]> {
    let params = new HttpParams().set('fechaDesde', fechaDesde).set('fechaHasta', fechaHasta);
    if (idProveedor != null) params = params.set('idProveedor', idProveedor);
    return this.http.get<CampanaGastoRegistroResponse[]>(`${this.leadUrl}/campanas/gastos/registros`, { params });
  }

  listarCierresDiariosCampanaPeriodo(
    idCampana: number,
    fechaDesde: string,
    fechaHasta: string
  ): Observable<CampanaGastoResponse[]> {
    const params = new HttpParams().set('fechaDesde', fechaDesde).set('fechaHasta', fechaHasta);
    return this.http.get<CampanaGastoResponse[]>(`${this.leadUrl}/campanas/${idCampana}/gastos/periodo`, {
      params
    });
  }

  obtenerResumenGastosDiario(fecha?: string, idProveedor?: number | null): Observable<CampanaGastoResumenDiarioResponse> {
    let params = this.optionalDateParam('fecha', fecha);
    if (idProveedor !== null && idProveedor !== undefined) {
      params = params.set('idProveedor', idProveedor);
    }
    return this.http.get<CampanaGastoResumenDiarioResponse>(`${this.leadUrl}/campanas/gastos/resumen-diario`, {
      params
    });
  }

  obtenerResumenGastosMensual(
    anio?: number,
    mes?: number,
    idProveedor?: number | null
  ): Observable<CampanaGastoResumenMensualResponse> {
    let params = new HttpParams();
    if (anio && mes) {
      params = params.set('anio', anio).set('mes', mes);
    }
    if (idProveedor !== null && idProveedor !== undefined) {
      params = params.set('idProveedor', idProveedor);
    }
    return this.http.get<CampanaGastoResumenMensualResponse>(`${this.leadUrl}/campanas/gastos/resumen-mensual`, {
      params
    });
  }

  obtenerResumenGastosPeriodo(
    fechaDesde: string,
    fechaHasta: string,
    idProveedor?: number | null
  ): Observable<CampanaGastoResumenPeriodoResponse> {
    let params = new HttpParams().set('fechaDesde', fechaDesde).set('fechaHasta', fechaHasta);
    if (idProveedor !== null && idProveedor !== undefined) {
      params = params.set('idProveedor', idProveedor);
    }
    return this.http.get<CampanaGastoResumenPeriodoResponse>(
      `${this.leadUrl}/campanas/gastos/resumen-periodo`,
      { params }
    );
  }

  registrarAdicional(request: unknown): Observable<AdicionalResponse> {
    return this.http.post<AdicionalResponse>(`${this.leadUrl}/planes/adicionales`, request);
  }

  listarAdicionales(idProveedor?: number): Observable<AdicionalResponse[]> {
    let params = new HttpParams();
    if (idProveedor) {
      params = params.set('idProveedor', idProveedor);
    }
    return this.http.get<AdicionalResponse[]>(`${this.leadUrl}/planes/adicionales`, { params });
  }

  registrarPlan(request: unknown): Observable<PlanResponse> {
    return this.http.post<PlanResponse>(`${this.leadUrl}/planes`, request);
  }

  listarPlanes(idProveedor?: number, soloVigentes?: boolean): Observable<PlanResponse[]> {
    let params = new HttpParams();
    if (idProveedor) {
      params = params.set('idProveedor', idProveedor);
    }
    if (soloVigentes !== undefined) {
      params = params.set('soloVigentes', soloVigentes);
    }
    return this.http.get<PlanResponse[]>(`${this.leadUrl}/planes`, { params });
  }

  listarServiciosProveedor(idProveedor: number): Observable<ServiciosProveedorResponse> {
    return this.http.get<ServiciosProveedorResponse>(`${this.leadUrl}/planes/servicios`, {
      params: new HttpParams().set('idProveedor', idProveedor)
    });
  }

  listarPlanCampanas(idProveedor?: number, incluirInactivas = false): Observable<PlanCampanaResponse[]> {
    let params = new HttpParams().set('incluirInactivas', incluirInactivas);
    if (idProveedor) {
      params = params.set('idProveedor', idProveedor);
    }
    return this.http.get<PlanCampanaResponse[]>(`${this.leadUrl}/plan-campanas`, { params });
  }

  actualizarPlanCampana(
    idPlanCampana: number,
    request: { idProveedor: number; nombre: string; activo?: boolean }
  ): Observable<PlanCampanaResponse> {
    return this.http.put<PlanCampanaResponse>(`${this.leadUrl}/plan-campanas/${idPlanCampana}`, request);
  }

  actualizarPlan(idPlan: number, request: unknown): Observable<PlanResponse> {
    return this.http.put<PlanResponse>(`${this.leadUrl}/planes/${idPlan}`, request);
  }

  desactivarPlan(idPlan: number): Observable<void> {
    return this.http.delete<void>(`${this.leadUrl}/planes/${idPlan}`);
  }

  registrarPromocion(request: unknown): Observable<PromocionComercialResponse> {
    return this.http.post<PromocionComercialResponse>(`${this.leadUrl}/promociones`, request);
  }

  editarPromocion(idPromocion: number, request: unknown): Observable<PromocionComercialResponse> {
    return this.http.put<PromocionComercialResponse>(`${this.leadUrl}/promociones/${idPromocion}`, request);
  }

  listarPromociones(filters: { idProveedor?: number; idZona?: number; idPlan?: number; etapa?: string }): Observable<PromocionComercialResponse[]> {
    let params = new HttpParams();
    if (filters.idProveedor) {
      params = params.set('idProveedor', filters.idProveedor);
    }
    if (filters.idZona) {
      params = params.set('idZona', filters.idZona);
    }
    if (filters.idPlan) {
      params = params.set('idPlan', filters.idPlan);
    }
    if (filters.etapa) {
      params = params.set('etapa', filters.etapa);
    }
    return this.http.get<PromocionComercialResponse[]>(`${this.leadUrl}/promociones`, { params });
  }

  desactivarPromocion(idPromocion: number): Observable<void> {
    return this.http.delete<void>(`${this.leadUrl}/promociones/${idPromocion}`);
  }

  registrarPlataformaDigital(request: unknown): Observable<PlataformaDigitalResponse> {
    return this.http.post<PlataformaDigitalResponse>(`${this.leadUrl}/postventa/plataformas-digitales/plataformas`, request);
  }

  listarPlataformasDigitales(): Observable<PlataformaDigitalResponse[]> {
    return this.http.get<PlataformaDigitalResponse[]>(`${this.leadUrl}/postventa/plataformas-digitales/plataformas`);
  }

  registrarPaquetePlataforma(request: unknown): Observable<PaquetePlataformaResponse> {
    return this.http.post<PaquetePlataformaResponse>(`${this.leadUrl}/postventa/plataformas-digitales/paquetes`, request);
  }

  listarPaquetesPlataforma(idPlataforma: number): Observable<PaquetePlataformaResponse[]> {
    return this.http.get<PaquetePlataformaResponse[]>(`${this.leadUrl}/postventa/plataformas-digitales/paquetes`, {
      params: new HttpParams().set('idPlataforma', idPlataforma)
    });
  }

  registrarCredencialPlataforma(request: unknown): Observable<CredencialPlataformaResponse> {
    return this.http.post<CredencialPlataformaResponse>(`${this.leadUrl}/postventa/plataformas-digitales/credenciales`, request);
  }

  listarCredencialesPlataformaDisponibles(
    idPaquete: number,
    incluirHistoricas = false
  ): Observable<CredencialPlataformaResponse[]> {
    return this.http.get<CredencialPlataformaResponse[]>(`${this.leadUrl}/postventa/plataformas-digitales/credenciales`, {
      params: new HttpParams().set('idPaquete', idPaquete).set('incluirHistoricas', incluirHistoricas)
    });
  }

  registrarZona(request: unknown): Observable<ZonaResponse> {
    return this.http.post<ZonaResponse>(`${this.leadUrl}/zonas`, request);
  }

  listarZonas(activo?: boolean, idProveedor?: number): Observable<ZonaResponse[]> {
    let params = this.optionalActivoParam(activo);
    if (idProveedor) {
      params = params.set('idProveedor', idProveedor);
    }
    return this.http.get<ZonaResponse[]>(`${this.leadUrl}/zonas`, { params });
  }

  alternarZona(idZona: number): Observable<ZonaResponse> {
    return this.http.patch<ZonaResponse>(`${this.leadUrl}/zonas/${idZona}/estado`, {});
  }

  actualizarZona(idZona: number, request: unknown): Observable<ZonaResponse> {
    return this.http.put<ZonaResponse>(`${this.leadUrl}/zonas/${idZona}`, request);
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

  private optionalActivoParam(activo?: boolean): HttpParams {
    let params = new HttpParams();
    if (activo !== undefined) {
      params = params.set('activo', activo);
    }
    return params;
  }

  private optionalDateParam(name: string, value?: string): HttpParams {
    let params = new HttpParams();
    if (value) {
      params = params.set(name, value);
    }
    return params;
  }
}
