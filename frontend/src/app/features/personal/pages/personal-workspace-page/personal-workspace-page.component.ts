import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, HostListener, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { SessionService } from '../../../../core/services/session.service';
import { TokenService } from '../../../../core/services/token.service';
import { formatLabel } from '../../../../shared/utils/display-label';
import { AttendanceReportDrawerComponent } from '../../components/attendance-report-drawer/attendance-report-drawer.component';
import { EmployeeSeniorityReportDrawerComponent } from '../../components/employee-seniority-report-drawer/employee-seniority-report-drawer.component';
import { EmployeeReportDrawerComponent } from '../../components/employee-report-drawer/employee-report-drawer.component';
import { SalesConversionReportDrawerComponent } from '../../components/sales-conversion-report-drawer/sales-conversion-report-drawer.component';
import { EmployeeWorkspaceDrawerComponent } from '../../components/employee-workspace-drawer/employee-workspace-drawer.component';
import { PersonalCreationDrawerComponent } from '../../components/personal-creation-drawer/personal-creation-drawer.component';
import {
  PersonalCategoryFilter,
  PersonalDirectoryRow,
  personalScopeTypeForRole,
  PersonalWorkspaceFacade
} from '../../facades/personal-workspace.facade';

@Component({
  selector: 'app-personal-workspace-page',
  imports: [FormsModule, NgTemplateOutlet, AttendanceReportDrawerComponent, EmployeeReportDrawerComponent, EmployeeSeniorityReportDrawerComponent, SalesConversionReportDrawerComponent, EmployeeWorkspaceDrawerComponent, PersonalCreationDrawerComponent],
  providers: [PersonalWorkspaceFacade],
  templateUrl: './personal-workspace-page.component.html',
  styleUrl: './personal-workspace-page.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PersonalWorkspacePageComponent {
  protected readonly facade = inject(PersonalWorkspaceFacade);
  private readonly session = inject(SessionService);
  private readonly tokenService = inject(TokenService);
  private readonly router = inject(Router);

  protected readonly theme = signal<'light' | 'dark'>(this.readTheme());
  protected readonly expandedCategories = signal(new Set(['OPERATIVO']));
  protected readonly expandedRoles = signal(new Set<string>());
  protected readonly expandedCategoryRoles = signal(new Set<string>());
  protected readonly expandedTeams = signal(new Set<string>());
  protected readonly creationVisible = signal(false);
  protected readonly reportDrawerVisible = signal(false);
  protected readonly employeeReportVisible = signal(false);
  protected readonly reportMenuOpen = signal(false);
  protected readonly seniorityReportVisible = signal(false);
  protected readonly salaryReportVisible = signal(false);
  protected readonly conversionReportVisible = signal(false);
  protected readonly canExportAttendance = computed(() => this.tokenService.hasPermission('EXPORT_REPORTE_ASISTENCIA'));
  protected readonly canViewEmployeeReport = computed(() => this.canExportAttendance()
    && ['ADMINISTRADOR', 'RRHH'].includes(this.session.activeRole() ?? ''));
  protected readonly canViewSeniorityReport = computed(() => {
    const activeRole = this.session.activeRole();
    const primaryRole = this.session.primaryRole();
    return this.isAdministratorRole(activeRole) || this.isAdministratorRole(primaryRole);
  });
  protected readonly canViewSalaryReport = computed(() => this.isAdministratorRole(this.session.activeRole()));
  protected readonly canViewConversionReport = computed(() => {
    const activeRole = this.session.activeRole();
    const primaryRole = this.session.primaryRole();
    return this.isAdministratorRole(activeRole) || this.isAdministratorRole(primaryRole);
  });
  protected readonly rolePickerVisible = signal(false);
  protected readonly rolePickerSearch = signal('');
  protected readonly activeRole = this.session.activeRole;
  protected readonly filteredRoleOptions = computed(() => {
    const query = this.rolePickerSearch().trim().toLocaleLowerCase('es');
    return this.facade.roleOptions().filter((role) =>
      !query || this.label(role).toLocaleLowerCase('es').includes(query)
    );
  });

  constructor() {
    void this.facade.initialize();
  }

  private isAdministratorRole(role: string | null): boolean {
    return role?.trim().toUpperCase() === 'ADMINISTRADOR';
  }

  protected setCategoryFilter(value: PersonalCategoryFilter): void {
    this.facade.setCategoryFilter(value);
    const categoryToExpand = value === 'INACTIVO' ? 'SIN_CATEGORIA' : value;
    if (categoryToExpand !== 'TODOS') {
      this.expandedCategories.update((current) => new Set([...current, categoryToExpand]));
    }
  }

  protected toggleTheme(): void {
    const next = this.theme() === 'light' ? 'dark' : 'light';
    this.theme.set(next);
    localStorage.setItem('personal-workspace-theme', next);
  }

  protected toggleCategory(category: string): void {
    this.expandedCategories.update((current) => this.toggled(current, category));
  }

  protected toggleRole(role: string): void {
    this.expandedRoles.update((current) => this.toggled(current, role));
  }

  protected toggleCategoryRole(category: 'ESTRUCTURAL' | 'MANTENIMIENTO', role: string): void {
    this.expandedCategoryRoles.update((current) => this.toggled(current, this.categoryRoleKey(category, role)));
  }

  protected toggleTeam(role: string, team: string): void {
    this.expandedTeams.update((current) => this.toggled(current, this.teamKey(role, team)));
  }

  protected isCategoryExpanded(category: string): boolean {
    if (this.expandedCategories().has(category)) {
      return true;
    }

    if (!this.hasActiveSearch()) {
      return false;
    }

    if (category === 'SIN_CATEGORIA') {
      return this.facade.unclassifiedRows().length > 0;
    }
    if (category === 'ESTRUCTURAL') {
      return this.facade.structuralRows().length > 0;
    }
    if (category === 'OPERATIVO') {
      return this.facade.operationalGroups().length > 0;
    }
    return false;
  }

  protected isRoleExpanded(role: string): boolean {
    return this.expandedRoles().has(role)
      || (this.hasActiveSearch() && this.facade.operationalGroups().some((group) => group.role === role));
  }

  protected isCategoryRoleExpanded(category: 'ESTRUCTURAL' | 'MANTENIMIENTO', role: string): boolean {
    if (this.expandedCategoryRoles().has(this.categoryRoleKey(category, role))) {
      return true;
    }

    if (!this.hasActiveSearch()) {
      return false;
    }

    const groups = category === 'ESTRUCTURAL'
      ? this.facade.structuralGroups()
      : this.facade.maintenanceGroups();
    return groups.some((group) => group.role === role);
  }

  protected isTeamExpanded(role: string, team: string): boolean {
    if (this.expandedTeams().has(this.teamKey(role, team))) {
      return true;
    }

    if (!this.hasActiveSearch()) {
      return false;
    }

    return this.facade.operationalGroups().some((group) =>
      group.role === role
      && (group.teams.some((item) => item.key === team) || group.providers.some((item) => item.key === team))
    );
  }

  protected label(value: string | null | undefined): string {
    return formatLabel(value);
  }

  protected openRolePicker(): void {
    this.rolePickerSearch.set('');
    this.rolePickerVisible.set(true);
  }

  protected closeRolePicker(): void {
    this.rolePickerVisible.set(false);
    this.rolePickerSearch.set('');
  }

  protected selectRoleFilter(value: string, menu?: HTMLDetailsElement): void {
    this.facade.setRoleFilter(value);
    if (menu) menu.open = false;
    this.closeRolePicker();
  }

  protected preparation(row: PersonalDirectoryRow): { missing: string[]; summary: string } {
    const missing: string[] = [];
    if (!row.hasContract) missing.push('contrato');
    const hasAccess = !this.facade.canReadRoles() || !!row.access?.rolPrincipal;
    if (!hasAccess) missing.push('acceso');
    if (this.scopeState(row) === 'pending') missing.push('ámbito');
    return {
      missing,
      summary: missing.length ? `Falta ${missing.join(', ')}` : 'Sin pendientes conocidos'
    };
  }

  protected scopeState(row: PersonalDirectoryRow): 'done' | 'pending' | 'unknown' {
    const scopeType = personalScopeTypeForRole(row.primaryRole);
    if (scopeType === 'TEAM') return row.teamNames.length ? 'done' : 'pending';
    if (scopeType === 'PROVIDER') {
      if (!this.facade.canReadRoles() || this.facade.providerScopeStatus() !== 'ready') return 'unknown';
      return row.providerNames.length ? 'done' : 'pending';
    }
    return 'done';
  }

  protected openCreation(): void {
    this.creationVisible.set(true);
  }

  protected async closeCreation(changed: boolean): Promise<void> {
    this.creationVisible.set(false);
    if (changed) await this.facade.refresh();
  }

  protected openLegacySchedule(row: PersonalDirectoryRow): void {
    const route = this.activeRole() === 'RRHH' ? '/app/rrhh/personal' : '/app/admin/colaboradores/sin-equipo';
    void this.router.navigate([route], {
      queryParams: {
        empleadoId: row.employee.idEmpleado,
        dni: row.employee.numeroDocumento,
        accion: 'horario'
      }
    });
  }

  protected async handleEmployeeChanged(): Promise<void> {
    await this.facade.refresh();
  }

  protected openReportDrawer(): void {
    this.reportMenuOpen.set(false);
    this.reportDrawerVisible.set(true);
  }

  protected openEmployeeReportDrawer(): void {
    this.reportMenuOpen.set(false);
    this.employeeReportVisible.set(true);
  }

  protected openConversionReportDrawer(): void {
    this.reportMenuOpen.set(false);
    this.seniorityReportVisible.set(false);
    this.salaryReportVisible.set(false);
    this.conversionReportVisible.set(true);
  }

  protected closeReportDrawer(): void {
    this.reportDrawerVisible.set(false);
  }

  protected openSeniorityReportDrawer(): void {
    this.reportMenuOpen.set(false);
    this.salaryReportVisible.set(false);
    this.seniorityReportVisible.set(true);
  }

  protected openSalaryReportDrawer(): void {
    this.reportMenuOpen.set(false);
    this.seniorityReportVisible.set(false);
    this.salaryReportVisible.set(true);
  }

  protected closeEmployeeReportDrawer(): void {
    this.employeeReportVisible.set(false);
    this.seniorityReportVisible.set(false);
    this.salaryReportVisible.set(false);
    this.conversionReportVisible.set(false);
  }

  protected toggleReportMenu(event: MouseEvent): void {
    event.stopPropagation();
    this.reportMenuOpen.update((open) => !open);
  }

  @HostListener('document:click')
  protected closeReportMenu(): void {
    this.reportMenuOpen.set(false);
  }

  @HostListener('document:keydown.escape')
  protected closeReportMenuWithEscape(): void {
    this.reportMenuOpen.set(false);
  }

  private toggled(current: Set<string>, key: string): Set<string> {
    const next = new Set(current);
    next.has(key) ? next.delete(key) : next.add(key);
    return next;
  }

  private teamKey(role: string, team: string): string {
    return `${role}:${team}`;
  }

  private categoryRoleKey(category: 'ESTRUCTURAL' | 'MANTENIMIENTO', role: string): string {
    return `${category}:${role}`;
  }

  private hasActiveSearch(): boolean {
    return this.facade.search().trim().length > 0;
  }

  private readTheme(): 'light' | 'dark' {
    const stored = localStorage.getItem('personal-workspace-theme');
    return stored === 'dark' ? 'dark' : 'light';
  }
}
