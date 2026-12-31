import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, effect, HostListener, inject, input, output, signal, ViewChild } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { ContratoResponse } from '../../../../shared/models/rrhh/contrato-response';
import { CerrarContratoRequest } from '../../../../shared/models/rrhh/cerrar-contrato-request';
import { ActualizarContratoVigenteRequest } from '../../../../shared/models/rrhh/actualizar-contrato-vigente-request';
import { DatosContactoCorporativoRequest } from '../../../../shared/models/rrhh/datos-contacto-corporativo-request';
import { DatosContactoUbicacionRequest } from '../../../../shared/models/rrhh/datos-contacto-ubicacion-request';
import { DatosFinancierosRequest } from '../../../../shared/models/rrhh/datos-financieros-request';
import { EmpleadoResponse } from '../../../../shared/models/rrhh/empleado-response';
import { EmpresaContratistaResponse } from '../../../../shared/models/rrhh/empresa-contratista-response';
import { HorarioResponse } from '../../../../shared/models/schedule/horario-response';
import { AjusteJornadaRequest, RegistrarAjusteV2Request, RazonAjuste } from '../../../../shared/models/schedule/jornada-efectiva-response';
import { JornadaEfectivaPeriodoDiaResponse } from '../../../../shared/models/schedule/jornada-efectiva-periodo-response';
import { RegistrarExcepcionHorarioRequest } from '../../../../shared/models/schedule/registrar-excepcion-horario-request';
import { TipoDiaNoLaborable } from '../../../../shared/models/schedule/dia-no-laborable-request';
import { formatApiErrorMessage } from '../../../../shared/utils/api-error.utils';
import { formatLabel } from '../../../../shared/utils/display-label';
import { ambitoProveedorPorRol, esRolDeEquipo, esRolDeEmpresa, puedeMultiEquipo, PROVIDER_SCOPED_ROLES } from '../../../../shared/constants/multi-team-roles';
import { AdminRrhhService } from '../../../admin/services/admin-rrhh.service';
import { AdminEquipoService, AmbitoProveedor, EquipoResponse, ProveedorLite } from '../../../admin/services/admin-equipo.service';
import { PersonalDirectoryRow } from '../../facades/personal-workspace.facade';
import { PersonalScheduleFacade, ScheduleSaveDecision } from '../../facades/personal-schedule.facade';
import { ScheduleWeekEditorComponent } from '../../../../shared/components/schedule-week-editor/schedule-week-editor.component';
import { ScheduleExtensionTimelineComponent } from '../../../../shared/components/schedule-extension-timeline/schedule-extension-timeline.component';
import { ScheduleShiftEditorComponent } from '../../../../shared/components/schedule-shift-editor/schedule-shift-editor.component';
import { LunchDayEditorComponent } from '../../../../shared/components/lunch-day-editor/lunch-day-editor.component';
import { ScheduleDayEditorComponent } from '../../../../shared/components/schedule-day-editor/schedule-day-editor.component';
import { ScheduleFooterActionsComponent } from '../../../../shared/components/schedule-footer-actions/schedule-footer-actions.component';
import { ScheduleOverviewControlsComponent } from '../../../../shared/components/schedule-overview-controls/schedule-overview-controls.component';
import { SessionService } from '../../../../core/services/session.service';
import { PersonalAttendancePanelComponent } from '../personal-attendance-panel/personal-attendance-panel.component';
import { PersonalAttendanceFacade } from '../../facades/personal-attendance.facade';
import { PersonalMetricasPanelComponent } from '../personal-metricas-panel/personal-metricas-panel.component';
import { PersonalMetricasFacade } from '../../facades/personal-metricas.facade';
import { DateFieldComponent } from '../../../../shared/components/date-field/date-field.component';
import { DatePickerModule } from 'primeng/datepicker';
import {
  PersonalAccessService,
  RoleAuditEntry,
  RoleCatalogItem,
  UserRoles
} from '../../services/personal-access.service';

type DrawerSection = 'resumen' | 'contrato' | 'roles' | 'horario' | 'asistencia' | 'metricas';
type DrawerSubview = 'none' | 'mostrar-datos' | 'editar-datos' | 'confirmar-baja' | 'contrato-form' | 'gestionar-equipo' | 'gestionar-proveedores' | 'gestionar-empresas' | 'historial-roles' | 'editar-horario' | 'seleccionar-dia' | 'editar-dia' | 'editar-dia-opciones' | 'ajuste-extra' | 'ajuste-compensacion' | 'ajuste-corrimiento' | 'ajuste-jornada-extra' | 'ajuste-compensar-falta' | 'ajuste-almuerzo' | 'ajuste-dia-libre';
type DayAdjustmentSubview = Exclude<DrawerSubview, 'none' | 'mostrar-datos' | 'editar-datos' | 'confirmar-baja' | 'contrato-form' | 'gestionar-equipo' | 'gestionar-proveedores' | 'gestionar-empresas' | 'historial-roles' | 'editar-horario' | 'seleccionar-dia' | 'editar-dia' | 'editar-dia-opciones'>;
type EditDataSection = 'personal' | 'contacto-ubicacion' | 'corporativo' | 'financiero';
type ContractHistoryStatus = 'idle' | 'loading' | 'ready' | 'error';
type ContractSelectField = 'categoriaPersonal' | 'regimen' | 'modalidad' | 'seguroSalud' | 'sistemaPensiones';

export type EmployeeContractAction = 'REGISTRAR_CONTRATO' | 'RECONTRATAR' | 'DAR_DE_BAJA';

export function resolveEmployeeContractAction(
  estadoOperativo: string | null | undefined,
  hasContractHistory: boolean
): EmployeeContractAction {
  if (estadoOperativo === 'INACTIVO') {
    return hasContractHistory ? 'RECONTRATAR' : 'REGISTRAR_CONTRATO';
  }
  return 'DAR_DE_BAJA';
}

export interface DayOffTypeOption {
  label: string;
  value: TipoDiaNoLaborable;
  description: string;
  effects: string[];
  allowsRange: boolean;
  appliesGlobally: boolean;
}

export const DAY_OFF_TYPE_OPTIONS: DayOffTypeOption[] = [
  {
    label: 'Permiso',
    value: 'PERMISO',
    description: 'Justifica la ausencia del empleado sin cambiar su meta contractual.',
    effects: ['Evita sumar faltas', 'No reduce las horas objetivo', 'Reduce las horas programadas'],
    allowsRange: false,
    appliesGlobally: false
  },
  {
    label: 'Feriado',
    value: 'FERIADO',
    description: 'Declara una fecha no laborable para toda la operación.',
    effects: ['Evita sumar faltas', 'Reduce las horas objetivo', 'Reduce las horas programadas'],
    allowsRange: false,
    appliesGlobally: true
  },
  {
    label: 'Vacaciones',
    value: 'VACACIONES',
    description: 'Libera al empleado de su jornada durante un período de vacaciones.',
    effects: ['Evita sumar faltas', 'Reduce las horas objetivo', 'Reduce las horas programadas'],
    allowsRange: true,
    appliesGlobally: false
  },
  {
    label: 'Descanso médico',
    value: 'DESCANSO_MEDICO',
    description: 'Libera al empleado de su jornada durante el período médico indicado.',
    effects: ['Evita sumar faltas', 'Reduce las horas objetivo', 'Reduce las horas programadas'],
    allowsRange: true,
    appliesGlobally: false
  }
];

export interface DrawerScopeCapabilities {
  team: boolean;
  provider: boolean;
  empresa: boolean;
}

export function scopeCapabilitiesForRoles(roles: string[]): DrawerScopeCapabilities {
  return {
    team: roles.some((role) => esRolDeEquipo(role)),
    provider: roles.some((role) => Boolean(PROVIDER_SCOPED_ROLES[role])),
    empresa: roles.some((role) => esRolDeEmpresa(role))
  };
}

export function canEditVigenteContract(roles: string[], hasContract: boolean): boolean {
  return hasContract && roles.some((role) => role === 'ADMINISTRADOR' || role === 'RRHH');
}

export function canViewContractSection(activeRole: string | null): boolean {
  return activeRole === 'ADMINISTRADOR' || activeRole === 'RRHH';
}

export function canManageContractLifecycle(activeRole: string | null): boolean {
  return canViewContractSection(activeRole);
}

export function canEditScheduleForEmployee(
  activeRole: string | null,
  hasSchedule: boolean,
  hasContract: boolean
): boolean {
  return hasSchedule && (hasContract || activeRole === 'ADMINISTRADOR');
}

export function canOpenScheduleEditor(
  activeRole: string | null,
  hasSchedule: boolean,
  hasContract: boolean
): boolean {
  return hasSchedule
    ? canEditScheduleForEmployee(activeRole, true, hasContract)
    : hasContract;
}

export type DayEditorView = 'ajuste-jornada-extra' | 'editar-dia-opciones' | 'editar-dia';

export function dayEditorViewFor(
  day: Pick<JornadaEfectivaPeriodoDiaResponse, 'estado' | 'cambios'>
): DayEditorView {
  const hasEmployeeChange = day.cambios.some((change) =>
    change.tipo !== 'DIA_NO_LABORABLE' || change.alcance === 'EMPLEADO'
  );
  if (hasEmployeeChange) return 'editar-dia-opciones';
  if (day.estado === 'DESCANSO_BASE' || day.estado === 'DIA_LIBRE') return 'ajuste-jornada-extra';
  return 'editar-dia';
}

@Component({
  selector: 'app-employee-workspace-drawer',
  imports: [DatePipe, FormsModule, ReactiveFormsModule, DateFieldComponent, DatePickerModule, ScheduleWeekEditorComponent, ScheduleDayEditorComponent, ScheduleFooterActionsComponent, ScheduleOverviewControlsComponent, ScheduleExtensionTimelineComponent, ScheduleShiftEditorComponent, LunchDayEditorComponent, PersonalAttendancePanelComponent, PersonalMetricasPanelComponent],
  providers: [PersonalScheduleFacade, PersonalAttendanceFacade, PersonalMetricasFacade],
  templateUrl: './employee-workspace-drawer.component.html',
  styleUrl: './employee-workspace-drawer.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class EmployeeWorkspaceDrawerComponent {
  private readonly rrhh = inject(AdminRrhhService);
  private readonly equipos = inject(AdminEquipoService);
  private readonly accessService = inject(PersonalAccessService);
  private readonly session = inject(SessionService);
  protected readonly scheduleFacade = inject(PersonalScheduleFacade);
  protected readonly attendanceFacade = inject(PersonalAttendanceFacade);
  private readonly formBuilder = inject(FormBuilder);
  private activeEmployeeId: number | null = null;

  readonly row = input<PersonalDirectoryRow | null>(null);
  readonly employeeNames = input<Record<number, string>>({});
  readonly visible = input(false);
  readonly theme = input<'light' | 'dark'>('light');
  readonly canManageRoles = input(false);
  readonly roleCatalog = input<RoleCatalogItem[]>([]);
  readonly teamOptions = input<EquipoResponse[]>([]);
  readonly providerOptions = input<ProveedorLite[]>([]);
  readonly providerLoadError = input('');

  readonly closed = output<void>();
  readonly employeeChanged = output<void>();
  readonly manageSchedule = output<PersonalDirectoryRow>();
  readonly rolesUpdated = output<UserRoles>();

  protected readonly documentoOptions = ['DNI', 'CE'];
  protected readonly nacionalidadOptions = ['PERUANO', 'EXTRANJERO'];
  protected readonly estadoCivilOptions = ['SOLTERO', 'CASADO', 'VIUDO', 'DIVORCIADO'];
  protected readonly categoriaPersonalOptions = ['ESTRUCTURAL', 'OPERATIVO', 'MANTENIMIENTO'];
  protected readonly regimenOptions = ['RECIBO_POR_HONORARIOS', 'PLANILLA'];
  protected readonly modalidadOptions = ['PART_TIME', 'FULL_TIME', 'SEMI_FULL', 'SUPER_FULL'];
  protected readonly seguroSaludOptions = ['SIS', 'ESSALUD'];
  protected readonly sistemaPensionesOptions = ['ONP', 'AFP_INTEGRA', 'AFP_PROFUTURO', 'AFP_HABITAT', 'PRIMA_AFP'];
  protected readonly bancoOptions = ['BCP', 'BBVA', 'INTERBANK', 'SCOTIABANK', 'BANCO_DE_LA_NACION'];
  protected readonly parentescoOptions = ['PADRE', 'MADRE', 'TIO', 'ESPOSO', 'HERMANO', 'ABUELO', 'PAREJA', 'OTRO'];
  protected readonly distritoOptions = [
    'ANCON', 'ATE', 'BARRANCO', 'BELLAVISTA', 'BREÑA', 'CALLAO', 'CARABAYLLO', 'CARMEN_DE_LA_LEGUA',
    'CERCADO_DE_LIMA', 'CHACLACAYO', 'CHORRILLOS', 'CIENEGUILLA', 'COMAS', 'EL_AGUSTINO', 'INDEPENDENCIA',
    'JESUS_MARIA', 'LA_MOLINA', 'LA_PUNTA', 'LA_PERLA', 'LA_VICTORIA', 'LINCE', 'LOS_OLIVOS', 'LURIN',
    'LURIGANCHO', 'MAGDALENA_DEL_MAR', 'MIRAFLORES', 'MI_PERU', 'PACHACAMAC', 'PUCUSANA', 'PUEBLO_LIBRE',
    'PUENTE_PIEDRA', 'PUNTA_HERMOSA', 'PUNTA_NEGRA', 'RIMAC', 'SAN_BARTOLO', 'SAN_BORJA', 'SAN_ISIDRO',
    'SAN_JUAN_DE_LURIGANCHO', 'SAN_JUAN_DE_MIRAFLORES', 'SAN_LUIS', 'SAN_MARTIN_DE_PORRES', 'SAN_MIGUEL',
    'SANTA_ANITA', 'SANTA_MARIA_DEL_MAR', 'SANTA_ROSA', 'SANTIAGO_DE_SURCO', 'SURQUILLO', 'VENTANILLA',
    'VILLA_EL_SALVADOR', 'VILLA_MARIA_DEL_TRIUNFO'
  ];

  protected readonly section = signal<DrawerSection>('resumen');
  protected readonly subview = signal<DrawerSubview>('none');
  protected readonly editDataSection = signal<EditDataSection | null>(null);
  protected readonly employeeDetails = signal<EmpleadoResponse | null>(null);
  protected readonly contractorOptions = signal<EmpresaContratistaResponse[]>([]);
  protected readonly contract = signal<ContratoResponse | null>(null);
  /** Contrato que aún no empieza (p. ej. corte a inicio de mes): permite dejar el horario listo antes. */
  protected readonly upcomingContract = signal<ContratoResponse | null>(null);
  /** Contrato al que se ancla el horario: el vigente o, si no hay, el próximo. */
  protected readonly scheduleContract = computed(() => this.contract() ?? this.upcomingContract());
  protected readonly contractHistory = signal<ContratoResponse[]>([]);
  protected readonly contractHistoryStatus = signal<ContractHistoryStatus>('idle');
  protected readonly historicalContracts = computed(() => {
    const currentId = this.contract()?.id;
    return this.contractHistory().filter((item) => item.id !== currentId);
  });
  protected readonly employeeContractAction = computed(() => resolveEmployeeContractAction(
    this.row()?.employee.estadoOperativo,
    this.contractHistory().length > 0
  ));
  protected readonly schedule = this.scheduleFacade.schedule;
  protected readonly scheduleSkeletonDays = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];
  protected readonly isLoadingEmployment = signal(false);
  protected readonly isLoadingEmployee = signal(false);
  protected readonly isSavingPersonal = signal(false);
  protected readonly isSavingEmployeeData = signal(false);
  protected readonly isDismissing = signal(false);
  protected readonly isSavingContract = signal(false);
  protected readonly isEditingContract = signal(false);
  protected readonly editingContractId = signal<number | null>(null);
  protected readonly isEditingHistoricalContract = signal(false);
  protected readonly isSavingTeam = signal(false);
  protected readonly isSavingProviders = signal(false);
  protected readonly actionError = signal('');
  protected readonly actionSuccess = signal('');
  protected readonly schedulePendingDeletion = signal<HorarioResponse | null>(null);
  protected readonly rolePrincipal = signal('');
  protected readonly secondaryRoles = signal<string[]>([]);
  private readonly persistedRolePrincipal = signal('');
  private readonly persistedSecondaryRoles = signal<string[]>([]);
  protected readonly roleAudit = signal<RoleAuditEntry[]>([]);
  protected readonly isSavingRoles = signal(false);
  protected readonly roleError = signal('');
  protected readonly roleSuccess = signal('');
  protected readonly teamSelectedId = signal(0);
  protected readonly teamSelectedIds = signal<number[]>([]);
  protected readonly teamError = signal('');
  protected readonly providerSelectedIds = signal<number[]>([]);
  protected readonly providerError = signal('');
  protected readonly empresaSelectedIds = signal<number[]>([]);
  protected readonly empresaCurrentIds = signal<number[]>([]);
  protected readonly empresaOptions = signal<EmpresaContratistaResponse[]>([]);
  protected readonly empresaError = signal('');
  protected readonly isSavingEmpresas = signal(false);
  protected readonly isLoadingEmpresas = signal(false);
  protected readonly adjustmentSubview = computed<DayAdjustmentSubview | null>(() => {
    const current = this.subview();
    return current.startsWith('ajuste-') ? current as DayAdjustmentSubview : null;
  });
  protected readonly adjustmentDate = this.scheduleFacade.adjustmentDate;
  protected readonly adjustmentJornada = this.scheduleFacade.adjustmentJornada;
  protected readonly adjustmentReport = this.scheduleFacade.adjustmentReport;
  protected readonly isLoadingAdjustment = this.scheduleFacade.isLoadingAdjustment;
  protected readonly isSavingAdjustment = this.scheduleFacade.isSavingAdjustment;
  protected readonly adjustmentError = this.scheduleFacade.adjustmentError;
  protected readonly adjustmentReportError = this.scheduleFacade.adjustmentReportError;
  protected readonly adjustmentSuccess = this.scheduleFacade.adjustmentSuccess;
  protected readonly specificScheduleDay = this.scheduleFacade.specificScheduleDay;
  protected readonly isLoadingSpecificScheduleDay = this.scheduleFacade.isLoadingSpecificScheduleDay;
  protected readonly specificScheduleDayError = this.scheduleFacade.specificScheduleDayError;
  protected readonly specificScheduleDate = signal('');
  protected readonly specificScheduleDateError = signal('');
  protected readonly selectedScheduleDayDate = signal<string | null>(null);
  protected readonly resetDayConfirming = signal(false);
  protected readonly selectedScheduleDay = computed<JornadaEfectivaPeriodoDiaResponse | null>(() => {
    const date = this.selectedScheduleDayDate();
    const specific = this.specificScheduleDay();
    if (specific && specific.fecha === date) return specific;
    return date
      ? this.scheduleFacade.jornadaPeriodo()?.dias.find((day) => day.fecha === date) ?? null
      : null;
  });
  protected readonly selectedDayCanReset = computed(() => {
    const day = this.selectedScheduleDay();
    if (!day || !this.scheduleFacade.canMutateOperationalData()) return false;
    if (day.fecha < this.today() && !this.scheduleFacade.canApplyRetroactiveCorrection()) return false;
    return day.cambios.some((change) =>
      change.tipo !== 'DIA_NO_LABORABLE' || change.alcance === 'EMPLEADO'
    );
  });
  protected readonly selectedDayResetReason = computed(() => {
    const day = this.selectedScheduleDay();
    if (!day) return 'Selecciona un día del horario semanal.';
    if (day.fecha < this.today() && !this.scheduleFacade.canApplyRetroactiveCorrection()) {
      return 'Las fechas pasadas se pueden consultar, pero no modificar.';
    }
    if (!this.scheduleFacade.canMutateOperationalData()) return this.scheduleFacade.blockedMessage();
    if (this.selectedDayCanReset()) return '';
    if (day.cambios.length) return 'Este día solo tiene un descanso global y no se puede quitar desde aquí.';
    return 'Este día no tiene cambios propios para restablecer.';
  });
  protected readonly adjustmentExtraEntrada = signal('09:00');
  protected readonly adjustmentExtraSalida = signal('18:00');
  protected readonly adjustmentExtraMotivo = signal('');
  protected readonly adjustmentLunchDate = signal(this.today());
  protected readonly adjustmentDayOffDate = signal(this.today());
  protected readonly adjustmentDayOffHasta = signal('');
  protected readonly adjustmentDayOffCalendarDate = computed(() => this.toCalendarDate(this.adjustmentDayOffDate()));
  protected readonly adjustmentDayOffHastaCalendarDate = computed(() => this.toCalendarDate(this.adjustmentDayOffHasta()));
  protected readonly adjustmentDayOffType = signal<TipoDiaNoLaborable | ''>('');
  protected readonly adjustmentDayOffReason = signal('');
  protected readonly tipoDiaNoLaborableOptions = DAY_OFF_TYPE_OPTIONS;
  protected readonly adjustmentDayOffTypeOption = computed(() =>
    DAY_OFF_TYPE_OPTIONS.find((option) => option.value === this.adjustmentDayOffType()) ?? null
  );

  protected onDayOffTypeChange(value: string): void {
    const option = DAY_OFF_TYPE_OPTIONS.find((item) => item.value === value);
    this.adjustmentDayOffType.set(option?.value ?? '');
    this.adjustmentDayOffHasta.set(option?.allowsRange ? this.adjustmentDayOffDate() : '');
  }

  protected onDayOffStartDateChange(value: string): void {
    if (!value) {
      this.adjustmentDayOffDate.set('');
      if (this.dayOffEsRango()) this.adjustmentDayOffHasta.set('');
      return;
    }
    const previousDate = this.adjustmentDayOffDate();
    const currentEndDate = this.adjustmentDayOffHasta();
    this.adjustmentDayOffDate.set(value);
    if (this.dayOffEsRango() && (!currentEndDate || currentEndDate === previousDate || currentEndDate < value)) {
      this.adjustmentDayOffHasta.set(value);
    }
  }

  protected onDayOffEndDateChange(value: Date | string | null): void {
    this.adjustmentDayOffHasta.set(this.toIsoDate(value));
  }

  protected onDayOffStartDatePickerChange(value: Date | string | null): void {
    this.onDayOffStartDateChange(this.toIsoDate(value));
  }

  /** Un feriado siempre es para todos; los demás tipos quedan limitados al empleado actual. */
  protected dayOffEsFeriado(): boolean {
    return this.adjustmentDayOffType() === 'FERIADO';
  }

  /** Vacaciones y descanso médico suelen abarcar varios días → se habilita el rango (desde–hasta). */
  protected dayOffEsRango(): boolean {
    return this.adjustmentDayOffTypeOption()?.allowsRange ?? false;
  }

  @ViewChild(ScheduleExtensionTimelineComponent) private extensionEditor?: ScheduleExtensionTimelineComponent;
  @ViewChild(ScheduleShiftEditorComponent) private shiftEditor?: ScheduleShiftEditorComponent;
  @ViewChild(LunchDayEditorComponent) private lunchEditor?: LunchDayEditorComponent;
  @ViewChild(ScheduleDayEditorComponent) protected singleDayEditor?: ScheduleDayEditorComponent;

  protected readonly personalForm = this.formBuilder.nonNullable.group({
    nombres: ['', [Validators.required]],
    apellidos: ['', [Validators.required]],
    tipoDocumento: ['DNI', [Validators.required]],
    numeroDocumento: ['', [Validators.required]],
    nacionalidad: ['PERUANO', [Validators.required]],
    fechaNacimiento: ['', [Validators.required]],
    estadoCivil: ['SOLTERO', [Validators.required]],
    tieneHijos: [false, [Validators.required]]
  });

  protected readonly contactLocationForm = this.formBuilder.nonNullable.group({
    celularPersonal: ['', [Validators.required]],
    correoPersonal: ['', [Validators.required, Validators.email]],
    distrito: ['CALLAO', [Validators.required]],
    direccion: ['', [Validators.required]]
  });

  protected readonly corporateForm = this.formBuilder.nonNullable.group({
    celularCorporativo: ['', [Validators.required]],
    correoCorporativo: ['', [Validators.required, Validators.email]]
  });

  protected readonly financialForm = this.formBuilder.nonNullable.group({
    banco: ['BCP', [Validators.required]],
    cuentaBancaria: ['', [Validators.required]],
    cuentaInterbancaria: ['', [Validators.required]],
    cuentaPropia: [true, [Validators.required]],
    parentesco: [''],
    celularTransferencia: [''],
    idEmpresaContratista: [0]
  });

  protected readonly contractForm = this.formBuilder.nonNullable.group({
    categoriaPersonal: ['ESTRUCTURAL', [Validators.required]],
    regimen: ['PLANILLA', [Validators.required]],
    modalidad: ['FULL_TIME', [Validators.required]],
    seguroSalud: ['ESSALUD'],
    sistemaPensiones: ['ONP'],
    sueldoBase: [1130, [Validators.required, Validators.min(0.01)]],
    fechaInicio: [this.today(), [Validators.required]],
    fechaFinHabilitada: [false],
    fechaFin: ['']
  });

  protected readonly dismissForm = this.formBuilder.nonNullable.group({
    fechaFin: [this.today(), [Validators.required]]
  });

  constructor() {
    effect(() => {
      const row = this.row();
      if (!row) {
        this.activeEmployeeId = null;
        this.contractHistory.set([]);
        this.contractHistoryStatus.set('idle');
        return;
      }
      if (this.activeEmployeeId === row.employee.idEmpleado) return;

      this.activeEmployeeId = row.employee.idEmpleado;
      this.section.set('resumen');
      this.subview.set('none');
      this.specificScheduleDate.set('');
      this.specificScheduleDateError.set('');
      this.selectedScheduleDayDate.set(null);
      this.resetDayConfirming.set(false);
      this.schedulePendingDeletion.set(null);
      this.isEditingContract.set(false);
      this.editingContractId.set(null);
      this.isEditingHistoricalContract.set(false);
      this.editDataSection.set(null);
      this.employeeDetails.set(null);
      this.contractorOptions.set([]);
      this.contractHistory.set([]);
      const canViewContract = this.canViewContract();
      this.contractHistoryStatus.set(canViewContract ? 'loading' : 'idle');
      this.scheduleFacade.reset();
      this.rolePrincipal.set(row.access?.rolPrincipal ?? '');
      this.secondaryRoles.set([...(row.access?.rolesSecundarios ?? [])].sort());
      this.persistedRolePrincipal.set(row.access?.rolPrincipal ?? '');
      this.persistedSecondaryRoles.set([...(row.access?.rolesSecundarios ?? [])].sort());
      this.roleAudit.set([]);
      this.clearActionFeedback();
      this.roleError.set('');
      this.roleSuccess.set('');
      this.providerSelectedIds.set([...row.providerIds]);
      this.providerError.set('');
      void Promise.all([
        this.loadEmployeeDetails(row),
        this.loadContractors(),
        this.loadEmployment(row.employee.idEmpleado),
        ...(canViewContract ? [this.loadContractHistory(row.employee.idEmpleado)] : [])
      ]);
    });
  }

  protected setSection(section: DrawerSection): void {
    if (section === 'contrato' && !this.canViewContract()) return;

    this.section.set(section);
    this.subview.set('none');
    this.schedulePendingDeletion.set(null);
    this.clearActionFeedback();
    if (section === 'roles' && this.canManageRoles() && !this.roleAudit().length) {
      const employeeId = this.row()?.employee.idEmpleado;
      if (employeeId) void this.loadAudit(employeeId);
    }
  }

  protected close(): void {
    if (this.isBusy()) return;
    this.closed.emit();
  }

  protected isBusy(): boolean {
    return this.isSavingPersonal() || this.isSavingEmployeeData() || this.isDismissing() || this.isSavingContract() || this.isSavingTeam() || this.isSavingProviders() || this.isSavingEmpresas() || this.isSavingRoles() || this.scheduleFacade.isSaving() || this.scheduleFacade.isDeleting() || this.scheduleFacade.isApplyingCorrection() || this.isSavingAdjustment();
  }

  protected canManageTeam(row?: PersonalDirectoryRow | null): boolean {
    if (!this.canManageRoles()) return false;
    const roles = row ? [row.primaryRole, ...row.secondaryRoles] : this.selectedRoles();
    return scopeCapabilitiesForRoles(roles).team;
  }

  protected canManageProviderScope(row?: PersonalDirectoryRow | null): boolean {
    if (!this.canManageRoles()) return false;
    const roles = row ? [row.primaryRole, ...row.secondaryRoles] : this.selectedRoles();
    return scopeCapabilitiesForRoles(roles).provider;
  }

  protected canSelectMultipleTeams(row?: PersonalDirectoryRow | null): boolean {
    const roles = row ? [row.primaryRole, ...row.secondaryRoles] : this.selectedRoles();
    const teamRoles = roles.filter((role) => esRolDeEquipo(role));
    // Los roles GTR habilitan el alcance multi-equipo aunque convivan con un rol operativo que
    // normalmente es de equipo único, por ejemplo SUPERVISOR_VENTAS.
    return teamRoles.includes('ASESOR_GTR') || teamRoles.includes('SUPERVISOR_GTR')
      || (teamRoles.length > 0 && teamRoles.every((role) => puedeMultiEquipo(role)));
  }

  protected rolesDirty(): boolean {
    return this.rolePrincipal() !== this.persistedRolePrincipal()
      || this.secondaryRoles().join('|') !== this.persistedSecondaryRoles().join('|');
  }

  protected selectedRoles(): string[] {
    return [this.rolePrincipal(), ...this.secondaryRoles()].filter(Boolean);
  }

  protected selectedProviderScopes(): AmbitoProveedor[] {
    return [...new Set(
      this.selectedRoles()
        .map((role) => ambitoProveedorPorRol(role))
        .filter((scope): scope is AmbitoProveedor => scope !== null)
    )];
  }

  protected hasTeamScopeForSelectedRoles(): boolean {
    return this.canManageTeam();
  }

  protected hasProviderScopeForSelectedRoles(): boolean {
    return this.canManageProviderScope();
  }

  protected hasEmpresaScopeForSelectedRoles(): boolean {
    if (!this.canManageRoles()) return false;
    const roles = this.selectedRoles();
    return scopeCapabilitiesForRoles(roles).empresa;
  }

  protected scopeActionsDisabled(): boolean {
    return this.rolesEditingBlocked() || this.rolesDirty() || this.isSavingRoles();
  }

  protected rolesEditingBlocked(): boolean {
    return this.isInactiveEmployee() || this.row()?.access?.activo === false;
  }

  protected fullName(): string {
    const employee = this.row()?.employee;
    return employee ? `${employee.nombres} ${employee.apellidos}`.trim() : '';
  }

  protected label(value: string | null | undefined): string {
    return formatLabel(value);
  }

  protected documentTypeLabel(value: string | null | undefined): string {
    return this.label(value).toLocaleUpperCase('es-PE');
  }

  protected labels(values: string[]): string {
    return values.map((value) => formatLabel(value)).join(', ');
  }

  protected formatMoney(value: number | null | undefined): string {
    return value === null || value === undefined
      ? 'No registrado'
      : new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' }).format(value);
  }

  protected canViewContractSalary(): boolean {
    return this.session.getActiveRole() === 'ADMINISTRADOR';
  }

  protected canEditEmployeeData(): boolean {
    const roles = this.session.session()?.roles ?? [];
    return roles.includes('ADMINISTRADOR') || roles.includes('RRHH');
  }

  protected canEditContract(target: ContratoResponse | null = this.contract()): boolean {
    return this.canViewContract()
      && canEditVigenteContract(this.session.session()?.roles ?? [], !!target);
  }

  protected canViewContract(): boolean {
    return canViewContractSection(this.session.getActiveRole());
  }

  protected canManageContractLifecycle(): boolean {
    return canManageContractLifecycle(this.session.getActiveRole());
  }

  protected isInactiveEmployee(): boolean {
    return this.row()?.employee.estadoOperativo === 'INACTIVO';
  }

  protected canEditSchedule(): boolean {
    return canEditScheduleForEmployee(
      this.session.getActiveRole(),
      !!this.schedule(),
      !!this.scheduleContract()
    );
  }

  protected displayValue(value: string | number | boolean | null | undefined): string {
    if (value === null || value === undefined || value === '') return 'No registrado';
    if (typeof value === 'boolean') return value ? 'SI' : 'NO';
    return String(value);
  }

  protected maskedValue(value: string | null | undefined): string {
    const normalized = value?.trim();
    if (!normalized) return 'No registrado';
    if (normalized.length <= 4) return '••••';
    return `•••• ${normalized.slice(-4)}`;
  }

  protected openEmployeeDetails(): void {
    if (!this.employeeDetails()) {
      this.actionError.set('Aún no se pudieron cargar los datos completos del empleado. Vuelve a intentarlo.');
      return;
    }
    this.editDataSection.set(null);
    this.clearActionFeedback();
    this.subview.set('mostrar-datos');
  }

  protected openDataEditor(section: EditDataSection): void {
    const employee = this.employeeDetails();
    if (!employee) {
      this.actionError.set('Aún no se pudieron cargar los datos completos del empleado. Vuelve a intentarlo.');
      return;
    }
    if (!this.canEditEmployeeData()) return;
    if (section === 'personal') {
      this.personalForm.reset({
        nombres: employee.nombres,
        apellidos: employee.apellidos,
        tipoDocumento: employee.tipoDocumento,
        numeroDocumento: employee.numeroDocumento,
        nacionalidad: employee.nacionalidad,
        fechaNacimiento: employee.fechaNacimiento,
        estadoCivil: employee.estadoCivil,
        tieneHijos: employee.tieneHijos
      });
    } else if (section === 'contacto-ubicacion') {
      this.contactLocationForm.reset({
        celularPersonal: employee.celularPersonal ?? '',
        correoPersonal: employee.correoPersonal ?? '',
        distrito: employee.distrito ?? 'CALLAO',
        direccion: employee.direccion ?? ''
      });
    } else if (section === 'corporativo') {
      this.corporateForm.reset({
        celularCorporativo: employee.celularCorporativo ?? '',
        correoCorporativo: employee.correoCorporativo ?? ''
      });
    } else {
      this.financialForm.reset({
        banco: employee.banco ?? 'BCP',
        cuentaBancaria: employee.cuentaBancaria ?? '',
        cuentaInterbancaria: employee.cuentaInterbancaria ?? '',
        cuentaPropia: employee.cuentaPropia ?? true,
        parentesco: employee.parentesco ?? '',
        celularTransferencia: employee.celularTransferencia ?? '',
        idEmpresaContratista: employee.idEmpresaContratista ?? 0
      });
    }
    this.editDataSection.set(section);
    this.clearActionFeedback();
    this.subview.set('editar-datos');
  }

  protected closeDataEditor(): void {
    this.editDataSection.set(null);
    this.clearActionFeedback();
    this.subview.set('mostrar-datos');
  }

  protected normalizeDocument(value: string): void {
    const normalized = value.replace(/\D/g, '').slice(0, 15);
    if (this.personalForm.controls.numeroDocumento.value !== normalized) {
      this.personalForm.controls.numeroDocumento.setValue(normalized);
    }
  }

  protected async submitPersonalEdit(): Promise<void> {
    const row = this.row();
    if (!row) return;
    if (this.personalForm.invalid) {
      this.personalForm.markAllAsTouched();
      this.actionError.set('Completa los campos obligatorios antes de guardar.');
      return;
    }
    const raw = this.personalForm.getRawValue();
    this.isSavingPersonal.set(true);
    this.clearActionFeedback();
    try {
      const updated = await firstValueFrom(this.rrhh.actualizarDatosPersonales(row.employee.idEmpleado, {
        nombres: raw.nombres.trim(),
        apellidos: raw.apellidos.trim(),
        tipoDocumento: raw.tipoDocumento,
        numeroDocumento: raw.numeroDocumento.trim(),
        nacionalidad: raw.nacionalidad,
        fechaNacimiento: raw.fechaNacimiento,
        estadoCivil: raw.estadoCivil,
        tieneHijos: raw.tieneHijos
      }));
      this.employeeDetails.set(updated);
      this.editDataSection.set(null);
      this.subview.set('mostrar-datos');
      this.actionSuccess.set('Datos personales actualizados.');
      this.employeeChanged.emit();
    } catch (error) {
      this.actionError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudieron actualizar los datos personales.'));
    } finally {
      this.isSavingPersonal.set(false);
    }
  }

  protected submitDataEdit(): void {
    switch (this.editDataSection()) {
      case 'personal': void this.submitPersonalEdit(); break;
      case 'contacto-ubicacion': void this.submitContactLocationEdit(); break;
      case 'corporativo': void this.submitCorporateEdit(); break;
      case 'financiero': void this.submitFinancialEdit(); break;
    }
  }

  private async submitContactLocationEdit(): Promise<void> {
    const row = this.row();
    if (!row) return;
    if (this.contactLocationForm.invalid) {
      this.contactLocationForm.markAllAsTouched();
      this.actionError.set('Completa los campos obligatorios antes de guardar.');
      return;
    }
    const raw = this.contactLocationForm.getRawValue();
    this.isSavingEmployeeData.set(true);
    this.clearActionFeedback();
    try {
      const updated = await firstValueFrom(this.rrhh.actualizarDatosContactoUbicacion(row.employee.idEmpleado, {
        celularPersonal: raw.celularPersonal.trim(),
        correoPersonal: raw.correoPersonal.trim(),
        distrito: raw.distrito,
        direccion: raw.direccion.trim()
      } satisfies DatosContactoUbicacionRequest));
      this.employeeDetails.set(updated);
      this.editDataSection.set(null);
      this.subview.set('mostrar-datos');
      this.actionSuccess.set('Contacto y domicilio actualizados.');
      this.employeeChanged.emit();
    } catch (error) {
      this.actionError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudieron actualizar el contacto y domicilio.'));
    } finally {
      this.isSavingEmployeeData.set(false);
    }
  }

  private async submitCorporateEdit(): Promise<void> {
    const row = this.row();
    if (!row) return;
    if (this.corporateForm.invalid) {
      this.corporateForm.markAllAsTouched();
      this.actionError.set('Completa los campos obligatorios antes de guardar.');
      return;
    }
    const raw = this.corporateForm.getRawValue();
    this.isSavingEmployeeData.set(true);
    this.clearActionFeedback();
    try {
      const updated = await firstValueFrom(this.rrhh.actualizarDatosCorporativos(row.employee.idEmpleado, {
        celularCorporativo: raw.celularCorporativo.trim(),
        correoCorporativo: raw.correoCorporativo.trim()
      } satisfies DatosContactoCorporativoRequest));
      this.employeeDetails.set(updated);
      this.editDataSection.set(null);
      this.subview.set('mostrar-datos');
      this.actionSuccess.set('Contacto corporativo actualizado.');
      this.employeeChanged.emit();
    } catch (error) {
      this.actionError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo actualizar el contacto corporativo.'));
    } finally {
      this.isSavingEmployeeData.set(false);
    }
  }

  private async submitFinancialEdit(): Promise<void> {
    const row = this.row();
    if (!row) return;
    if (this.financialForm.invalid) {
      this.financialForm.markAllAsTouched();
      this.actionError.set('Completa los campos obligatorios antes de guardar.');
      return;
    }
    const raw = this.financialForm.getRawValue();
    const request: DatosFinancierosRequest = {
      banco: raw.banco,
      cuentaBancaria: raw.cuentaBancaria.trim(),
      cuentaInterbancaria: raw.cuentaInterbancaria.trim(),
      cuentaPropia: raw.cuentaPropia,
      parentesco: raw.parentesco.trim() || null,
      celularTransferencia: raw.celularTransferencia.trim() || null,
      idEmpresaContratista: raw.idEmpresaContratista > 0 ? raw.idEmpresaContratista : null
    };
    this.isSavingEmployeeData.set(true);
    this.clearActionFeedback();
    try {
      const updated = await firstValueFrom(this.rrhh.actualizarDatosFinancieros(row.employee.idEmpleado, request));
      this.employeeDetails.set(updated);
      this.editDataSection.set(null);
      this.subview.set('mostrar-datos');
      this.actionSuccess.set('Información financiera actualizada.');
      this.employeeChanged.emit();
    } catch (error) {
      this.actionError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo actualizar la información financiera.'));
    } finally {
      this.isSavingEmployeeData.set(false);
    }
  }

  protected openDismissConfirmation(): void {
    this.dismissForm.reset({ fechaFin: this.today() });
    this.clearActionFeedback();
    this.subview.set('confirmar-baja');
  }

  protected async confirmDismiss(): Promise<void> {
    const row = this.row();
    if (!row || !this.canManageContractLifecycle() || this.dismissForm.invalid) return;
    this.isDismissing.set(true);
    this.clearActionFeedback();
    try {
      const request: CerrarContratoRequest = this.dismissForm.getRawValue();
      await firstValueFrom(this.rrhh.darDeBaja(row.employee.idEmpleado, request));
      this.employeeChanged.emit();
      this.closed.emit();
    } catch (error) {
      this.actionError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo completar la baja. Intenta nuevamente.'));
    } finally {
      this.isDismissing.set(false);
    }
  }

  protected openContractForm(): void {
    if (!this.canViewContract()) return;

    const current = this.contract();
    this.isEditingContract.set(false);
    this.editingContractId.set(null);
    this.isEditingHistoricalContract.set(false);
    this.contractForm.reset({
      categoriaPersonal: current?.categoriaPersonal ?? 'ESTRUCTURAL',
      regimen: current?.regimen ?? 'PLANILLA',
      modalidad: current?.modalidad ?? 'FULL_TIME',
      seguroSalud: current?.seguroSalud ?? 'ESSALUD',
      sistemaPensiones: current?.sistemaPensiones ?? 'ONP',
      sueldoBase: current?.sueldoBase ?? 1130,
      fechaInicio: this.today(),
      fechaFinHabilitada: false,
      fechaFin: ''
    });
    this.clearActionFeedback();
    this.subview.set('contrato-form');
  }

  protected openRehireFlow(): void {
    if (!this.canManageRoles() || !this.isInactiveEmployee() || this.employeeContractAction() !== 'RECONTRATAR' || !this.canViewContract()) return;
    this.section.set('contrato');
    this.openContractForm();
  }

  protected openInitialContractFlow(): void {
    if (!this.canManageRoles() || !this.isInactiveEmployee() || this.employeeContractAction() !== 'REGISTRAR_CONTRATO' || !this.canViewContract()) return;
    this.section.set('contrato');
    this.openContractForm();
  }

  protected openEditContract(target: ContratoResponse): void {
    if (!this.canEditContract(target)) return;

    const current = this.contract();
    const isHistorical = !current || target.id !== current.id;

    this.isEditingContract.set(true);
    this.editingContractId.set(target.id);
    this.isEditingHistoricalContract.set(isHistorical);
    this.contractForm.reset({
      categoriaPersonal: target.categoriaPersonal ?? 'ESTRUCTURAL',
      regimen: target.regimen ?? 'PLANILLA',
      modalidad: target.modalidad ?? 'FULL_TIME',
      seguroSalud: target.seguroSalud ?? 'ESSALUD',
      sistemaPensiones: target.sistemaPensiones ?? 'ONP',
      sueldoBase: target.sueldoBase ?? 1130,
      fechaInicio: target.fechaInicio,
      fechaFinHabilitada: isHistorical || !!target.fechaFin,
      fechaFin: target.fechaFin ?? ''
    });
    this.clearActionFeedback();
    this.subview.set('contrato-form');
  }

  protected openTeamManagement(): void {
    const row = this.row();
    if (!row || !this.hasTeamScopeForSelectedRoles() || this.scopeActionsDisabled()) return;
    this.teamSelectedId.set(row.teamIds[0] ?? 0);
    this.teamSelectedIds.set([...row.teamIds]);
    this.teamError.set('');
    this.clearActionFeedback();
    this.subview.set('gestionar-equipo');
  }

  protected closeTeamManagement(): void {
    this.teamError.set('');
    this.subview.set('none');
  }

  protected setTeamSelectedId(value: string | number | null): void {
    this.teamSelectedId.set(Number(value) || 0);
  }

  protected toggleTeam(teamId: number, selected: boolean): void {
    const current = new Set(this.teamSelectedIds());
    if (selected) current.add(teamId); else current.delete(teamId);
    this.teamSelectedIds.set([...current].sort((left, right) => left - right));
  }

  protected isTeamSelected(teamId: number): boolean {
    return this.teamSelectedIds().includes(teamId);
  }

  protected async saveTeamManagement(): Promise<void> {
    const row = this.row();
    if (!row || !this.hasTeamScopeForSelectedRoles() || this.scopeActionsDisabled()) return;
    const teamIds = this.canSelectMultipleTeams()
      ? [...new Set(this.teamSelectedIds())]
      : this.teamSelectedId() > 0 ? [this.teamSelectedId()] : [];
    this.isSavingTeam.set(true);
    this.teamError.set('');
    this.clearActionFeedback();
    try {
      await firstValueFrom(this.equipos.asignarEquiposAEmpleado(row.employee.idEmpleado, teamIds));
      this.subview.set('none');
      this.actionSuccess.set(teamIds.length ? 'Equipo actualizado.' : 'El empleado quedó sin equipo.');
      this.employeeChanged.emit();
    } catch (error) {
      this.teamError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudo actualizar el equipo. Revisa las reglas del rol.'));
    } finally {
      this.isSavingTeam.set(false);
    }
  }

  protected selectedContractorLabel(): string {
    const selectedId = this.financialForm.controls.idEmpresaContratista.value;
    if (!selectedId) return 'Sin empresa contratista';
    return this.contractorOptions().find((company) => company.id === selectedId)?.nombre.toLocaleUpperCase('es-PE')
      ?? 'Sin empresa contratista';
  }

  protected selectPersonalOption(
    field: 'tipoDocumento' | 'nacionalidad' | 'estadoCivil',
    value: string,
    menu: HTMLDetailsElement
  ): void {
    if (this.isSavingPersonal()) return;
    this.personalForm.controls[field].setValue(value);
    this.personalForm.controls[field].markAsTouched();
    menu.open = false;
  }

  protected selectPersonalBooleanOption(value: boolean, menu: HTMLDetailsElement): void {
    if (this.isSavingPersonal()) return;
    this.personalForm.controls.tieneHijos.setValue(value);
    this.personalForm.controls.tieneHijos.markAsTouched();
    menu.open = false;
  }

  protected selectContactLocationOption(value: string, menu: HTMLDetailsElement): void {
    if (this.isSavingEmployeeData()) return;
    this.contactLocationForm.controls.distrito.setValue(value);
    this.contactLocationForm.controls.distrito.markAsTouched();
    menu.open = false;
  }

  protected selectFinancialOption(field: 'banco' | 'parentesco', value: string, menu: HTMLDetailsElement): void {
    if (this.isSavingEmployeeData()) return;
    this.financialForm.controls[field].setValue(value);
    this.financialForm.controls[field].markAsTouched();
    menu.open = false;
  }

  protected selectFinancialBooleanOption(value: boolean, menu: HTMLDetailsElement): void {
    if (this.isSavingEmployeeData()) return;
    this.financialForm.controls.cuentaPropia.setValue(value);
    this.financialForm.controls.cuentaPropia.markAsTouched();
    menu.open = false;
  }

  protected selectContractorOption(value: number, menu: HTMLDetailsElement): void {
    if (this.isSavingEmployeeData()) return;
    this.financialForm.controls.idEmpresaContratista.setValue(value);
    menu.open = false;
  }

  protected isPlanilla(): boolean {
    return this.contractForm.controls.regimen.value === 'PLANILLA';
  }

  protected selectContractOption(field: ContractSelectField, value: string, menu: HTMLDetailsElement): void {
    if (this.isSavingContract()) return;
    this.contractForm.controls[field].setValue(value);
    this.contractForm.controls[field].markAsTouched();
    menu.open = false;
  }

  @HostListener('document:click', ['$event'])
  protected closeContractSelectMenus(event: MouseEvent): void {
    const target = event.target;
    if (!(target instanceof Node)) return;
    document.querySelectorAll<HTMLDetailsElement>('details.contract-select[open]').forEach((menu) => {
      if (!menu.contains(target)) menu.open = false;
    });
  }

  @HostListener('document:keydown.escape')
  protected closeContractSelectMenusOnEscape(): void {
    document.querySelectorAll<HTMLDetailsElement>('details.contract-select[open]').forEach((menu) => menu.open = false);
  }

  protected hasContractEndDate(): boolean {
    return this.contractForm.controls.fechaFinHabilitada.value;
  }

  protected toggleContractEndDate(enabled: boolean): void {
    if (this.isEditingHistoricalContract()) return;
    this.contractForm.controls.fechaFinHabilitada.setValue(enabled);
    if (!enabled) this.contractForm.controls.fechaFin.setValue('');
  }

  protected async submitContract(): Promise<void> {
    const row = this.row();
    if (!row || !this.canViewContract()) return;
    if (this.contractForm.invalid || (this.hasContractEndDate() && !this.contractForm.controls.fechaFin.value)) {
      this.contractForm.markAllAsTouched();
      this.actionError.set('Completa los datos obligatorios del contrato.');
      return;
    }
    const raw = this.contractForm.getRawValue();
    const editing = this.isEditingContract();
    const editingId = this.editingContractId();
    const editingHistorical = this.isEditingHistoricalContract();
    const rehire = !editing && this.employeeContractAction() === 'RECONTRATAR';
    if (editing && editingId === null) return;
    const request: ActualizarContratoVigenteRequest = {
      categoriaPersonal: raw.categoriaPersonal as 'ESTRUCTURAL' | 'OPERATIVO' | 'MANTENIMIENTO',
      regimen: raw.regimen,
      modalidad: raw.modalidad,
      seguroSalud: raw.regimen === 'PLANILLA' ? raw.seguroSalud || null : null,
      sistemaPensiones: raw.regimen === 'PLANILLA' ? raw.sistemaPensiones || null : null,
      ...(this.canViewContractSalary() ? { sueldoBase: Number(raw.sueldoBase) } : {}),
      fechaInicio: raw.fechaInicio,
      fechaFin: raw.fechaFinHabilitada && raw.fechaFin ? raw.fechaFin : null
    };
    this.isSavingContract.set(true);
    this.clearActionFeedback();
    try {
      const saved = editing
        ? await firstValueFrom(this.rrhh.actualizarContrato(editingId!, request))
        : await firstValueFrom(this.rrhh.registrarContrato(row.employee.idEmpleado, request));
      if (!editing || editingId === this.contract()?.id) this.contract.set(saved);
      await this.loadContractHistory(row.employee.idEmpleado);
      await this.loadEmployment(row.employee.idEmpleado);
      await this.attendanceFacade.refresh();
      this.subview.set('none');
      this.isEditingContract.set(false);
      this.editingContractId.set(null);
      this.isEditingHistoricalContract.set(false);
      this.actionSuccess.set(editing
        ? `${editingHistorical ? 'Contrato histórico' : 'Contrato vigente'} actualizado y horario sincronizado.`
        : rehire
          ? 'Empleado recontratado, acceso activado y horario sincronizado.'
          : 'Contrato registrado y horario sincronizado.');
      this.employeeChanged.emit();
    } catch (error) {
      this.actionError.set(formatApiErrorMessage(
        error as HttpErrorResponse,
        editing ? `No se pudo actualizar ${editingHistorical ? 'el contrato histórico.' : 'el contrato vigente.'}` : 'No se pudo registrar el contrato.'
      ));
    } finally {
      this.isSavingContract.set(false);
    }
  }

  protected closeSubview(): void {
    this.subview.set('none');
    this.resetDayConfirming.set(false);
    this.isEditingContract.set(false);
    this.editingContractId.set(null);
    this.isEditingHistoricalContract.set(false);
    this.clearActionFeedback();
  }

  protected openRoleHistory(): void {
    this.subview.set('historial-roles');
  }

  protected openScheduleEditor(schedule: HorarioResponse | null = this.schedule()): void {
    if (!canOpenScheduleEditor(this.session.getActiveRole(), !!schedule, !!this.scheduleContract())) return;
    this.scheduleFacade.openEditor(schedule);
    this.clearActionFeedback();
    this.subview.set('editar-horario');
  }

  protected openFutureSchedule(): void {
    if (!this.scheduleContract() || !this.schedule()) return;
    this.scheduleFacade.openFutureSchedule();
    this.clearActionFeedback();
    this.subview.set('editar-horario');
  }

  protected closeScheduleEditor(): void {
    this.scheduleFacade.closeEditor();
    this.subview.set('none');
  }

  protected selectScheduleHistory(schedule: HorarioResponse): void {
    this.openScheduleEditor(schedule);
  }

  protected async confirmScheduleSave(decision: ScheduleSaveDecision): Promise<void> {
    const saved = await this.scheduleFacade.confirmSaveDecision(decision);
    if (!saved) return;
    this.subview.set('none');
    this.actionSuccess.set(this.scheduleFacade.success());
    await this.refreshAttendanceAfterScheduleMutation();
    this.employeeChanged.emit();
  }

  protected cancelScheduleSaveDecision(): void {
    this.scheduleFacade.cancelSaveDecision();
  }

  protected openScheduleDeletion(schedule: HorarioResponse): void {
    if (schedule.id === this.schedule()?.id || this.scheduleFacade.isDeleting()) return;
    this.clearActionFeedback();
    this.schedulePendingDeletion.set(schedule);
  }

  protected cancelScheduleDeletion(): void {
    this.schedulePendingDeletion.set(null);
  }

  protected async confirmScheduleDeletion(): Promise<void> {
    const schedule = this.schedulePendingDeletion();
    if (!schedule) return;
    const deleted = await this.scheduleFacade.deleteSchedule(schedule);
    if (!deleted) {
      this.actionError.set(this.scheduleFacade.error());
      return;
    }
    this.schedulePendingDeletion.set(null);
    this.actionSuccess.set(this.scheduleFacade.success());
    await this.refreshAttendanceAfterScheduleMutation();
    this.employeeChanged.emit();
  }

  protected async saveSchedule(): Promise<void> {
    const saved = await this.scheduleFacade.save();
    if (!saved) return;
    this.subview.set('none');
    this.actionSuccess.set(this.scheduleFacade.success());
    await this.refreshAttendanceAfterScheduleMutation();
    this.employeeChanged.emit();
  }

  protected cancelScheduleCorrection(): void {
    this.scheduleFacade.cancelCorrection();
  }

  protected async applyScheduleCorrection(action: 'today' | 'tomorrow' | 'today-and-tomorrow' | 'custom'): Promise<void> {
    const applied = await this.scheduleFacade.applyCorrection(action);
    if (!applied) return;
    this.subview.set('none');
    this.actionSuccess.set(this.scheduleFacade.success());
    await this.refreshAttendanceAfterScheduleMutation();
    this.employeeChanged.emit();
  }

  private async refreshAttendanceAfterScheduleMutation(): Promise<void> {
    await this.attendanceFacade.refresh();
  }

  protected canReprogramAttendance(): boolean {
    return !!this.schedule() && this.scheduleFacade.canMutateOperationalData();
  }

  protected async openAttendanceReprogram(date: string): Promise<void> {
    if (!this.canReprogramAttendance()) return;
    if (date < this.today() && !this.scheduleFacade.canApplyRetroactiveCorrection()) {
      this.actionError.set('Solo ADMINISTRADOR puede modificar fechas pasadas.');
      return;
    }

    this.clearActionFeedback();
    this.resetDayConfirming.set(false);
    const day = await this.scheduleFacade.loadSpecificScheduleDay(date, this.row()?.employee.idEmpleado);
    if (!day) {
      this.actionError.set(this.scheduleFacade.specificScheduleDayError() || 'No fue posible cargar la jornada seleccionada.');
      return;
    }
    this.openLoadedSpecificScheduleDay(day);
  }

  protected canCorrimientoCompensable(): boolean {
    return this.session.getActiveRole() === 'ADMINISTRADOR';
  }

  protected canCorrimientoJustificada(): boolean {
    const roles = this.session.session()?.roles ?? [];
    return roles.includes('ADMINISTRADOR') || roles.includes('RRHH');
  }

  protected onWeeklyDaySelected(day: JornadaEfectivaPeriodoDiaResponse | null): void {
    this.scheduleFacade.clearSpecificScheduleDay();
    if (!day) {
      this.selectedScheduleDayDate.set(null);
      this.resetDayConfirming.set(false);
      this.clearActionFeedback();
      return;
    }
    this.selectedScheduleDayDate.set(day.fecha);
    this.resetDayConfirming.set(false);
    this.clearActionFeedback();
  }

  protected openSelectedDayEditor(): void {
    const day = this.selectedScheduleDay();
    if (!day) {
      this.openSpecificDayPicker();
      return;
    }
    if (day.fecha < this.today() && !this.scheduleFacade.canApplyRetroactiveCorrection()) {
      this.actionError.set('Solo ADMINISTRADOR puede modificar fechas pasadas.');
      return;
    }
    this.openLoadedSpecificScheduleDay(day);
  }

  protected openSpecificDayPicker(): void {
    this.specificScheduleDate.set('');
    this.specificScheduleDateError.set('');
    this.scheduleFacade.clearSpecificScheduleDay();
    this.selectedScheduleDayDate.set(null);
    this.resetDayConfirming.set(false);
    this.clearActionFeedback();
    this.subview.set('seleccionar-dia');
  }

  protected onSpecificScheduleDateChange(value: string): void {
    this.specificScheduleDate.set(value);
    this.specificScheduleDateError.set('');
    this.scheduleFacade.clearSpecificScheduleDay();
  }

  protected async confirmSpecificScheduleDate(): Promise<void> {
    const date = this.specificScheduleDate();
    if (!date) {
      this.specificScheduleDateError.set('Selecciona la fecha que deseas reprogramar.');
      return;
    }
    if (date < this.today() && !this.scheduleFacade.canApplyRetroactiveCorrection()) {
      this.specificScheduleDateError.set('Solo ADMINISTRADOR puede modificar fechas pasadas.');
      return;
    }
    const day = await this.scheduleFacade.loadSpecificScheduleDay(date, this.row()?.employee.idEmpleado);
    if (!day) return;
    this.openLoadedSpecificScheduleDay(day);
  }

  private openLoadedSpecificScheduleDay(day: JornadaEfectivaPeriodoDiaResponse): void {
    this.selectedScheduleDayDate.set(day.fecha);
    this.resetDayConfirming.set(false);
    this.clearActionFeedback();
    this.scheduleFacade.adjustmentDate.set(day.fecha);
    // Un día liberado (descanso base o feriado/vacaciones) no se "reprograma" reemplazando la jornada:
    // trabajarlo se registra como jornada extraordinaria (tramo extra), que conserva el día liberado.
    const view = dayEditorViewFor(day);
    if (view === 'ajuste-jornada-extra') {
      this.openDayAdjustment('ajuste-jornada-extra', day.fecha);
      return;
    }
    this.subview.set(view);
  }

  protected openSingleDayEditor(): void {
    const day = this.selectedScheduleDay();
    if (!day) return;
    this.clearActionFeedback();
    this.resetDayConfirming.set(false);
    const view = dayEditorViewFor(day);
    if (view === 'ajuste-jornada-extra') {
      this.openDayAdjustment('ajuste-jornada-extra', day.fecha);
      return;
    }
    this.subview.set(view);
  }

  protected requestResetDay(): void {
    if (!this.selectedDayCanReset()) return;
    this.resetDayConfirming.set(true);
  }

  protected cancelResetDay(): void {
    this.resetDayConfirming.set(false);
  }

  protected async confirmResetDay(): Promise<void> {
    const date = this.selectedScheduleDayDate();
    if (!date || !this.selectedDayCanReset()) return;
    const saved = await this.scheduleFacade.resetDay(date);
    if (!saved) return;
    this.resetDayConfirming.set(false);
    this.subview.set('none');
    this.actionSuccess.set(this.scheduleFacade.adjustmentSuccess());
    await this.attendanceFacade.refresh();
    this.employeeChanged.emit();
  }

  protected async onSingleDaySaved(request: RegistrarExcepcionHorarioRequest): Promise<void> {
    const saved = await this.scheduleFacade.submitSingleDaySchedule(request.fecha, request);
    if (saved) await this.finishDayAdjustment();
  }

  protected onSingleDayNonWorkingRequested(): void {
    const date = this.selectedScheduleDayDate() ?? this.adjustmentDate();
    this.openDayAdjustment('ajuste-dia-libre', date);
  }

  protected openDayAdjustment(view: DayAdjustmentSubview, date = this.adjustmentDate()): void {
    if (!this.schedule() || !this.scheduleFacade.canMutateOperationalData()) return;
    this.scheduleFacade.adjustmentDate.set(date);
    const base = this.adjustmentBaseTimes();
    this.adjustmentExtraEntrada.set(base.entrada);
    this.adjustmentExtraSalida.set(base.salida);
    this.adjustmentExtraMotivo.set(view === 'ajuste-compensar-falta' ? 'Compensación de falta' : '');
    this.adjustmentLunchDate.set(this.adjustmentDate());
    this.adjustmentDayOffDate.set(this.adjustmentDate());
    this.adjustmentDayOffHasta.set('');
    this.adjustmentDayOffType.set('');
    this.adjustmentDayOffReason.set('');
    this.clearActionFeedback();
    this.subview.set(view);
    void this.scheduleFacade.loadDayAdjustment(this.row()?.employee.idEmpleado, date);
  }

  protected closeDayAdjustment(): void {
    this.subview.set('none');
    this.scheduleFacade.adjustmentError.set('');
    this.scheduleFacade.adjustmentReportError.set('');
  }

  protected onAdjustmentDateChange(event: Event): void {
    const input = event.target as HTMLInputElement;
    const value = input.value;
    if (!value) return;
    if (this.subview() === 'ajuste-corrimiento' && value < this.today()
        && !this.scheduleFacade.canApplyRetroactiveCorrection()) {
      input.value = this.adjustmentDate();
      this.scheduleFacade.adjustmentError.set('Solo ADMINISTRADOR puede correr horarios de fechas pasadas.');
      return;
    }
    void this.scheduleFacade.loadDayAdjustment(this.row()?.employee.idEmpleado, value);
  }

  protected adjustmentTitle(): string {
    switch (this.subview()) {
      case 'ajuste-extra': return 'Agregar horas extra';
      case 'ajuste-compensacion': return 'Compensar horas';
      case 'ajuste-corrimiento': return 'Correr horario';
      case 'ajuste-jornada-extra': return 'Habilitar jornada en día libre';
      case 'ajuste-compensar-falta': return 'Compensar falta con día libre';
      case 'ajuste-almuerzo': return 'Modificar almuerzo del día';
      case 'ajuste-dia-libre': return 'Declarar Excepción de Asistencia';
      default: return 'Ajuste del día';
    }
  }

  protected adjustmentBaseTimes(): { entrada: string; salida: string } {
    const tramo = this.adjustmentJornada()?.tramos.find((item) => item.base);
    return {
      entrada: this.timeOnly(tramo?.inicio) || '09:00',
      salida: this.timeOnly(tramo?.fin) || '18:00'
    };
  }

  protected canCompensateHours(): boolean {
    return !this.scheduleFacade.isLoadingMonthlyBalance()
      && !this.scheduleFacade.monthlyBalanceError()
      && this.scheduleFacade.monthlyBalanceMinutes() !== null
      && this.scheduleFacade.monthlyDebtMinutes() > 0;
  }

  protected compensationDebtLabel(): string {
    const minutes = this.scheduleFacade.monthlyDebtMinutes();
    if (!minutes) return '';
    const hours = Math.floor(minutes / 60);
    const rest = minutes % 60;
    const duration = hours === 0 ? `${rest} min` : rest === 0 ? `${hours} h` : `${hours} h ${rest} min`;
    return `Debe ${duration}`;
  }

  protected adjustmentLunchStart(): string | null {
    return this.timeOnly(this.adjustmentReport()?.inicioAlmuerzoProgramado);
  }

  protected adjustmentLunchEnd(): string | null {
    return this.timeOnly(this.adjustmentReport()?.finAlmuerzoProgramado);
  }

  private timeOnly(value: string | null | undefined): string | null {
    if (!value) return null;
    const match = /(?:T|\s)?(\d{2}:\d{2})/.exec(value);
    return match?.[1] ?? null;
  }

  protected async saveDayAdjustment(): Promise<void> {
    const view = this.subview();
    if (view === 'ajuste-extra') {
      this.extensionEditor?.submit();
    } else if (view === 'ajuste-compensacion') {
      this.extensionEditor?.submit();
    } else if (view === 'ajuste-corrimiento') {
      this.shiftEditor?.submit();
    } else if (view === 'ajuste-almuerzo') {
      this.lunchEditor?.submit();
    } else if (view === 'ajuste-jornada-extra' || view === 'ajuste-compensar-falta') {
      const fecha = this.adjustmentDate();
      const razon: RazonAjuste = view === 'ajuste-compensar-falta' ? 'COMPENSACION' : 'AMPLIACION_OPERATIVA';
      const saved = await this.scheduleFacade.submitJornadaExtraordinaria(
        fecha,
        this.adjustmentExtraEntrada(),
        this.adjustmentExtraSalida(),
        this.adjustmentExtraMotivo().trim() || (razon === 'COMPENSACION' ? 'Compensación de falta' : 'Jornada extraordinaria'),
        razon
      );
      if (saved) await this.finishDayAdjustment();
    } else if (view === 'ajuste-dia-libre') {
      const tipo = this.adjustmentDayOffType();
      if (!tipo) {
        this.scheduleFacade.adjustmentError.set('Selecciona el tipo de excepción.');
        return;
      }
      const saved = await this.scheduleFacade.submitDiaLibre(
        this.adjustmentDayOffDate(),
        tipo,
        this.adjustmentDayOffReason().trim() || 'Excepción declarada',
        false,
        this.dayOffEsRango() ? (this.adjustmentDayOffHasta() || undefined) : undefined
      );
      if (saved) await this.finishDayAdjustment();
    }
  }

  protected async onSaveDayExtension(requests: AjusteJornadaRequest[]): Promise<void> {
    const reason: RazonAjuste = this.subview() === 'ajuste-compensacion' ? 'COMPENSACION' : 'AMPLIACION_OPERATIVA';
    const saved = await this.scheduleFacade.submitDayExtension(requests, reason);
    if (saved) await this.finishDayAdjustment();
  }

  protected async onSaveDayShift(request: RegistrarAjusteV2Request): Promise<void> {
    const saved = await this.scheduleFacade.submitCorrimiento(request);
    if (saved) await this.finishDayAdjustment();
  }

  protected async onSaveDayLunch(value: { inicio: string | null; fin: string | null }): Promise<void> {
    const saved = await this.scheduleFacade.submitLunchAdjustment(value.inicio, value.fin);
    if (saved) await this.finishDayAdjustment();
  }

  private async finishDayAdjustment(): Promise<void> {
    this.subview.set('none');
    this.actionSuccess.set(this.scheduleFacade.adjustmentSuccess());
    await this.attendanceFacade.refresh();
    this.employeeChanged.emit();
  }

  protected openProviderManagement(): void {
    const row = this.row();
    if (!row || !this.hasProviderScopeForSelectedRoles() || this.scopeActionsDisabled()) return;
    this.providerSelectedIds.set([...row.providerIds]);
    this.providerError.set('');
    this.clearActionFeedback();
    this.subview.set('gestionar-proveedores');
  }

  protected toggleProvider(providerId: number, selected: boolean): void {
    const current = new Set(this.providerSelectedIds());
    if (selected) current.add(providerId); else current.delete(providerId);
    this.providerSelectedIds.set([...current].sort((left, right) => left - right));
  }

  protected isProviderSelected(providerId: number): boolean {
    return this.providerSelectedIds().includes(providerId);
  }

  protected closeProviderManagement(): void {
    this.providerError.set('');
    this.subview.set('none');
  }

  protected async saveProviderManagement(): Promise<void> {
    const row = this.row();
    if (!row || !this.hasProviderScopeForSelectedRoles() || this.scopeActionsDisabled()) return;
    this.isSavingProviders.set(true);
    this.providerError.set('');
    this.clearActionFeedback();
    try {
      await firstValueFrom(this.equipos.asignarScopeProveedor(
        row.employee.idEmpleado,
        this.providerSelectedIds(),
        this.selectedProviderScopes()
      ));
      this.subview.set('none');
      this.actionSuccess.set(this.providerSelectedIds().length ? 'Proveedores actualizados.' : 'El empleado quedó sin proveedor.');
      this.employeeChanged.emit();
    } catch (error) {
      this.providerError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudieron actualizar los proveedores.'));
    } finally {
      this.isSavingProviders.set(false);
    }
  }

  protected async openEmpresaManagement(): Promise<void> {
    const row = this.row();
    if (!row || !this.hasEmpresaScopeForSelectedRoles() || this.scopeActionsDisabled()) return;
    this.empresaError.set('');
    this.isLoadingEmpresas.set(true);
    this.clearActionFeedback();
    this.subview.set('gestionar-empresas');
    try {
      const [allEmpresas, assigned] = await Promise.all([
        firstValueFrom(this.rrhh.listarEmpresasContratistas(true)),
        firstValueFrom(this.rrhh.listarAsignacionesEmpresaContratista(row.employee.idEmpleado))
      ]);
      this.empresaOptions.set(allEmpresas);
      const ids = assigned.map((e) => e.id);
      this.empresaSelectedIds.set(ids);
      this.empresaCurrentIds.set(ids);
    } catch (error) {
      this.empresaError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudieron cargar las empresas.'));
    } finally {
      this.isLoadingEmpresas.set(false);
    }
  }

  protected toggleEmpresa(empresaId: number, selected: boolean): void {
    const current = new Set(this.empresaSelectedIds());
    if (selected) current.add(empresaId); else current.delete(empresaId);
    this.empresaSelectedIds.set([...current].sort((a, b) => a - b));
  }

  protected isEmpresaSelected(empresaId: number): boolean {
    return this.empresaSelectedIds().includes(empresaId);
  }

  protected closeEmpresaManagement(): void {
    this.empresaError.set('');
    this.subview.set('none');
  }

  protected async saveEmpresaManagement(): Promise<void> {
    const row = this.row();
    if (!row || !this.hasEmpresaScopeForSelectedRoles() || this.scopeActionsDisabled()) return;
    this.isSavingEmpresas.set(true);
    this.empresaError.set('');
    this.clearActionFeedback();
    try {
      const selected = new Set(this.empresaSelectedIds());
      const current = new Set(this.empresaCurrentIds());
      const toAdd = [...selected].filter((id) => !current.has(id));
      const toRemove = [...current].filter((id) => !selected.has(id));
      if (toAdd.length) {
        await firstValueFrom(this.rrhh.asignarEmpresasContratistas(row.employee.idEmpleado, toAdd));
      }
      for (const id of toRemove) {
        await firstValueFrom(this.rrhh.desasignarEmpresaContratista(row.employee.idEmpleado, id));
      }
      this.subview.set('none');
      this.actionSuccess.set(selected.size ? 'Empresas contratistas actualizadas.' : 'El empleado quedó sin empresa contratista.');
      this.employeeChanged.emit();
    } catch (error) {
      this.empresaError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudieron actualizar las empresas contratistas.'));
    } finally {
      this.isSavingEmpresas.set(false);
    }
  }

  protected toggleSecondaryRole(role: string, selected: boolean): void {
    if (this.rolesEditingBlocked()) return;
    const current = new Set(this.secondaryRoles());
    if (selected) current.add(role); else current.delete(role);
    current.delete(this.rolePrincipal());
    this.secondaryRoles.set([...current].sort());
  }

  protected changePrincipal(role: string): void {
    if (this.rolesEditingBlocked()) return;
    this.rolePrincipal.set(role);
    this.secondaryRoles.update((roles) => roles.filter((item) => item !== role));
  }

  protected isSecondarySelected(role: string): boolean {
    return this.secondaryRoles().includes(role);
  }

  protected async saveRoles(): Promise<void> {
    const row = this.row();
    const principal = this.rolePrincipal();
    if (this.rolesEditingBlocked()) {
      this.roleError.set('No se pueden modificar los roles de un usuario inactivo. Recontrata al empleado para volver a activar su acceso.');
      return;
    }
    if (!row || !principal) {
      this.roleError.set('Selecciona un rol principal.');
      return;
    }
    this.isSavingRoles.set(true);
    this.roleError.set('');
    this.roleSuccess.set('');
    try {
      const updated = await firstValueFrom(
        this.accessService.updateRoles(row.employee.idEmpleado, principal, this.secondaryRoles())
      );
      this.rolesUpdated.emit(updated);
      this.persistedRolePrincipal.set(updated.rolPrincipal ?? '');
      this.persistedSecondaryRoles.set([...updated.rolesSecundarios].sort());
      this.employeeChanged.emit();
      this.roleSuccess.set('Roles actualizados. Las sesiones anteriores fueron cerradas.');
      await this.loadAudit(row.employee.idEmpleado);
    } catch (error) {
      this.roleError.set(formatApiErrorMessage(error as HttpErrorResponse, 'No se pudieron actualizar los roles. Revisa las reglas de equipos.'));
    } finally {
      this.isSavingRoles.set(false);
    }
  }

  protected scheduleSummary(): string {
    const schedule = this.schedule();
    const workingDays = schedule?.detalles?.filter((detail) => detail.laborable) ?? [];
    if (!workingDays.length) return 'Pendiente de asignación';
    const ranges = [...new Set(workingDays.map((detail) => `${detail.horaEntrada}–${detail.horaSalida}`))];
    return ranges.length === 1 ? ranges[0] : `${workingDays.length} días configurados`;
  }

  protected restDayLabel(schedule: HorarioResponse | null): string {
    const restDays = schedule?.detalles
      .filter((detail) => !detail.laborable)
      .map((detail) => this.label(detail.dia)) ?? [];
    return restDays.length ? restDays.join(' · ') : 'No definido';
  }

  private async loadEmployeeDetails(row: PersonalDirectoryRow): Promise<void> {
    this.isLoadingEmployee.set(true);
    try {
      // Por id de empleo: una persona puede tener varios empleos activos (reworks/62).
      this.employeeDetails.set(await firstValueFrom(this.rrhh.getEmpleado(row.employee.idEmpleado)));
    } catch {
      this.employeeDetails.set(null);
    } finally {
      this.isLoadingEmployee.set(false);
    }
  }

  private async loadContractors(): Promise<void> {
    try {
      this.contractorOptions.set(await firstValueFrom(this.rrhh.listarEmpresasContratistas()));
    } catch {
      this.contractorOptions.set([]);
    }
  }

  private async loadEmployment(employeeId: number): Promise<void> {
    this.isLoadingEmployment.set(true);
    const [contract, schedule] = await Promise.allSettled([
      firstValueFrom(this.rrhh.getContratoVigente(employeeId)),
      firstValueFrom(this.rrhh.getHorarioVigente(employeeId))
    ]);
    const vigente = contract.status === 'fulfilled' ? contract.value : null;
    const upcoming = vigente ? null : await this.findUpcomingContract(employeeId);
    this.contract.set(vigente);
    this.upcomingContract.set(upcoming);
    this.schedule.set(schedule.status === 'fulfilled' ? schedule.value : null);
    this.scheduleFacade.initialize(
      employeeId,
      vigente ?? upcoming,
      schedule.status === 'fulfilled' ? schedule.value : null
    );
    this.isLoadingEmployment.set(false);
  }

  private async findUpcomingContract(employeeId: number): Promise<ContratoResponse | null> {
    try {
      const page = await firstValueFrom(this.rrhh.listarContratos(employeeId));
      const today = this.today();
      return page.content
        .filter((item) => item.fechaInicio > today)
        .sort((left, right) => left.fechaInicio.localeCompare(right.fechaInicio))[0] ?? null;
    } catch {
      return null;
    }
  }

  private async loadContractHistory(employeeId: number): Promise<void> {
    this.contractHistoryStatus.set('loading');
    try {
      const page = await firstValueFrom(this.rrhh.listarContratos(employeeId));
      this.contractHistory.set(page.content);
      this.contractHistoryStatus.set('ready');
    } catch {
      this.contractHistory.set([]);
      this.contractHistoryStatus.set('error');
    }
  }

  private async loadAudit(employeeId: number): Promise<void> {
    try {
      const page = await firstValueFrom(this.accessService.getRoleAudit(employeeId));
      this.roleAudit.set(page.content);
    } catch {
      this.roleAudit.set([]);
    }
  }

  private clearActionFeedback(): void {
    this.actionError.set('');
    this.actionSuccess.set('');
  }

  protected today(): string {
    const now = new Date();
    const month = String(now.getMonth() + 1).padStart(2, '0');
    const day = String(now.getDate()).padStart(2, '0');
    return `${now.getFullYear()}-${month}-${day}`;
  }

  private toCalendarDate(value: string): Date | null {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return null;
    const [year, month, day] = value.split('-').map(Number);
    const date = new Date(year, month - 1, day);
    return date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day ? date : null;
  }

  private toIsoDate(value: Date | string | null): string {
    if (value instanceof Date && !Number.isNaN(value.getTime())) {
      const month = String(value.getMonth() + 1).padStart(2, '0');
      const day = String(value.getDate()).padStart(2, '0');
      return `${value.getFullYear()}-${month}-${day}`;
    }
    return typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value) ? value : '';
  }
}
