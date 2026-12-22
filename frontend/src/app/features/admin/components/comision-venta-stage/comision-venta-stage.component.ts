import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import {
  AdminComisionVentaFacade,
  AsesorCorteVM,
  CorteVM,
  Modalidad
} from '../../facades/admin-comision-venta.facade';
import { ComisionVentaAuditDrawerComponent } from '../comision-venta-audit-drawer/comision-venta-audit-drawer.component';

const MODALIDAD_LABELS: Record<Modalidad, string> = {
  PART_TIME: 'Part Time',
  SEMI_FULL: 'Semi Full',
  FULL_TIME: 'Full Time',
  SUPER_FULL: 'Super Full'
};

const MODALIDAD_CORTA: Record<Modalidad, string> = {
  PART_TIME: 'Part',
  SEMI_FULL: 'Semi',
  FULL_TIME: 'Full',
  SUPER_FULL: 'Super'
};

function formatFecha(iso: string): string {
  const [, m, d] = iso.split('-');
  return `${d}/${m}`;
}

type TabId = 'totales' | string;

/** Resultado de un asesor en un corte; `asesor` null si no tuvo ventas en ese corte. */
interface CorteAsesorVM {
  etiqueta: string;
  etiquetaCorta: string;
  asesor: AsesorCorteVM | null;
}

/** Fila de la vista Comisiones: total del asesor + su detalle por corte (para el hover). */
interface TotalFilaVM {
  idAsesor: number;
  nombreAsesor: string;
  comisionBruta: number;
  comisionFinal: number;
  cortes: CorteAsesorVM[];
}

interface HoverDetalle {
  fila: TotalFilaVM;
  left: number;
  top: number | null;
  bottom: number | null;
}

const MESES_CORTOS: Record<string, string> = {
  enero: 'Ene', febrero: 'Feb', marzo: 'Mar', abril: 'Abr', mayo: 'May', junio: 'Jun', julio: 'Jul',
  agosto: 'Ago', septiembre: 'Sep', setiembre: 'Set', octubre: 'Oct', noviembre: 'Nov', diciembre: 'Dic'
};

/** "Octubre · Corte 2" → "Oct · C2". */
function etiquetaCorta(etiqueta: string): string {
  const [mes, corte] = etiqueta.split('·').map(s => s.trim());
  const mesCorto = MESES_CORTOS[(mes ?? '').toLowerCase()] ?? mes;
  const num = corte?.match(/\d+/)?.[0];
  return num ? `${mesCorto} · C${num}` : etiqueta;
}

@Component({
  selector: 'app-comision-venta-stage',
  imports: [DecimalPipe, ComisionVentaAuditDrawerComponent],
  providers: [AdminComisionVentaFacade],
  templateUrl: './comision-venta-stage.component.html',
  styleUrl: './comision-venta-stage.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ComisionVentaStageComponent implements OnInit {
  protected readonly facade = inject(AdminComisionVentaFacade);

  protected readonly cortes = this.facade.cortes;
  protected readonly totales = this.facade.totales;
  protected readonly excluidosPorBaja = this.facade.excluidosPorBaja;
  protected readonly isLoading = this.facade.isLoading;
  protected readonly mesLabel = this.facade.mesLabel;
  protected readonly canGoNext = this.facade.canGoNext;
  protected readonly errorMessage = this.facade.errorMessage;
  protected readonly config = this.facade.config;
  protected readonly fechaLimiteMorosidad = this.facade.fechaLimiteMorosidad;
  protected readonly auditContext = this.facade.auditContext;
  protected readonly auditRows = this.facade.auditRows;
  protected readonly auditLoading = this.facade.auditLoading;
  protected readonly auditError = this.facade.auditError;
  protected readonly auditEstado = this.facade.auditEstado;
  protected readonly auditTotalLeads = this.facade.auditTotalLeads;
  protected readonly auditTotalValidas = this.facade.auditTotalValidas;
  protected readonly auditTotalNoValidas = this.facade.auditTotalNoValidas;
  protected readonly auditDesde = this.facade.auditDesde;
  protected readonly auditHasta = this.facade.auditHasta;
  protected readonly auditTotalElements = this.facade.auditTotalElements;
  protected readonly auditPage = this.facade.auditPage;
  protected readonly auditTotalPages = this.facade.auditTotalPages;
  private auditOrigin: HTMLElement | null = null;

  protected readonly activeTab = signal<TabId>('totales');
  protected readonly proveedorActivo = signal<'WIN' | 'CLARO'>('WIN');

  protected readonly tabs = computed(() => {
    const result: { id: TabId; label: string }[] = [
      { id: 'totales', label: 'Comisiones' }
    ];
    for (const c of this.cortes()) {
      result.push({ id: c.etiqueta, label: c.etiqueta });
    }
    return result;
  });

  protected readonly activeCorte = computed(() => {
    const id = this.activeTab();
    if (id === 'totales') return null;
    return this.cortes().find(c => c.etiqueta === id) ?? null;
  });

  protected readonly totalesFiltrados = computed<TotalFilaVM[]>(() => {
    const cortes = this.cortes();
    const proveedor = this.proveedorActivo();
    const map = new Map<number, TotalFilaVM>();
    cortes.forEach((c, i) => {
      const asesores = proveedor === 'WIN' ? c.asesoresWin : c.asesoresClaro;
      for (const a of asesores) {
        let fila = map.get(a.idAsesor);
        if (!fila) {
          fila = {
            idAsesor: a.idAsesor,
            nombreAsesor: a.nombreAsesor,
            comisionBruta: 0,
            comisionFinal: 0,
            cortes: cortes.map(cc => ({ etiqueta: cc.etiqueta, etiquetaCorta: etiquetaCorta(cc.etiqueta), asesor: null }))
          };
          map.set(a.idAsesor, fila);
        }
        fila.comisionBruta += a.comisionBruta;
        fila.comisionFinal += a.comisionFinal;
        fila.cortes[i].asesor = a;
      }
    });
    return [...map.values()]
      .filter(a => a.comisionFinal > 0)
      .sort((a, b) => b.comisionFinal - a.comisionFinal);
  });

  protected readonly hoverDetalle = signal<HoverDetalle | null>(null);

  protected readonly totalGeneral = computed(() =>
    this.totalesFiltrados().reduce((sum, a) => sum + a.comisionFinal, 0)
  );

  ngOnInit(): void {
    this.facade.start();
  }

  protected mesAnterior(): void {
    this.activeTab.set('totales');
    this.facade.mesAnterior();
  }

  protected mesSiguiente(): void {
    this.activeTab.set('totales');
    this.facade.mesSiguiente();
  }
  protected recargar(): void { this.facade.recargar(); }
  protected resetConfig(): void { this.facade.resetConfig(); }

  protected onFechaLimiteCambio(event: Event): void {
    const valor = (event.target as HTMLInputElement).value;
    this.facade.setFechaLimiteMorosidad(valor || null);
  }

  protected selectTab(id: TabId): void {
    this.facade.invalidarAuditoria();
    this.activeTab.set(id);
  }

  protected selectProveedor(p: 'WIN' | 'CLARO'): void {
    this.facade.invalidarAuditoria();
    this.proveedorActivo.set(p);
  }

  protected abrirAuditoria(event: Event, corte: CorteVM, asesor: AsesorCorteVM): void {
    this.auditOrigin = event.currentTarget as HTMLElement;
    this.facade.abrirAuditoria(corte, asesor, this.proveedorActivo());
  }

  protected cerrarAuditoria(): void {
    this.facade.cerrarAuditoria();
    const origin = this.auditOrigin;
    this.auditOrigin = null;
    queueMicrotask(() => origin?.focus());
  }

  protected reintentarAuditoria(): void { this.facade.reintentarAuditoria(); }

  protected cambiarEstadoAuditoria(estado: 'TODOS' | 'VALIDAS' | 'NO_VALIDAS'): void {
    this.facade.cambiarEstadoAuditoria(estado);
  }

  protected cambiarPaginaAuditoria(delta: number): void { this.facade.cambiarPaginaAuditoria(delta); }

  /** "Full Time" si un solo tramo; "Part → Semi" si cambió de modalidad; "Sin contrato" si no hubo. */
  protected modalidadResumen(a: AsesorCorteVM): string {
    if (a.tramos.length === 0) return 'Sin contrato';
    if (a.tramos.length === 1) return MODALIDAD_LABELS[a.tramos[0].modalidad];
    const secuencia: Modalidad[] = [];
    for (const t of a.tramos) {
      if (secuencia[secuencia.length - 1] !== t.modalidad) secuencia.push(t.modalidad);
    }
    return secuencia.map(m => MODALIDAD_CORTA[m]).join(' → ');
  }

  protected detalleModalidad(a: AsesorCorteVM): string | null {
    if (a.tramos.length === 0) return 'Sin contrato vigente en el mes de asistencia de este corte';
    if (!a.prorrateado) return null;
    const lineas = a.tramos.map(t =>
      `${MODALIDAD_LABELS[t.modalidad]}: ${formatFecha(t.desde)} – ${formatFecha(t.hasta)} (${t.dias} d)`
    );
    const sinContrato = a.diasMes - a.diasConContrato;
    if (sinContrato > 0) lineas.push(`Sin contrato: ${sinContrato} d`);
    return lineas.join('\n');
  }

  /** "2 + 28 d" (cambio de modalidad), "22 de 30 d" (ingreso/cese) o ambos: "2 + 20 de 30 d". */
  protected diasProrrateo(a: AsesorCorteVM): string {
    const dias = a.tramos.map(t => t.dias).join(' + ');
    return a.diasConContrato < a.diasMes ? `${dias} de ${a.diasMes} d` : `${dias} d`;
  }

  /** Ventas mínimas para cumplir la cuota (las ventas son enteras). */
  protected cuotaMinima(cuota: number): number {
    return Math.ceil(cuota - 1e-9);
  }

  /** Cortes en los que el asesor tuvo ventas (para las columnas Modalidad/Cuota del resumen). */
  protected cortesConVentas(fila: TotalFilaVM): (CorteAsesorVM & { asesor: AsesorCorteVM })[] {
    return fila.cortes.filter((c): c is CorteAsesorVM & { asesor: AsesorCorteVM } => c.asesor !== null);
  }

  /** true si todos los cortes con ventas tienen la misma modalidad (se muestra una sola vez). */
  protected modalidadUniforme(fila: TotalFilaVM): boolean {
    const valores = new Set(this.cortesConVentas(fila).map(c => this.modalidadResumen(c.asesor)));
    return valores.size <= 1;
  }

  protected cuotaUniforme(fila: TotalFilaVM): boolean {
    const valores = new Set(this.cortesConVentas(fila).map(c => this.cuotaTexto(c.asesor)));
    return valores.size <= 1;
  }

  protected cuotaTexto(a: AsesorCorteVM): string {
    return a.cuotaEfectiva !== null ? String(this.cuotaMinima(a.cuotaEfectiva)) : '—';
  }

  protected mostrarDetalle(event: Event, fila: TotalFilaVM): void {
    const rect = (event.currentTarget as HTMLElement).getBoundingClientRect();
    const abajo = rect.top < window.innerHeight * 0.55;
    this.hoverDetalle.set({
      fila,
      left: Math.max(8, rect.left + 8),
      top: abajo ? rect.bottom + 6 : null,
      bottom: abajo ? null : window.innerHeight - rect.top + 6
    });
  }

  protected ocultarDetalle(): void {
    this.hoverDetalle.set(null);
  }

  protected formatFechaCorta(iso: string): string {
    return formatFecha(iso);
  }

  protected formatMinutos(min: number): string {
    const h = Math.floor(min / 60);
    const m = min % 60;
    return `${h}h ${String(m).padStart(2, '0')}m`;
  }
}
