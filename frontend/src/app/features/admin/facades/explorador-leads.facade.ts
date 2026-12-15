import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { MetricsPeriodo } from '../../../shared/components/period-selector/period-selector.component';
import { MetricsRango, localToday, monthStart, weekStart } from '../../../shared/utils/metrics-period';
import { CampoTipificacion, TipificacionResponse } from '../../../shared/models/preventa/preventa.models';
import { AdminEquipoService, ProveedorLite } from '../services/admin-equipo.service';
import { AdminTipificacionService } from '../services/admin-tipificacion.service';
import { OrigenResponse } from '../../../shared/models/common/origen.models';
import {
  EstadoClientePostventa,
  EstadoCredencialesExplorador,
  EstadoPagoExplorador,
  EstadoSeguimiento,
  EstadoServicioExplorador,
  ExploradorColumna,
  ExploradorColumnasResponse,
  ExploradorCortesResponse,
  ExploradorGrupo,
  ExploradorLeadsFilter,
  ExploradorLeadsRequest,
  ExploradorLeadsService,
  ExploradorRow,
  FechaExplorador,
  VistaExplorador
} from '../services/explorador-leads.service';

export interface Opcion<T> {
  label: string;
  value: T;
}

/** Valor del multiselect de cortes: "2026-11-01|1", o SIN_CORTE. */
export const SIN_CORTE = 'SIN_CORTE';

const PAGE_SIZE = 50;
/** Tope de leads seleccionados (el backend acepta hasta 1000 ids por consulta). */
export const MAX_SELECCION = 1000;
/** Tamano de pagina maximo del backend: la copia trae la seleccion en tandas de este tamano. */
const LOTE_COPIA = 200;
const DEBOUNCE_MS = 350;
const STORAGE_COLUMNAS = 'albru_explorador_columnas_';
/**
 * Filtros de la sesion: sobreviven a recargar la pagina (sessionStorage) y se borran al salir del tab
 * (`olvidarFiltros()` desde el ngOnDestroy de la pagina, que una recarga no dispara).
 */
const STORAGE_FILTROS = 'albru_explorador_filtros';
const VISTAS: VistaExplorador[] = ['PREVENTA', 'VENTA', 'POSTVENTA', 'COBRANZA', 'INSTALADAS'];

interface FiltrosGuardados {
  idProveedor: number;
  vista: VistaExplorador;
  fechaTipo: FechaExplorador;
  periodo: MetricsPeriodo;
  dia: string | null;
  hasta: string | null;
  estados: EstadoSeguimiento[];
  rango: CampoTipificacion;
  codigosTipificacion: string[];
  codigosSubtipificacion: string[];
  cortesSeleccionados: string[];
  estadosCliente: EstadoClientePostventa[];
  estadosPago: EstadoPagoExplorador[];
  estadosServicio: EstadoServicioExplorador[];
  estadosCredenciales: EstadoCredencialesExplorador[];
  ordenarPor: string | null;
  direccion: 'ASC' | 'DESC';
  agruparPor: string | null;
  page: number;
}

export const VISTA_OPCIONES: Opcion<VistaExplorador>[] = [
  { label: 'Preventa', value: 'PREVENTA' },
  { label: 'Venta', value: 'VENTA' },
  { label: 'Postventa', value: 'POSTVENTA' },
  { label: 'Cobranza', value: 'COBRANZA' },
  { label: 'Instaladas (todas las etapas)', value: 'INSTALADAS' }
];

const FECHAS_POR_VISTA: Partial<Record<VistaExplorador, Opcion<FechaExplorador>[]>> = {
  PREVENTA: [
    { label: 'Fecha de registro', value: 'INGRESO_ETAPA' },
    { label: 'Fecha de última gestión', value: 'ULTIMA_GESTION' }
  ],
  VENTA: [
    { label: 'Fecha ingreso', value: 'INGRESO_ETAPA' },
    { label: 'Fecha registro', value: 'REGISTRO_CRM' },
    { label: 'Fecha grabación', value: 'GRABACION' },
    { label: 'Fecha programación', value: 'PROGRAMACION' },
    { label: 'Fecha rechazo', value: 'RECHAZO' }
  ]
};

export const ESTADO_OPCIONES: Opcion<EstadoSeguimiento>[] = [
  { label: 'Nuevo', value: 'NUEVO' },
  { label: 'Asignado', value: 'ASIGNADO' },
  { label: 'En gestión', value: 'EN_GESTION' },
  { label: 'Gestionado', value: 'GESTIONADO' }
];

export const RANGO_OPCIONES: Opcion<CampoTipificacion>[] = [
  { label: 'Mayor', value: 'MAYOR' },
  { label: 'Última', value: 'ULTIMA' },
  { label: 'Primera', value: 'PRIMERA' }
];

export const CLIENTE_OPCIONES: Opcion<EstadoClientePostventa>[] = [
  { label: 'Activo', value: 'ACTIVO' },
  { label: 'Suspendido', value: 'SUSPENDIDO' },
  { label: 'Baja', value: 'BAJA' }
];

export const PAGO_OPCIONES: Opcion<EstadoPagoExplorador>[] = [
  { label: 'Por emitir', value: 'POR_EMITIR' },
  { label: 'Pendiente de pago', value: 'PENDIENTE_PAGO' },
  { label: 'Vencida', value: 'VENCIDA' },
  { label: 'Pagada', value: 'PAGADA' }
];

export const SERVICIO_OPCIONES: Opcion<EstadoServicioExplorador>[] = [
  { label: 'Sin calificar', value: 'SIN_CALIFICAR' },
  { label: 'Insatisfecho', value: 'INSATISFECHO' },
  { label: 'Satisfecho', value: 'SATISFECHO' },
  { label: 'Muy satisfecho', value: 'MUY_SATISFECHO' }
];

export const CREDENCIALES_OPCIONES: Opcion<EstadoCredencialesExplorador>[] = [
  { label: 'Entregadas', value: 'ENTREGADAS' },
  { label: 'Pendientes', value: 'PENDIENTES' },
  { label: 'No requiere', value: 'NO_REQUIERE' }
];

/** Columna por la que ordena el backend cuando el usuario no eligio orden (sigue a "Fecha de"). */
const ORDEN_POR_FECHA: Record<FechaExplorador, string> = {
  INGRESO_ETAPA: 'FECHA_INGRESO_ETAPA',
  ULTIMA_GESTION: 'FECHA_ULTIMA_GESTION',
  REGISTRO_CRM: 'FECHA_REGISTRO_CRM',
  GRABACION: 'FECHA_GRABACION',
  PROGRAMACION: 'FECHA_PROGRAMACION',
  RECHAZO: 'FECHA_RECHAZO',
  INSTALACION: 'FECHA_INSTALACION'
};

const MESES = ['ENE', 'FEB', 'MAR', 'ABR', 'MAY', 'JUN', 'JUL', 'AGO', 'SEP', 'OCT', 'NOV', 'DIC'];

/**
 * Estado del Explorador de Leads. Sin effects: cada accion del usuario llama a `programarBusqueda()`
 * (debounce) de forma explicita, para no caer en loops effect+signal (PITFALLS #4).
 */
@Injectable()
export class ExploradorLeadsFacade {
  private readonly service = inject(ExploradorLeadsService);
  private readonly equipoService = inject(AdminEquipoService);
  private readonly tipificacionService = inject(AdminTipificacionService);

  // ── Filtros persistentes ──
  readonly idProveedor = signal<number | null>(null);
  readonly vista = signal<VistaExplorador | null>(null);

  // ── Filtros por vista ──
  readonly fechaTipo = signal<FechaExplorador>('INGRESO_ETAPA');
  readonly periodo = signal<MetricsPeriodo>('mes');
  readonly dia = signal<string | null>(monthStart());
  readonly hasta = signal<string | null>(localToday());
  readonly estados = signal<EstadoSeguimiento[]>([]);
  readonly rango = signal<CampoTipificacion>('MAYOR');
  readonly codigosTipificacion = signal<string[]>([]);
  readonly codigosSubtipificacion = signal<string[]>([]);
  readonly cortesSeleccionados = signal<string[]>([]);
  readonly estadosCliente = signal<EstadoClientePostventa[]>([]);
  readonly estadosPago = signal<EstadoPagoExplorador[]>([]);
  readonly estadosServicio = signal<EstadoServicioExplorador[]>([]);
  readonly estadosCredenciales = signal<EstadoCredencialesExplorador[]>([]);

  // ── Presentacion ──
  readonly columnasVisibles = signal<string[]>([]);
  readonly ordenarPor = signal<string | null>(null);
  readonly direccion = signal<'ASC' | 'DESC'>('DESC');
  readonly agruparPor = signal<string | null>(null);
  readonly page = signal(0);
  readonly pageSize = PAGE_SIZE;

  // ── Catalogos ──
  readonly proveedores = signal<ProveedorLite[]>([]);
  readonly origenes = signal<OrigenResponse[]>([]);
  readonly catalogoColumnas = signal<ExploradorColumnasResponse | null>(null);
  readonly tipificaciones = signal<TipificacionResponse[]>([]);
  readonly cortes = signal<ExploradorCortesResponse | null>(null);
  readonly isLoadingCatalog = signal(false);
  readonly isLoadingTipificaciones = signal(false);
  readonly isLoadingCortes = signal(false);
  readonly catalogError = signal<string | null>(null);

  // ── Resultados ──
  readonly rows = signal<ExploradorRow[]>([]);
  readonly grupos = signal<ExploradorGrupo[]>([]);
  readonly totalElements = signal(0);
  readonly isLoading = signal(false);
  readonly error = signal<string | null>(null);
  /** Columnas con las que se pidio la pagina actual (la tabla las pinta aunque cambie la seleccion). */
  readonly columnasConsulta = signal<string[]>([]);
  readonly agrupadoConsulta = signal<string | null>(null);

  // ── Descargas ──
  readonly isExportingExcel = signal(false);
  readonly isExportingAlb = signal(false);
  readonly exportError = signal<string | null>(null);
  readonly origenCodigo = signal('PREDICTIVO');
  readonly maxLeadsPorArchivo = signal(1000);

  private busquedaTimer: ReturnType<typeof setTimeout> | null = null;
  private busquedaId = 0;
  private tipificacionesId = 0;
  private cortesId = 0;
  private columnasId = 0;
  /** Pagina a la que volver tras restaurar los filtros guardados (se usa una sola vez). */
  private paginaRestaurada: number | null = null;
  /** false despues de salir del tab: una busqueda o carga que termine tarde ya no vuelve a guardar. */
  private guardarActivo = true;

  readonly listo = computed(() => this.idProveedor() != null && this.vista() != null);
  readonly fechaOpciones = computed(() => FECHAS_POR_VISTA[this.vista() ?? 'PREVENTA'] ?? []);
  readonly usaPeriodo = computed(() => ['PREVENTA', 'VENTA', 'INSTALADAS'].includes(this.vista() ?? ''));
  readonly usaTipificacion = computed(() => this.vista() === 'PREVENTA' || this.vista() === 'VENTA');
  readonly usaCorte = computed(() => this.vista() === 'POSTVENTA' || this.vista() === 'COBRANZA');

  readonly proveedorOpciones = computed(() =>
    [...this.proveedores()]
      .sort((a, b) => Number(b.activo !== false) - Number(a.activo !== false) || a.nombre.localeCompare(b.nombre))
      .map(p => ({ label: p.activo === false ? `${p.nombre} (inactivo)` : p.nombre, value: p.id }))
  );

  readonly proveedorNombre = computed(() =>
    this.proveedores().find(p => p.id === this.idProveedor())?.nombre ?? ''
  );

  readonly tipificacionOpciones = computed(() =>
    this.tipificaciones().map(t => ({ label: t.codigo, value: t.codigo }))
  );

  /** Subtipificaciones de las tipificaciones elegidas (o de todas), sin repetir codigos. */
  readonly subtipificacionOpciones = computed(() => {
    const elegidas = this.codigosTipificacion();
    const fuente = elegidas.length
      ? this.tipificaciones().filter(t => elegidas.includes(t.codigo))
      : this.tipificaciones();
    const vistos = new Set<string>();
    const opciones: Opcion<string>[] = [];
    for (const t of fuente) {
      for (const s of t.subtipificaciones ?? []) {
        if (!vistos.has(s.codigo)) {
          vistos.add(s.codigo);
          opciones.push({ label: s.codigo, value: s.codigo });
        }
      }
    }
    return opciones.sort((a, b) => a.label.localeCompare(b.label));
  });

  readonly corteOpciones = computed(() => {
    const data = this.cortes();
    if (!data) return [];
    const opciones = data.cortes.map(c => ({
      label: `${corteLabel(c.mesCorteBase, c.numeroCorteBase)} (${c.cantidad})`,
      value: `${c.mesCorteBase}|${c.numeroCorteBase}`
    }));
    if (data.sinCorte > 0) {
      opciones.push({ label: `Sin corte (${data.sinCorte})`, value: SIN_CORTE });
    }
    return opciones;
  });

  /** Mapa key -> columna del catalogo de la vista actual. */
  readonly columnasPorKey = computed(() => {
    const map = new Map<string, ExploradorColumna>();
    for (const g of this.catalogoColumnas()?.grupos ?? []) {
      for (const c of g.columnas) map.set(c.key, c);
    }
    return map;
  });

  readonly agruparOpciones = computed(() => {
    const opciones: Opcion<string | null>[] = [{ label: 'Sin agrupar', value: null }];
    for (const g of this.catalogoColumnas()?.grupos ?? []) {
      for (const c of g.columnas) {
        if (c.agrupable) opciones.push({ label: c.label, value: c.key });
      }
    }
    return opciones;
  });

  /** Orden efectivo (el elegido o el de por defecto de la vista), para marcar aria-sort. */
  readonly ordenEfectivo = computed(() => ({
    key: this.ordenarPor() ?? (this.usaCorte() ? 'CORTE' : ORDEN_POR_FECHA[this.fechaTipo()]),
    direccion: this.ordenarPor() ? this.direccion() : 'DESC'
  }));

  readonly totalPages = computed(() => Math.max(1, Math.ceil(this.totalElements() / PAGE_SIZE)));

  // ── Seleccion ──
  /**
   * Ids marcados. Sobrevive a paginar, ordenar, agrupar y cambiar columnas (la copia vuelve a consultar
   * esos ids con las columnas y el orden actuales); se limpia cuando cambian los filtros.
   */
  readonly seleccion = signal<ReadonlySet<number>>(new Set());
  readonly cantidadSeleccion = computed(() => this.seleccion().size);
  readonly isCopiando = signal(false);

  readonly maxLeadsValido = computed(() => {
    const v = this.maxLeadsPorArchivo();
    return Number.isFinite(v) && v >= 50 && v <= 5000;
  });

  readonly archivosEstimados = computed(() =>
    this.maxLeadsValido() ? Math.ceil(this.totalElements() / this.maxLeadsPorArchivo()) : 0
  );

  // ── Inicio ──

  async init(): Promise<void> {
    this.isLoadingCatalog.set(true);
    this.catalogError.set(null);
    const [proveedores, origenes] = await Promise.allSettled([
      firstValueFrom(this.equipoService.listarProveedoresIncluyendoInactivos()),
      firstValueFrom(this.service.listarOrigenes())
    ]);
    const errores: string[] = [];
    if (proveedores.status === 'fulfilled') {
      this.proveedores.set(proveedores.value);
    } else {
      errores.push('proveedores');
    }
    if (origenes.status === 'fulfilled') {
      const lista = origenes.value.filter(o => !o.esCampana);
      this.origenes.set(lista);
      if (lista.length && !lista.some(o => o.codigo === this.origenCodigo())) {
        this.origenCodigo.set(lista[0].codigo);
      }
    } else {
      errores.push('orígenes');
    }
    this.catalogError.set(errores.length ? `No se pudieron cargar: ${errores.join(' y ')}.` : null);
    this.isLoadingCatalog.set(false);
    this.restaurarFiltros();
  }

  // ── Filtros guardados (recarga de pagina) ──

  private guardarFiltros(page: number): void {
    if (!this.guardarActivo) return;
    const idProveedor = this.idProveedor();
    const vista = this.vista();
    try {
      if (idProveedor == null || vista == null) {
        sessionStorage.removeItem(STORAGE_FILTROS);
        return;
      }
      const data: FiltrosGuardados = {
        idProveedor,
        vista,
        fechaTipo: this.fechaTipo(),
        periodo: this.periodo(),
        dia: this.dia(),
        hasta: this.hasta(),
        estados: this.estados(),
        rango: this.rango(),
        codigosTipificacion: this.codigosTipificacion(),
        codigosSubtipificacion: this.codigosSubtipificacion(),
        cortesSeleccionados: this.cortesSeleccionados(),
        estadosCliente: this.estadosCliente(),
        estadosPago: this.estadosPago(),
        estadosServicio: this.estadosServicio(),
        estadosCredenciales: this.estadosCredenciales(),
        ordenarPor: this.ordenarPor(),
        direccion: this.direccion(),
        agruparPor: this.agruparPor(),
        page
      };
      sessionStorage.setItem(STORAGE_FILTROS, JSON.stringify(data));
    } catch (e) {
      console.warn('ExploradorLeads: no se pudieron guardar los filtros', e);
    }
  }

  /** Vuelve a aplicar los filtros guardados (tras recargar). Si no valen, se descartan sin ruido. */
  private restaurarFiltros(): void {
    let data: FiltrosGuardados | null = null;
    try {
      const raw = sessionStorage.getItem(STORAGE_FILTROS);
      data = raw ? (JSON.parse(raw) as FiltrosGuardados) : null;
    } catch (e) {
      console.warn('ExploradorLeads: filtros guardados invalidos, se descartan', e);
    }
    if (!data) return;
    const proveedorExiste = this.proveedores().some(p => p.id === data.idProveedor);
    if (!proveedorExiste || !VISTAS.includes(data.vista)) {
      sessionStorage.removeItem(STORAGE_FILTROS);
      return;
    }
    this.idProveedor.set(data.idProveedor);
    this.vista.set(data.vista);
    this.fechaTipo.set(data.fechaTipo);
    this.periodo.set(data.periodo);
    this.dia.set(data.dia);
    this.hasta.set(data.hasta);
    this.estados.set(data.estados ?? []);
    this.rango.set(data.rango ?? 'MAYOR');
    this.codigosTipificacion.set(data.codigosTipificacion ?? []);
    this.codigosSubtipificacion.set(data.codigosSubtipificacion ?? []);
    this.cortesSeleccionados.set(data.cortesSeleccionados ?? []);
    this.estadosCliente.set(data.estadosCliente ?? []);
    this.estadosPago.set(data.estadosPago ?? []);
    this.estadosServicio.set(data.estadosServicio ?? []);
    this.estadosCredenciales.set(data.estadosCredenciales ?? []);
    this.ordenarPor.set(data.ordenarPor ?? null);
    this.direccion.set(data.direccion ?? 'DESC');
    this.agruparPor.set(data.agruparPor ?? null);
    this.paginaRestaurada = Number.isInteger(data.page) && data.page > 0 ? data.page : null;
    void this.cargarColumnas();
    void this.cargarCatalogosDeVista();
  }

  /** Al salir del tab: los filtros no se conservan para la proxima visita. */
  olvidarFiltros(): void {
    this.guardarActivo = false;
    if (this.busquedaTimer) {
      clearTimeout(this.busquedaTimer);
      this.busquedaTimer = null;
    }
    try {
      sessionStorage.removeItem(STORAGE_FILTROS);
    } catch (e) {
      console.warn('ExploradorLeads: no se pudieron borrar los filtros guardados', e);
    }
  }

  // ── Cambios de filtros persistentes ──

  setProveedor(id: number | null): void {
    if (id === this.idProveedor()) return;
    this.idProveedor.set(id);
    // La matriz de tipificaciones y los cortes dependen del proveedor.
    this.codigosTipificacion.set([]);
    this.codigosSubtipificacion.set([]);
    this.cortesSeleccionados.set([]);
    void this.cargarCatalogosDeVista();
    this.programarBusqueda(true);
  }

  setVista(vista: VistaExplorador | null): void {
    if (vista === this.vista()) return;
    this.vista.set(vista);
    this.resetFiltrosDeVista(vista);
    void this.cargarColumnas();
    void this.cargarCatalogosDeVista();
    this.programarBusqueda(true);
  }

  private resetFiltrosDeVista(vista: VistaExplorador | null): void {
    this.fechaTipo.set(vista === 'INSTALADAS' ? 'INSTALACION' : 'INGRESO_ETAPA');
    this.periodo.set('mes');
    this.dia.set(monthStart());
    this.hasta.set(localToday());
    this.estados.set([]);
    this.rango.set('MAYOR');
    this.codigosTipificacion.set([]);
    this.codigosSubtipificacion.set([]);
    this.cortesSeleccionados.set([]);
    this.estadosCliente.set([]);
    this.estadosPago.set([]);
    this.estadosServicio.set([]);
    this.estadosCredenciales.set([]);
    this.ordenarPor.set(null);
    this.direccion.set('DESC');
    this.agruparPor.set(null);
    this.rows.set([]);
    this.grupos.set([]);
    this.totalElements.set(0);
  }

  // ── Cambios de filtros de la vista ──

  setFechaTipo(value: FechaExplorador): void {
    this.fechaTipo.set(value);
    // Sin orden manual, el backend ordena por la fecha elegida (ver ORDEN_POR_FECHA).
    this.programarBusqueda(true);
  }

  setPeriodo(value: MetricsPeriodo): void {
    this.periodo.set(value);
    if (value === 'dia') {
      this.dia.set(localToday());
      this.hasta.set(localToday());
    }
    this.programarBusqueda(true);
  }

  setRango(rango: MetricsRango): void {
    this.periodo.set('dia');
    this.dia.set(rango.desde);
    this.hasta.set(rango.hasta);
    this.programarBusqueda(true);
  }

  setTipificaciones(codigos: string[]): void {
    this.codigosTipificacion.set(codigos ?? []);
    // Limpia subtipificaciones que ya no pertenecen a las tipificaciones elegidas.
    const validas = new Set(this.subtipificacionOpciones().map(o => o.value));
    this.codigosSubtipificacion.update(subs => subs.filter(s => validas.has(s)));
    this.programarBusqueda(true);
  }

  /** Setter generico para los multiselect/select simples de la vista. */
  actualizar<T>(target: { set(value: T): void }, value: T): void {
    target.set(value);
    this.programarBusqueda(true);
  }

  limpiarFiltros(): void {
    this.resetFiltrosDeVista(this.vista());
    this.programarBusqueda(true);
  }

  // ── Presentacion ──

  ordenar(key: string): void {
    const actual = this.ordenEfectivo();
    if (actual.key === key) {
      this.ordenarPor.set(key);
      this.direccion.set(actual.direccion === 'ASC' ? 'DESC' : 'ASC');
    } else {
      this.ordenarPor.set(key);
      this.direccion.set('ASC');
    }
    this.programarBusqueda(true, 0);
  }

  setAgruparPor(key: string | null): void {
    this.agruparPor.set(key);
    this.programarBusqueda(true, 0);
  }

  aplicarColumnas(keys: string[]): void {
    const vista = this.vista();
    if (!vista || !keys.length) return;
    this.columnasVisibles.set(keys);
    try {
      localStorage.setItem(STORAGE_COLUMNAS + vista, JSON.stringify(keys));
    } catch (e) {
      console.warn('ExploradorLeads: no se pudo guardar la seleccion de columnas', e);
    }
    // Si se oculto la columna por la que se ordenaba, vuelve al orden por defecto.
    const orden = this.ordenarPor();
    if (orden && !keys.includes(orden)) {
      this.ordenarPor.set(null);
      this.direccion.set('DESC');
    }
    this.programarBusqueda(false, this.page());
  }

  columnasPorDefecto(): string[] {
    return this.catalogoColumnas()?.porDefecto ?? [];
  }

  cambiarPagina(page: number): void {
    if (page < 0 || page >= this.totalPages()) return;
    this.programarBusqueda(false, page);
  }

  // ── Busqueda ──

  /** Agenda la busqueda. `resetPagina`: los filtros cambian el universo, se vuelve a la pagina 1. */
  programarBusqueda(resetPagina: boolean, pagina?: number): void {
    if (this.busquedaTimer) clearTimeout(this.busquedaTimer);
    // Sin pagina explicita y volviendo a la 1 = cambio de filtros (ordenar/agrupar pasan pagina 0):
    // el universo cambia, asi que la seleccion anterior ya no aplica.
    if (resetPagina && pagina === undefined) this.limpiarSeleccion();
    const destino = pagina ?? (resetPagina ? 0 : this.page());
    this.guardarFiltros(destino);
    this.busquedaTimer = setTimeout(() => void this.buscar(destino), DEBOUNCE_MS);
  }

  async buscar(pagina = 0): Promise<void> {
    if (this.busquedaTimer) {
      clearTimeout(this.busquedaTimer);
      this.busquedaTimer = null;
    }
    const request = this.armarRequest(pagina);
    if (!request) {
      this.rows.set([]);
      this.grupos.set([]);
      this.totalElements.set(0);
      return;
    }
    const id = ++this.busquedaId;
    this.isLoading.set(true);
    this.error.set(null);
    try {
      const res = await firstValueFrom(this.service.buscar(request));
      if (id !== this.busquedaId) return;
      // Pagina guardada que ya no existe (hay menos leads que al recargar): ir a la ultima.
      if (!res.content.length && res.totalElements > 0 && pagina > 0) {
        const ultima = Math.ceil(res.totalElements / PAGE_SIZE) - 1;
        this.guardarFiltros(ultima);
        return this.buscar(ultima);
      }
      this.rows.set(res.content);
      this.grupos.set(res.grupos ?? []);
      this.totalElements.set(res.totalElements);
      this.page.set(pagina);
      this.columnasConsulta.set(this.columnasDeRequest(request));
      this.agrupadoConsulta.set(request.agruparPor ?? null);
    } catch (e) {
      if (id !== this.busquedaId) return;
      this.rows.set([]);
      this.grupos.set([]);
      this.totalElements.set(0);
      this.error.set(mensajeError(e, 'No se pudo consultar los leads.'));
    } finally {
      if (id === this.busquedaId) this.isLoading.set(false);
    }
  }

  /** Columnas en el orden en que llegan las filas: el grupo primero (igual que el backend). */
  private columnasDeRequest(request: ExploradorLeadsRequest): string[] {
    const grupo = request.agruparPor;
    return grupo ? [grupo, ...request.columnas.filter(c => c !== grupo)] : request.columnas;
  }

  private armarFiltro(): ExploradorLeadsFilter | null {
    const vista = this.vista();
    const idProveedor = this.idProveedor();
    if (!vista || idProveedor == null) return null;
    const f: ExploradorLeadsFilter = { vista, idProveedor };

    if (this.usaPeriodo()) {
      const { desde, hasta } = this.rangoPeriodo();
      f.desde = desde;
      f.hasta = hasta;
      f.fechaTipo = this.fechaTipo();
    }
    if (this.usaTipificacion()) {
      if (this.estados().length) f.estados = this.estados();
      if (vista === 'PREVENTA') f.rangoTipificacion = this.rango();
      if (this.codigosTipificacion().length) f.codigosTipificacion = this.codigosTipificacion();
      if (this.codigosSubtipificacion().length) f.codigosSubtipificacion = this.codigosSubtipificacion();
    }
    if (this.usaCorte()) {
      const sel = this.cortesSeleccionados();
      f.sinCorte = sel.includes(SIN_CORTE);
      f.cortes = sel
        .filter(v => v !== SIN_CORTE)
        .map(v => {
          const [mes, numero] = v.split('|');
          return { mesCorteBase: mes, numeroCorteBase: Number(numero) };
        });
    }
    if ((vista === 'POSTVENTA' || vista === 'INSTALADAS') && this.estadosCliente().length) {
      f.estadosCliente = this.estadosCliente();
    }
    if (vista === 'POSTVENTA') {
      if (this.estadosPago().length) f.estadosPago = this.estadosPago();
      if (this.estadosServicio().length) f.estadosServicio = this.estadosServicio();
      if (this.estadosCredenciales().length) f.estadosCredenciales = this.estadosCredenciales();
    }
    return f;
  }

  private armarRequest(pagina: number): ExploradorLeadsRequest | null {
    const filter = this.armarFiltro();
    // Sin catalogo de columnas aun no se sabe que columnas aplican: se espera a que cargue.
    if (!filter || !this.catalogoColumnas()) return null;
    const columnas = this.columnasVisibles().length ? this.columnasVisibles() : this.columnasPorDefecto();
    return {
      filter,
      columnas,
      ordenarPor: this.ordenarPor(),
      direccion: this.ordenarPor() ? this.direccion() : null,
      agruparPor: this.agruparPor(),
      page: pagina,
      size: PAGE_SIZE
    };
  }

  /** Cotas del periodo elegido. 'semana' y 'mes' van del inicio del periodo hasta hoy. */
  rangoPeriodo(): { desde: string; hasta: string } {
    const hoy = localToday();
    switch (this.periodo()) {
      case 'semana':
        return { desde: weekStart(), hasta: hoy };
      case 'mes':
        return { desde: monthStart(), hasta: hoy };
      default: {
        const desde = this.dia() ?? hoy;
        return { desde, hasta: this.hasta() ?? desde };
      }
    }
  }

  // ── Catalogos dependientes ──

  private async cargarColumnas(): Promise<void> {
    const vista = this.vista();
    const id = ++this.columnasId;
    this.catalogoColumnas.set(null);
    this.columnasVisibles.set([]);
    if (!vista) return;
    try {
      const catalogo = await firstValueFrom(this.service.columnas(vista));
      if (id !== this.columnasId) return;
      this.catalogoColumnas.set(catalogo);
      this.columnasVisibles.set(this.columnasGuardadas(vista, catalogo));
      const pagina = this.paginaRestaurada;
      this.paginaRestaurada = null;
      // Al restaurar se vuelve a la pagina guardada (sin limpiar nada); si no, a la 1.
      this.programarBusqueda(true, pagina ?? undefined);
    } catch (e) {
      if (id !== this.columnasId) return;
      this.catalogError.set(mensajeError(e, 'No se pudo cargar el catálogo de columnas.'));
    }
  }

  /** Columnas guardadas de la vista, descartando las que ya no existen en el catalogo. */
  private columnasGuardadas(vista: VistaExplorador, catalogo: ExploradorColumnasResponse): string[] {
    const validas = new Set(catalogo.grupos.flatMap(g => g.columnas.map(c => c.key)));
    try {
      const raw = localStorage.getItem(STORAGE_COLUMNAS + vista);
      if (raw) {
        const guardadas = (JSON.parse(raw) as string[]).filter(k => validas.has(k));
        if (guardadas.length) return guardadas;
      }
    } catch (e) {
      console.warn('ExploradorLeads: seleccion de columnas guardada invalida, se usan las de por defecto', e);
      localStorage.removeItem(STORAGE_COLUMNAS + vista);
    }
    return catalogo.porDefecto;
  }

  private async cargarCatalogosDeVista(): Promise<void> {
    const vista = this.vista();
    const idProveedor = this.idProveedor();
    await Promise.all([this.cargarTipificaciones(vista, idProveedor), this.cargarCortes(vista, idProveedor)]);
  }

  private async cargarTipificaciones(vista: VistaExplorador | null, idProveedor: number | null): Promise<void> {
    const id = ++this.tipificacionesId;
    this.tipificaciones.set([]);
    if (!idProveedor || (vista !== 'PREVENTA' && vista !== 'VENTA')) {
      this.isLoadingTipificaciones.set(false);
      return;
    }
    this.isLoadingTipificaciones.set(true);
    try {
      const catalogo = await firstValueFrom(this.tipificacionService.getCatalogo(vista, idProveedor, false));
      if (id === this.tipificacionesId) this.tipificaciones.set(catalogo.tipificaciones ?? []);
    } catch (e) {
      if (id === this.tipificacionesId) {
        this.catalogError.set(mensajeError(e, 'No se pudo cargar la matriz de tipificaciones.'));
      }
    } finally {
      if (id === this.tipificacionesId) this.isLoadingTipificaciones.set(false);
    }
  }

  private async cargarCortes(vista: VistaExplorador | null, idProveedor: number | null): Promise<void> {
    const id = ++this.cortesId;
    this.cortes.set(null);
    if (!idProveedor || (vista !== 'POSTVENTA' && vista !== 'COBRANZA')) {
      this.isLoadingCortes.set(false);
      return;
    }
    this.isLoadingCortes.set(true);
    try {
      const data = await firstValueFrom(this.service.cortes(vista, idProveedor));
      if (id === this.cortesId) this.cortes.set(data);
    } catch (e) {
      if (id === this.cortesId) this.catalogError.set(mensajeError(e, 'No se pudieron cargar los cortes.'));
    } finally {
      if (id === this.cortesId) this.isLoadingCortes.set(false);
    }
  }

  // ── Seleccion ──

  /** Marca o desmarca leads. Devuelve false si se pasaria del tope (entonces no marca ninguno). */
  marcar(ids: number[], marcado: boolean): boolean {
    const next = new Set(this.seleccion());
    for (const id of ids) {
      if (marcado) next.add(id);
      else next.delete(id);
    }
    if (marcado && next.size > MAX_SELECCION) return false;
    this.seleccion.set(next);
    return true;
  }

  limpiarSeleccion(): void {
    if (this.seleccion().size) this.seleccion.set(new Set());
  }

  /**
   * Vuelve a consultar los leads seleccionados con las columnas, el orden y la agrupacion actuales,
   * para que lo copiado sea igual a lo que se ve aunque los leads esten en otras paginas.
   */
  async filasSeleccionadas(): Promise<{ columnas: string[]; filas: ExploradorRow[] }> {
    const base = this.armarRequest(0);
    const ids = [...this.seleccion()];
    if (!base || !ids.length) return { columnas: [], filas: [] };
    base.filter.ids = ids;
    base.size = LOTE_COPIA;
    const filas: ExploradorRow[] = [];
    const paginas = Math.ceil(ids.length / LOTE_COPIA);
    this.isCopiando.set(true);
    try {
      for (let p = 0; p < paginas; p++) {
        const res = await firstValueFrom(this.service.buscar({ ...base, page: p }));
        filas.push(...res.content);
      }
    } finally {
      this.isCopiando.set(false);
    }
    return { columnas: this.columnasDeRequest(base), filas };
  }

  // ── Descargas ──

  nombreArchivo(): string {
    const vista = this.vista() ?? 'LEADS';
    const proveedor = this.proveedorNombre().trim().toUpperCase().replace(/[^A-Z0-9_]/g, '_').replace(/_+/g, '_');
    const periodo = this.usaPeriodo()
      ? `${this.rangoPeriodo().desde.replaceAll('-', '')}-${this.rangoPeriodo().hasta.replaceAll('-', '')}`
      : localToday().replaceAll('-', '');
    return `LEADS_${vista}_${proveedor || 'PROVEEDOR'}_${periodo}`;
  }

  async exportarExcel(): Promise<void> {
    const request = this.armarRequest(0);
    if (!request) return;
    this.isExportingExcel.set(true);
    this.exportError.set(null);
    try {
      const blob = await firstValueFrom(this.service.exportExcel(request));
      descargar(blob, `${this.nombreArchivo()}.xlsx`);
    } catch (e) {
      this.exportError.set(await mensajeErrorBlob(e, 'No se pudo generar el Excel.'));
    } finally {
      this.isExportingExcel.set(false);
    }
  }

  async exportarAlb(): Promise<boolean> {
    const filter = this.armarFiltro();
    if (!filter || !this.maxLeadsValido()) return false;
    this.isExportingAlb.set(true);
    this.exportError.set(null);
    try {
      const blob = await firstValueFrom(
        this.service.exportAlb(filter, this.origenCodigo(), this.maxLeadsPorArchivo())
      );
      descargar(blob, `${this.nombreArchivo()}.zip`);
      return true;
    } catch (e) {
      this.exportError.set(await mensajeErrorBlob(e, 'No se pudo generar el archivo encriptado.'));
      return false;
    } finally {
      this.isExportingAlb.set(false);
    }
  }
}

// ── Helpers ──

export function corteLabel(mesCorteBase: string, numero: number): string {
  const [anio, mes] = mesCorteBase.split('-').map(Number);
  return `${MESES[mes - 1]} ${anio} · Corte ${numero}`;
}

function descargar(blob: Blob, nombre: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = nombre;
  a.click();
  URL.revokeObjectURL(url);
}

function mensajeError(e: unknown, fallback: string): string {
  if (e instanceof HttpErrorResponse) {
    const body = e.error as { message?: string; mensaje?: string } | null;
    return body?.message ?? body?.mensaje ?? fallback;
  }
  return fallback;
}

/** Con responseType 'blob' el cuerpo del error tambien llega como Blob: hay que leerlo. */
async function mensajeErrorBlob(e: unknown, fallback: string): Promise<string> {
  if (e instanceof HttpErrorResponse && e.error instanceof Blob) {
    try {
      const body = JSON.parse(await e.error.text()) as { message?: string; mensaje?: string };
      return body.message ?? body.mensaje ?? fallback;
    } catch {
      return fallback;
    }
  }
  return mensajeError(e, fallback);
}
