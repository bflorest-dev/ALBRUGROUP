import { ChangeDetectionStrategy, Component, OnInit, computed, inject } from '@angular/core';
import { AsesorVentasComisionFacade } from '../../facades/asesor-ventas-comision.facade';
import {
  EstadoCumplimientoSemana,
  MiComisionCorte,
  ModalidadContrato,
  TramoContrato
} from '../../services/mi-comision.service';

const MODALIDAD: Record<ModalidadContrato, string> = {
  PART_TIME: 'Part time',
  SEMI_FULL: 'Semi full',
  FULL_TIME: 'Full time',
  SUPER_FULL: 'Super full'
};

const ESTADO: Record<EstadoCumplimientoSemana, { label: string; tone: 'ok' | 'wait' | 'off' }> = {
  CUMPLE: { label: 'Cuenta', tone: 'ok' },
  PENDIENTE_INSTALACION: { label: 'Por instalar', tone: 'wait' },
  NO_CUMPLE: { label: 'No cuenta', tone: 'off' },
  NO_EVALUABLE: { label: 'Sin evaluar', tone: 'off' }
};

const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];
const DIAS = ['Dom', 'Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb'];
const MESES_LARGOS = ['Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio', 'Julio', 'Agosto', 'Septiembre',
  'Octubre', 'Noviembre', 'Diciembre'];

const soles = new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN', minimumFractionDigits: 2 });

interface TierVM {
  ventas: number;
  factor: string;
  alcanzado: boolean;
  actual: boolean;
  /** Posición del umbral sobre la escala del medidor (0–100). */
  pos: number;
}

/** Condiciones del periodo, sin la mecánica del cálculo: modalidad y cuota a alcanzar. */
interface ContratoVM {
  modalidad: string;
  cuota: number;
  /** La cuota se ajustó porque el contrato no cubre todo el periodo. */
  ajustada: boolean;
}

interface CorteVM {
  key: string;
  titulo: string;
  proveedor: string;
  sinContrato: boolean;
  contrato: ContratoVM | null;
  ventasTotales: number;
  cuota: number | null;
  cumpleCuota: boolean;
  pctAvance: number;
  pctCuota: number;
  estado: string;
  tiers: TierVM[];
  ventasValidas: number;
  criterio: string;
  factor: string;
  bruta: string;
  faltas: number;
  pctFaltas: number;
  minutosTardanza: number;
  pctTardanzas: number;
  descuento: string;
  final: string;
  finalCero: boolean;
}

@Component({
  selector: 'app-asesor-ventas-comision-page',
  templateUrl: './asesor-ventas-comision-page.component.html',
  styleUrl: './asesor-ventas-comision-page.component.scss',
  providers: [AsesorVentasComisionFacade],
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class AsesorVentasComisionPageComponent implements OnInit {
  protected readonly facade = inject(AsesorVentasComisionFacade);

  protected readonly semana = computed(() => {
    const s = this.facade.semanal();
    if (!s) return null;
    const cuota = s.cuota;
    const cuotaEntera = cuota === null ? null : Math.ceil(cuota - 1e-9);
    // Escala del medidor: la cuota queda al 70 % si nadie la superó, para que haya aire a la derecha.
    const escala = Math.max(s.ventas + (s.enCurso ? s.pendientesInstalacion : 0), (cuotaEntera ?? 0) / 0.7, 1);
    const potencial = cuotaEntera === null ? 0 : Math.max(s.ventas + s.pendientesInstalacion, cuotaEntera);
    let estado: string;
    if (s.excluidoPorBaja) {
      estado = 'Tu contrato terminó en esta semana: no entra en la comisión semanal.';
    } else if (cuota === null) {
      estado = 'No tuviste contrato en esta semana.';
    } else if (s.cumpleCuota) {
      estado = `Llegaste a la cuota: cada venta de la semana te paga ${soles.format(s.pagoPorVenta)}.`;
    } else if (s.enCurso) {
      estado = `Te ${s.ventasParaCuota === 1 ? 'falta 1 venta' : `faltan ${s.ventasParaCuota} ventas`} instaladas esta semana para llegar a ${cuotaEntera}.`;
    } else {
      estado = `Cerraste con ${s.ventas} de ${cuotaEntera}: la semana no llegó a la cuota.`;
    }
    return {
      rango: rangoSemana(s.semanaInicio, s.semanaFin),
      proveedor: s.proveedor.nombre,
      enCurso: s.enCurso,
      excluido: s.excluidoPorBaja,
      pago: soles.format(s.pago),
      pagoCero: s.pago === 0,
      formula: s.cumpleCuota ? `${s.ventas} × ${soles.format(s.pagoPorVenta)}` : null,
      potencial: s.enCurso && !s.cumpleCuota && cuota !== null && !s.excluidoPorBaja
        ? soles.format(potencial * s.pagoPorVenta) : null,
      estado,
      cumpleCuota: s.cumpleCuota,
      ventas: s.ventas,
      cuota: cuotaEntera,
      pendientes: s.pendientesInstalacion,
      noCumplen: s.noCumplen,
      total: s.totalPreventas,
      pctVentas: pct(s.ventas, escala),
      pctPendientes: s.enCurso ? pct(s.pendientesInstalacion, escala) : 0,
      pctCuota: cuotaEntera === null ? null : pct(cuotaEntera, escala),
      contrato: describirContrato(s.tramos, s.prorrateado, cuota),
      leads: s.leads.map(l => ({
        id: l.idLead,
        cliente: l.nombreCliente ?? 'Cliente sin nombre',
        preventa: fechaCorta(l.fechaPreventa),
        instalacion: l.fechaInstalacion ? fechaCorta(l.fechaInstalacion) : '—',
        // Semana cerrada: la preventa sin instalar ya no puede contar.
        estado: l.estado === 'PENDIENTE_INSTALACION' && !s.enCurso ? 'Sin instalar' : ESTADO[l.estado]?.label ?? l.estado,
        tone: l.estado === 'PENDIENTE_INSTALACION' && !s.enCurso ? 'off' : ESTADO[l.estado]?.tone ?? 'off'
      }))
    };
  });

  protected readonly mes = computed(() => {
    const m = this.facade.mensual();
    if (!m) return null;
    return {
      etiqueta: m.etiqueta,
      estimado: m.estimado,
      excluido: m.excluidoPorBaja,
      fechaBaja: m.fechaBaja ? fechaCorta(m.fechaBaja) : null,
      final: soles.format(m.comisionFinal),
      finalCero: m.comisionFinal === 0,
      bruta: soles.format(m.comisionBruta),
      descuentos: m.comisionBruta - m.comisionFinal > 0.004 ? soles.format(m.comisionBruta - m.comisionFinal) : null,
      cortes: m.cortes.map(corteVM)
    };
  });

  protected readonly totalEstimado = computed(() => soles.format(this.facade.totalEstimado()));

  ngOnInit(): void {
    this.facade.start();
  }
}

function corteVM(c: MiComisionCorte): CorteVM {
  const cuota = c.cuota === null ? null : Math.ceil(c.cuota - 1e-9);
  const umbrales = c.tramosFactor.map(t => Math.ceil(t.desde - 1e-9)).filter(n => Number.isFinite(n) && n < 1e6);
  // Escala: hasta el último tramo + un 15 % de aire, o las ventas si lo superan.
  const escala = Math.max(c.ventasTotales, (umbrales[umbrales.length - 1] ?? cuota ?? 1) * 1.15, 1);
  const actualIdx = c.cumpleCuota ? c.tramosFactor.reduce((acc, t, i) => (c.ventasTotales >= t.desde ? i : acc), -1) : -1;
  const [anio, mes] = c.mesCorteBase.split('-').map(Number);

  let estado: string;
  if (c.modalidad === null) {
    estado = `Sin contrato en ${MESES_LARGOS[mes - 1].toLowerCase()} ${anio}: este corte no comisiona.`;
  } else if (!c.cumpleCuota) {
    estado = `Vas ${c.ventasTotales} de ${cuota}: ${c.ventasParaCuota === 1 ? 'falta 1 venta' : `faltan ${c.ventasParaCuota} ventas`} para la cuota.`;
  } else if (c.siguienteTramo && c.ventasParaSiguienteTramo !== null) {
    estado = `Cuota cumplida. Con ${c.ventasParaSiguienteTramo} ${c.ventasParaSiguienteTramo === 1 ? 'venta' : 'ventas'} más subes a ${soles.format(c.siguienteTramo.factor)} por venta.`;
  } else {
    estado = 'Cuota cumplida en el tramo más alto.';
  }

  return {
    key: `${c.mesCorteBase}-${c.numeroCorte}-${c.proveedor}`,
    titulo: c.etiqueta,
    proveedor: c.proveedor,
    sinContrato: c.modalidad === null,
    contrato: describirContrato(c.tramos, c.prorrateado, c.cuota),
    ventasTotales: c.ventasTotales,
    cuota,
    cumpleCuota: c.cumpleCuota,
    pctAvance: pct(c.ventasTotales, escala),
    pctCuota: cuota === null ? 0 : pct(cuota, escala),
    estado,
    tiers: c.tramosFactor
      .map((t, i) => ({
        ventas: Math.ceil(t.desde - 1e-9),
        factor: soles.format(t.factor),
        alcanzado: c.cumpleCuota && c.ventasTotales >= t.desde,
        actual: i === actualIdx,
        pos: pct(Math.ceil(t.desde - 1e-9), escala)
      }))
      .filter(t => Number.isFinite(t.ventas) && t.ventas < 1e6),
    ventasValidas: c.ventasValidas,
    criterio: c.criterioVentasValidas,
    factor: soles.format(c.factor),
    bruta: soles.format(c.comisionBruta),
    faltas: c.faltas,
    pctFaltas: c.pctDsctoFaltas,
    minutosTardanza: c.minutosTardanza,
    pctTardanzas: c.pctDsctoTardanzas,
    descuento: soles.format(c.montoDescuento),
    final: soles.format(c.comisionFinal),
    finalCero: c.comisionFinal === 0
  };
}

function describirContrato(tramos: TramoContrato[], prorrateado: boolean, cuota: number | null): ContratoVM | null {
  if (tramos.length === 0 || cuota === null) return null;
  return {
    modalidad: [...new Set(tramos.map(t => MODALIDAD[t.modalidad] ?? t.modalidad))].join(' → '),
    cuota: Math.ceil(cuota - 1e-9),
    ajustada: prorrateado
  };
}

function pct(valor: number, escala: number): number {
  return Math.max(0, Math.min(100, (valor / escala) * 100));
}

function parse(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}

function fechaCorta(iso: string | null): string {
  if (!iso) return '—';
  const d = parse(iso);
  return `${d.getDate()} ${MESES[d.getMonth()]}`;
}

function rangoSemana(inicio: string, fin: string): string {
  const a = parse(inicio);
  const b = parse(fin);
  const mismoMes = a.getMonth() === b.getMonth();
  return `${DIAS[a.getDay()]} ${a.getDate()}${mismoMes ? '' : ` ${MESES[a.getMonth()]}`} – ${DIAS[b.getDay()]} ${b.getDate()} ${MESES[b.getMonth()]}`;
}
