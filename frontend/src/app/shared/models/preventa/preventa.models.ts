import { PageResponse } from '../common/page-response';

export type Direction = 'asc' | 'desc';
export type Etapa = 'PREVENTA' | 'VENTA' | 'POSTVENTA' | 'COBRANZA';
export type EstadoSeguimiento = 'NUEVO' | 'ASIGNADO' | 'EN_GESTION' | 'AGENDADO' | 'GESTIONADO';
export type BaseLead =
  | 'WHATSAPP'
  | 'MESSENGER'
  | 'RECONTACTO'
  | 'PREDICTIVO'
  | 'REFERIDO'
  | 'MASIVO'
  | 'SIN_IDENTIFICAR';

export interface PageQuery {
  pageNumber: number;
  pageSize: number;
  sortBy: string;
  direction: Direction;
}

export interface LeadPendienteResponse {
  id: number;
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  estadoSeguimiento?: EstadoSeguimiento | string | null;
  lastEntryAt?: string | null;
}

export interface AsesorLeadsPendientesResponse {
  idAsesor: number;
  nombreAsesor: string;
  total: number;
  leads: LeadPendienteResponse[];
}

export interface AsesorSinLeadsResponse {
  idAsesor: number;
  sinLeadsDesde?: string | null;
}

export interface SupervisorVentasProveedorResumenResponse {
  idProveedor: number;
  nombreProveedor: string;
  cantidad: number;
}

export interface SupervisorVentasResumenResponse {
  idAsesor: number;
  nombreAsesor: string;
  asignadosActuales: number;
  gestionadosHoy: number;
  preventasHoy: number;
  preventasMes: number;
  preventasMesPorProveedor: SupervisorVentasProveedorResumenResponse[];
}

export interface ProveedorEquipoOption {
  id: number;
  nombre: string;
  fallbackLeadSinCampana?: boolean | null;
  activo?: boolean | null;
}

export interface LeadGtrResponse {
  id: number;
  idEquipo?: number | null;
  createdAt: string;
  lastEntryAt?: string | null;
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  nombreCampana?: string | null;
  nombreCuentaPublicitaria?: string | null;
  nombreProveedorCampana?: string | null;
  idProveedorEquipo?: number | null;
  nombreProveedorEquipo?: string | null;
  numeroWhatsappEmpresa?: string | null;
  origen?: string | null;
  origenCodigo?: string | null;
  nombreTitular?: string | null;
  numeroDocumentoTitularServicio?: string | null;
  direccionSnapshot?: string | null;
  primeraCodigoTipificacion?: string | null;
  primeraCodigoSubtipificacion?: string | null;
  mayorRangoCodigoTipificacion?: string | null;
  mayorRangoCodigoSubtipificacion?: string | null;
  codigoTipificacion?: string | null;
  codigoSubtipificacion?: string | null;
  nombrePlanOfrecido?: string | null;
  nombreAsesorAsignado?: string | null;
  estadoSeguimiento?: EstadoSeguimiento | string | null;
  totalAsignaciones: number;
  totalAsignacionesPreventa?: number | null;
  totalAsignacionesHoyPreventa?: number | null;
  tieneAlertaRegistrosDia?: boolean;
  tieneMultiplesRegistrosDia?: boolean;
  tieneRegistrosMismaCampanaDia?: boolean;
  // Etapa real del lead. En la bandeja diaria casi siempre PREVENTA; si es otra, es una atención GTR.
  etapa?: Etapa | string | null;
}

export interface EquipoCampanaResponse {
  id: number;
  nombre: string;
  activo: boolean;
  idProveedor?: number | null;
  nombreProveedor?: string | null;
  idEquipoAsignado?: number | null;
}

export interface DistribucionCampanaEquipoRequest {
  idCampana: number;
  idEquipo: number | null;
}

export interface DistribucionCampanasProveedorRequest {
  asignaciones: DistribucionCampanaEquipoRequest[];
}

export interface ProveedorCampanasEquipoResponse {
  idProveedor: number;
  nombreProveedor: string;
  equipoIds: number[];
  campanas: EquipoCampanaResponse[];
}

export interface LeadGtrMetricasProveedorResponse {
  idProveedor: number;
  nombreProveedor: string;
  nuevos: number;
  sinGestionar: number;
  gestionados: number;
  preventas: number;
  ingresos: number;
}

export type LeadGtrGroupType =
  | 'ASESOR'
  | 'CAMPANA'
  | 'ESTADO'
  | 'INGRESO'
  | 'PRIMERA_TIPIFICACION'
  | 'MAYOR_TIPIFICACION'
  | 'ULTIMA_TIPIFICACION';

export type LeadGtrGroupMode = 'SIN_AGRUPAR' | LeadGtrGroupType;
export type CampoTipificacion = 'PRIMERA' | 'MAYOR' | 'ULTIMA';

export type MasivoFechaMode = 'GESTIONADOS' | 'REGISTRADOS';

export interface LeadGtrGroupItemResponse {
  idGrupo?: number | null;
  codigoTipificacion?: string | null;
  codigoSubtipificacion?: string | null;
  etiqueta: string;
  cantidad: number;
  sinValor: boolean;
  valor?: string | null;
}

export interface LeadGtrGroupsResponse {
  asesores: LeadGtrGroupItemResponse[];
  campanas: LeadGtrGroupItemResponse[];
  estados: LeadGtrGroupItemResponse[];
  primerasTipificaciones: LeadGtrGroupItemResponse[];
  mayoresTipificaciones: LeadGtrGroupItemResponse[];
  ultimasTipificaciones: LeadGtrGroupItemResponse[];
  ingresos?: LeadGtrGroupItemResponse[];
}

export type LeadVentaGroupType = 'ESTADO' | 'PROVEEDOR' | 'PLAN' | 'ULTIMO_GESTOR' | 'TIPIFICACION';
export type LeadVentaGroupMode = 'SIN_AGRUPAR' | LeadVentaGroupType;

export interface LeadVentaGroupsResponse {
  estados: LeadGtrGroupItemResponse[];
  proveedores: LeadGtrGroupItemResponse[];
  planes: LeadGtrGroupItemResponse[];
  ultimosGestores: LeadGtrGroupItemResponse[];
  tipificaciones: LeadGtrGroupItemResponse[];
}

export interface LeadVentaGroupFilter {
  tipoGrupo?: LeadVentaGroupType;
  valorGrupo?: string[];
  sinValor?: boolean;
}

export interface LeadGtrGroupFilter {
  tipoGrupo?: LeadGtrGroupType;
  idGrupo?: number;
  estado?: EstadoSeguimiento | string;
  codigoTipificacion?: string;
  codigoSubtipificacion?: string;
  fechaIngreso?: string;
  sinValor?: boolean;
}

export interface LeadAgendadoGtrResponse {
  id: number;
  idEquipo?: number | null;
  createdAt: string;
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  nombreCampana?: string | null;
  nombreProveedorCampana?: string | null;
  nombreProveedorEquipo?: string | null;
  origen?: string | null;
  nombreTitular?: string | null;
  codigoTipificacion?: string | null;
  codigoSubtipificacion?: string | null;
  nombreAsesorAsignado?: string | null;
  nombreAsesorTipifico?: string | null;
  estadoSeguimiento?: EstadoSeguimiento | string | null;
  totalAsignaciones: number;
  totalAsignacionesPreventa?: number | null;
  totalAsignacionesHoyPreventa?: number | null;
  fechaAgendamiento?: string | null;
  comentario?: string | null;
  horaProgramada?: string | null;
  fechaProgramacion?: string | null;
}

export interface AgendadosGtrResumenResponse {
  totalActivos: number;
  programadosHoyPorHora: Record<string, number>;
}

export interface MasivoLeadFilters {
  idProveedor?: number;
  idEquipo?: number;
  etapa?: Etapa | string;
  codigosTipificacion?: string[];
  codigosSubtipificacion?: string[];
  campoTipificacion?: CampoTipificacion;
  modoFecha?: MasivoFechaMode;
  fechaDesde?: string;
  fechaHasta?: string;
  tipoGrupo?: LeadGtrGroupType;
  estado?: EstadoSeguimiento | string;
  codigoTipificacion?: string;
  codigoSubtipificacion?: string;
  fechaIngreso?: string;
  sinValor?: boolean;
}

export interface SupervisorHistoricosEquipoMasivoRequest {
  idsLead: number[];
  idEquipo: number;
}

export interface SupervisorHistoricosEquipoResultadoResponse {
  idLead: number;
  movido: boolean;
  operacion: 'MOVIDO' | 'SIN_CAMBIO' | 'ERROR' | string;
  idEquipoAnterior?: number | null;
  idEquipoDestino?: number | null;
  mensaje: string;
}

export interface SupervisorHistoricosEquipoMasivoResponse {
  totalSolicitados: number;
  totalProcesados: number;
  totalMovidos: number;
  totalFallidos: number;
  resultados: SupervisorHistoricosEquipoResultadoResponse[];
}

export interface LeadAsesorVentasResponse {
  id: number;
  fechaAsignacion?: string | null;
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  idCampana?: number | null;
  nombreCampana?: string | null;
  // Snapshots del contacto (documento y direccion) que el GTR puede llenar, o el valor real de
  // preventa si ya existe: identifican el lead en la bandeja sin abrir el modal.
  numeroDocumento?: string | null;
  direccion?: string | null;
  // Origen del lead (logo de proveedor): campaña si la tiene; si no, el fallback del equipo del lead.
  nombreProveedorCampana?: string | null;
  nombreProveedorEquipo?: string | null;
  estadoSeguimiento?: EstadoSeguimiento | string | null;
  // Etapa real del lead y bandera de atención: si el lead no está en PREVENTA, el asesor lo atiende
  // en solo lectura y solo puede tipificarlo (informativo) o crear nuevas oportunidades.
  etapa?: Etapa | string | null;
  atencionOtraEtapa?: boolean;
  esDerivado?: boolean;
}

export interface LeadVentaResponse {
  id: number;
  prefijo: string;
  lead: string;
  usermeta?: string | null;
  etapa?: Etapa | string | null;
  estadoSeguimiento?: EstadoSeguimiento | string | null;
  idAsesorAsignado?: number | null;
  nombreAsesorAsignado?: string | null;
  tipoDocumento?: string | null;
  numeroDocumentoTitularServicio?: string | null;
  origen?: string | null;
  idTipificacion?: number | null;
  codigoTipificacion?: string | null;
  idSubtipificacion?: number | null;
  codigoSubtipificacion?: string | null;
  nombrePlanSnapshot?: string | null;
  nombreProveedorSnapshot?: string | null;
  precioPlanSnapshot?: number | null;
  /** Opción de precio promocional vendida (rework 69). null = precio regular. */
  idPlanPrecioPromocional?: number | null;
  precioPromocionalSnapshot?: number | null;
  mesesPromocionPrecioSnapshot?: number | null;
  nombrePromocionInternaSnapshot?: string | null;
  precioAdicionalesSnapshot?: number | null;
  precioFinal?: number | null;
  diaCorteFacturacion?: number | null;
  mesesPermanenciaSnapshot?: number | null;
  createdAt?: string | null;
  lastEntryAt?: string | null;
  fechaIngresoEtapa?: string | null;
  updatedAt?: string | null;
  totalAsignaciones?: number | null;
  fechaProgramacion?: string | null;
  horaProgramada?: string | null;
  fechaRechazo?: string | null;
  sec?: string | null;
  sot?: string | null;
  customerId?: string | null;
  requiereSecSotVenta?: boolean | null;
  nombreAsesorMeritoPreventa?: string | null;
  nombreAsesorUltimaGestion?: string | null;
  fechaUltimaGestion?: string | null;
  ultimoComentarioTipificacion?: string | null;
  // Enriquecimiento del plan ofrecido (velocidad regular y promocional) para la bandeja BackOffice.
  internetVelocidad?: number | null;
  internetUnidad?: string | null;
  velocidadPromocional?: number | null;
  mesesPromocionVelocidad?: number | null;
  // Fecha/hora de la ultima tipificacion del lead.
  ultimaTipificacionAt?: string | null;
  comentario?: string | null;
  comentarioPreventa?: string | null;
  comentarioValidaciones?: string | null;
  comentarioSeguimiento?: string | null;
}

export type OrigenFilaBandejaVenta = 'ESTADO_ACTUAL' | 'EVENTO_TIPIFICACION';
export type TipoFechaRelevanteVenta =
  | 'PROGRAMACION'
  | 'RECHAZO'
  | 'INSTALACION'
  | 'REGISTRO_CRM'
  | 'GRABACION'
  | 'TIPIFICACION'
  | 'INGRESO'
  | 'ULTIMA_GESTION';
export type CampoFechaListadoVenta =
  | 'AUTO'
  | 'PROGRAMACION'
  | 'RECHAZO'
  | 'INSTALACION'
  | 'TIPIFICACION'
  | 'TIPIFICACION_INSTALADO'
  | 'INGRESO'
  | 'ULTIMA_GESTION';

export interface LeadBandejaVentaResponse {
  idLead: number;
  idEventoReferencia?: number | null;
  origenFila?: OrigenFilaBandejaVenta | string | null;
  etapaActual?: Etapa | string | null;
  estadoSeguimiento?: EstadoSeguimiento | string | null;
  estadoClientePostventa?: string | null;
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  tipoDocumento?: string | null;
  numeroDocumento?: string | null;
  nombreCliente?: string | null;
  departamentoGrupo?: string | null;
  origen?: string | null;
  idTipificacionActual?: number | null;
  codigoTipificacionActual?: string | null;
  idSubtipificacionActual?: number | null;
  codigoSubtipificacionActual?: string | null;
  codigoTipificacionBandeja?: string | null;
  codigoSubtipificacionBandeja?: string | null;
  idSubtipificacionBandeja?: number | null;
  proveedor?: string | null;
  plan?: string | null;
  precioPlan?: number | null;
  promocion?: string | null;
  precioAdicionales?: number | null;
  precioFinal?: number | null;
  diaCorteFacturacion?: number | null;
  mesesPermanencia?: number | null;
  createdAt?: string | null;
  lastEntryAt?: string | null;
  fechaIngresoEtapa?: string | null;
  updatedAt?: string | null;
  sec?: string | null;
  sot?: string | null;
  customerId?: string | null;
  requiereSecSotVenta?: boolean | null;
  nombreAsesorMeritoPreventa?: string | null;
  nombreAsesorUltimaGestion?: string | null;
  fechaUltimaGestion?: string | null;
  idAsesorEvento?: number | null;
  nombreAsesorEvento?: string | null;
  fechaProgramacion?: string | null;
  horaProgramada?: string | null;
  fechaRechazo?: string | null;
  fechaInstalacion?: string | null;
  fechaRegistroCrm?: string | null;
  fechaGrabacion?: string | null;
  fechaTipificacion?: string | null;
  comentarioTipificacion?: string | null;
  comentarioLead?: string | null;
  comentarioPreventa?: string | null;
  comentarioValidaciones?: string | null;
  comentarioSeguimiento?: string | null;
  fechaRelevante?: string | null;
  horaRelevante?: string | null;
  fechaRelevanteAt?: string | null;
  tipoFechaRelevante?: TipoFechaRelevanteVenta | string | null;
}

export interface LeadInstaladoBackofficeResponse {
  idLead: number;
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  tipoDocumento?: string | null;
  numeroDocumento?: string | null;
  nombreCliente?: string | null;
  proveedor?: string | null;
  plan?: string | null;
  nombreAsesorMeritoPreventa?: string | null;
  fechaInstalacion?: string | null;
  fechaTipificacionInstalado?: string | null;
  idAsesorInstalador?: number | null;
  nombreAsesorInstalador?: string | null;
  estadoClientePostventa?: string | null;
  estadoExpediente?: string | null;
  etapaActual?: Etapa | string | null;
}

export interface LeadInstalacionCorreccionCandidatoResponse {
  idLead: number;
  lead?: string | null;
  usermeta?: string | null;
  tipoDocumento?: string | null;
  numeroDocumento?: string | null;
  nombreCliente?: string | null;
  proveedor?: string | null;
  plan?: string | null;
  etapa?: Etapa | string | null;
  sec?: string | null;
  sot?: string | null;
  fechaInstalacion?: string | null;
  fechaTipificacionInstalado?: string | null;
  nombreAsesorInstalador?: string | null;
  faltaSec: boolean;
  faltaSot: boolean;
  faltaFechaInstalacion: boolean;
}

export interface LeadInstalacionCorreccionRequest {
  sec?: string | null;
  sot?: string | null;
  fechaInstalacion?: string | null;
}

export interface LeadInstalacionCorreccionResponse {
  idLead: number;
  lead?: string | null;
  etapa?: Etapa | string | null;
  secAnterior?: string | null;
  secNuevo?: string | null;
  sotAnterior?: string | null;
  sotNuevo?: string | null;
  fechaInstalacionAnterior?: string | null;
  fechaInstalacionNueva?: string | null;
  idEventoInstalado?: number | null;
}

export interface LeadGtrMetricasResponse {
  nuevos: number;
  sinGestionar: number;
  gestionados: number;
  preventas: number;
  ingresos: number;
}

export interface LeadGtrLookupResponse {
  existe: boolean;
  idLead?: number | null;
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  etapaActual?: Etapa | string | null;
  estadoActual?: EstadoSeguimiento | string | null;
  puedeGestionarseEnGtr: boolean;
  // El lead está en otra etapa y el contacto no tiene ninguno en PREVENTA: al registrarlo solo se
  // asigna para que un asesor atienda la comunicación, sin afectar su gestión actual.
  atencionOtraEtapa?: boolean;
  mensajeUsuario?: string | null;
}

export interface LeadContextoLookupResponse {
  existe: boolean;
  idLead?: number | null;
  prefijo?: string | null;
  lead?: string | null;
  etapaActual?: Etapa | string | null;
  estadoActual?: EstadoSeguimiento | string | null;
  puedeGestionar: boolean;
  disponibleParaTomar: boolean;
  gestionadoPorOtroAsesor: boolean;
  nombreAsesorAsignado?: string | null;
  mensajeUsuario?: string | null;
}

// Catalogo de campos de captura cuya visibilidad/obligatoriedad varia por proveedor/equipo (espejo
// del enum CampoConfigurable del backend). Los campos nucleo no entran aqui: van siempre visibles.
export type CampoCaptura =
  | 'NOMBRE_MADRE'
  | 'NOMBRE_PADRE'
  | 'DOC_TITULAR_CELULAR'
  | 'NOMBRE_TITULAR_CELULAR'
  | 'PLANO';

export type Tecnologia = 'HFC' | 'FTTH' | 'HIBRIDA';

export type ParentescoPreventa = 'TITULAR' | 'MADRE' | 'PADRE' | 'HERMANO_A' | 'TIO_A' | 'CONOCIDO';

export interface CampoConfigItem {
  campo: CampoCaptura;
  tab: 'DATOS' | 'DIRECCION';
  descripcion: string;
  visible: boolean;
  requerido: boolean;
}

export interface LeadDetalleResponse extends LeadAsesorVentasResponse {
  /** Opción de precio promocional vendida (rework 69). null = precio regular. */
  idPlanPrecioPromocional?: number | null;
  /** Precio promocional y meses congelados al asignar el plan. */
  precioPromocionalSnapshot?: number | null;
  mesesPromocionPrecioSnapshot?: number | null;
  lastEntryAt?: string | null;
  nombreCampana?: string | null;
  nombreProveedorCampana?: string | null;
  proveedoresEquipo?: ProveedorEquipoOption[] | null;
  idProveedorEquipo?: number | null;
  nombreProveedorEquipo?: string | null;
  numeroParaLlamar?: string | null;
  origen?: string | null;
  idAsesorAsignado?: number | null;
  nombreAsesorAsignado?: string | null;
  tipoDocumento?: string | null;
  numeroDocumentoTitularServicio?: string | null;
  // El detalle sí resuelve titular y correo desde datosPreventa (la bandeja ya no los expone). Se
  // declaran aquí porque el padre dejó de tenerlos al pasar a Documento/Direccion.
  nombreTitular?: string | null;
  correo?: string | null;
  celularRegistro?: string | null;
  celularReferencia?: string | null;
  celularGrabacion?: string | null;
  nombreMadre?: string | null;
  nombrePadre?: string | null;
  fechaNacimiento?: string | null;
  parentesco?: ParentescoPreventa | string | null;
  numeroDocumentoTitularCelularRegistro?: string | null;
  nombreTitularCelularRegistro?: string | null;
  ubigeoNacimiento?: string | null;
  departamentoNacimiento?: string | null;
  provinciaNacimiento?: string | null;
  distritoNacimiento?: string | null;
  ubigeoDomicilio?: string | null;
  departamentoDomicilio?: string | null;
  provinciaDomicilio?: string | null;
  distritoDomicilio?: string | null;
  idTipoDomicilio?: number | null;
  nombreTipoDomicilio?: string | null;
  esVertical?: boolean | null;
  tipoVia?: string | null;
  via?: string | null;
  direccion?: string | null;
  referencia?: string | null;
  latitud?: string | null;
  longitud?: string | null;
  tipoUrbanizacion?: string | null;
  sec?: string | null;
  sot?: string | null;
  customerId?: string | null;
  requiereSecSotVenta?: boolean | null;
  tipificacionActual?: string | null;
  subtipificacionActual?: string | null;
  nombreAsesorMeritoPreventa?: string | null;
  nombreAsesorMeritoVenta?: string | null;
  idZona?: number | null;
  nombreZona?: string | null;
  urbanizacion?: string | null;
  numero?: string | null;
  manzana?: string | null;
  lote?: string | null;
  nombreEdificio?: string | null;
  nombreCondominio?: string | null;
  plano?: string | null;
  piso?: string | null;
  interior?: string | null;
  idPlan?: number | null;
  nombrePlan?: string | null;
  nombreProveedorPlan?: string | null;
  precioPlan?: number | null;
  idPromocionInterna?: number | null;
  nombrePromocionInterna?: string | null;
  precioAdicionales?: number | null;
  precioFinal?: number | null;
  diaCorteFacturacion?: number | null;
  mesesPermanenciaSnapshot?: number | null;
  adicionales?: LeadAdicionalDetalleResponse[] | null;
  totalAsignaciones?: number | null;
  fechaIngresoEtapa?: string | null;
  fechaProgramacion?: string | null;
  fechaRechazo?: string | null;
  horaProgramada?: string | null;
  fechaRelevante?: string | null;
  horaRelevante?: string | null;
  fechaRelevanteAt?: string | null;
  tipoFechaRelevante?: TipoFechaRelevanteVenta | string | null;
  plan?: LeadPlanDetalleResponse | null;
  promocionInterna?: LeadPromocionDetalleResponse | null;
  promocionesInternas?: LeadPromocionDetalleResponse[] | null;
  // Config de campos de captura resuelta por el backend: por cada campo configurable, si se muestra
  // y si es obligatorio para cerrar la venta.
  camposConfig?: CampoConfigItem[] | null;
  ofertaComercialActualizadaVenta?: boolean;
  comentario?: string | null;
  comentarioPreventa?: string | null;
  comentarioValidaciones?: string | null;
  comentarioSeguimiento?: string | null;
  tecnologia?: Tecnologia | string | null;
  esFullClaro?: boolean | null;
  esJalaCobertura?: boolean | null;
  esZonaPintada?: boolean | null;
  estadoExpediente?: string | null;
}

/** Resultado de una operación transaccional exclusiva del Drawer PREVENTA V2. */
export interface PreventaGestionV2Response {
  idLeadTipificado?: number | null;
  idNuevaOportunidad?: number | null;
}

export interface LeadPlanDetalleResponse {
  id?: number | null;
  nombre?: string | null;
  precio?: number | null;
  precioPromocional?: number | null;
  mesesPromocionPrecio?: number | null;
  vigenciaDesde?: string | null;
  vigenciaHasta?: string | null;
  nombreProveedor?: string | null;
  internet?: { id?: number | null; velocidad?: number | null; unidad?: string | null; tecnologia?: string | null } | null;
  television?: { id?: number | null; nombre?: string | null; cantidadCanales?: number | null } | null;
  telefono?: { id?: number | null; minutos?: number | null; descripcion?: string | null } | null;
  velocidadPromocional?: number | null;
  mesesPromocionVelocidad?: number | null;
  nombreZona?: string | null;
  adicionalesIncluidos?: Array<{
    idAdicional?: number | null;
    nombreAdicional?: string | null;
    cantidadIncluida?: number | null;
    permiteCompraAdicional?: boolean | null;
    cantidadMaximaAdicional?: number | null;
  }> | null;
  /** Rework 69: campaña, N PLAY y opciones de precio activas del plan. */
  idPlanCampana?: number | null;
  nombreCampana?: string | null;
  cantidadServicios?: number | null;
  preciosPromocionales?: PlanPrecioPromocionalOpcion[] | null;
}

export interface LeadPromocionCashbackPeriodoResponse {
  numeroPeriodo?: number | null;
  monto?: number | null;
}

export interface LeadPromocionDetalleResponse {
  id?: number | null;
  reglaComercial?: string | null;
  etapa?: string | null;
  nombreProveedor?: string | null;
  nombresZonas?: string[] | null;
  cashbackPeriodos?: LeadPromocionCashbackPeriodoResponse[] | null;
}

export interface LeadAdicionalDetalleResponse {
  idAdicional?: number | null;
  nombreAdicional?: string | null;
  cantidad?: number | null;
  precioUnitario?: number | null;
  subtotal?: number | null;
}

export interface MisPreventaResponse {
  idEventoCierre: number;
  idLead: number;
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  numeroDocumento?: string | null;
  plan?: string | null;
  internetVelocidad?: number | null;
  internetUnidad?: string | null;
  velocidadPromocional?: number | null;
  mesesPromocionVelocidad?: number | null;
  adicionales?: LeadAdicionalDetalleResponse[] | null;
  departamento?: string | null;
  fechaRegistro?: string | null;
  etapaActual?: Etapa | string | null;
  estado?: string | null;
  fechaInstalacionRechazo?: string | null;
  // Ultima gestion de venta dentro del intento; queda disponible para auditoria visual futura.
  codigoTipificacion?: string | null;
  codigoSubtipificacion?: string | null;
}

export interface LeadMeritoCorreccionCandidatoResponse {
  idLead: number;
  lead: string;
  etapaActual: Etapa;
  estadoActual: EstadoSeguimiento;
  idEquipo?: number | null;
  nombreCampana?: string | null;
  nombreProveedorCampana?: string | null;
  nombreProveedorEquipo?: string | null;
  idAsesorMeritoActualPreventa?: number | null;
  asesorMeritoActualPreventa?: string | null;
  fechaMeritoPreventa?: string | null;
  yaCorregido: boolean;
  corregible: boolean;
  motivoNoCorregible?: string | null;
}

export interface LeadMeritoCorreccionRequest {
  idAsesorMerito: number;
  motivo?: string | null;
}

export interface LeadMeritoAdminCorreccionRequest {
  etapaMerito: Etapa;
  idAsesorMerito: number;
  motivo?: string | null;
}

export interface LeadMeritoCorreccionResponse {
  idLead: number;
  lead: string;
  etapaActual: Etapa;
  estadoActual: EstadoSeguimiento;
  idAsesorAnterior: number;
  nombreAsesorAnterior: string;
  idAsesorNuevo: number;
  nombreAsesorNuevo: string;
  fechaMeritoPreventa?: string | null;
  idActor: number;
  nombreActor: string;
  rolActor: string;
  motivo?: string | null;
  fechaCorreccion?: string | null;
}

export interface MisPreventasResumenResponse {
  preventas: number;
  registradas: number;
  instaladas: number;
  registradasEInstaladas: number;
  rechazadas: number;
}

export interface MisPreventasEnfoqueDia {
  sinIngresar: number;
  registradas: number;
  programadas: number;
  subsanables: number;
  rechazadas: number;
  instaladas: number;
  instaladasEnVentana: number;
}

export interface MisPreventasEnfoqueGeneral {
  sinIngresar: number;
  registradas: number;
  programadas: number;
  subsanables: number;
  rechazadas: number;
  instaladas: number;
}

export interface MisPreventasCuadranteResponse {
  preventas: number;
  delMes: MisPreventasEnfoqueDia;
  general: MisPreventasEnfoqueGeneral;
}

export interface LeadRealtimeEvent {
  tipo: string;
  idLead?: number;
  etapa?: Etapa | string | null;
  etapaAnterior?: Etapa | string | null;
  estado?: EstadoSeguimiento | string | null;
  idAsesorAsignado?: number | null;
  idAsesorAnterior?: number | null;
  codigoTipificacion?: string | null;
  codigoSubtipificacion?: string | null;
  idCampanaAnterior?: number | null;
  idCampanaNueva?: number | null;
  nombreCampanaAnterior?: string | null;
  nombreCampanaNueva?: string | null;
  eventosActualizados?: number;
  totalProcesados?: number;
  totalRegistrados?: number;
  totalFallidos?: number;
  occurredAt?: string | null;
}

export interface LeadIntakeRequest {
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
  idCampana?: number | null;
  idOrigen: number;
}

export interface LeadIntakeRetroactivoRequest extends LeadIntakeRequest {
  fechaRegistro?: string;
  horaRegistro: string;
}

export interface LeadSnapshotsRequest {
  numeroDocumentoTitularServicio?: string | null;
  direccion?: string | null;
}

export interface LeadIdentidadRequest {
  prefijo?: string | null;
  lead?: string | null;
  usermeta?: string | null;
}

export interface LeadAsignacionRequest {
  idAsesorAsignado: number;
  nombreAsesorAsignado: string;
  confirmarReasignacion?: boolean;
  confirmarGestionPrevia?: boolean;
  esDerivado?: boolean;
}

export interface LeadTomaGestionGtrRequest {
  confirmarReasignacion?: boolean;
  confirmarGestionPrevia?: boolean;
}

export interface LeadTomaVentaRequest {
  confirmarReasignacion?: boolean;
}

export interface LeadAperturaVentaRequest {
  modoConsulta?: boolean;
  confirmarReasignacion?: boolean;
  idAsesorConfirmado?: number;
}

export interface LeadAperturaVentaResponse {
  modo: 'GESTION' | 'CONSULTA';
  detalle: LeadDetalleResponse;
}

export interface LeadAsignacionMasivaRequest {
  idsLead: number[];
  idAsesorAsignado: number;
  nombreAsesorAsignado: string;
  confirmarReasignacion?: boolean;
  esDerivado?: boolean;
}

export interface LeadAsignacionResultadoResponse {
  idLead: number;
  asignado: boolean;
  mensaje?: string | null;
}

export interface LeadAsignacionMasivaResponse {
  totalSolicitados: number;
  totalProcesados: number;
  totalAsignados: number;
  totalFallidos: number;
  resultados: LeadAsignacionResultadoResponse[];
}

export interface LeadEquipoAsignacionMasivaRequest {
  idsLead: number[];
  idEquipo: number;
}

export interface LeadEquipoAsignacionResultadoResponse {
  idLead: number;
  asignado: boolean;
  mensaje?: string | null;
}

export interface LeadEquipoAsignacionMasivaResponse {
  totalSolicitados: number;
  totalProcesados: number;
  totalAsignados: number;
  totalFallidos: number;
  resultados: LeadEquipoAsignacionResultadoResponse[];
}

export interface LeadIntakeMasivoExcelResultadoResponse {
  fila: number;
  lead?: string | null;
  idLead?: number | null;
  registrado: boolean;
  mensaje?: string | null;
  advertencias?: string[] | null;
  baseUsada?: BaseLead | string | null;
  idCampanaUsada?: number | null;
  campanaUsada?: string | null;
  campanaInferida: boolean;
  operacion?: 'NUEVO' | 'REUTILIZADO' | 'REENCOLADO' | 'NUEVO_POR_PROVEEDOR' | null;
  idEquipoDestino?: number | null;
  proveedorDestino?: string | null;
}

export interface LeadIntakeMasivoExcelResponse {
  totalSolicitados: number;
  totalProcesados: number;
  totalRegistrados: number;
  totalFallidos: number;
  resultados: LeadIntakeMasivoExcelResultadoResponse[];
}

export interface LeadDatosPreventaRequest {
  tipoDocumento: string;
  numeroDocumentoTitularServicio: string;
  ubigeoNacimiento?: string | null;
  nombreTitularServicio?: string | null;
  celularRegistro?: string | null;
  celularReferencia?: string | null;
  celularGrabacion?: string | null;
  correo?: string | null;
  fechaNacimiento?: string | null;
  parentesco?: ParentescoPreventa | string | null;
  nombreMadre?: string | null;
  nombrePadre?: string | null;
  numeroDocumentoTitularCelularRegistro?: string | null;
  nombreTitularCelularRegistro?: string | null;
}

export type TipoNumeroLlamada = 'NUMERO_PARA_LLAMAR' | 'LEAD' | 'CELULAR_REFERENCIA' | 'CELULAR_REGISTRO' | 'CELULAR_GRABACION';

export interface NumeroLlamadaResponse {
  tipo: TipoNumeroLlamada;
  label: string;
  numero: string;
  prioridad: number;
}

export interface LeadNumeroParaLlamarRequest {
  numeroParaLlamar: string;
}

export interface OportunidadHermana {
  id: number;
  numeroDocumentoTitular?: string | null;
  estado?: string | null;
  etapa?: string | null;
  nombreAsesorAsignado?: string | null;
  nombrePlanSnapshot?: string | null;
  lastEntryAt?: string | null;
}

export interface TipoDomicilioOption {
  id: number;
  nombre: string;
  esVertical: boolean;
}

export type TipoUrbanizacion =
  | 'URBANIZACION'
  | 'ASENTAMIENTO_HUMANO'
  | 'ASOCIACION'
  | 'PUEBLO_JOVEN'
  | 'COOPERATIVA'
  | 'CONJUNTO_HABITACIONAL'
  | 'ASOCIACION_PROVIVIENDA'
  | 'AGRUPACION_DE_VIVIENDA'
  | 'RESIDENCIAL';

export interface LeadDireccionRequest {
  ubigeoDomicilio: string;
  idProveedor?: number | null;
  idTipoDomicilio?: number | null;
  tipoVia?: string | null;
  via?: string | null;
  direccion: string;
  referencia?: string | null;
  latitud?: string | null;
  longitud?: string | null;
  tipoUrbanizacion?: TipoUrbanizacion | string | null;
  urbanizacion?: string | null;
  numero?: string | null;
  manzana?: string | null;
  lote?: string | null;
  nombreEdificio?: string | null;
  nombreCondominio?: string | null;
  plano?: string | null;
  piso?: string | null;
  interior?: string | null;
  tecnologia?: Tecnologia | string | null;
  esFullClaro?: boolean | null;
  esJalaCobertura?: boolean | null;
  esZonaPintada?: boolean | null;
}

export interface LeadOfertaAdicionalRequest {
  idAdicional: number;
  cantidad: number;
}

export interface LeadOfertaComercialRequest {
  idPlan?: number | null;
  /** Opción de precio promocional elegida (debe ser del plan). */
  idPlanPrecioPromocional?: number | null;
  /** true = se eligió "Precio regular" explícitamente. */
  sinPrecioPromocional?: boolean | null;
  idPromocionInterna?: number | null;
  adicionales?: LeadOfertaAdicionalRequest[] | null;
}

export interface LeadTipificacionRequest {
  codigoTipificacion: string;
  codigoSubtipificacion: string;
  comentario?: string | null;
  horaProgramada?: string | null;
  idProveedor?: number | null;
  idPlataformaDigitalOfrecida?: number | null;
  tecnologia?: Tecnologia | null;
  esFullClaro?: boolean | null;
}

export interface PlataformaDigitalResponse {
  id: number;
  nombre?: string | null;
  activo?: boolean | null;
}

export interface LeadTipificacionVentaRequest {
  codigoTipificacion: string;
  codigoSubtipificacion: string;
  comentario?: string | null;
  fechaInstalacion?: string | null;
  fechaProgramacion?: string | null;
  fechaRechazo?: string | null;
  horaProgramada?: string | null;
  sec?: string | null;
  sot?: string | null;
  customerId?: string | null;
}

export interface EventoResponse {
  id: number;
  idLead: number;
  // Numero de lead (humano). Solo lo pobla el listado de eventos por empleado.
  lead?: string | null;
  idCampana?: number | null;
  idActor?: number | null;
  nombreActor?: string | null;
  rolActor?: string | null;
  idAsesorAsignado?: number | null;
  nombreAsesorAsignado?: string | null;
  idPlanOfrecido?: number | null;
  idTipificacionResultado?: number | null;
  idSubtipificacionResultado?: number | null;
  accion?: string | null;
  etapa?: Etapa | string | null;
  tipificacion?: string | null;
  subtipificacion?: string | null;
  tipificacionResultado?: string | null;
  subtipificacionResultado?: string | null;
  fechaInstalacion?: string | null;
  fechaProgramacion?: string | null;
  fechaRechazo?: string | null;
  comentario?: string | null;
  horaProgramada?: string | null;
  createdAt?: string | null;
}

export interface CatalogoResponse {
  etapa: string;
  tipificaciones: TipificacionResponse[];
  flujos?: FlujoMatrizTipificacionResponse[];
}

export interface CatalogoProveedorResponse {
  idProveedor: number;
  nombreProveedor: string;
  etapa: string;
  tipificaciones: TipificacionResponse[];
}

export interface FlujoMatrizTipificacionResponse {
  id?: number | null;
  tipificacionOrigenId?: number | null;
  tipificacionDestinoId: number;
  activo?: boolean | null;
}

export interface TipificacionResponse {
  id: number;
  codigo: string;
  descripcion: string;
  orden: number;
  seleccionableManual?: boolean | null;
  subtipificaciones: SubtipificacionResponse[];
}

// Comportamientos data-driven que una subtipi puede disparar (espejo del enum del backend).
export type ComportamientoTipificacion =
  | 'REQUIERE_HORA_PROGRAMADA'
  | 'REQUIERE_FECHA_PROGRAMACION'
  | 'REQUIERE_FECHA_RECHAZO'
  | 'REQUIERE_FECHA_INSTALACION'
  | 'REQUIERE_SEC_SOT'
  | 'REQUIERE_CUSTOMER_ID'
  | 'ASIGNA_ASESOR_MERITO'
  | 'ASIGNA_FECHA_MERITO'
  | 'ANULA_ASESOR_MERITO'
  | 'ANULA_FECHA_MERITO'
  | 'ES_CIERRE_PREVENTA'
  | 'APARECE_EN_AGENDADOS_GTR'
  | 'ES_CANCELACION_PROGRAMACION'
  | 'CIERRA_PERIODO_PAGO_CONFIRMADO'
  | 'CIERRA_PERIODO_BAJA'
  | 'RETORNO_PREVENTA_POR_CONTACTO';

export interface SubtipificacionResponse {
  id: number;
  codigo: string;
  descripcion: string;
  orden: number;
  etapaCambio?: string | null;
  tipificacionConversionId?: number | null;
  subtipificacionConversionId?: number | null;
  comportamientos?: ComportamientoTipificacion[];
}

export interface SubtipificacionCatalogoRequest {
  id?: number | null;
  codigo: string;
  descripcion: string;
  orden: number;
  etapaCambio?: string | null;
  tipificacionConversionId?: number | null;
  subtipificacionConversionId?: number | null;
  comportamientos?: ComportamientoTipificacion[];
}

export interface TipificacionCatalogoRequest {
  id?: number | null;
  codigo: string;
  descripcion: string;
  orden: number;
  seleccionableManual?: boolean | null;
  subtipificaciones: SubtipificacionCatalogoRequest[];
}

export interface CatalogoRequest {
  etapa: string;
  idProveedor: number;
  tipificaciones: TipificacionCatalogoRequest[];
  flujos?: FlujoMatrizTipificacionResponse[];
}

export type MatrizCatalogoRequest = CatalogoRequest;

// Clona la matriz de una etapa desde un proveedor origen a uno destino.
export interface ClonarMatrizRequest {
  etapa: string;
  idProveedorOrigen: number;
  idProveedorDestino: number;
}

export interface CatalogoEstadoRequest {
  etapa: string;
  idProveedor: number;
  tipificacionesActivar: number[];
  tipificacionesDesactivar: number[];
  subtipificacionesActivar: number[];
  subtipificacionesDesactivar: number[];
}

export interface CampanaResponse {
  id: number;
  nombre: string;
  numeroWhatsappEmpresa?: string;
  idProveedor?: number;
  nombreProveedor?: string;
  activo?: boolean;
}

export interface PlanPrecioPromocionalOpcion {
  id: number;
  precio: number;
  meses: number;
}

export interface PlanResponse {
  id: number;
  /** Etiqueta calculada: "<CAMPAÑA> · <N> PLAY" o "<N> PLAY" si es Regular. */
  nombre: string;
  /** null = Regular. */
  idPlanCampana?: number | null;
  nombreCampana?: string | null;
  /** 1/2/3 PLAY. */
  cantidadServicios?: number | null;
  precio?: number;
  /** Opciones de precio promocional activas (rework 69). */
  preciosPromocionales?: PlanPrecioPromocionalOpcion[] | null;
  /** @deprecated primera opción de preciosPromocionales. */
  precioPromocional?: number | null;
  /** @deprecated primera opción de preciosPromocionales. */
  mesesPromocionPrecio?: number | null;
  idProveedor?: number;
  nombreProveedor?: string;
  idZona?: number | null;
  nombreZona?: string | null;
  activo?: boolean;
  // Internet
  internetVelocidad?: number | null;
  internetUnidad?: string | null;
  internetTecnologia?: string | null;
  velocidadPromocional?: number | null;
  mesesPromocionVelocidad?: number | null;
  // Television
  televisionNombre?: string | null;
  televisionCanales?: number | null;
  // Telefono
  telefonoMinutos?: number | null;
  telefonoDescripcion?: string | null;
  // Vigencia
  vigenciaDesde?: string | null;
  vigenciaHasta?: string | null;
}

export type PlanOfertaServiceComposition =
  | 'INTERNET'
  | 'INTERNET_TV'
  | 'INTERNET_TELEFONIA'
  | 'INTERNET_TV_TELEFONIA'
  | 'TV'
  | 'TELEFONIA'
  | 'TV_TELEFONIA';

export type PlanOfertaFilterKey =
  | 'tienePrecioPromocional'
  | 'tieneVelocidadPromocional'
  | 'tienePromocionInterna'
  | 'tipoServicio';

export type PlanOfertaFilterValue = boolean | PlanOfertaServiceComposition | null;

export interface PlanOfertaFilterState {
  tienePrecioPromocional: boolean;
  tieneVelocidadPromocional: boolean;
  tienePromocionInterna: boolean;
  tipoServicio: PlanOfertaServiceComposition | null;
}

export interface PlanOfertaFilterChange {
  key: PlanOfertaFilterKey;
  value: PlanOfertaFilterValue;
}

export interface PlanOfertaFilters extends Partial<PlanOfertaFilterState> {
  idProveedor: number;
  idZona: number | null;
  ignorarZona?: boolean;
}

export interface PromocionComercialResponse {
  id: number;
  reglaComercial: string;
  etapa?: string;
  idProveedor?: number;
  nombreProveedor?: string;
  idsZonas?: number[];
  nombresZonas?: string[];
  idsPlanes?: number[];
  nombresPlanes?: string[];
  cashbackPeriodos?: { numeroPeriodo: number; monto: number }[];
}

export interface AdicionalResponse {
  id: number;
  nombre: string;
  precioUnitario?: number;
  idProveedor?: number;
  nombreProveedor?: string;
}

export interface ZonaResponse {
  id: number;
  nombre: string;
  activo?: boolean;
  idProveedor: number;
  nombreProveedor?: string;
  esGeografica: boolean;
}

export interface UbigeoItem {
  id: number;
  nombre: string;
  codigo?: string;
}

export type LeadPage<T> = PageResponse<T>;

export interface GtrRankingAsesorResponse {
  idAsesor: number;
  nombreAsesor: string | null;
  nuevosGestionadosPeriodo: number;
  asignadosPeriodo: number;
  gestionadosPeriodo: number;
  nuevasOportunidadesPeriodo: number;
  preventasPeriodo: number;
  preventasMes: number;
  preventasMesPorProveedor: { idProveedor: number; nombreProveedor: string; cantidad: number }[];
}

export interface GtrTipificacionCampanaResponse {
  idCampana: number;
  nombreCampana: string;
  codigoTipificacion: string | null;
  codigoSubtipificacion: string | null;
  cantidad: number;
  porcentaje: number;
}

export interface GtrTipificacionRankingResponse {
  codigoTipificacion: string;
  cantidad: number;
  porcentaje: number;
}

export interface GtrSubtipificacionRankingResponse {
  codigoSubtipificacion: string;
  cantidad: number;
  porcentaje: number;
}

// ── MIS PREVENTAS V2 ─────────────────────────────────────────────────────────

export interface MisPreventasV2Conversiones {
  registradasFunnel: number;
  instaladasFunnel: number;
  rechazadasFunnel: number;
  programadasTotal: number;
  programadasInstaladas: number;
  programadasRechazadas: number;
}

export interface MisPreventasV2Response {
  preventas: number;
  delDia: MisPreventasEnfoqueDia;
  delMes: MisPreventasEnfoqueDia;
  conversiones: MisPreventasV2Conversiones;
  /** Único proveedor que gestiona el asesor; lo resuelve el backend por su equipo (no elegible). */
  proveedor: { id: number; nombre: string };
}
