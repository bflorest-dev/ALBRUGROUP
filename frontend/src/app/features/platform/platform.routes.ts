import { Routes } from '@angular/router';
import { roleGuard } from '../../core/guards/role.guard';
import { AdminDashboardPageComponent } from '../admin/pages/admin-dashboard-page/admin-dashboard-page.component';
import { AdminDeleteLeadsPageComponent } from '../admin/pages/admin-delete-leads-page/admin-delete-leads-page.component';
import { AdminEmployabilityPageComponent } from '../admin/pages/admin-employability-page/admin-employability-page.component';
import { AdminEquiposPageComponent } from '../admin/pages/admin-equipos-page/admin-equipos-page.component';
import { AdminProveedoresPageComponent } from '../admin/pages/admin-proveedores-page/admin-proveedores-page.component';
import { AdminFinancePageComponent } from '../admin/pages/admin-finance-page/admin-finance-page.component';
import { AdminBillingPageComponent } from '../admin/pages/admin-billing-page/admin-billing-page.component';
import { AdminDashboardPlaceholderPageComponent } from '../admin/pages/admin-dashboard-placeholder-page/admin-dashboard-placeholder-page.component';
import { AdminGastosGeneralesPageComponent } from '../admin/pages/admin-gastos-generales-page/admin-gastos-generales-page.component';
import { AdminMaintenancePageComponent } from '../admin/pages/admin-maintenance-page/admin-maintenance-page.component';
import { AdminMetricsPageComponent } from '../admin/pages/admin-metrics-page/admin-metrics-page.component';
import { RevisionSemanalPageComponent } from '../admin/pages/revision-semanal-page/revision-semanal-page.component';
import { AdminDashboardPostventaPageComponent } from '../admin/pages/admin-dashboard-postventa-page/admin-dashboard-postventa-page.component';
import { DashboardCobranzaStageComponent } from '../admin/components/dashboard-cobranza-stage/dashboard-cobranza-stage.component';
import { DashboardFinancieroStageComponent } from '../admin/components/dashboard-financiero-stage/dashboard-financiero-stage.component';
import { DashboardPostventaStageComponent } from '../admin/components/dashboard-postventa-stage/dashboard-postventa-stage.component';
import { DashboardPreventaStageComponent } from '../admin/components/dashboard-preventa-stage/dashboard-preventa-stage.component';
import { DashboardFunnelStageComponent } from '../admin/components/dashboard-funnel-stage/dashboard-funnel-stage.component';
import { DashboardVentaStageComponent } from '../admin/components/dashboard-venta-stage/dashboard-venta-stage.component';
import { ComisionVentaStageComponent } from '../admin/components/comision-venta-stage/comision-venta-stage.component';
import { AdminBaseLeadsPageComponent } from '../admin/pages/admin-base-leads-page/admin-base-leads-page.component';
import { AdminExploradorLeadsPageComponent } from '../admin/pages/admin-explorador-leads-page/admin-explorador-leads-page.component';
import { AdminBuscadorUniversalPageComponent } from '../admin/pages/admin-buscador-universal-page/admin-buscador-universal-page.component';
import { AdminDataOpsPageComponent } from '../admin/pages/admin-data-ops-page/admin-data-ops-page.component';
import {
  AdminTipificacionesPageComponent,
  canDeactivateAdminTipificaciones
} from '../admin/pages/admin-tipificaciones-page/admin-tipificaciones-page.component';
import { BitacoraPageComponent } from '../bitacora/pages/bitacora-page/bitacora-page.component';
import { AsesorVentasWorkspacePageComponent } from '../asesor-ventas/pages/asesor-ventas-workspace-page/asesor-ventas-workspace-page.component';
import { SupervisorVentasMonitoreoPageComponent } from '../supervisor-ventas/pages/supervisor-ventas-monitoreo-page/supervisor-ventas-monitoreo-page.component';
import { AsesorVentasHorarioPageComponent } from '../asesor-ventas/pages/asesor-ventas-horario-page/asesor-ventas-horario-page.component';
import { AsesorVentasMisPreventasPageComponent } from '../asesor-ventas/pages/asesor-ventas-mis-preventas-page/asesor-ventas-mis-preventas-page.component';
import { AsesorVentasMetricasPageComponent } from '../asesor-ventas/pages/asesor-ventas-metricas-page/asesor-ventas-metricas-page.component';
import { BackofficeWorkspacePageComponent } from '../backoffice/pages/backoffice-workspace-page/backoffice-workspace-page.component';
import {
  BackofficeGeneralBoardPageComponent,
  canDeactivateBackofficeGeneralBoard
} from '../backoffice/pages/backoffice-general-board-page/backoffice-general-board-page.component';
import { CommunityCampaignCorrectionPageComponent } from '../community/pages/community-campaign-correction-page/community-campaign-correction-page.component';
import { CommunityWorkspacePageComponent } from '../community/pages/community-workspace-page/community-workspace-page.component';
import { DailyLeadsPageComponent } from '../daily-leads/pages/daily-leads-page/daily-leads-page.component';
import { GtrWorkspacePageComponent } from '../gtr/pages/gtr-workspace-page/gtr-workspace-page.component';
import { SupervisorGtrCampaignsPageComponent } from '../gtr/pages/supervisor-gtr-campaigns-page/supervisor-gtr-campaigns-page.component';
import { SupervisorGtrOperativoPageComponent } from '../gtr/pages/supervisor-gtr-operativo-page/supervisor-gtr-operativo-page.component';
import { PostventaWorkspacePageComponent } from '../postventa/pages/postventa-workspace-page/postventa-workspace-page.component';
import { PostulantesBoardPageComponent } from '../recruiter/pages/postulantes-board-page/postulantes-board-page.component';
import { OperationalInboxPageComponent } from '../recruiter/pages/operational-inbox-page/operational-inbox-page.component';
import { TrainingGroupsPageComponent } from '../recruiter/pages/training-groups-page/training-groups-page.component';
import { TrainingAgendaPageComponent } from '../recruiter/pages/training-agenda-page/training-agenda-page.component';
import { ReporteAsistenciaPageComponent } from '../rrhh/asistencia/pages/reporte-asistencia-page/reporte-asistencia-page.component';
import { RrhhPersonalPageComponent } from '../rrhh/pages/rrhh-personal-page/rrhh-personal-page.component';
import { RrhhRecruitmentPageComponent } from '../rrhh/pages/rrhh-recruitment-page/rrhh-recruitment-page.component';
import { FreelancePageComponent } from '../freelance/pages/freelance-page/freelance-page.component';
import { RoleHomeRedirectComponent } from './pages/role-home-redirect/role-home-redirect.component';
import { RolePlatformPageComponent } from './pages/role-platform-page/role-platform-page.component';
import { PersonalWorkspacePageComponent } from '../personal/pages/personal-workspace-page/personal-workspace-page.component';
import { RecruitmentSupervisorHomePageComponent } from '../recruitment-supervisor/pages/recruitment-supervisor-home-page/recruitment-supervisor-home-page.component';
import { NoRoleWorkspacePageComponent } from './pages/no-role-workspace-page/no-role-workspace-page.component';

export const PLATFORM_ROUTES: Routes = [
  {
    path: '',
    component: RoleHomeRedirectComponent
  },
  {
    path: 'sin-rol',
    component: NoRoleWorkspacePageComponent
  },
  {
    path: 'personal',
    component: PersonalWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR', 'RRHH']
    }
  },
  {
    path: 'admin',
    pathMatch: 'full',
    redirectTo: 'admin/dashboard/preventa'
  },
  {
    path: 'admin/inicio',
    pathMatch: 'full',
    redirectTo: 'admin/dashboard/preventa'
  },
  {
    path: 'admin/dashboard',
    pathMatch: 'full',
    redirectTo: 'admin/dashboard/preventa'
  },
  {
    path: 'admin/dashboard/preventa',
    component: AdminMetricsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/revision-semanal',
    component: RevisionSemanalPageComponent,
    canActivate: [roleGuard],
    data: { roles: ['ADMINISTRADOR'] }
  },
  {
    path: 'admin/dashboard/postventa',
    component: AdminDashboardPostventaPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/dashboard/venta',
    component: DashboardVentaStageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
    }
  },
  {
    path: 'admin/dashboard/cobranza',
    component: DashboardCobranzaStageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
    }
  },
  {
    path: 'admin/dashboard/financiero',
    component: DashboardFinancieroStageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
    }
  },
  {
    path: 'admin/dashboard/comisiones',
    component: ComisionVentaStageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
    }
  },
  {
    path: 'admin/dashboard/funnel',
    component: DashboardFunnelStageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
    }
  },
  {
    path: 'admin/bitacora',
    component: BitacoraPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/colaboradores',
    component: AdminDashboardPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
      mode: 'colaboradores'
    }
  },
  {
    path: 'admin/colaboradores/:categoria',
    component: AdminDashboardPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
      mode: 'colaboradores'
    }
  },
  {
    path: 'admin/personal',
    component: AdminDashboardPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
      mode: 'personal'
    }
  },
  {
    path: 'admin/empleabilidad',
    component: AdminEmployabilityPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/asistencia',
    component: ReporteAsistenciaPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/finanzas',
    component: AdminFinancePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/finanzas/gastos-generales',
    component: AdminGastosGeneralesPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/planillas',
    component: AdminBillingPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/tipificaciones',
    component: AdminTipificacionesPageComponent,
    canActivate: [roleGuard],
    canDeactivate: [canDeactivateAdminTipificaciones],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/equipos',
    component: AdminEquiposPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/campanas-por-equipo',
    component: SupervisorGtrCampaignsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/proveedores',
    component: AdminProveedoresPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/mantenimiento',
    component: AdminMaintenancePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/leads-del-dia',
    component: DailyLeadsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/correccion-campana',
    component: CommunityCampaignCorrectionPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/eliminar-leads',
    component: AdminDeleteLeadsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/operaciones',
    component: AdminDataOpsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/explorador-leads',
    component: AdminExploradorLeadsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/base-leads',
    component: AdminBaseLeadsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/buscador-universal',
    component: AdminBuscadorUniversalPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/plataformas',
    pathMatch: 'full',
    redirectTo: 'admin/plataformas/postventa'
  },
  {
    path: 'admin/plataformas/postventa',
    component: PostventaWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR']
    }
  },
  {
    path: 'admin/plataformas/equipos/:idEquipo/plataforma',
    component: GtrWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
      section: 'plataforma'
    }
  },
  {
    path: 'admin/plataformas/equipos/:idEquipo/agendados',
    component: GtrWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
      section: 'agendados'
    }
  },
  {
    path: 'admin/plataformas/equipos/:idEquipo/historicos',
    component: GtrWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR'],
      section: 'historicos'
    }
  },
  {
    path: 'rrhh',
    pathMatch: 'full',
    redirectTo: 'rrhh/asistencia'
  },
  {
    path: 'rrhh/asistencia',
    component: ReporteAsistenciaPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['RRHH']
    }
  },
  {
    path: 'rrhh/personal',
    component: RrhhPersonalPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['RRHH']
    }
  },
  {
    path: 'rrhh/reclutamiento',
    component: RrhhRecruitmentPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['RRHH']
    }
  },
  {
    path: 'reclutador',
    pathMatch: 'full',
    redirectTo: 'reclutador/bandeja-operativa'
  },
  {
    path: 'reclutador/grupos-capacitacion',
    component: TrainingGroupsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['RECLUTADOR']
    }
  },
  {
    path: 'reclutador/agenda-capacitacion',
    component: TrainingAgendaPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['RECLUTADOR', 'ADMINISTRADOR'],
      canManage: true
    }
  },
  {
    path: 'reclutador/bandeja-operativa',
    component: OperationalInboxPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['RECLUTADOR', 'ADMINISTRADOR']
    }
  },
  {
    path: 'reclutador/postulantes',
    component: PostulantesBoardPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['RECLUTADOR']
    }
  },
  {
    path: 'reclutador/inicio',
    component: RolePlatformPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['RECLUTADOR'],
      title: 'RECLUTADOR Platform'
    }
  },
  {
    path: 'reclutamiento',
    pathMatch: 'full',
    redirectTo: 'reclutamiento/inicio'
  },
  {
    path: 'reclutamiento/inicio',
    component: RecruitmentSupervisorHomePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['SUPERVISOR_RECLUTAMIENTO', 'ADMINISTRADOR']
    }
  },
  {
    path: 'capacitador',
    pathMatch: 'full',
    redirectTo: 'capacitador/agenda-capacitacion'
  },
  {
    path: 'capacitador/agenda-capacitacion',
    component: TrainingAgendaPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['CAPACITADOR', 'ADMINISTRADOR'],
      canManage: false
    }
  },
  {
    path: 'freelance',
    component: FreelancePageComponent,
    canActivate: [roleGuard],
    data: { roles: ['FREELANCE'] }
  },
  {
    path: 'gtr',
    pathMatch: 'full',
    redirectTo: 'gtr/plataforma'
  },
  {
    path: 'gtr/plataforma',
    component: GtrWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ASESOR_GTR', 'SUPERVISOR_GTR'],
      section: 'plataforma'
    }
  },
  {
    path: 'gtr/agendados',
    component: GtrWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ASESOR_GTR', 'SUPERVISOR_GTR'],
      section: 'agendados'
    }
  },
  {
    path: 'gtr/historicos',
    component: GtrWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ASESOR_GTR', 'SUPERVISOR_GTR'],
      section: 'historicos'
    }
  },
  {
    path: 'gtr/leads-del-dia',
    component: DailyLeadsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ASESOR_GTR', 'SUPERVISOR_GTR']
    }
  },
  {
    path: 'gtr/operativo',
    component: SupervisorGtrOperativoPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['SUPERVISOR_GTR']
    }
  },
  {
    path: 'gtr/campanas',
    component: SupervisorGtrCampaignsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['SUPERVISOR_GTR']
    }
  },
  {
    path: 'gtr/dashboard',
    component: DashboardPreventaStageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ASESOR_GTR', 'SUPERVISOR_GTR']
    }
  },
  {
    path: 'asesor-ventas',
    pathMatch: 'full',
    redirectTo: 'asesor-ventas/plataforma'
  },
  {
    path: 'asesor-ventas/plataforma',
    component: AsesorVentasWorkspacePageComponent,
    canActivate: [roleGuard],
    data: { roles: ['ASESOR_VENTAS', 'OJT'] }
  },
  {
    path: 'asesor-ventas/mis-preventas',
    component: AsesorVentasMisPreventasPageComponent,
    canActivate: [roleGuard],
    data: { roles: ['ASESOR_VENTAS', 'OJT'] }
  },
  {
    path: 'asesor-ventas/horario',
    component: AsesorVentasHorarioPageComponent,
    canActivate: [roleGuard],
    data: { roles: ['ASESOR_VENTAS'] }
  },
  {
    path: 'asesor-ventas/metricas',
    component: AsesorVentasMetricasPageComponent,
    canActivate: [roleGuard],
    data: { roles: ['ASESOR_VENTAS', 'OJT'] }
  },
  {
    path: 'backoffice',
    pathMatch: 'full',
    redirectTo: 'backoffice/general'
  },
  {
    path: 'backoffice/plataforma',
    component: BackofficeWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR', 'ASESOR_BACKOFFICE', 'SUPERVISOR_BACKOFFICE', 'MONITOR'],
      section: 'plataforma'
    }
  },
  {
    path: 'backoffice/general',
    component: BackofficeGeneralBoardPageComponent,
    canActivate: [roleGuard],
    canDeactivate: [canDeactivateBackofficeGeneralBoard],
    data: {
      roles: ['ADMINISTRADOR', 'ASESOR_BACKOFFICE', 'SUPERVISOR_BACKOFFICE', 'MONITOR']
    }
  },
  {
    path: 'backoffice/gestion',
    pathMatch: 'full',
    redirectTo: 'backoffice/general'
  },
  {
    path: 'backoffice/programados',
    component: BackofficeWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR', 'ASESOR_BACKOFFICE', 'SUPERVISOR_BACKOFFICE', 'MONITOR'],
      section: 'programados'
    }
  },
  {
    path: 'backoffice/subsanables',
    component: BackofficeWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR', 'ASESOR_BACKOFFICE', 'SUPERVISOR_BACKOFFICE', 'MONITOR'],
      section: 'subsanables'
    }
  },
  {
    path: 'backoffice/rechazados',
    component: BackofficeWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR', 'ASESOR_BACKOFFICE', 'SUPERVISOR_BACKOFFICE', 'MONITOR'],
      section: 'rechazados'
    }
  },
  {
    path: 'backoffice/instalados',
    component: BackofficeWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR', 'ASESOR_BACKOFFICE', 'SUPERVISOR_BACKOFFICE', 'MONITOR'],
      section: 'instalados'
    }
  },
  {
    path: 'backoffice/dashboard',
    component: DashboardVentaStageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ASESOR_BACKOFFICE', 'SUPERVISOR_BACKOFFICE', 'MONITOR']
    }
  },
  {
    path: 'postventa/dashboard',
    component: DashboardPostventaStageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ASESOR_POSTVENTA', 'SUPERVISOR_POSTVENTA']
    }
  },
  {
    path: 'postventa',
    component: PostventaWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['ADMINISTRADOR', 'ASESOR_POSTVENTA', 'SUPERVISOR_POSTVENTA']
    }
  },
  {
    path: 'community',
    pathMatch: 'full',
    redirectTo: 'community/mantenimiento'
  },
  {
    path: 'community/mantenimiento',
    component: CommunityWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['COMMUNITY'],
      section: 'mantenimiento'
    }
  },
  {
    path: 'community/metricas',
    component: CommunityWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['COMMUNITY'],
      section: 'metricas'
    }
  },
  {
    path: 'community/finanzas',
    component: CommunityWorkspacePageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['COMMUNITY'],
      section: 'finanzas'
    }
  },
  {
    path: 'community/leads-del-dia',
    component: DailyLeadsPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['COMMUNITY']
    }
  },
  {
    path: 'community/correccion-campana',
    component: CommunityCampaignCorrectionPageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['COMMUNITY']
    }
  },
  {
    path: 'community/dashboard',
    component: DashboardPreventaStageComponent,
    canActivate: [roleGuard],
    data: {
      roles: ['COMMUNITY']
    }
  },
  {
    path: 'monitor',
    pathMatch: 'full',
    redirectTo: 'backoffice/general'
  },
  {
    path: 'supervisor-ventas',
    pathMatch: 'full',
    redirectTo: 'supervisor-ventas/monitoreo'
  },
  {
    path: 'supervisor-ventas/monitoreo',
    component: SupervisorVentasMonitoreoPageComponent,
    canActivate: [roleGuard],
    data: { roles: ['SUPERVISOR_VENTAS'] }
  },
  {
    path: 'supervisor-ventas/gestion',
    component: AsesorVentasWorkspacePageComponent,
    canActivate: [roleGuard],
    data: { roles: ['SUPERVISOR_VENTAS'] }
  },
  {
    path: 'supervisor-ventas/dashboard',
    component: DashboardVentaStageComponent,
    canActivate: [roleGuard],
    data: { roles: ['SUPERVISOR_VENTAS'] }
  },
  {
    path: 'supervisor-ventas/revision-semanal',
    component: RevisionSemanalPageComponent,
    canActivate: [roleGuard],
    data: { roles: ['SUPERVISOR_VENTAS'] }
  }
];
