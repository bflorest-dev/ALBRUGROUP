import { ChangeDetectionStrategy, Component, OnInit, computed, effect, inject, input, signal, viewChild } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { firstValueFrom } from 'rxjs';
import { ButtonModule } from 'primeng/button';
import { DialogModule } from 'primeng/dialog';
import { MessageModule } from 'primeng/message';
import { TooltipModule } from 'primeng/tooltip';
import { MetricsPeriodo } from '../../../../shared/components/period-selector/period-selector.component';
import { resolveMetricsRange } from '../../../../shared/utils/metrics-period';
import { GestionCampoTipi, GestionModo } from '../../services/admin-gestion-campana.service';
import {
  EstadoLeadDetalle,
  PreventaDetalle,
  RankingAsesorDetalle,
  ResumenDiarioService,
  TipificacionesPorHora
} from '../../services/resumen-diario.service';
import { colorRampa } from '../../models/tipificacion-ramp';
import { ResumenAsesorVista, ResumenDiarioFacade, ResumenEstadoFila } from '../../facades/resumen-diario.facade';
import { LeadFichaDetalleDialogComponent } from '../lead-ficha-detalle-dialog/lead-ficha-detalle-dialog.component';
import {
  ResumenTipificacionesHoraDialogComponent,
  TipificacionesPorHoraFilaVista
} from '../resumen-tipificaciones-hora-dialog/resumen-tipificaciones-hora-dialog.component';

/**
 * Panel RESUMEN DIARIO del DASHBOARD de PREVENTA: las 4 tablas del reporte diario como un poster
 * capturable, para un equipo. Provee su propio facade (bloque autónomo) y proyecta los controles
 * compartidos del dashboard por `ng-content`.
 */
@Component({
  selector: 'app-resumen-diario-panel',
  imports: [
    ButtonModule,
    DecimalPipe,
    DialogModule,
    MessageModule,
    ResumenTipificacionesHoraDialogComponent,
    TooltipModule,
    LeadFichaDetalleDialogComponent
  ],
  providers: [ResumenDiarioFacade],
  templateUrl: './resumen-diario-panel.component.html',
  styleUrl: './resumen-diario-panel.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ResumenDiarioPanelComponent implements OnInit {
  protected readonly facade = inject(ResumenDiarioFacade);
  private readonly detalleService = inject(ResumenDiarioService);

  // Modal de detalle de preventas y válidas (drill-down de ambos contadores de los cards).
  protected readonly detalleVisible = signal(false);
  protected readonly detalleLoading = signal(false);
  protected readonly detalleError = signal(false);
  protected readonly detalle = signal<PreventaDetalle[]>([]);
  private readonly detalleModo = signal<GestionModo>('GESTIONADOS');
  protected readonly detalleTipo = signal<'PREVENTAS' | 'VALIDAS'>('VALIDAS');

  protected readonly rankingDetalleVisible = signal(false);
  protected readonly rankingDetalleLoading = signal(false);
  protected readonly rankingDetalleError = signal(false);
  protected readonly rankingDetalle = signal<RankingAsesorDetalle[]>([]);
  protected readonly rankingDetalleAsesor = signal<ResumenAsesorVista | null>(null);
  protected readonly rankingDetalleAsignados = computed(
    () => this.rankingDetalle().filter((row) => row.asignado).length
  );
  protected readonly rankingDetallePreventas = computed(
    () => this.rankingDetalle().filter((row) => row.preventa).length
  );

  protected readonly estadoDetalleVisible = signal(false);
  protected readonly estadoDetalleLoading = signal(false);
  protected readonly estadoDetalleError = signal(false);
  protected readonly estadoDetalle = signal<EstadoLeadDetalle[]>([]);
  protected readonly estadoDetalleFila = signal<ResumenEstadoFila | null>(null);

  protected readonly tipificacionesHoraVisible = signal(false);
  protected readonly tipificacionesHoraLoading = signal(false);
  protected readonly tipificacionesHoraError = signal(false);
  private readonly tipificacionesHora = signal<TipificacionesPorHora[]>([]);

  private readonly fichaDialog = viewChild<LeadFichaDetalleDialogComponent>('fichaDialog');

  /** Card del que se abrió el detalle (para el subtítulo del modal). */
  protected readonly detalleCard = computed(() =>
    this.detalleModo() === 'INGRESADOS' ? 'Ingresos del día' : 'Gestión del día'
  );

  protected readonly detalleTitulo = computed(() =>
    this.detalleTipo() === 'VALIDAS' ? 'Válidas financieras' : 'Preventas del período'
  );

  protected readonly detalleConteoLabel = computed(() =>
    this.detalleTipo() === 'VALIDAS' ? 'válida(s)' : 'preventa(s)'
  );

  readonly externalControls = input(false);
  readonly idEquipo = input<number | null>(null);
  readonly teamScoped = input(false);
  readonly periodo = input<MetricsPeriodo | null>(null);
  readonly dia = input<string | null>(null);
  readonly hasta = input<string | null>(null);
  readonly modo = input<GestionModo | null>(null);
  readonly campo = input<GestionCampoTipi | null>(null);

  private static readonly MESES = [
    'ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'
  ];

  private static readonly ACCENT_FALLBACK = '#64748b';

  /** Color de marca del equipo (con fallback neutro si el equipo no tiene color). */
  protected readonly teamAccent = computed(
    () => this.facade.equipoInfo()?.color || ResumenDiarioPanelComponent.ACCENT_FALLBACK
  );

  /**
   * Color de texto legible sobre la banda de color del equipo. Se decide por la luminancia percibida
   * (fórmula YIQ): colores claros (naranja WinTeam) → texto oscuro; oscuros (rojo ClaroTeam) → blanco.
   * Así funciona con cualquier color que se asigne a un equipo nuevo.
   */
  protected readonly teamOn = computed(() => {
    const rgb = this.parseHex(this.teamAccent());
    if (!rgb) {
      return '#ffffff';
    }
    const yiq = (rgb.r * 299 + rgb.g * 587 + rgb.b * 114) / 1000;
    return yiq >= 150 ? '#1a1005' : '#ffffff';
  });

  private parseHex(hex: string): { r: number; g: number; b: number } | null {
    const clean = hex.replace('#', '').trim();
    if (clean.length !== 6) {
      return null;
    }
    const value = Number.parseInt(clean, 16);
    if (Number.isNaN(value)) {
      return null;
    }
    return { r: (value >> 16) & 255, g: (value >> 8) & 255, b: value & 255 };
  }

  protected readonly modoLabel = computed(() =>
    this.modo() === 'INGRESADOS' ? 'Ingresados' : 'Gestionados'
  );

  protected readonly campoLabel = computed(() => {
    switch (this.campo()) {
      case 'PRIMERA':
        return 'Primera';
      case 'ULTIMA':
        return 'Última';
      default:
        return 'Mayor';
    }
  });

  protected readonly estadoCampo = computed<GestionCampoTipi>(() =>
    this.campo() ?? 'ULTIMA'
  );

  protected readonly estadoCampoLabel = computed(() => {
    const c = this.estadoCampo();
    return c === 'PRIMERA' ? 'Primera' : c === 'MAYOR' ? 'Mayor' : 'Última';
  });

  protected readonly puedeAbrirTipificacionesHora = computed(
    () => this.facade.periodo() === 'dia' && !!this.dia() && (!this.hasta() || this.hasta() === this.dia())
  );

  protected readonly tipificacionesHoraAyuda = computed(() =>
    this.puedeAbrirTipificacionesHora()
      ? 'Muestra la última tipificación registrada por lead en cada hora.'
      : 'Disponible para un solo día.'
  );

  protected readonly tipificacionesHoraEquipo = computed(
    () => this.facade.equipoInfo()?.nombre ?? 'Todos los equipos'
  );

  protected readonly tipificacionesHoraFecha = computed(() => {
    const dia = this.dia();
    return dia ? this.fechaLarga(dia) : 'Hoy';
  });

  protected readonly tipificacionesHoraFilas = computed<TipificacionesPorHoraFilaVista[]>(() =>
    this.tipificacionesHora().map((fila) => {
      const tipificacionesOrdenadas = fila.tipificaciones.slice().sort((a, b) => {
        const ordenA = this.facade.tipificacionOrden(a.codigoTipificacion) ?? Number.MAX_SAFE_INTEGER;
        const ordenB = this.facade.tipificacionOrden(b.codigoTipificacion) ?? Number.MAX_SAFE_INTEGER;
        return ordenA - ordenB || a.codigoTipificacion.localeCompare(b.codigoTipificacion);
      });

      return {
        hora: fila.hora,
        horaLabel: this.horaLabel(fila.hora),
        total: fila.total,
        ariaLabel: `${this.horaLabel(fila.hora)}: ${tipificacionesOrdenadas
          .map((segmento) => `${this.tipificacionNombre(segmento.codigoTipificacion)} ${segmento.cantidad}`)
          .join(', ')}`,
        tipificaciones: tipificacionesOrdenadas.map((segmento) => {
          const label = this.tipificacionNombre(segmento.codigoTipificacion);
          const cantidadLabel = segmento.cantidad === 1 ? 'lead' : 'leads';
          return {
            codigoTipificacion: segmento.codigoTipificacion,
            label,
            orden: this.facade.tipificacionOrden(segmento.codigoTipificacion),
            cantidad: segmento.cantidad,
            porcentaje: segmento.porcentaje,
            color: colorRampa(this.facade.tipificacionOrden(segmento.codigoTipificacion) ?? -1, true),
            tooltip: `${label}: ${segmento.cantidad} ${cantidadLabel} · ${segmento.porcentaje}%`
          };
        })
      };
    })
  );

  protected readonly fechaLabel = computed(() => {
    const periodo = this.periodo();
    if (periodo === 'semana') {
      return 'Semana operativa';
    }
    if (periodo === 'mes') {
      return 'Mes en curso';
    }
    const dia = this.dia();
    if (!dia) {
      return 'Hoy';
    }
    const hasta = this.hasta();
    if (hasta && hasta !== dia) {
      return `${this.fechaLarga(dia)} – ${this.fechaLarga(hasta)}`;
    }
    return this.fechaLarga(dia);
  });

  /** `2026-08-24` → `24 ago 2026` (o el ISO tal cual si no parsea). */
  private fechaLarga(iso: string): string {
    const [anio, mes, dd] = iso.split('-').map((parte) => Number(parte));
    if (!anio || !mes || !dd) {
      return iso;
    }
    return `${dd} ${ResumenDiarioPanelComponent.MESES[mes - 1]} ${anio}`;
  }

  constructor() {
    effect(() => {
      if (!this.externalControls()) {
        return;
      }
      this.facade.setIdEquipo(this.idEquipo());
      this.facade.setModo(this.modo());
      this.facade.setCampo(this.campo());
      this.facade.setPeriodo(this.periodo());
      const dia = this.dia();
      if (dia) {
        this.facade.setRango(dia, this.hasta() || dia);
      }
    });
  }

  ngOnInit(): void {
    this.facade.setIdEquipo(this.idEquipo());
    if (this.modo()) {
      this.facade.setModo(this.modo());
    }
    if (this.campo()) {
      this.facade.setCampo(this.campo());
    }
    if (this.periodo()) {
      this.facade.setPeriodo(this.periodo());
    }
    const dia = this.dia();
    if (dia) {
      this.facade.setRango(dia, this.hasta() || dia);
    }
    this.facade.start();
  }

  /** Abre el detalle de todas las preventas o solo de las válidas del card indicado. */
  protected async abrirDetalle(
    modo: GestionModo,
    tipo: 'PREVENTAS' | 'VALIDAS'
  ): Promise<void> {
    this.detalleModo.set(modo);
    this.detalleTipo.set(tipo);
    this.detalleVisible.set(true);
    this.detalleLoading.set(true);
    this.detalleError.set(false);
    this.detalle.set([]);
    try {
      const range = resolveMetricsRange(this.periodo() ?? 'dia', this.dia(), this.hasta());
      const obtenerDetalle = tipo === 'VALIDAS'
        ? this.detalleService.obtenerValidasDetalle.bind(this.detalleService)
        : this.detalleService.obtenerPreventasDetalle.bind(this.detalleService);
      const filas = await firstValueFrom(
        obtenerDetalle(
          this.idEquipo(),
          modo,
          this.campo() ?? 'ULTIMA',
          range.desde,
          range.hasta
        )
      );
      this.detalle.set(filas);
    } catch {
      this.detalleError.set(true);
    } finally {
      this.detalleLoading.set(false);
    }
  }

  protected estadoFinancieroLabel(estado: PreventaDetalle['estadoFinanciero']): string {
    switch (estado) {
      case 'VALIDA':
        return 'Aprobado';
      case 'DESAPROBADA':
        return 'Desaprobado';
      default:
        return 'Pendiente';
    }
  }

  protected estadoFinancieroClase(estado: PreventaDetalle['estadoFinanciero']): string {
    switch (estado) {
      case 'VALIDA':
        return 'estado-financiero--valida';
      case 'DESAPROBADA':
        return 'estado-financiero--desaprobada';
      default:
        return 'estado-financiero--pendiente';
    }
  }

  protected async abrirTipificacionesHora(): Promise<void> {
    if (!this.puedeAbrirTipificacionesHora()) {
      return;
    }
    this.tipificacionesHoraVisible.set(true);
    await this.cargarTipificacionesHora();
  }

  protected async recargarTipificacionesHora(): Promise<void> {
    if (!this.tipificacionesHoraVisible() || !this.puedeAbrirTipificacionesHora()) {
      return;
    }
    await this.cargarTipificacionesHora();
  }

  private async cargarTipificacionesHora(): Promise<void> {
    const dia = this.dia();
    if (!dia) {
      return;
    }
    this.tipificacionesHoraLoading.set(true);
    this.tipificacionesHoraError.set(false);
    this.tipificacionesHora.set([]);
    try {
      const filas = await firstValueFrom(
        this.detalleService.obtenerTipificacionesPorHora(this.idEquipo(), dia)
      );
      this.tipificacionesHora.set(filas);
    } catch {
      this.tipificacionesHoraError.set(true);
    } finally {
      this.tipificacionesHoraLoading.set(false);
    }
  }

  protected async abrirDetalleRanking(asesor: ResumenAsesorVista): Promise<void> {
    this.rankingDetalleAsesor.set(asesor);
    this.rankingDetalleVisible.set(true);
    this.rankingDetalleLoading.set(true);
    this.rankingDetalleError.set(false);
    this.rankingDetalle.set([]);
    try {
      const range = resolveMetricsRange(this.periodo() ?? 'dia', this.dia(), this.hasta());
      const filas = await firstValueFrom(
        this.detalleService.obtenerRankingAsesorDetalle(
          this.idEquipo(),
          asesor.idAsesor,
          asesor.idAsesor == null && asesor.nombreAsesor === 'OJT',
          this.modo() ?? 'GESTIONADOS',
          range.desde,
          range.hasta
        )
      );
      this.rankingDetalle.set(filas);
    } catch {
      this.rankingDetalleError.set(true);
    } finally {
      this.rankingDetalleLoading.set(false);
    }
  }

  protected async abrirDetalleEstado(fila: ResumenEstadoFila): Promise<void> {
    this.estadoDetalleFila.set(fila);
    this.estadoDetalleVisible.set(true);
    this.estadoDetalleLoading.set(true);
    this.estadoDetalleError.set(false);
    this.estadoDetalle.set([]);
    try {
      const range = resolveMetricsRange(this.periodo() ?? 'dia', this.dia(), this.hasta());
      const filas = await firstValueFrom(
        this.detalleService.obtenerEstadoLeadsDetalle(
          this.idEquipo(),
          fila.key,
          this.modo() ?? 'GESTIONADOS',
          this.estadoCampo(),
          range.desde,
          range.hasta
        )
      );
      this.estadoDetalle.set(filas);
    } catch {
      this.estadoDetalleError.set(true);
    } finally {
      this.estadoDetalleLoading.set(false);
    }
  }

  protected abrirFichaDetalle(idLead: number, lead: string | null, usermeta: string | null, event: Event): void {
    event.stopPropagation();
    const label = lead || (usermeta ? `@${usermeta}` : `#${idLead}`);
    this.fichaDialog()?.abrir(idLead, label);
  }

  /** Hora local (America/Lima) HH:MM de un instante ISO. */
  protected hora(iso: string | null): string {
    if (!iso) {
      return '—';
    }
    const fecha = new Date(iso);
    if (Number.isNaN(fecha.getTime())) {
      return '—';
    }
    return fecha.toLocaleTimeString('es-PE', {
      timeZone: 'America/Lima',
      hour: '2-digit',
      minute: '2-digit',
      hour12: false
    });
  }

  protected fechaHora(iso: string | null): string {
    if (!iso) {
      return '—';
    }
    const fecha = new Date(iso);
    if (Number.isNaN(fecha.getTime())) {
      return '—';
    }
    return fecha.toLocaleString('es-PE', {
      timeZone: 'America/Lima',
      day: '2-digit',
      month: '2-digit',
      year: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      hour12: false
    });
  }

  protected fechaParte(iso: string | null): string {
    if (!iso) {
      return '—';
    }
    const fecha = new Date(iso);
    if (Number.isNaN(fecha.getTime())) {
      return '—';
    }
    return fecha.toLocaleDateString('es-PE', {
      timeZone: 'America/Lima',
      day: '2-digit',
      month: '2-digit',
      year: '2-digit'
    });
  }

  protected horaParte(iso: string | null): string {
    return this.hora(iso);
  }

  private horaLabel(hora: number): string {
    const horaDoce = hora % 12 || 12;
    const meridiano = hora < 12 ? 'AM' : 'PM';
    return `${String(horaDoce).padStart(2, '0')} ${meridiano}`;
  }

  private tipificacionNombre(codigo: string | null): string {
    return (codigo ?? '')
      .trim()
      .replace(/[_-]+/g, ' ')
      .replace(/\s+/g, ' ')
      .toUpperCase();
  }

  protected tipificacionPrincipal(codigo: string | null): string {
    const limpio = codigo?.trim();
    return limpio ? limpio.toUpperCase() : '—';
  }

  protected subtipificacionSecundaria(codigo: string | null): string {
    return this.capitalizarCodigo(codigo);
  }

  protected esFilaPreventa(row: RankingAsesorDetalle): boolean {
    return row.preventa;
  }

  /**
   * Etiqueta compacta del asesor: primer nombre + apellido final.
   *
   * El endpoint entrega el nombre completo concatenado, sin separar nombres y apellidos. El apellido
   * final es la señal más estable para diferenciar asesores con el mismo primer nombre; el tooltip de
   * la tabla conserva el nombre completo.
   */
  protected asesorCorto(nombre: string | null): string {
    const partes = nombre?.trim().split(/\s+/).filter(Boolean) ?? [];
    if (!partes.length) {
      return '—';
    }
    if (partes.length === 1) {
      return partes[0];
    }
    return `${partes[0]} ${partes[partes.length - 1]}`;
  }

  private capitalizarCodigo(codigo: string | null): string {
    const limpio = codigo?.trim();
    if (!limpio) {
      return '—';
    }
    return limpio.toLowerCase().replace(/(^|[\s_])(\p{L})/gu, (_, sep: string, char: string) =>
      `${sep === '_' ? ' ' : sep}${char.toUpperCase()}`
    );
  }

}
