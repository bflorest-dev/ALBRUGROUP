import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  BillingBaseHoras,
  BillingConcepto,
  BillingModoLiquidacionHoras,
  BillingModalidad,
  BillingService,
  BillingTipoBono,
  EmpleadoBonoResponse,
  PagoResponse,
  MatrizPlanillaRequest,
  MatrizPlanillaResponse,
  PlanillaAjustesResponse,
  PlanillaEmpleadoResponse,
  PlanillaGeneralResponse,
  ResumenPagoEmpleadoResponse
} from '../../services/billing.service';
import { AdminRrhhService } from '../../../admin/services/admin-rrhh.service';
import { EmpresaContratistaResponse } from '../../../../shared/models/rrhh/empresa-contratista-response';

type PeriodValue = `${number}-${string}`;

@Injectable()
export class BillingWorkspaceFacade {
  private readonly billingService = inject(BillingService);
  private readonly rrhhService = inject(AdminRrhhService);

  readonly isLoading = signal(false);
  readonly isCalculating = signal(false);
  readonly isApproving = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);
  readonly selectedMonth = signal<PeriodValue>(this.lastClosedMonthValue());
  readonly planilla = signal<PlanillaGeneralResponse | null>(null);
  readonly selectedEmployee = signal<PlanillaEmpleadoResponse | null>(null);
  readonly detailVisible = signal(false);
  readonly matrixVisible = signal(false);
  readonly isSavingMatrix = signal(false);
  readonly isSavingAdjustment = signal(false);
  readonly matrixForm = signal<MatrizPlanillaRequest | null>(null);
  readonly activeMatrix = signal<MatrizPlanillaResponse | null>(null);
  readonly adjustments = signal<PlanillaAjustesResponse | null>(null);
  readonly adelantoMonto = signal<number | null>(null);
  readonly adelantoDescripcion = signal('');
  readonly bonoAdicionalMonto = signal<number | null>(null);
  readonly bonoAdicionalComentario = signal('');
  readonly bonoAsignaciones = signal<EmpleadoBonoResponse[]>([]);
  readonly isSavingBonos = signal(false);
  readonly liderazgoMonto = signal<number | null>(null);
  readonly pagos = signal<PagoResponse[]>([]);
  readonly montoRealInput = signal<number | null>(null);
  readonly isSavingPago = signal(false);
  readonly pagosByEmpleado = computed(() => new Map(this.pagos().map(p => [p.idEmpleado, p])));
  // Totales calculados SOBRE la seleccion mostrada (filtro de empresa + busqueda), no sobre toda la planilla.
  readonly totales = computed(() => {
    const rows = this.filteredRows();
    const pagos = this.pagosByEmpleado();
    let gasto = 0;
    let descuentos = 0;
    let bonificaciones = 0;
    let pagados = 0;
    let montoPagado = 0;
    for (const r of rows) {
      const pago = pagos.get(r.idEmpleado);
      // Gasto total = lo que realmente se desembolsa: monto real pagado donde ya se pago, calculado donde no
      // (consistente con la columna "Remuneracion neta").
      gasto += pago ? Number(pago.montoReal ?? 0) : Number(r.remuneracionNeta ?? 0);
      descuentos += Number(r.totalDescuento ?? 0);
      bonificaciones += Number(r.totalBonificaciones ?? 0);
      if (pago) {
        pagados += 1;
        montoPagado += Number(pago.montoReal ?? 0);
      }
    }
    return { gasto, descuentos, bonificaciones, empleados: rows.length, pagados, montoPagado };
  });
  // Bonificaciones del empleado del resumen, tomadas de los detalles de la planilla (todas: productividad,
  // puntualidad, movilidad, liderazgo, capacitacion, adicional, horas extra), no de columnas fijas.
  readonly bonificacionesResumen = computed(() => {
    const row = this.resumenEmployee();
    if (!row?.detalles) return [];
    const adicionales = this.employeeBonosAdicionales();
    return row.detalles
      .filter(d => d.tipoMovimiento === 'INGRESO' && d.concepto !== 'SUELDO_AFECTO' && Number(d.monto) > 0)
      .map(d => {
        if (d.concepto === 'HORAS_ADICIONALES') {
          // Rework 70: en modo INFORMATIVO se muestra pero no suma al neto.
          return {
            descripcion: `Horas adicionales (${this.hoursFromMinutes(Math.abs(row.minutosBalanceHoras))} × ${this.money(row.valorHora)})`,
            monto: Number(d.monto),
            comentario: this.comentarioHoras(row.baseHoras),
            informativo: this.resumenData()?.modoHorasAdicionales === 'INFORMATIVO'
          };
        }
        if (d.concepto === 'BONO_ADICIONAL') {
          const comentario = adicionales.length > 1
            ? adicionales.map(b => `${this.money(b.monto)} — ${b.comentario}`).join(' · ')
            : (adicionales[0]?.comentario ?? '');
          return { descripcion: 'Bono adicional', monto: Number(d.monto), comentario, informativo: false };
        }
        return { descripcion: d.descripcion, monto: Number(d.monto), comentario: '', informativo: false };
      });
  });
  /** Rework 70: linea de deficit de horas del resumen (null si no hay). */
  readonly deficitHorasResumen = computed(() => {
    const row = this.resumenEmployee();
    const resumen = this.resumenData();
    if (!row || !resumen || Number(resumen.descuentoDeficitHoras ?? 0) <= 0) return null;
    return {
      descripcion: `Déficit de horas (${this.hoursFromMinutes(Math.abs(resumen.minutosBalanceHoras))} × ${this.money(resumen.valorHora)})`,
      monto: Number(resumen.descuentoDeficitHoras),
      comentario: this.comentarioHoras(resumen.baseHoras),
      informativo: resumen.modoDeficitHoras === 'INFORMATIVO'
    };
  });
  /** Rework 70: la liquidacion de horas esta encendida en la matriz de la planilla (algun concepto). */
  readonly liquidacionHorasActiva = computed(() => {
    const matriz = this.planilla()?.matrizCalculo;
    return !!matriz && (matriz.modoHorasAdicionales !== 'DESACTIVADO' || matriz.modoDeficitHoras !== 'DESACTIVADO');
  });
  readonly isSavingBaseHoras = signal(false);
  readonly basesHoras: ReadonlyArray<{ value: BillingBaseHoras; label: string }> = [
    { value: 'OPERACIONAL', label: 'Operacional' },
    { value: 'ESTRUCTURAL', label: 'Estructural' },
    { value: 'NINGUNO', label: 'Ninguno' }
  ];
  readonly modosLiquidacion: ReadonlyArray<{ value: BillingModoLiquidacionHoras; label: string }> = [
    { value: 'DESACTIVADO', label: 'Desactivado' },
    { value: 'INFORMATIVO', label: 'Informativo (no suma)' },
    { value: 'APLICADO', label: 'Aplicado' }
  ];

  // LIDERAZGO y ADICIONAL son manuales (monto por periodo), no asignacion permanente: no se togglean aqui.
  readonly bonosAsignables = computed(() =>
    this.bonoAsignaciones().filter(b => b.tipoBono !== 'LIDERAZGO' && b.tipoBono !== 'ADICIONAL'));

  // Una planilla por empresa contratista: la pestaña elegida decide que planilla se consulta/calcula.
  readonly empresas = signal<EmpresaContratistaResponse[]>([]);
  readonly selectedEmpresaId = signal<number | null>(null);
  /** Planillas ya calculadas del periodo (una por empresa), para mostrar el estado en cada pestaña. */
  readonly planillasPeriodo = signal<PlanillaGeneralResponse[]>([]);
  readonly estadoPorEmpresa = computed(() =>
    new Map(this.planillasPeriodo().map(p => [p.idEmpresaContratista, p.estado])));
  readonly selectedEmpresaNombre = computed(() =>
    this.empresas().find(e => e.id === this.selectedEmpresaId())?.nombre ?? null);
  readonly search = signal('');

  readonly resumenVisible = signal(false);
  readonly resumenEmployee = signal<PlanillaEmpleadoResponse | null>(null);
  readonly resumenData = signal<ResumenPagoEmpleadoResponse | null>(null);
  readonly isLoadingResumen = signal(false);

  readonly isClosedMonth = computed(() => this.periodIsClosed(this.selectedMonth()));
  readonly rows = computed(() => this.planilla()?.empleados ?? []);
  readonly filteredRows = computed(() => {
    const query = this.search().trim().toLowerCase();
    let result = this.rows();
    if (query) {
      result = result.filter(row =>
        `${row.nombres} ${row.apellidos}`.toLowerCase().includes(query) ||
        row.numeroDocumento.includes(query)
      );
    }
    return result;
  });
  readonly periodLabel = computed(() => this.formatPeriod(this.selectedMonth()));
  readonly employeeAdelantos = computed(() => {
    const employee = this.resumenEmployee();
    if (!employee) return [];
    return this.adjustments()?.adelantos.filter(item => item.idEmpleado === employee.idEmpleado) ?? [];
  });
  readonly employeeBonosAdicionales = computed(() => {
    const employee = this.resumenEmployee();
    if (!employee) return [];
    return this.adjustments()?.bonosAdicionales.filter(item => item.idEmpleado === employee.idEmpleado) ?? [];
  });

  async initialize(): Promise<void> {
    await this.loadEmpresas();
    await this.loadPlanilla();
  }

  async onEmpresaChange(idEmpresa: number): Promise<void> {
    if (idEmpresa === this.selectedEmpresaId()) return;
    this.selectedEmpresaId.set(idEmpresa);
    this.planilla.set(null);
    await this.loadPlanilla();
  }

  async onMonthChange(value: string): Promise<void> {
    if (!/^\d{4}-\d{2}$/.test(value)) {
      return;
    }
    this.selectedMonth.set(value as PeriodValue);
    this.planilla.set(null);
    await this.loadPlanilla();
  }

  async loadPlanilla(): Promise<void> {
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    const idEmpresa = this.selectedEmpresaId();
    this.isLoading.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    await this.loadPlanillasPeriodo();
    if (idEmpresa === null) {
      this.planilla.set(null);
      this.adjustments.set(null);
      this.isLoading.set(false);
      this.errorMessage.set('No hay empresas contratistas activas para mostrar planillas.');
      return;
    }
    try {
      const planilla = await firstValueFrom(this.billingService.obtenerPlanilla(anio, mes, idEmpresa));
      this.planilla.set(planilla);
      await Promise.all([this.loadAdjustments(), this.loadPagos()]);
    } catch (error) {
      this.planilla.set(null);
      this.adjustments.set(null);
      this.errorMessage.set(this.getErrorMessage(error,
        `No hay planilla calculada de ${this.selectedEmpresaNombre() ?? 'esta empresa'} para el periodo seleccionado.`));
    } finally {
      this.isLoading.set(false);
    }
  }

  async calcular(): Promise<void> {
    const esMesCerrado = this.isClosedMonth();
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    const idEmpresa = this.selectedEmpresaId();
    if (idEmpresa === null) return;
    this.isCalculating.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    try {
      const planilla = await firstValueFrom(this.billingService.calcularPlanilla(anio, mes, idEmpresa, !esMesCerrado));
      this.planilla.set(planilla);
      await Promise.all([this.loadAdjustments(), this.loadPagos(), this.loadPlanillasPeriodo()]);
      this.successMessage.set(
        esMesCerrado
          ? `Planilla de ${this.selectedEmpresaNombre() ?? 'la empresa'} calculada en borrador.`
          : 'Proyección calculada. Los datos de asistencia son del mes en curso y pueden cambiar.'
      );
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo calcular la planilla.'));
    } finally {
      this.isCalculating.set(false);
    }
  }

  async aprobar(): Promise<void> {
    const planilla = this.planilla();
    if (!planilla || planilla.estado !== 'REVISION') {
      return;
    }
    this.isApproving.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    try {
      const aprobada = await firstValueFrom(this.billingService.aprobarPlanilla(planilla.id));
      this.planilla.set(aprobada);
      await Promise.all([this.loadAdjustments(), this.loadPlanillasPeriodo()]);
      this.successMessage.set('Planilla aprobada y congelada.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo aprobar la planilla.'));
    } finally {
      this.isApproving.set(false);
    }
  }

  openDetail(row: PlanillaEmpleadoResponse): void {
    this.selectedEmployee.set(row);
    this.detailVisible.set(true);
  }

  closeDetail(): void {
    this.detailVisible.set(false);
    this.selectedEmployee.set(null);
  }

  async openResumen(row: PlanillaEmpleadoResponse): Promise<void> {
    const planilla = this.planilla();
    if (!planilla) return;
    this.resumenEmployee.set(row);
    this.resumenData.set(null);
    this.resumenVisible.set(true);
    this.isLoadingResumen.set(true);
    this.errorMessage.set(null);
    this.liderazgoMonto.set(null);
    this.bonoAsignaciones.set([]);
    this.adelantoMonto.set(null);
    this.adelantoDescripcion.set('');
    this.bonoAdicionalMonto.set(null);
    this.bonoAdicionalComentario.set('');
    try {
      const data = await firstValueFrom(this.billingService.obtenerResumenPago(planilla.id, row.idEmpleado));
      this.resumenData.set(data);
      const pago = this.pagosByEmpleado().get(row.idEmpleado);
      this.montoRealInput.set(pago ? Number(pago.montoReal) : Number(data.remuneracionNeta));
      await this.loadBonoAsignaciones(row.idEmpleado);
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cargar el resumen de pago.'));
      this.resumenVisible.set(false);
    } finally {
      this.isLoadingResumen.set(false);
    }
  }

  closeResumen(): void {
    this.resumenVisible.set(false);
    this.resumenEmployee.set(null);
    this.resumenData.set(null);
  }

  bancoLabel(banco: string | null | undefined): string {
    if (!banco) return '—';
    const labels: Record<string, string> = {
      BCP: 'BCP',
      BBVA: 'BBVA',
      INTERBANK: 'Interbank',
      SCOTIABANK: 'Scotiabank',
      BANCO_DE_LA_NACION: 'Banco de la Nación'
    };
    return labels[banco] ?? banco;
  }

  tipoDocumentoLabel(tipo: string | null | undefined): string {
    if (!tipo) return '—';
    const labels: Record<string, string> = {
      DNI: 'DNI',
      CE: 'Carné de Extranjería',
      RUC10: 'RUC (persona natural)',
      RUC20: 'RUC (empresa)'
    };
    return labels[tipo] ?? tipo;
  }

  async openMatrix(): Promise<void> {
    this.matrixVisible.set(true);
    this.errorMessage.set(null);
    try {
      const matrix = await firstValueFrom(this.billingService.obtenerMatrizActiva());
      this.activeMatrix.set(matrix);
      this.matrixForm.set({
        bonoCapacitacion: Number(matrix.bonoCapacitacion),
        comentario: matrix.comentario ?? '',
        modalidades: matrix.modalidades.map(item => ({
          modalidad: item.modalidad,
          horasDia: item.horasDia,
          bonoPuntualidad: Number(item.bonoPuntualidad),
          ventasMinimasProductividad: item.ventasMinimasProductividad,
          bonoProductividad: Number(item.bonoProductividad)
        })),
        tardanzas: matrix.tardanzas.map(item => ({
          minutosDesde: item.minutosDesde,
          minutosHasta: item.minutosHasta,
          montoDescuento: Number(item.montoDescuento)
        })),
        modoHorasAdicionales: matrix.modoHorasAdicionales ?? 'DESACTIVADO',
        modoDeficitHoras: matrix.modoDeficitHoras ?? 'DESACTIVADO'
      });
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cargar la matriz de calculo.'));
    }
  }

  closeMatrix(): void {
    this.matrixVisible.set(false);
  }

  updateMatrixCapacitacion(value: number): void {
    this.matrixForm.update(form => form ? { ...form, bonoCapacitacion: Number(value ?? 0) } : form);
  }

  updateMatrixComment(value: string): void {
    this.matrixForm.update(form => form ? { ...form, comentario: value } : form);
  }

  updateMatrixModalidad(index: number, field: 'horasDia' | 'bonoPuntualidad' | 'ventasMinimasProductividad' | 'bonoProductividad', value: number): void {
    this.matrixForm.update(form => {
      if (!form) return form;
      const modalidades = form.modalidades.map((item, i) => i === index ? { ...item, [field]: Number(value ?? 0) } : item);
      return { ...form, modalidades };
    });
  }

  updateMatrixTardanza(index: number, field: 'minutosDesde' | 'minutosHasta' | 'montoDescuento', value: number): void {
    this.matrixForm.update(form => {
      if (!form) return form;
      const tardanzas = form.tardanzas.map((item, i) => i === index ? { ...item, [field]: Number(value ?? 0) } : item);
      return { ...form, tardanzas };
    });
  }

  updateMatrixModoHoras(field: 'modoHorasAdicionales' | 'modoDeficitHoras', value: BillingModoLiquidacionHoras): void {
    this.matrixForm.update(form => form ? { ...form, [field]: value } : form);
  }

  addTardanzaRule(): void {
    this.matrixForm.update(form => form ? { ...form, tardanzas: [...form.tardanzas, { minutosDesde: 0, minutosHasta: 0, montoDescuento: 0 }] } : form);
  }

  removeTardanzaRule(index: number): void {
    this.matrixForm.update(form => form ? { ...form, tardanzas: form.tardanzas.filter((_, i) => i !== index) } : form);
  }

  async saveMatrix(): Promise<void> {
    const form = this.matrixForm();
    if (!form) return;
    this.isSavingMatrix.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    try {
      const saved = await firstValueFrom(this.billingService.guardarMatriz(form));
      this.activeMatrix.set(saved);
      this.matrixVisible.set(false);
      this.successMessage.set('Matriz guardada. Presiona Calcular planilla para regenerar el borrador.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo guardar la matriz.'));
    } finally {
      this.isSavingMatrix.set(false);
    }
  }

  toggleBono(tipo: BillingTipoBono, asignado: boolean): void {
    this.bonoAsignaciones.update(list => list.map(b => b.tipoBono === tipo ? { ...b, asignado } : b));
  }

  async saveBonos(): Promise<void> {
    const employee = this.resumenEmployee();
    if (!employee) return;
    const tipos = this.bonoAsignaciones().filter(b => b.asignado).map(b => b.tipoBono);
    this.isSavingBonos.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    try {
      const result = await firstValueFrom(this.billingService.asignarBonos(employee.idEmpleado, tipos));
      this.bonoAsignaciones.set(result);
      await this.recalcularYRefrescarResumen(employee.idEmpleado);
      this.successMessage.set('Bonos guardados y recalculados.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron guardar los bonos.'));
    } finally {
      this.isSavingBonos.set(false);
    }
  }

  async saveLiderazgo(): Promise<void> {
    const employee = this.resumenEmployee();
    const monto = Number(this.liderazgoMonto() ?? 0);
    if (!employee || monto <= 0) {
      this.errorMessage.set('Ingresa el monto del bono de liderazgo.');
      return;
    }
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    this.isSavingBonos.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    try {
      await firstValueFrom(this.billingService.registrarBonoManual({ idEmpleado: employee.idEmpleado, anio, mes, tipoBono: 'LIDERAZGO', monto }));
      this.liderazgoMonto.set(null);
      await this.recalcularYRefrescarResumen(employee.idEmpleado);
      this.successMessage.set('Bono de liderazgo guardado y recalculado.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo guardar el bono de liderazgo.'));
    } finally {
      this.isSavingBonos.set(false);
    }
  }

  private async loadBonoAsignaciones(idEmpleado: number): Promise<void> {
    try {
      this.bonoAsignaciones.set(await firstValueFrom(this.billingService.listarAsignacionesBono(idEmpleado)));
    } catch {
      this.bonoAsignaciones.set([]);
    }
  }

  isPaid(idEmpleado: number): boolean {
    return this.pagosByEmpleado().has(idEmpleado);
  }

  pagoDe(idEmpleado: number): PagoResponse | undefined {
    return this.pagosByEmpleado().get(idEmpleado);
  }

  /** Neto a mostrar: el monto real pagado si ya se registro el pago; si no, el calculado. */
  netoFinal(idEmpleado: number, calculado: number): number {
    const pago = this.pagosByEmpleado().get(idEmpleado);
    return pago ? Number(pago.montoReal) : Number(calculado);
  }

  /** true si el neto calculado actual difiere de un monto ya pagado (con tolerancia de centavo). */
  difiereDePagado(netoCalculado: number, montoPagado: number): boolean {
    return Math.abs(Number(netoCalculado) - Number(montoPagado)) >= 0.01;
  }

  /** Monto calculado de un bono para el empleado del resumen (desde los detalles de la planilla).
   *  null = aún no recalculado; 0 = asignado pero no calificó; > 0 = monto ganado. */
  bonoCalculadoMonto(tipo: BillingTipoBono): number | null {
    const row = this.resumenEmployee();
    if (!row || !row.detalles) return null;
    const detalle = row.detalles.find(d => d.concepto === this.conceptoDeBono(tipo));
    return detalle ? Number(detalle.monto) : null;
  }

  private conceptoDeBono(tipo: BillingTipoBono): BillingConcepto {
    switch (tipo) {
      case 'PUNTUALIDAD': return 'BONO_PUNTUALIDAD';
      case 'MOVILIDAD': return 'BONO_MOVILIDAD';
      case 'PRODUCTIVIDAD': return 'BONO_PRODUCTIVIDAD';
      case 'CAPACITACION': return 'BONO_CAPACITACION';
      case 'LIDERAZGO': return 'BONO_LIDERAZGO';
      default: return 'BONO_ADICIONAL';
    }
  }

  private async recalcularYRefrescarResumen(idEmpleado: number): Promise<void> {
    const esMesCerrado = this.isClosedMonth();
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    const idEmpresa = this.selectedEmpresaId();
    if (idEmpresa === null) return;
    const planilla = await firstValueFrom(this.billingService.calcularPlanilla(anio, mes, idEmpresa, !esMesCerrado));
    this.planilla.set(planilla);
    await Promise.all([this.loadAdjustments(), this.loadPagos()]);
    const row = planilla.empleados.find(e => e.idEmpleado === idEmpleado);
    if (row) {
      this.resumenEmployee.set(row);
      try {
        const data = await firstValueFrom(this.billingService.obtenerResumenPago(planilla.id, idEmpleado));
        this.resumenData.set(data);
        // Sincronizar el input de "Registrar pago" con el nuevo total a depositar (si aún no está pagado).
        const pago = this.pagosByEmpleado().get(idEmpleado);
        this.montoRealInput.set(pago ? Number(pago.montoReal) : Number(data.remuneracionNeta));
      } catch {
        /* mantener resumen previo */
      }
    }
  }

  async registrarPago(): Promise<void> {
    const employee = this.resumenEmployee();
    if (!employee) return;
    const monto = this.montoRealInput();
    const montoReal = monto != null && Number(monto) > 0 ? Number(monto) : undefined;
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    this.isSavingPago.set(true);
    this.errorMessage.set(null);
    try {
      await firstValueFrom(this.billingService.registrarPago({ idEmpleado: employee.idEmpleado, anio, mes, montoReal }));
      await this.loadPlanilla();
      this.successMessage.set('Pago registrado.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo registrar el pago.'));
    } finally {
      this.isSavingPago.set(false);
    }
  }

  async anularPago(): Promise<void> {
    const employee = this.resumenEmployee();
    if (!employee) return;
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    this.isSavingPago.set(true);
    this.errorMessage.set(null);
    try {
      await firstValueFrom(this.billingService.anularPago(employee.idEmpleado, anio, mes));
      await this.loadPlanilla();
      this.successMessage.set('Pago revertido.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo revertir el pago.'));
    } finally {
      this.isSavingPago.set(false);
    }
  }

  private async loadPagos(): Promise<void> {
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    try {
      this.pagos.set(await firstValueFrom(this.billingService.listarPagos(anio, mes)));
    } catch {
      this.pagos.set([]);
    }
  }

  /** Rework 70: elige con que horas se liquida el mes del empleado y recalcula su boleta. */
  async elegirBaseHoras(baseHoras: BillingBaseHoras): Promise<void> {
    const employee = this.resumenEmployee();
    if (!employee || employee.baseHoras === baseHoras && employee.baseHorasManual) return;
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    this.isSavingBaseHoras.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    try {
      await firstValueFrom(this.billingService.elegirBaseHoras({ idEmpleado: employee.idEmpleado, anio, mes, baseHoras }));
      await this.recalcularYRefrescarResumen(employee.idEmpleado);
      this.successMessage.set('Liquidación de horas actualizada y recalculada.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo cambiar la liquidación de horas.'));
    } finally {
      this.isSavingBaseHoras.set(false);
    }
  }

  /** Fila calculada antes del rework 70 (horas en 0 y base por default de la columna): hay que recalcular. */
  sinHorasCalculadas(row: PlanillaEmpleadoResponse): boolean {
    return !row.baseHorasManual
      && !Number(row.minutosObjetivoMes)
      && !Number(row.minutosCumplidosOperativo)
      && !Number(row.minutosCumplidosMarcacional);
  }

  /** Balance (cumplidas - objetivo neto de faltas) que daria cada base, para comparar antes de elegir. */
  balanceHorasCon(row: PlanillaEmpleadoResponse, base: BillingBaseHoras): number {
    if (base === 'NINGUNO') return 0;
    const cumplidas = base === 'ESTRUCTURAL' ? row.minutosCumplidosMarcacional : row.minutosCumplidosOperativo;
    return Number(cumplidas ?? 0) - Number(row.minutosObjetivoMes ?? 0);
  }

  /** Monto (sin signo) que daria la base: valor hora x balance / 60, como en billing. */
  montoHorasCon(row: PlanillaEmpleadoResponse, base: BillingBaseHoras): number {
    const balance = Math.abs(this.balanceHorasCon(row, base));
    return Math.round(Number(row.valorHora ?? 0) * balance / 60 * 100) / 100;
  }

  /** Horas con signo: "+3 h 10 min" / "−12 h 24 min" / "0 h". */
  signedHours(minutes: number | null | undefined): string {
    const value = Number(minutes ?? 0);
    if (value === 0) return '0 h';
    return `${value > 0 ? '+' : '−'}${this.hoursFromMinutes(Math.abs(value))}`;
  }

  /** Celda de la tabla: monto del concepto de horas y si es solo informativo (no suma al neto). */
  modoHoras(concepto: 'HORAS_ADICIONALES' | 'DESCUENTO_DEFICIT_HORAS'): BillingModoLiquidacionHoras {
    const matriz = this.planilla()?.matrizCalculo;
    const modo = concepto === 'HORAS_ADICIONALES' ? matriz?.modoHorasAdicionales : matriz?.modoDeficitHoras;
    return modo ?? 'DESACTIVADO';
  }

  horasTooltip(row: PlanillaEmpleadoResponse): string {
    if (row.baseHoras === 'NINGUNO') return 'Sin liquidación de horas para este colaborador.';
    return `${this.comentarioHoras(row.baseHoras)}: objetivo ${this.hoursFromMinutes(row.minutosObjetivoMes)}, `
      + `cumplidas ${this.hoursFromMinutes(row.minutosCumplidosMes)}, balance ${this.signedHours(row.minutosBalanceHoras)} `
      + `× ${this.money(row.valorHora)} por hora.`;
  }

  private comentarioHoras(base: BillingBaseHoras): string {
    return base === 'ESTRUCTURAL' ? 'Horas estructurales (marcación)' : 'Horas operacionales';
  }

  async saveAdelanto(): Promise<void> {
    const employee = this.resumenEmployee();
    const monto = Number(this.adelantoMonto() ?? 0);
    const descripcion = this.adelantoDescripcion().trim();
    if (!employee || monto <= 0 || !descripcion) {
      this.errorMessage.set('Ingresa monto y comentario del adelanto.');
      return;
    }
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    this.isSavingAdjustment.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    try {
      await firstValueFrom(this.billingService.registrarAdelanto({ idEmpleado: employee.idEmpleado, anio, mes, monto, descripcion }));
      this.adelantoMonto.set(null);
      this.adelantoDescripcion.set('');
      await this.recalcularYRefrescarResumen(employee.idEmpleado);
      this.successMessage.set('Adelanto guardado y recalculado.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo registrar el adelanto.'));
    } finally {
      this.isSavingAdjustment.set(false);
    }
  }

  async saveBonoAdicional(): Promise<void> {
    const employee = this.resumenEmployee();
    const monto = Number(this.bonoAdicionalMonto() ?? 0);
    const comentario = this.bonoAdicionalComentario().trim();
    if (!employee || monto <= 0 || !comentario) {
      this.errorMessage.set('Ingresa monto y comentario del bono adicional.');
      return;
    }
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    this.isSavingAdjustment.set(true);
    this.errorMessage.set(null);
    this.successMessage.set(null);
    try {
      await firstValueFrom(this.billingService.registrarBonoAdicional({ idEmpleado: employee.idEmpleado, anio, mes, monto, comentario }));
      this.bonoAdicionalMonto.set(null);
      this.bonoAdicionalComentario.set('');
      await this.recalcularYRefrescarResumen(employee.idEmpleado);
      this.successMessage.set('Bono adicional guardado y recalculado.');
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudo registrar el bono adicional.'));
    } finally {
      this.isSavingAdjustment.set(false);
    }
  }

  modalityLabel(value: BillingModalidad): string {
    return value;
  }

  ajusteDate(value: string | null): string {
    if (!value) return '';
    return new Date(value).toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' });
  }

  bonoAdicionalTooltip(row: PlanillaEmpleadoResponse): string {
    if (Number(row.bonoAdicional ?? 0) <= 0) {
      return 'Sin bono adicional registrado.';
    }
    const bonos = this.adjustments()?.bonosAdicionales.filter(item => item.idEmpleado === row.idEmpleado) ?? [];
    if (bonos.length === 0) {
      return `Bono adicional calculado: ${this.money(row.bonoAdicional)}.`;
    }
    return bonos
      .map(item => `${this.money(item.monto)} - ${item.comentario}`)
      .join('\n');
  }

  money(value: number | null | undefined): string {
    const amount = Number(value ?? 0);
    return amount.toLocaleString('es-PE', {
      style: 'currency',
      currency: 'PEN',
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    });
  }

  number(value: number | null | undefined): string {
    return Number(value ?? 0).toLocaleString('es-PE');
  }

  hoursFromMinutes(value: number | null | undefined): string {
    const minutes = Number(value ?? 0);
    const hours = Math.floor(minutes / 60);
    const remainder = minutes % 60;
    return remainder === 0 ? `${hours} h` : `${hours} h ${remainder} min`;
  }

  date(value: string | null | undefined): string {
    if (!value) return '';
    const [year, month, day] = value.split('-');
    return `${day}/${month}/${year}`;
  }

  private lastClosedMonthValue(): PeriodValue {
    const now = new Date();
    const firstOfCurrent = new Date(now.getFullYear(), now.getMonth(), 1);
    const lastClosed = new Date(firstOfCurrent);
    lastClosed.setMonth(lastClosed.getMonth() - 1);
    return `${lastClosed.getFullYear()}-${String(lastClosed.getMonth() + 1).padStart(2, '0')}` as PeriodValue;
  }

  private periodIsClosed(value: string): boolean {
    const { anio, mes } = this.parseMonth(value);
    const now = new Date();
    const current = now.getFullYear() * 12 + now.getMonth() + 1;
    return anio * 12 + mes < current;
  }

  private parseMonth(value: string): { anio: number; mes: number } {
    const [year, month] = value.split('-').map(Number);
    return { anio: year, mes: month };
  }

  private formatPeriod(value: string): string {
    const { anio, mes } = this.parseMonth(value);
    const date = new Date(anio, mes - 1, 1);
    const formatted = new Intl.DateTimeFormat('es-PE', { month: 'long', year: 'numeric' }).format(date);
    return formatted.charAt(0).toLocaleUpperCase('es-PE') + formatted.slice(1);
  }

  private async loadAdjustments(): Promise<void> {
    const planilla = this.planilla();
    if (!planilla) return;
    try {
      this.adjustments.set(await firstValueFrom(this.billingService.obtenerAjustes(planilla.id)));
    } catch (error) {
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron cargar los ajustes.'));
    }
  }

  private async loadEmpresas(): Promise<void> {
    try {
      const empresas = await firstValueFrom(this.rrhhService.listarEmpresasContratistas());
      const ordenadas = [...empresas].sort((a, b) => a.nombre.localeCompare(b.nombre, 'es'));
      this.empresas.set(ordenadas);
      if (this.selectedEmpresaId() === null && ordenadas.length) {
        this.selectedEmpresaId.set(ordenadas[0].id);
      }
    } catch (error) {
      this.empresas.set([]);
      this.errorMessage.set(this.getErrorMessage(error, 'No se pudieron cargar las empresas contratistas.'));
    }
  }

  private async loadPlanillasPeriodo(): Promise<void> {
    const { anio, mes } = this.parseMonth(this.selectedMonth());
    try {
      this.planillasPeriodo.set(await firstValueFrom(this.billingService.listarPlanillasPeriodo(anio, mes)));
    } catch (error) {
      console.warn('BillingWorkspaceFacade: no se pudo listar las planillas del periodo', error);
      this.planillasPeriodo.set([]);
    }
  }

  private getErrorMessage(error: unknown, fallback: string): string {
    if (typeof error === 'object' && error !== null && 'error' in error) {
      const responseError = (error as { error?: { message?: string; error?: string } }).error;
      return responseError?.message ?? responseError?.error ?? fallback;
    }
    return fallback;
  }
}
