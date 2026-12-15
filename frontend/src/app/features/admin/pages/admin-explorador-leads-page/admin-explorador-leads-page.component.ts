import { CdkDrag, CdkDragDrop, CdkDragHandle, CdkDropList, moveItemInArray } from '@angular/cdk/drag-drop';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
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
}

interface Encabezado {
  key: string;
  label: string;
  ariaSort: 'ascending' | 'descending' | null;
}

type Item =
  | { tipo: 'grupo'; key: string; label: string; cantidad: number | null; continua: boolean; plegado: boolean }
  | { tipo: 'fila'; id: number; celdas: Celda[] };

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
export class AdminExploradorLeadsPageComponent implements OnInit {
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

  protected readonly encabezados = computed<Encabezado[]>(() => {
    const porKey = this.facade.columnasPorKey();
    const orden = this.facade.ordenEfectivo();
    return this.facade.columnasConsulta().map(key => ({
      key,
      label: porKey.get(key)?.label ?? key,
      ariaSort: orden.key === key ? (orden.direccion === 'ASC' ? 'ascending' : 'descending') : null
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
    case 'ENUM':
      return {
        texto: etiqueta(String(v)),
        mono: false,
        tono: COLUMNAS_CON_TONO.has(key) ? TONOS[String(v)] ?? 'muted' : null
      };
    default:
      return { texto: String(v), mono: COLUMNAS_MONO.has(key), tono: null };
  }
}
