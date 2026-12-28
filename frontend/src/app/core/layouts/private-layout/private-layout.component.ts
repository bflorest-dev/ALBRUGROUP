import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  HostListener,
  ViewChild,
  computed,
  effect,
  inject,
  signal,
  untracked
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { debounceTime, filter, firstValueFrom, take } from 'rxjs';
import { AttendanceFacade } from '../../facades/attendance.facade';
import { AttendanceRealtimeService } from '../../services/attendance-realtime.service';
import { AuthSessionService } from '../../services/auth-session.service';
import { SessionService } from '../../services/session.service';
import { TopBannerComponent } from '../../../shared/components/top-banner/top-banner.component';
import { formatLabel } from '../../../shared/utils/display-label';
import { ATTENDANCE_STATUS_META, AttendanceActionId } from '../../../shared/models/schedule/estado-asistencia';
import { AsesorVentasWorkspaceStateService } from '../../services/asesor-ventas-workspace-state.service';
import { STORAGE_KEYS } from '../../constants/storage.constants';
import { ALWAYS_OPERATIONAL_ROLES } from '../../constants/operational-roles.constants';
import { ROLE_HOME_ROUTES } from '../../constants/role.constants';
import { GtrAgendadosAlertFacade } from '../../../features/gtr/facades/gtr-agendados-alert.facade';
import { EquiposNavService } from '../../services/equipos-nav.service';
import { CurrentUserProviderScopeService } from '../../services/current-user-provider-scope.service';
import { CurrentUserTeamScopeService } from '../../services/current-user-team-scope.service';
import { CurrentUserEmpresaScopeService } from '../../services/current-user-empresa-scope.service';
import { CurrentUserRecruitmentNegocioScopeService } from '../../services/current-user-recruitment-negocio-scope.service';
import { ProyeccionVentasService } from '../../services/proyeccion-ventas.service';
import { LeadRealtimeService } from '../../../features/preventa/services/lead-realtime.service';
import { ProyeccionBannerData } from '../../../shared/components/top-banner/top-banner.component';
import { LeadMeritoCorreccionDrawerComponent } from '../../../shared/components/lead-merito-correccion-drawer/lead-merito-correccion-drawer.component';
import { MyScheduleDrawerComponent } from '../../../shared/components/my-schedule-drawer/my-schedule-drawer.component';
import { AdminSidebarV2Component } from './admin-sidebar-v2.component';
import { SidebarDomainDefinition, SidebarItem, SidebarRoleModeOption, SidebarTeamOption } from './sidebar-item.model';
import { sidebarDomainsForRole } from './sidebar-v2.config';
import { shouldGuideAttendanceLogout } from './attendance-logout-guidance';
import { SidebarAttendancePickerComponent } from './sidebar-attendance-picker.component';

const ROLE_THEME_CLASS: Record<string, string> = {
  ADMINISTRADOR: 'theme-admin',
  RRHH: 'theme-rrhh',
  RECLUTADOR: 'theme-recruiter',
  SUPERVISOR_RECLUTAMIENTO: 'theme-recruiter',
  CAPACITADOR: 'theme-trainer',
  FREELANCE: 'theme-freelance',
  ASESOR_GTR: 'theme-gtr',
  SUPERVISOR_GTR: 'theme-gtr',
  ASESOR_VENTAS: 'theme-sales',
  OJT: 'theme-sales',
  SUPERVISOR_VENTAS: 'theme-sales',
  ASESOR_BACKOFFICE: 'theme-backoffice',
  SUPERVISOR_BACKOFFICE: 'theme-backoffice',
  ASESOR_POSTVENTA: 'theme-postventa',
  SUPERVISOR_POSTVENTA: 'theme-postventa',
  COMMUNITY: 'theme-community',
  MONITOR: 'theme-monitor'
};

const ROLE_MODE_ICON: Record<string, string> = {
  ADMINISTRADOR: 'ti ti-shield-lock',
  RRHH: 'ti ti-users-group',
  RECLUTADOR: 'ti ti-user-search',
  CAPACITADOR: 'ti ti-school',
  ASESOR_GTR: 'ti ti-headphones',
  SUPERVISOR_GTR: 'ti ti-headphones-filled',
  ASESOR_VENTAS: 'ti ti-shopping-cart',
  SUPERVISOR_VENTAS: 'ti ti-chart-dots',
  OJT: 'ti ti-user-star',
  ASESOR_BACKOFFICE: 'ti ti-briefcase',
  SUPERVISOR_BACKOFFICE: 'ti ti-briefcase-filled',
  ASESOR_POSTVENTA: 'ti ti-headset',
  SUPERVISOR_POSTVENTA: 'ti ti-chart-bar',
  COMMUNITY: 'ti ti-speakerphone',
  MONITOR: 'ti ti-device-desktop-analytics'
};

export function buildAdminPlatformsNavigation(teams: readonly SidebarTeamOption[]): SidebarItem[] {
  const equipos = teams.map((team) => ({
    key: `plataformas-equipo-${team.id}`,
    label: team.nombre,
    icon: 'pi pi-building',
    children: [
      {
        label: 'Plataforma',
        route: `/app/admin/plataformas/equipos/${team.id}/plataforma`,
        icon: 'pi pi-desktop',
        exact: true
      },
      {
        label: 'Agendados',
        route: `/app/admin/plataformas/equipos/${team.id}/agendados`,
        icon: 'pi pi-calendar',
        exact: true
      },
      {
        label: 'Historicos',
        route: `/app/admin/plataformas/equipos/${team.id}/historicos`,
        icon: 'pi pi-history',
        exact: true
      }
    ]
  }));

  return [
    {
      key: 'plataformas-equipos',
      label: 'Equipos',
      icon: 'pi pi-building',
      children: equipos
    },
    {
      key: 'plataformas-backoffice',
      label: 'Backoffice',
      icon: 'pi pi-briefcase',
      children: [
        { label: 'Gestión', route: '/app/backoffice/general', icon: 'pi pi-list-check', exact: true },
        { label: 'Plataforma', route: '/app/backoffice/plataforma', icon: 'pi pi-desktop', exact: true },
        { label: 'Programados', route: '/app/backoffice/programados', icon: 'pi pi-calendar-clock', exact: true },
        { label: 'Subsanables', route: '/app/backoffice/subsanables', icon: 'pi pi-wrench', exact: true },
        { label: 'Rechazados', route: '/app/backoffice/rechazados', icon: 'pi pi-exclamation-triangle', exact: true },
        { label: 'Instalados', route: '/app/backoffice/instalados', icon: 'pi pi-check-circle', exact: true }
      ]
    },
    {
      label: 'Postventa',
      route: '/app/admin/plataformas/postventa',
      icon: 'pi pi-briefcase',
      exact: true,
      startsGroup: true
    }
  ];
}

export function buildAdminRecruitmentNavigation(): SidebarItem[] {
  return [
    {
      domainId: 'recruitment',
      key: 'recruitment-supervision',
      label: 'Supervisión',
      route: '/app/reclutamiento/inicio',
      icon: 'pi pi-eye',
      exact: true
    },
    {
      domainId: 'recruitment',
      key: 'recruitment-recruiter',
      label: 'Reclutamiento',
      icon: 'pi pi-user-plus',
      children: [
        {
          label: 'Bandeja operativa',
          route: '/app/reclutador/bandeja-operativa',
          icon: 'pi pi-inbox',
          exact: true
        },
        {
          label: 'Agenda de capacitación',
          route: '/app/reclutador/agenda-capacitacion',
          icon: 'pi pi-calendar',
          exact: true
        }
      ]
    },
    {
      domainId: 'recruitment',
      key: 'recruitment-training',
      label: 'Capacitación',
      route: '/app/capacitador/agenda-capacitacion',
      icon: 'pi pi-calendar',
      exact: true
    }
  ];
}

@Component({
  selector: 'app-private-layout',
  imports: [
    RouterOutlet,
    TopBannerComponent,
    LeadMeritoCorreccionDrawerComponent,
    MyScheduleDrawerComponent,
    AdminSidebarV2Component,
    SidebarAttendancePickerComponent
  ],
  templateUrl: './private-layout.component.html',
  styleUrl: './private-layout.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PrivateLayoutComponent implements AfterViewInit {
  @ViewChild(RouterOutlet) private primaryOutlet?: RouterOutlet;
  @ViewChild('mobileAttendancePicker') private mobileAttendancePicker?: SidebarAttendancePickerComponent;
  @ViewChild(AdminSidebarV2Component) private sidebarV2?: AdminSidebarV2Component;
  @ViewChild(LeadMeritoCorreccionDrawerComponent) private meritoDrawer?: LeadMeritoCorreccionDrawerComponent;
  @ViewChild(MyScheduleDrawerComponent) private myScheduleDrawer?: MyScheduleDrawerComponent;
  protected readonly attendanceFacade = inject(AttendanceFacade);
  private readonly authSessionService = inject(AuthSessionService);
  private readonly attendanceRealtimeService = inject(AttendanceRealtimeService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly asesorVentasState = inject(AsesorVentasWorkspaceStateService);
  private readonly sessionService = inject(SessionService);
  private readonly gtrAgendadosAlertFacade = inject(GtrAgendadosAlertFacade);
  private readonly equiposNav = inject(EquiposNavService);
  private readonly teamScope = inject(CurrentUserTeamScopeService);
  private readonly providerScope = inject(CurrentUserProviderScopeService);
  private readonly empresaScope = inject(CurrentUserEmpresaScopeService);
  private readonly recruitmentNegocioScope = inject(CurrentUserRecruitmentNegocioScopeService);
  private readonly proyeccionService = inject(ProyeccionVentasService);
  private readonly leadRealtime = inject(LeadRealtimeService);
  private readonly router = inject(Router);
  // Selector de proveedor (BACKOFFICE / POSTVENTA con más de un proveedor asignado).
  protected readonly proveedoresUsuario = this.providerScope.proveedores;
  protected readonly proveedorActivoId = this.providerScope.activeId;
  protected readonly mostrarSelectorProveedor = this.providerScope.mostrarSelector;
  protected readonly equiposUsuario = this.teamScope.equipos;
  protected readonly equipoActivoId = this.teamScope.activeId;
  protected readonly mostrarSelectorEquipo = this.teamScope.mostrarSelector;
  protected readonly empresasUsuario = this.empresaScope.empresas;
  protected readonly empresaActivaId = this.empresaScope.activeId;
  protected readonly mostrarSelectorEmpresa = this.empresaScope.mostrarSelector;
  protected readonly negociosUsuario = this.recruitmentNegocioScope.negocios;
  protected readonly negocioActivo = this.recruitmentNegocioScope.active;
  protected readonly mostrarSelectorNegocio = this.recruitmentNegocioScope.mostrarSelector;
  protected readonly mobileMenuOpen = signal(false);
  private readonly currentUrl = signal(this.router.url);
  protected readonly adminDeleteLeadsVisible = signal(this.readAdminDeleteLeadsVisible());
  protected readonly attendanceErrorMessage = signal('');
  protected readonly logoutGuidanceActive = signal(false);
  protected readonly isMobileViewport = signal(window.innerWidth <= 900);
  private attendanceInitialized = false;
  // Ultimo tick de salida ya procesado: al marcar OFFLINE (REGISTRAR_SALIDA) cerramos la sesion, y
  // este contador evita re-disparar el logout en un layout recreado tras un re-login.
  private handledSalidaTick = this.attendanceFacade.salidaSuccessTick();
  protected readonly session = this.sessionService.session;
  protected readonly activeRole = this.sessionService.activeRole;
  protected readonly isAdmin = computed(() => this.activeRole() === 'ADMINISTRADOR');
  protected readonly sidebarDomainDefinitions = computed<SidebarDomainDefinition[]>(() =>
    sidebarDomainsForRole(this.activeRole())
  );
  protected readonly canCorrectMerito = computed(() => {
    const activeRole = this.activeRole();
    return activeRole === 'ADMINISTRADOR' || activeRole === 'SUPERVISOR_VENTAS';
  });
  protected readonly isAlwaysOnlineRole = computed(() => {
    const activeRole = this.activeRole();
    return Boolean(activeRole && ALWAYS_OPERATIONAL_ROLES.has(activeRole));
  });
  protected readonly attendanceStatusLabel = computed(() => {
    if (this.isAlwaysOnlineRole()) return 'ONLINE';
    // Sin confirmacion del backend mostramos un estado neutro "Verificando", nunca un OFFLINE por
    // defecto (que ademas dispararia el vaciado de la bandeja). Solo pintamos el estado real una vez
    // confirmado.
    if (!this.attendanceFacade.statusConfirmed()) return 'Verificando';
    if (this.activeRole() === 'COMMUNITY') {
      return ATTENDANCE_STATUS_META[this.attendanceFacade.rawStatus()].label;
    }
    return this.attendanceFacade.currentStatusMeta().label;
  });
  protected readonly attendanceStatusColor = computed(() => {
    if (this.isAlwaysOnlineRole()) return '#37c676';
    // Gris neutro mientras no haya confirmacion (coherente con "Verificando").
    if (!this.attendanceFacade.statusConfirmed()) return '#8f96ad';
    if (this.activeRole() === 'COMMUNITY') {
      return ATTENDANCE_STATUS_META[this.attendanceFacade.rawStatus()].color;
    }
    return this.attendanceFacade.currentStatusMeta().color;
  });
  protected readonly attendanceActions = computed(() =>
    this.isAlwaysOnlineRole() ? [] : this.attendanceFacade.availableActions()
  );
  protected readonly isAttendanceLoading = computed(() => {
    if (this.isAlwaysOnlineRole()) return false;
    return this.attendanceFacade.isLoading() || this.attendanceFacade.isInitializing();
  });
  protected readonly isAttendancePickerDisabled = computed(() => this.isAlwaysOnlineRole());
  protected readonly attendanceHint = computed(() =>
    this.isAlwaysOnlineRole() ? '' : this.attendanceFacade.scheduleHint()
  );
  protected readonly attendanceTramos = computed(() =>
    this.isAlwaysOnlineRole() ? [] : this.attendanceFacade.tramosVm()
  );
  protected readonly attendanceTimerText = computed(() =>
    this.isAlwaysOnlineRole() ? null : this.attendanceFacade.timerText()
  );
  protected readonly attendanceTimerOver = computed(() =>
    this.isAlwaysOnlineRole() ? false : this.attendanceFacade.timerOver()
  );
  protected readonly attendanceLunchWait = computed(() =>
    this.isAlwaysOnlineRole() ? false : this.attendanceFacade.lunchWait()
  );
  protected readonly attendanceLunchDuration = computed(() =>
    this.isAlwaysOnlineRole() ? null : this.attendanceFacade.lunchDurationMinutes()
  );
  protected readonly shouldGuideLogout = computed(() =>
    shouldGuideAttendanceLogout({
      alwaysOnlineRole: this.isAlwaysOnlineRole(),
      statusConfirmed: this.attendanceFacade.statusConfirmed(),
      status: this.attendanceFacade.rawStatus(),
      shiftEnded: this.attendanceFacade.isPastSalida()
    })
  );
  protected readonly themeClass = computed(() => {
    const activeRole = this.activeRole();
    return activeRole ? ROLE_THEME_CLASS[activeRole] ?? 'theme-monitor' : 'theme-monitor';
  });
  protected readonly primaryRoleLabel = computed(() => {
    const activeRole = this.activeRole();
    return activeRole ? formatLabel(activeRole) : 'Sin rol asignado';
  });
  protected readonly proyeccionData = signal<ProyeccionBannerData | null>(null);
  protected readonly roleModes = computed<SidebarRoleModeOption[]>(() => {
    const session = this.session();
    const roles = [...new Set(session?.roles ?? [])];
    if (roles.length < 2) return [];
    const principal = session?.primaryRole;
    return roles
      .sort((left, right) => {
        if (left === principal) return -1;
        if (right === principal) return 1;
        return formatLabel(left).localeCompare(formatLabel(right), 'es');
      })
      .map((role) => ({
        role,
        label: formatLabel(role),
        description: role === principal ? 'Rol principal' : 'Rol secundario',
        icon: ROLE_MODE_ICON[role] ?? 'ti ti-switch-horizontal'
      }));
  });
  protected readonly userDisplayName = computed(() => {
    const session = this.session();
    return session?.nombreCompleto || session?.username || 'Usuario';
  });
  protected readonly menuItems = computed<SidebarItem[]>(() => {
    const session = this.session();
    const activeRole = this.activeRole();

    if (!session) {
      return [];
    }

    if (activeRole === 'ADMINISTRADOR') {
      const dashboardChildren: SidebarItem[] = [
        { label: 'Preventa', route: '/app/admin/dashboard/preventa', icon: 'pi pi-users', exact: true },
        { label: 'Venta', route: '/app/admin/dashboard/venta', icon: 'pi pi-shopping-cart', exact: true },
        { label: 'Postventa', route: '/app/admin/dashboard/postventa', icon: 'pi pi-briefcase', exact: true },
        { label: 'Cobranza', route: '/app/admin/dashboard/cobranza', icon: 'pi pi-wallet', exact: true },
        { label: 'Funnel', route: '/app/admin/dashboard/funnel', icon: 'pi pi-filter', exact: true },
        { label: 'Proyeccion De Ventas', route: '/app/admin/dashboard/financiero', icon: 'pi pi-chart-line', exact: true },
        { label: 'Comisión Semanal', route: '/app/admin/revision-semanal', icon: 'pi pi-calendar-clock', exact: true },
        { label: 'Comisión Mensual', route: '/app/admin/dashboard/comisiones', icon: 'pi pi-dollar', exact: true }
      ];

      const plataformasChildren = buildAdminPlatformsNavigation(this.equiposNav.activeTeams());

      const items: SidebarItem[] = [
        { domainId: 'overview', label: 'Dashboard', icon: 'pi pi-chart-pie', children: dashboardChildren },
        { domainId: 'overview', label: 'Bitácora', route: '/app/admin/bitacora', icon: 'pi pi-book', exact: true },
        { domainId: 'operation', key: 'Plataformas', label: 'Plataformas', icon: 'pi pi-th-large', children: plataformasChildren },
        { domainId: 'people', label: 'Personal', route: '/app/personal', icon: 'pi pi-users', exact: true },
        { domainId: 'people', label: 'Asistencia', route: '/app/admin/asistencia', icon: 'pi pi-clock', exact: true },
        { domainId: 'people', label: 'Planillas', route: '/app/admin/planillas', icon: 'pi pi-receipt', exact: true },
        { domainId: 'people', label: 'Empleabilidad', route: '/app/admin/empleabilidad', icon: 'pi pi-briefcase' },
        ...buildAdminRecruitmentNavigation(),
        { domainId: 'system', label: 'Tipificaciones', route: '/app/admin/tipificaciones', icon: 'pi pi-sitemap', exact: true },
        { domainId: 'system', label: 'Equipos', route: '/app/admin/equipos', icon: 'pi pi-th-large', exact: true },
        { domainId: 'system', label: 'Campañas por equipo', route: '/app/admin/campanas-por-equipo', icon: 'pi pi-share-alt', exact: true },
        { domainId: 'system', label: 'Proveedores', route: '/app/admin/proveedores', icon: 'pi pi-building', exact: true },
        { domainId: 'operation', label: 'Mantenimiento', route: '/app/admin/mantenimiento', icon: 'pi pi-database', exact: true },
        { domainId: 'overview', label: 'Leads del día', route: '/app/admin/leads-del-dia', icon: 'pi pi-user-plus', exact: true },
        { domainId: 'operation', label: 'CorrecciÃ³n de campaÃ±a', route: '/app/admin/correccion-campana', icon: 'pi pi-sync', exact: true },
        {
          domainId: 'overview',
          key: 'Finanzas',
          label: 'Finanzas',
          icon: 'pi pi-wallet',
          children: [
            { label: 'Gastos Generales', route: '/app/admin/finanzas/gastos-generales', icon: 'pi pi-receipt', exact: true },
            { label: 'Gastos Por Campaña', route: '/app/admin/finanzas', icon: 'pi pi-chart-bar', exact: true }
          ]
        },
        { domainId: 'operation', label: 'Operaciones', route: '/app/admin/operaciones', icon: 'pi pi-wrench', exact: true },
        { domainId: 'operation', label: 'Explorador de Leads', route: '/app/admin/explorador-leads', icon: 'pi pi-table', exact: true }
      ];

      if (this.adminDeleteLeadsVisible()) {
        items.push({ domainId: 'system', label: 'Eliminar Leads', route: '/app/admin/eliminar-leads', icon: 'pi pi-trash', exact: true });
      }

      this.sortAdminMenu(items);
      return items;
    }

    if (activeRole === 'RRHH') {
      return [
        { label: 'Asistencia', route: '/app/rrhh/asistencia', icon: 'pi pi-clock', exact: true },
        { label: 'Personal', route: '/app/personal', icon: 'pi pi-users', exact: true },
        { domainId: 'people', label: 'Reclutamiento', route: '/app/rrhh/reclutamiento', icon: 'pi pi-user-plus', exact: true }
      ];
    }

    if (activeRole === 'RECLUTADOR') {
      return [
        { label: 'Bandeja operativa', route: '/app/reclutador/bandeja-operativa', icon: 'pi pi-inbox', exact: true },
        { label: 'Agenda capacitación', route: '/app/reclutador/agenda-capacitacion', icon: 'pi pi-calendar', exact: true }
      ];
    }

    if (activeRole === 'CAPACITADOR') {
      return [
        { label: 'Agenda capacitación', route: '/app/capacitador/agenda-capacitacion', icon: 'pi pi-calendar', exact: true }
      ];
    }

    if (activeRole === 'SUPERVISOR_RECLUTAMIENTO') {
      return [
        {
          domainId: 'recruitment',
          label: 'Inicio',
          route: '/app/reclutamiento/inicio',
          icon: 'pi pi-home',
          exact: true
        }
      ];
    }

    if (activeRole === 'COMMUNITY') {
      return [
        {
          domainId: 'workspace',
          label: 'Mantenimiento',
          route: '/app/community/mantenimiento',
          icon: 'pi pi-database',
          exact: true
        },
        {
          domainId: 'workspace',
          label: 'Leads del día',
          route: '/app/community/leads-del-dia',
          icon: 'pi pi-user-plus',
          exact: true
        },
        {
          domainId: 'workspace',
          label: 'Corrección de campaña',
          route: '/app/community/correccion-campana',
          icon: 'pi pi-sync',
          exact: true
        },
        { domainId: 'insights', label: 'Finanzas', route: '/app/community/finanzas', icon: 'pi pi-wallet', exact: true },
        { domainId: 'insights', label: 'Métricas', route: '/app/community/metricas', icon: 'pi pi-chart-line', exact: true },
        { domainId: 'insights', label: 'Dashboard', route: '/app/community/dashboard', icon: 'pi pi-chart-pie', exact: true }
      ];
    }

    if (activeRole === 'FREELANCE') {
      return [
        {
          domainId: 'workspace',
          label: 'Seguimiento',
          route: '/app/freelance',
          icon: 'pi pi-chart-line',
          exact: true
        }
      ];
    }

    if (activeRole === 'ASESOR_VENTAS' || activeRole === 'OJT') {
      // Sección 1 (Gestión comercial): solo la plataforma de gestión.
      // Sección 2 (Rendimiento): Comisión (solo ASESOR_VENTAS; OJT no comisiona) y Ventas.
      // El horario/asistencia del empleado se trabaja como funcionalidad común a todos los roles.
      return [
        {
          domainId: 'workspace',
          label: 'Plataforma',
          route: '/app/asesor-ventas/plataforma',
          icon: 'pi pi-desktop',
          exact: true
        },
        ...(activeRole === 'ASESOR_VENTAS'
          ? [{
              domainId: 'insights',
              label: 'Comisión',
              route: '/app/asesor-ventas/comision',
              icon: 'pi pi-wallet',
              exact: true
            }]
          : []),
        {
          domainId: 'insights',
          label: 'Ventas',
          route: '/app/asesor-ventas/ventas',
          icon: 'pi pi-chart-line',
          exact: true
        }
      ];
    }

    if (activeRole === 'SUPERVISOR_VENTAS') {
      return [
        {
          domainId: 'workspace',
          label: 'Monitoreo',
          route: '/app/supervisor-ventas/monitoreo',
          icon: 'pi pi-chart-line',
          exact: true
        },
        {
          domainId: 'workspace',
          label: 'Gestión',
          route: '/app/supervisor-ventas/gestion',
          icon: 'pi pi-desktop',
          exact: true
        },
        {
          domainId: 'workspace',
          label: 'Mantenimiento',
          route: '/app/community/mantenimiento',
          icon: 'pi pi-database',
          exact: true
        },
        { domainId: 'insights', label: 'Dashboard', route: '/app/supervisor-ventas/dashboard', icon: 'pi pi-chart-pie', exact: true },
        { domainId: 'insights', label: 'Comisión Semanal', route: '/app/supervisor-ventas/revision-semanal', icon: 'pi pi-calendar-clock', exact: true }
      ];
    }

    if (activeRole === 'SUPERVISOR_GTR') {
      return [
        { domainId: 'workspace', label: 'Operativo', route: '/app/gtr/operativo', icon: 'pi pi-inbox', exact: true },
        { domainId: 'workspace', label: 'Historicos', route: '/app/gtr/historicos', icon: 'pi pi-history', exact: true },
        { domainId: 'workspace', label: 'Campañas', route: '/app/gtr/campanas', icon: 'pi pi-share-alt', exact: true },
        { domainId: 'insights', label: 'Leads del día', route: '/app/gtr/leads-del-dia', icon: 'pi pi-user-plus', exact: true },
        { domainId: 'insights', label: 'Dashboard', route: '/app/gtr/dashboard', icon: 'pi pi-chart-pie', exact: true }
      ];
    }

    if (activeRole === 'ASESOR_GTR') {
      return [
        { domainId: 'workspace', label: 'Plataforma', route: '/app/gtr/plataforma', icon: 'pi pi-desktop', exact: true },
        {
          domainId: 'workspace',
          label: 'Agendados',
          route: '/app/gtr/agendados',
          icon: 'pi pi-calendar',
          badge: this.gtrAgendadosAlertFacade.totalProgramadosHoy(),
          alertActive: this.gtrAgendadosAlertFacade.hasCurrentHourWarning(),
          alertLabel: this.gtrAgendadosAlertFacade.accessibleLabel(),
          exact: true
        },
        { domainId: 'workspace', label: 'Historicos', route: '/app/gtr/historicos', icon: 'pi pi-history', exact: true },
        { domainId: 'insights', label: 'Leads del día', route: '/app/gtr/leads-del-dia', icon: 'pi pi-user-plus', exact: true },
        { domainId: 'insights', label: 'Dashboard', route: '/app/gtr/dashboard', icon: 'pi pi-chart-pie', exact: true }
      ];
    }

    if (
      activeRole === 'ASESOR_BACKOFFICE'
      || activeRole === 'SUPERVISOR_BACKOFFICE'
      || activeRole === 'MONITOR'
    ) {
      return [
        { domainId: 'workspace', label: 'Gestión', route: '/app/backoffice/general', icon: 'pi pi-list-check', exact: true },
        { domainId: 'workspace', label: 'Plataforma', route: '/app/backoffice/plataforma', icon: 'pi pi-desktop', exact: true },
        { domainId: 'workspace', label: 'Programados', route: '/app/backoffice/programados', icon: 'pi pi-calendar-clock', exact: true },
        { domainId: 'workspace', label: 'Subsanables', route: '/app/backoffice/subsanables', icon: 'pi pi-wrench', exact: true },
        { domainId: 'workspace', label: 'Rechazados', route: '/app/backoffice/rechazados', icon: 'pi pi-exclamation-triangle', exact: true },
        { domainId: 'workspace', label: 'Instalados', route: '/app/backoffice/instalados', icon: 'pi pi-check-circle', exact: true },
        { domainId: 'insights', label: 'Dashboard', route: '/app/backoffice/dashboard', icon: 'pi pi-chart-pie', exact: true }
      ];
    }

    if (activeRole === 'ASESOR_POSTVENTA' || activeRole === 'SUPERVISOR_POSTVENTA') {
      return [
        {
          domainId: 'workspace',
          label: 'Postventa',
          route: '/app/postventa',
          icon: 'pi pi-briefcase',
          exact: true
        },
        { domainId: 'insights', label: 'Dashboard', route: '/app/postventa/dashboard', icon: 'pi pi-chart-pie', exact: true }
      ];
    }

    return [{ label: 'Inicio', route: session.homeRoute, icon: 'pi pi-home', exact: true }];
  });

  private sortAdminMenu(items: SidebarItem[]): void {
    for (const item of items) {
      if (item.route === '/app/admin/leads-del-dia') {
        item.label = 'Leads del Dia';
      }
      if (item.route === '/app/admin/correccion-campana') {
        item.label = 'Correccion de Campana';
      }
    }
    const order = new Map<string, number>([
      ['Dashboard', 1],
      ['/app/admin/bitacora', 1.5],
      ['Finanzas', 2],
      ['/app/admin/leads-del-dia', 3],
      ['Plataformas', 3.5],
      ['/app/personal', 4],
      ['/app/admin/asistencia', 4.5],
      ['/app/admin/planillas', 4.75],
      ['recruitment-supervision', 5],
      ['recruitment-recruiter', 5.1],
      ['recruitment-training', 5.2],
      ['/app/admin/correccion-campana', 6],
      ['/app/admin/mantenimiento', 8],
      ['/app/admin/tipificaciones', 9],
      ['/app/admin/equipos', 10],
      ['/app/admin/campanas-por-equipo', 10.25],
      ['/app/admin/proveedores', 10.5],
      ['/app/admin/operaciones', 11],
      ['/app/admin/empleabilidad', 13]
    ]);
    items.sort((left, right) => {
      const leftKey = this.itemKey(left);
      const rightKey = this.itemKey(right);
      return (order.get(leftKey) ?? 99) - (order.get(rightKey) ?? 99);
    });
  }

  private itemKey(item: SidebarItem): string {
    return item.key ?? item.route ?? item.label;
  }

  constructor() {
    this.router.events
      .pipe(
        filter((event): event is NavigationEnd => event instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe((event) => this.currentUrl.set(event.urlAfterRedirects));

    effect(() => {
      if (this.activeRole() === 'ADMINISTRADOR') {
        this.equiposNav.ensureLoaded();
      }
    });

    effect(() => {
      const role = this.activeRole();
      if (!role) {
        this.teamScope.clear();
        return;
      }
      untracked(() => void this.teamScope.load().catch(() => undefined));
    });

    effect(() => {
      const role = this.activeRole();
      const confirmed = this.attendanceFacade.statusConfirmed();
      const status = this.attendanceFacade.rawStatus();
      const isVenta = role === 'ASESOR_VENTAS' || role === 'SUPERVISOR_VENTAS';
      if (!isVenta || !confirmed || status === 'OFFLINE') {
        untracked(() => this.proyeccionData.set(null));
        return;
      }
      untracked(() => this.fetchProyeccion(role!));
    });

    const empleadoId = this.session()?.empleadoId;
    if (empleadoId) {
      this.leadRealtime.watchTopic(`/topic/leads/asesor/${empleadoId}`).pipe(
        filter(e => e.tipo === 'TIPIFICACION'),
        debounceTime(5000),
        takeUntilDestroyed(this.destroyRef)
      ).subscribe(() => {
        const role = this.activeRole();
        if (role === 'ASESOR_VENTAS') {
          this.fetchProyeccion(role);
        }
      });
    }
    this.leadRealtime.watchTopic('/topic/leads/etapa/VENTA').pipe(
      filter(e => e.tipo === 'TIPIFICACION'),
      debounceTime(10000),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(() => {
      if (this.activeRole() === 'SUPERVISOR_VENTAS') {
        this.fetchProyeccion('SUPERVISOR_VENTAS');
      }
    });

    // Marcar OFFLINE = terminar la jornada para roles operativos de bandeja. Si la salida respondio a
    // una intencion de logout guiada, completamos esa intencion en cualquier rol. COMMUNITY conserva
    // acceso cuando marco salida por iniciativa propia.
    effect(() => {
      const tick = this.attendanceFacade.salidaSuccessTick();
      if (tick === this.handledSalidaTick) {
        return;
      }
      this.handledSalidaTick = tick;
      if (this.logoutGuidanceActive()) {
        untracked(() => void this.performLogout());
        return;
      }
      if (this.activeRole() === 'COMMUNITY') {
        return;
      }
      untracked(() => void this.performLogout());
    });

    // Contrato "bandeja vacia" (fase schedule): el frontend reporta el vaciado. Si el asesor entro a
    // ALMUERZO y su bandeja quedo vacia, avisamos para que arranque el contador real. El emisor pasara
    // a lead-service (WebSocket) en una fase posterior sin tocar schedule (mismo contrato).
    effect(() => {
      const count = this.asesorVentasState.assignedLeadCount();
      const waiting = this.attendanceFacade.lunchWait();
      this.attendanceFacade.setAssignedLeadCount(count);
      if (waiting && count === 0) {
        untracked(() => this.attendanceFacade.reportBandejaVaciaSiCorresponde());
      }
    });

    effect(() => {
      const session = this.session();

      const activeRole = this.activeRole();
      if (activeRole === 'ASESOR_GTR') {
        this.gtrAgendadosAlertFacade.start();
      } else {
        this.gtrAgendadosAlertFacade.stop();
      }

      if (
        !session ||
        Boolean(activeRole && ALWAYS_OPERATIONAL_ROLES.has(activeRole)) ||
        this.attendanceInitialized
      ) {
        return;
      }

      this.attendanceInitialized = true;
      this.attendanceFacade.initialize();
      if (session.empleadoId) {
        this.attendanceRealtimeService
          .watchBajaEmpleado(session.empleadoId)
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe({ next: () => void this.authSessionService.logout() });

        this.attendanceRealtimeService
          .watchTopic(`/topic/asistencia/empleado/${session.empleadoId}`)
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe({
            next: (event) => {
              if (event.fecha !== this.getToday()) {
                return;
              }
              // EXCEPCION_HORARIO_AFECTADA: le corrigieron el horario. ASISTENCIA_ESTADO_CAMBIADO: un rol
              // externo cambio su estado (p. ej. lo pusieron en CAPACITACION) -> refrescar el badge en vivo.
              if (
                event.tipo === 'EXCEPCION_HORARIO_AFECTADA' ||
                event.tipo === 'ASISTENCIA_ESTADO_CAMBIADO'
              ) {
                this.attendanceFacade.reload();
              }
            }
          });
      }
    });

  }

  ngAfterViewInit(): void {
    void this.providerScope.load().catch(() => undefined);
    void this.empresaScope.load().catch(() => undefined);
  }

  protected seleccionarProveedor(idProveedor: number): void {
    this.providerScope.setActive(idProveedor);
  }

  protected seleccionarEquipo(idEquipo: number): void {
    this.teamScope.setActive(idEquipo);
  }

  protected seleccionarEmpresa(idEmpresa: number): void {
    this.empresaScope.setActive(idEmpresa);
  }

  protected seleccionarNegocio(negocio: string): void {
    if (negocio === 'WIN' || negocio === 'CLARO') {
      this.recruitmentNegocioScope.setActive(negocio);
    }
  }

  protected async seleccionarModoTrabajo(role: string): Promise<void> {
    if (!this.sessionService.hasRole(role) || role === this.activeRole()) {
      return;
    }
    try {
      await firstValueFrom(this.authSessionService.switchActiveRole(role));
      this.providerScope.resetForOperationalScopeChange();
      this.teamScope.resetForOperationalScopeChange();
      this.empresaScope.resetForOperationalScopeChange();
      const route = ROLE_HOME_ROUTES[role] ?? this.sessionService.getHomeRoute();
      await this.providerScope.load();
      await this.teamScope.load();
      await this.empresaScope.load();
      void this.router.navigate([route]);
    } catch {
      // La sesión conserva el rol anterior cuando el backend rechaza el cambio.
    }
  }

  @HostListener('window:resize')
  protected onWindowResize(): void {
    this.isMobileViewport.set(window.innerWidth <= 900);
  }

  @HostListener('document:keydown.escape')
  protected onEscape(): void {
    this.cancelLogoutGuidance();
  }

  private fetchProyeccion(role: string): void {
    const obs = role === 'SUPERVISOR_VENTAS'
      ? this.proyeccionService.obtenerProyeccionEquipo()
      : this.proyeccionService.obtenerProyeccionAsesor();
    obs.pipe(take(1)).subscribe({
      next: (r) => this.proyeccionData.set(r),
      error: () => this.proyeccionData.set(null)
    });
  }

  private getToday(): string {
    const now = new Date();
    const month = `${now.getMonth() + 1}`.padStart(2, '0');
    const day = `${now.getDate()}`.padStart(2, '0');
    return `${now.getFullYear()}-${month}-${day}`;
  }

  protected submitAttendanceAction(actionId: AttendanceActionId): void {
    this.attendanceErrorMessage.set('');
    if (
      actionId === 'REGISTRAR_SALIDA' &&
      (this.activeRole() === 'ASESOR_VENTAS' || this.activeRole() === 'OJT') &&
      this.asesorVentasState.assignedLeadCount() > 0
    ) {
      this.attendanceErrorMessage.set('No puedes marcar OFFLINE mientras tengas Leads en tu bandeja.');
      return;
    }

    this.attendanceFacade.submitAction(actionId);
  }

  protected attendancePickerErrorMessage(): string {
    if (this.isAlwaysOnlineRole()) {
      return '';
    }

    const blockedExitMessage = this.attendanceErrorMessage();
    if (blockedExitMessage && this.asesorVentasState.assignedLeadCount() > 0) {
      return blockedExitMessage;
    }

    return this.attendanceFacade.errorMessage();
  }

  protected toggleAdminDeleteLeadsVisible(): void {
    this.adminDeleteLeadsVisible.update((value) => {
      const nextValue = !value;
      localStorage.setItem(STORAGE_KEYS.adminDeleteLeadsVisible, String(nextValue));
      return nextValue;
    });
  }

  protected openMySchedule(): void {
    this.mobileMenuOpen.set(false);
    this.myScheduleDrawer?.open();
  }

  protected openMeritoCorrection(): void {
    this.mobileMenuOpen.set(false);
    this.meritoDrawer?.open();
  }

  protected toggleMobileMenu(): void {
    const shouldOpen = !this.mobileMenuOpen();
    this.mobileMenuOpen.set(shouldOpen);
    if (shouldOpen) {
      queueMicrotask(() => this.sidebarV2?.openNavigation());
    } else {
      this.sidebarV2?.closeNavigation();
    }
  }

  protected closeMobileMenu(): void {
    this.mobileMenuOpen.set(false);
    this.sidebarV2?.closeNavigation();
  }

  protected async logout(): Promise<void> {
    this.mobileMenuOpen.set(false);

    if (this.shouldGuideLogout()) {
      this.logoutGuidanceActive.set(true);
      queueMicrotask(() => {
        if (this.isMobileViewport()) {
          this.mobileAttendancePicker?.open(true);
        } else {
          this.sidebarV2?.openAttendance();
        }
      });
      return;
    }

    await this.performLogout();
  }

  protected cancelLogoutGuidance(): void {
    if (this.isAttendanceLoading()) {
      return;
    }
    this.logoutGuidanceActive.set(false);
    this.mobileAttendancePicker?.close();
    this.sidebarV2?.dismissAttendance();
  }

  private async performLogout(): Promise<void> {
    if (!(await this.canDeactivateCurrentRoute())) {
      return;
    }

    this.logoutGuidanceActive.set(false);
    this.providerScope.clear();
    this.empresaScope.clear();
    this.recruitmentNegocioScope.clear();
    await this.authSessionService.logout();
  }

  private async canDeactivateCurrentRoute(): Promise<boolean> {
    const component = this.primaryOutlet?.component as {
      canDeactivate?: () => boolean | Promise<boolean>;
    } | null;
    if (!component || typeof component.canDeactivate !== 'function') {
      return true;
    }

    try {
      return (await component.canDeactivate()) !== false;
    } catch {
      return false;
    }
  }

  private readAdminDeleteLeadsVisible(): boolean {
    return localStorage.getItem(STORAGE_KEYS.adminDeleteLeadsVisible) === 'true';
  }

}
