import { Component, ChangeDetectionStrategy, signal, computed, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { ReporteAsistenciaService, FilaReporteAsistencia } from '../../services/reporte-asistencia.service';

type HoraEntradaFiltro = 'actual' | 'todas' | number;

interface HoraEntradaOption {
  hora: number;
  label: string;
  cantidad: number;
}

interface GrupoHoraEntrada {
  hora: number | null;
  label: string;
  rango: string;
  filas: FilaReporteAsistencia[];
}

@Component({
  selector: 'app-reporte-asistencia-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './reporte-asistencia-page.component.html',
  styleUrls: ['./reporte-asistencia-page.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ReporteAsistenciaPageComponent {
  private readonly service = inject(ReporteAsistenciaService);

  private readonly THEME_KEY = 'reporteAsistencia-theme';
  protected readonly theme = signal<'light' | 'dark'>('dark');

  protected readonly anio = signal(new Date().getFullYear());
  protected readonly mes = signal(new Date().getMonth() + 1);
  protected readonly loading = signal(false);
  protected readonly filas = signal<FilaReporteAsistencia[]>([]);
  protected readonly hoveredCol = signal<number | null>(null);

  protected readonly empresaFiltro = signal<string | null>(null);
  protected readonly busqueda = signal('');
  protected readonly rolFiltro = signal<string | null>(null);
  protected readonly horaEntradaFiltro = signal<HoraEntradaFiltro>('actual');
  protected readonly horaActual = signal(new Date().getHours());
  protected readonly vistaTabla = signal<'completa' | 'operativa'>('completa');

  protected readonly empresasDisponibles = computed<string[]>(() => {
    const unique = new Set<string>();
    for (const f of this.filas()) {
      if (f.empleado.empresaContratista) unique.add(f.empleado.empresaContratista.toUpperCase());
    }
    return Array.from(unique).sort((a, b) => a.localeCompare(b));
  });

  protected readonly rolesDisponibles = computed<string[]>(() => {
    const empresa = this.empresaFiltro();
    const unique = new Set<string>();
    for (const f of this.filas()) {
      if (empresa && (f.empleado.empresaContratista ?? '').toUpperCase() !== empresa) continue;
      if (f.empleado.rolPrincipal) unique.add(f.empleado.rolPrincipal);
    }
    return Array.from(unique).sort((a, b) => a.localeCompare(b));
  });

  protected readonly horaEntradaOptions = computed<HoraEntradaOption[]>(() => {
    const empresa = this.empresaFiltro();
    const rol = this.rolFiltro();
    const q = this.busqueda().trim().toLowerCase();
    const porHora = new Map<number, number>();
    for (const fila of this.filas()) {
      if (empresa && (fila.empleado.empresaContratista ?? '').toUpperCase() !== empresa) continue;
      if (rol && fila.empleado.rolPrincipal !== rol) continue;
      if (q && !fila.empleado.nombreCompleto.toLowerCase().includes(q)) continue;
      const hora = this.horaDeEntrada(fila);
      if (hora !== null) porHora.set(hora, (porHora.get(hora) ?? 0) + 1);
    }
    return [...porHora.entries()]
      .sort(([horaA], [horaB]) => horaA - horaB)
      .map(([hora, cantidad]) => ({ hora, label: this.formatHoraEntrada(hora), cantidad }));
  });

  protected readonly horaEntradaActualDisponible = computed(() =>
    this.horaEntradaOptions().some(option => option.hora === this.horaActual())
  );

  protected readonly horaEntradaEfectiva = computed<number | null>(() => {
    const filtro = this.horaEntradaFiltro();
    if (filtro === 'todas') return null;
    if (filtro === 'actual') return this.horaEntradaActualDisponible() ? this.horaActual() : null;
    return filtro;
  });

  protected readonly filasFiltradas = computed<FilaReporteAsistencia[]>(() => {
    const empresa = this.empresaFiltro();
    const rol = this.rolFiltro();
    const q = this.busqueda().trim().toLowerCase();
    const hora = this.horaEntradaEfectiva();
    return this.filas().filter(f => {
      if (empresa && (f.empleado.empresaContratista ?? '').toUpperCase() !== empresa) return false;
      if (rol && f.empleado.rolPrincipal !== rol) return false;
      if (q && !f.empleado.nombreCompleto.toLowerCase().includes(q)) return false;
      if (hora !== null && this.horaDeEntrada(f) !== hora) return false;
      return true;
    });
  });

  protected readonly gruposHoraEntrada = computed<GrupoHoraEntrada[]>(() => {
    const porHora = new Map<number | null, FilaReporteAsistencia[]>();
    for (const fila of this.filasFiltradas()) {
      const hora = this.horaDeEntrada(fila);
      const grupo = porHora.get(hora);
      if (grupo) grupo.push(fila);
      else porHora.set(hora, [fila]);
    }

    return [...porHora.entries()]
      .sort(([horaA], [horaB]) => {
        if (horaA === null) return 1;
        if (horaB === null) return -1;
        return horaA - horaB;
      })
      .map(([hora, filas]) => ({
        hora,
        label: hora === null ? 'Sin horario de hoy' : this.formatHoraEntrada(hora),
        rango: hora === null ? 'No hay entrada programada' : this.formatRangoHora(hora),
        filas
      }));
  });

  protected readonly diasDelMes = computed(() => {
    const d = new Date(this.anio(), this.mes(), 0).getDate();
    return Array.from({ length: d }, (_, i) => i + 1);
  });

  protected readonly diasSemana = computed(() => {
    return this.diasDelMes().map(dia => {
      const d = new Date(this.anio(), this.mes() - 1, dia);
      return ['D', 'L', 'M', 'X', 'J', 'V', 'S'][d.getDay()];
    });
  });

  protected readonly meses = [
    { value: 1, label: 'Enero' }, { value: 2, label: 'Febrero' }, { value: 3, label: 'Marzo' },
    { value: 4, label: 'Abril' }, { value: 5, label: 'Mayo' }, { value: 6, label: 'Junio' },
    { value: 7, label: 'Julio' }, { value: 8, label: 'Agosto' }, { value: 9, label: 'Septiembre' },
    { value: 10, label: 'Octubre' }, { value: 11, label: 'Noviembre' }, { value: 12, label: 'Diciembre' }
  ];

  constructor() {
    try {
      const saved = localStorage.getItem(this.THEME_KEY);
      if (saved === 'light' || saved === 'dark') this.theme.set(saved);
    } catch {}
    this.cargar();
  }

  protected toggleTheme(): void {
    const next = this.theme() === 'light' ? 'dark' : 'light';
    this.theme.set(next);
    try { localStorage.setItem(this.THEME_KEY, next); } catch {}
  }

  protected cargar(): void {
    this.horaActual.set(new Date().getHours());
    this.loading.set(true);
    this.service.cargar(this.anio(), this.mes()).pipe(
      finalize(() => this.loading.set(false))
    ).subscribe(data => this.filas.set(data));
  }

  protected recalcular(): void {
    const ids = this.filas().map(f => f.empleado.idEmpleado);
    if (!ids.length) return;
    this.loading.set(true);
    this.service.recalcular(this.anio(), this.mes(), ids).pipe(
      finalize(() => this.loading.set(false))
    ).subscribe(() => this.cargar());
  }

  protected estadoLetra(estado: string | null): string {
    if (!estado) return '';
    switch (estado) {
      case 'P': return 'P';
      case 'T': case 'TC': case 'TJ': return 'T';
      case 'F': return 'F';
      case 'NL': return 'D';
      case 'ND': return 'ND';
      default: return '';
    }
  }

  protected estadoClase(estado: string | null): string {
    if (!estado) return '';
    switch (estado) {
      case 'P': return 'st-p';
      case 'T': case 'TC': case 'TJ': return 'st-t';
      case 'F': return 'st-f';
      case 'NL': return 'st-d';
      case 'ND': return 'st-nd';
      default: return '';
    }
  }

  protected contarEstado(fila: FilaReporteAsistencia, tipo: 'tardanza' | 'falta'): number {
    if (!fila.resumen) return 0;
    if (tipo === 'tardanza') {
      return fila.resumen.diasTardanza + fila.resumen.diasTardanzaCompensable + fila.resumen.diasTardanzaJustificada;
    }
    return fila.resumen.diasFalta;
  }

  protected formatFecha(fecha: string | null): string {
    if (!fecha) return '-';
    const d = new Date(fecha + 'T00:00:00');
    return `${String(d.getDate()).padStart(2, '0')}/${String(d.getMonth() + 1).padStart(2, '0')}/${d.getFullYear()}`;
  }

  protected formatModalidad(m: string | null): string {
    if (!m) return '-';
    return m.replace(/_/g, ' ').toLowerCase().replace(/^\w/, c => c.toUpperCase());
  }

  protected setEmpresaFiltro(value: string | null): void {
    this.empresaFiltro.set(value);
    this.rolFiltro.set(null);
  }

  protected setHoraEntradaFiltro(value: HoraEntradaFiltro): void {
    this.horaEntradaFiltro.set(value);
  }

  protected isTodasLasHorasActive(): boolean {
    return this.horaEntradaFiltro() === 'todas'
      || (this.horaEntradaFiltro() === 'actual' && !this.horaEntradaActualDisponible());
  }

  protected isHoraEntradaActive(hora: number): boolean {
    const filtro = this.horaEntradaFiltro();
    return filtro === hora
      || (filtro === 'actual' && this.horaEntradaActualDisponible() && this.horaActual() === hora);
  }

  protected formatRol(rol: string): string {
    return rol.toLowerCase().split('_').map(p => p.charAt(0).toUpperCase() + p.slice(1)).join(' ');
  }

  protected formatNombreCorto(nombreCompleto: string): string {
    const palabras = nombreCompleto.trim().split(/\s+/).filter(Boolean);
    if (palabras.length <= 2) return palabras.join(' ');
    return `${palabras[0]} ${palabras[2]}`;
  }

  protected setVistaTabla(vista: 'completa' | 'operativa'): void {
    this.vistaTabla.set(vista);
  }

  protected formatHoraEntrada(hora: number): string {
    const meridiano = hora < 12 ? 'AM' : 'PM';
    const horaVisible = hora % 12 || 12;
    return `${horaVisible} ${meridiano}`;
  }

  protected formatRangoHora(hora: number): string {
    const siguiente = (hora + 1) % 24;
    return `${this.padHora(hora)}:00–${this.padHora(siguiente)}:00`;
  }

  private horaDeEntrada(fila: FilaReporteAsistencia): number | null {
    const valor = fila.empleado.horaEntradaProgramada;
    if (!valor) return null;
    const hora = Number(valor.split(':')[0]);
    return Number.isInteger(hora) && hora >= 0 && hora <= 23 ? hora : null;
  }

  private padHora(hora: number): string {
    return String(hora).padStart(2, '0');
  }

  protected cambiarMes(delta: number): void {
    let m = this.mes() + delta;
    let a = this.anio();
    if (m < 1) { m = 12; a--; }
    if (m > 12) { m = 1; a++; }
    this.mes.set(m);
    this.anio.set(a);
    this.cargar();
  }
}
