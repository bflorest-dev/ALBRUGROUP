import { CdkDrag, CdkDragDrop, CdkDragHandle, CdkDropList, moveItemInArray } from '@angular/cdk/drag-drop';
import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DialogModule } from 'primeng/dialog';
import { MultiSelectModule } from 'primeng/multiselect';
import { SelectModule } from 'primeng/select';
import { PeriodSelectorComponent } from '../../../../shared/components/period-selector/period-selector.component';
import {
  CLIENTE_OPCIONES,
  CREDENCIALES_OPCIONES,
  ESTADO_OPCIONES,
  ExploradorLeadsFacade,
  MAX_SELECCION,
  PAGO_OPCIONES,
  RANGO_OPCIONES,
  SERVICIO_OPCIONES,
  VISTA_OPCIONES
} from '../../facades/explorador-leads.facade';
import { ExploradorColumna, ExploradorRow, TipoColumna } from '../../services/explorador-leads.service';

type Tono = 'ok' | 'warn' | 'bad' | 'muted';

interface Celda {
  texto: string;
  mono: boolean;
  tono: Tono | null;
  /** Texto completo al pasar el mouse (cuando el visible es una abreviatura). */
  titulo?: string;
}

interface Encabezado {
  key: string;
  label: string;
  ariaSort: 'ascending' | 'descending' | null;
  /** Columna de tags (estado): encabezado y contenido centrados. */
  centro: boolean;
}

type Item =
  | { tipo: 'grupo'; key: string; label: string; cantidad: number | null; continua: boolean; plegado: boolean }
  | { tipo: 'fila'; id: number; nombre: string; celdas: Celda[] };

/** Etiquetas de los codigos que devuelve el backend (mismas que el Excel). */
const ETIQUETAS: Record<string, string> = {
  NUEVO: 'Nuevo',
  ASIGNADO: 'Asignado',
  EN_GESTION: 'En gestión',
  GESTIONADO: 'Gestionado',
  PREVENTA: 'Preventa',
  VENTA: 'Venta',
  POSTVENTA: 'Postventa',
  COBRANZA: 'Cobranza',
  ACTIVO: 'Activo',
  SUSPENDIDO: 'Suspendido',
  BAJA: 'Baja',
  POR_EMITIR: 'Por emitir',
  PENDIENTE_PAGO: 'Pendiente de pago',
  VENCIDA: 'Vencida',
  PAGADA: 'Pagada',
  SIN_CALIFICAR: 'Sin calificar',
  INSATISFECHO: 'Insatisfecho',
  SATISFECHO: 'Satisfecho',
  MUY_SATISFECHO: 'Muy satisfecho',
  ENTREGADAS: 'Entregadas',
  PENDIENTES: 'Pendientes',
  NO_REQUIERE: 'No requiere'
};

/** PAGO con su recibo: un recibo por periodo, asi que periodo 2 = "Pendiente R2". */
const PAGO_CORTO: Record<string, string> = {
  POR_EMITIR: 'Por emitir',
  PENDIENTE_PAGO: 'Pendiente',
  VENCIDA: 'Vencida',
  PAGADA: 'Pagada'
};

const TONOS: Record<string, Tono> = {
  ACTIVO: 'ok', SUSPENDIDO: 'warn', BAJA: 'bad',
  PAGADA: 'ok', PENDIENTE_PAGO: 'warn', VENCIDA: 'bad', POR_EMITIR: 'muted',
  MUY_SATISFECHO: 'ok', SATISFECHO: 'ok', INSATISFECHO: 'bad', SIN_CALIFICAR: 'muted',
  ENTREGADAS: 'ok', PENDIENTES: 'warn', NO_REQUIERE: 'muted'
};

const COLUMNAS_CON_TONO = new Set(['ESTADO_CLIENTE', 'PAGO', 'SATISFACCION', 'CREDENCIALES']);
const COLUMNAS_MONEDA = new Set(['PRECIO_PLAN', 'PRECIO_FINAL']);
const COLUMNAS_MONO = new Set([
  'LEAD', 'DOCUMENTO', 'CELULAR_REGISTRO', 'CELULAR_REFERENCIA', 'COORDENADAS', 'CUSTOMER_ID', 'SEC', 'SOT'
]);

const FECHA_HORA = new Intl.DateTimeFormat('es-PE', {
  timeZone: 'America/Lima',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hour12: false
});

@Component({
  selector: 'app-admin-explorador-leads-page',
  standalone: true,
  imports: [
    FormsModule,
    SelectModule,
    MultiSelectModule,
    DialogModule,
    CdkDropList,
    CdkDrag,
    CdkDragHandle,
    PeriodSelectorComponent
  ],
  providers: [ExploradorLeadsFacade],
  templateUrl: './admin-explorador-leads-page.component.html',
  styleUrl: './admin-explorador-leads-page.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AdminExploradorLeadsPageComponent implements OnInit, OnDestroy {
  protected readonly facade = inject(ExploradorLeadsFacade);

  protected readonly vistaOpciones = VISTA_OPCIONES;
  protected readonly estadoOpciones = ESTADO_OPCIONES;
  protected readonly rangoOpciones = RANGO_OPCIONES;
  protected readonly clienteOpciones = CLIENTE_OPCIONES;
  protected readonly pagoOpciones = PAGO_OPCIONES;
  protected readonly servicioOpciones = SERVICIO_OPCIONES;
  protected readonly credencialesOpciones = CREDENCIALES_OPCIONES;

  /** Grupos plegados en la pagina actual (clave = valor del grupo). */
  protected readonly plegados = signal<ReadonlySet<string>>(new Set());

  // ── Dialogo de columnas ──
  protected readonly dialogoColumnas = signal(false);
  protected readonly borrador = signal<string[]>([]);
  protected readonly anuncio = signal('');

  // ── Dialogo .alb ──
  protected readonly dialogoAlb = signal(false);

  // ── Seleccion y copia ──
  /** Ultima fila marcada en la pagina: ancla para marcar un rango con Shift+clic. */
  private anclaSeleccion: number | null = null;
  /** Mensaje del aviso de copia; es a la vez la burbuja visible y la region `role="status"`. */
  protected readonly copiaMensaje = signal('');
  protected readonly copiaEstado = signal<'ok' | 'error' | null>(null);
  private copiaTimer: ReturnType<typeof setTimeout> | null = null;
  private ultimoMensaje = '';
  protected readonly maxSeleccion = MAX_SELECCION;

  protected readonly idsPagina = computed(() => this.facade.rows().map(r => r.id));

  /** Estado del checkbox del encabezado respecto de la pagina visible. */
  protected readonly estadoPagina = computed<'todos' | 'algunos' | 'ninguno'>(() => {
    const ids = this.idsPagina();
    const sel = this.facade.seleccion();
    const marcados = ids.filter(id => sel.has(id)).length;
    if (!marcados) return 'ninguno';
    return marcados === ids.length ? 'todos' : 'algunos';
  });

  protected readonly encabezados = computed<Encabezado[]>(() => {
    const porKey = this.facade.columnasPorKey();
    const orden = this.facade.ordenEfectivo();
    return this.facade.columnasConsulta().map(key => ({
      key,
      label: porKey.get(key)?.label ?? key,
      ariaSort: orden.key === key ? (orden.direccion === 'ASC' ? 'ascending' : 'descending') : null,
      centro: COLUMNAS_CON_TONO.has(key)
    }));
  });

  /** Filas ya formateadas, con encabezados de grupo intercalados. Cacheado (PITFALLS #5). */
  protected readonly items = computed<Item[]>(() => {
    const columnas = this.facade.columnasConsulta();
    const porKey = this.facade.columnasPorKey();
    const grupo = this.facade.agrupadoConsulta();
    const conteos = new Map(this.facade.grupos().map(g => [g.valor ?? '', g.cantidad]));
    const plegados = this.plegados();
    const tipos = columnas.map(k => porKey.get(k)?.tipo ?? 'TEXTO');

    const items: Item[] = [];
    let grupoActual: string | undefined;
    this.facade.rows().forEach((row, idx) => {
      if (grupo) {
        const valor = row[grupo] == null ? '' : String(row[grupo]);
        if (valor !== grupoActual) {
          grupoActual = valor;
          items.push({
            tipo: 'grupo',
            key: valor,
            label: valor === '' ? 'Sin dato' : etiqueta(valor),
            cantidad: conteos.get(valor) ?? null,
            // La pagina empieza a mitad de un grupo que viene de la pagina anterior.
            continua: idx === 0 && this.facade.page() > 0,
            plegado: plegados.has(valor)
          });
        }
        if (plegados.has(valor)) return;
      }
      items.push({
        tipo: 'fila',
        id: row.id,
        nombre: String(row['LEAD'] ?? row['NOMBRE_TITULAR'] ?? row.id),
        celdas: columnas.map((key, i) => celda(key, tipos[i], row))
      });
    });
    return items;
  });

  protected readonly estadoTabla = computed(() => {
    if (this.facade.isLoading()) return 'Cargando leads…';
    const orden = this.facade.ordenEfectivo();
    const label = orden.key ? this.facade.columnasPorKey().get(orden.key)?.label : null;
    const dir = orden.direccion === 'ASC' ? 'ascendente' : 'descendente';
    return `${this.facade.totalElements()} leads${label ? `, ordenados por ${label} ${dir}` : ''}`;
  });

  // ── Columnas del dialogo ──
  protected readonly grupoColumnas = computed(() => this.facade.catalogoColumnas()?.grupos ?? []);
  protected readonly borradorSet = computed(() => new Set(this.borrador()));
  protected readonly borradorDetalle = computed(() => {
    const porKey = this.facade.columnasPorKey();
    return this.borrador()
      .map(k => porKey.get(k))
      .filter((c): c is ExploradorColumna => !!c);
  });

  /** Salir del tab borra los filtros guardados; recargar la pagina no pasa por aqui y los conserva. */
  ngOnDestroy(): void {
    this.facade.olvidarFiltros();
  }

  ngOnInit(): void {
    void this.facade.init();
  }

  // ── Tabla ──

  protected togglePlegado(key: string): void {
    this.plegados.update(set => {
      const next = new Set(set);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  }

  protected setAgrupar(key: string | null): void {
    this.plegados.set(new Set());
    this.facade.setAgruparPor(key);
  }

  // ── Seleccion ──

  protected toggleFila(id: number, event: Event): void {
    const input = event.target as HTMLInputElement;
    const ids = this.idsPagina();
    const idx = ids.indexOf(id);
    let objetivo = [id];
    // Shift+clic marca (o desmarca) todo el tramo desde la ultima fila tocada.
    if ((event as MouseEvent).shiftKey && this.anclaSeleccion !== null) {
      const desde = Math.min(this.anclaSeleccion, idx);
      const hasta = Math.max(this.anclaSeleccion, idx);
      objetivo = ids.slice(desde, hasta + 1);
    }
    if (!this.facade.marcar(objetivo, input.checked)) {
      input.checked = false;
      this.avisar('error', `Puedes seleccionar hasta ${MAX_SELECCION} leads`);
      return;
    }
    this.anclaSeleccion = idx;
  }

  protected togglePagina(event: Event): void {
    const input = event.target as HTMLInputElement;
    // Con la pagina a medias, el clic completa la pagina (no la vacia).
    const marcar = this.estadoPagina() !== 'todos';
    if (!this.facade.marcar(this.idsPagina(), marcar)) {
      input.checked = false;
      this.avisar('error', `Puedes seleccionar hasta ${MAX_SELECCION} leads`);
    }
    this.anclaSeleccion = null;
  }

  protected limpiarSeleccion(): void {
    this.facade.limpiarSeleccion();
    this.anclaSeleccion = null;
  }

  /**
   * Copia la seleccion como fichas: cada dato en su linea con el nombre de su columna ("Lead: 9535…")
   * y una linea en blanco entre leads. Con una sola columna, una lista simple sin etiquetas. Usa las
   * columnas, el orden y los formatos que se ven en pantalla, y omite los datos vacios.
   */
  protected async copiarSeleccion(): Promise<void> {
    try {
      const { columnas, filas } = await this.facade.filasSeleccionadas();
      if (!filas.length) {
        this.avisar('error', 'Los leads seleccionados ya no cumplen el filtro');
        return;
      }
      const porKey = this.facade.columnasPorKey();
      const tipos = columnas.map(k => porKey.get(k)?.tipo ?? 'TEXTO');
      const limpiar = (t: string) => (t === '—' ? '' : t.replace(/\s*[\r\n]+\s*/g, ' ').trim());
      const etiquetas = columnas.map(k => porKey.get(k)?.label ?? k);
      const conEtiqueta = columnas.length > 1;
      const bloques = filas
        .map(row =>
          columnas
            .map((k, i) => {
              const valor = limpiar(celda(k, tipos[i], row).texto);
              if (!valor) return '';
              return conEtiqueta ? `${etiquetas[i]}: ${valor}` : valor;
            })
            .filter(Boolean)
            .join('\n')
        )
        .filter(Boolean);
      await navigator.clipboard.writeText(bloques.join(columnas.length > 1 ? '\n\n' : '\n'));
      this.avisar('ok', `${filas.length} ${filas.length === 1 ? 'lead copiado' : 'leads copiados'}`);
    } catch (e) {
      console.warn('ExploradorLeads: no se pudo copiar la seleccion', e);
      this.avisar('error', 'No se pudo copiar');
    }
  }

  private avisar(estado: 'ok' | 'error', mensaje: string): void {
    if (this.copiaTimer) clearTimeout(this.copiaTimer);
    // VoiceOver omite un mensaje identico al anterior: un espacio duro lo hace distinto sin leerse.
    const texto = mensaje === this.ultimoMensaje ? mensaje + '\u00A0' : mensaje;
    this.ultimoMensaje = texto;
    this.copiaEstado.set(estado);
    this.copiaMensaje.set('');
    requestAnimationFrame(() => this.copiaMensaje.set(texto));
    this.copiaTimer = setTimeout(() => {
      this.copiaEstado.set(null);
      this.copiaMensaje.set('');
    }, 2600);
  }

  // ── Paginacion ──

  protected irAPagina(event: Event): void {
    const input = event.target as HTMLInputElement;
    const n = Math.trunc(Number(input.value));
    const destino = Number.isFinite(n) ? Math.min(Math.max(n, 1), this.facade.totalPages()) : this.facade.page() + 1;
    input.value = String(destino);
    if (destino - 1 !== this.facade.page()) this.facade.cambiarPagina(destino - 1);
  }

  // ── Dialogo de columnas ──

  protected abrirColumnas(): void {
    const actuales = this.facade.columnasVisibles();
    this.borrador.set(actuales.length ? [...actuales] : [...this.facade.columnasPorDefecto()]);
    this.anuncio.set('');
    this.dialogoColumnas.set(true);
  }

  protected toggleColumna(key: string, visible: boolean): void {
    this.borrador.update(lista => (visible ? [...lista, key] : lista.filter(k => k !== key)));
  }

  protected mover(index: number, delta: -1 | 1): void {
    const destino = index + delta;
    const lista = [...this.borrador()];
    if (destino < 0 || destino >= lista.length) return;
    moveItemInArray(lista, index, destino);
    this.borrador.set(lista);
    const label = this.facade.columnasPorKey().get(lista[destino])?.label ?? '';
    this.anuncio.set(`${label}: posición ${destino + 1} de ${lista.length}`);
  }

  protected soltar(event: CdkDragDrop<string[]>): void {
    if (event.previousIndex === event.currentIndex) return;
    const lista = [...this.borrador()];
    moveItemInArray(lista, event.previousIndex, event.currentIndex);
    this.borrador.set(lista);
    const label = this.facade.columnasPorKey().get(lista[event.currentIndex])?.label ?? '';
    this.anuncio.set(`${label}: posición ${event.currentIndex + 1} de ${lista.length}`);
  }

  protected restablecerColumnas(): void {
    this.borrador.set([...this.facade.columnasPorDefecto()]);
  }

  protected aplicarColumnas(): void {
    if (!this.borrador().length) return;
    this.facade.aplicarColumnas(this.borrador());
    this.dialogoColumnas.set(false);
  }

  // ── Dialogo .alb ──

  protected async confirmarAlb(): Promise<void> {
    const ok = await this.facade.exportarAlb();
    if (ok) this.dialogoAlb.set(false);
  }
}

function etiqueta(codigo: string): string {
  return ETIQUETAS[codigo] ?? codigo;
}

function celda(key: string, tipo: TipoColumna, row: ExploradorRow): Celda {
  const v = row[key];
  if (v == null || v === '') return { texto: '—', mono: false, tono: null };
  switch (tipo) {
    case 'FECHA_HORA':
      return { texto: FECHA_HORA.format(new Date(String(v))).replace(',', ''), mono: true, tono: null };
    case 'FECHA': {
      const [y, m, d] = String(v).split('-');
      return { texto: `${d}/${m}/${y}`, mono: true, tono: null };
    }
    case 'NUMERO':
      return {
        texto: COLUMNAS_MONEDA.has(key)
          ? Number(v).toLocaleString('es-PE', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
          : Number(v).toLocaleString('es-PE'),
        mono: true,
        tono: null
      };
    case 'CORTE':
      return { texto: String(v), mono: true, tono: null };
    case 'ENUM': {
      const recibo = key === 'PAGO' ? row['PAGO_RECIBO'] : null;
      if (typeof recibo === 'number') {
        return {
          texto: `${PAGO_CORTO[String(v)] ?? etiqueta(String(v))} R${recibo}`,
          mono: false,
          tono: TONOS[String(v)] ?? 'muted',
          titulo: `${etiqueta(String(v))} · recibo del periodo ${recibo}`
        };
      }
      return {
        texto: etiqueta(String(v)),
        mono: false,
        tono: COLUMNAS_CON_TONO.has(key) ? TONOS[String(v)] ?? 'muted' : null
      };
    }
    default:
      return { texto: String(v), mono: COLUMNAS_MONO.has(key), tono: null };
  }
}
