import '@angular/compiler';
import { describe, expect, it } from 'vitest';
import { PLATFORM_ROUTES } from './platform.routes';

describe('rutas ADMIN de plataformas', () => {
  it('mantiene las tres vistas GTR con equipo y sin el nivel intermedio GTR', () => {
    const adminTeamRoutes = PLATFORM_ROUTES.filter((route) => route.path?.startsWith('admin/plataformas/equipos/'));

    expect(adminTeamRoutes.map((route) => route.path)).toEqual([
      'admin/plataformas/equipos/:idEquipo/plataforma',
      'admin/plataformas/equipos/:idEquipo/agendados',
      'admin/plataformas/equipos/:idEquipo/historicos'
    ]);
    expect(adminTeamRoutes.every((route) => route.data?.['section'])).toBe(true);
  });

  it('autoriza ADMINISTRADOR en las rutas globales de Backoffice', () => {
    const backofficeRoutes = PLATFORM_ROUTES.filter((route) => route.path?.startsWith('backoffice/'))
      .filter((route) => route.path !== 'backoffice/dashboard');

    expect(backofficeRoutes.map((route) => route.path)).toEqual([
      'backoffice/plataforma',
      'backoffice/general',
      'backoffice/gestion',
      'backoffice/programados',
      'backoffice/subsanables',
      'backoffice/rechazados',
      'backoffice/instalados'
    ]);
    expect(
      backofficeRoutes
        .filter((route) => route.data?.['roles'])
        .every((route) => (route.data?.['roles'] as string[]).includes('ADMINISTRADOR'))
    ).toBe(true);
  });

  it('retira las rutas ADMIN antiguas por equipo', () => {
    expect(PLATFORM_ROUTES.some((route) => route.path?.includes('admin/plataformas/equipos/:idEquipo/gtr'))).toBe(false);
    expect(PLATFORM_ROUTES.some((route) => route.path?.includes('admin/plataformas/equipos/:idEquipo/backoffice'))).toBe(false);
  });

  it('expone la entrada de supervisión para SUPERVISOR_RECLUTAMIENTO y ADMINISTRADOR', () => {
    const route = PLATFORM_ROUTES.find((item) => item.path === 'reclutamiento/inicio');

    expect(route?.data?.['roles']).toEqual(['SUPERVISOR_RECLUTAMIENTO', 'ADMINISTRADOR']);
  });

  it('autoriza ADMINISTRADOR en las vistas operativas de reclutamiento y capacitación', () => {
    const paths = [
      'reclutador/bandeja-operativa',
      'reclutador/agenda-capacitacion',
      'capacitador/agenda-capacitacion'
    ];

    expect(paths.every((path) => {
      const route = PLATFORM_ROUTES.find((item) => item.path === path);
      return (route?.data?.['roles'] as string[] | undefined)?.includes('ADMINISTRADOR');
    })).toBe(true);
  });

  it('expone un inicio privado para usuarios sin rol o con rol pendiente de implementación', () => {
    const route = PLATFORM_ROUTES.find((item) => item.path === 'sin-rol');

    expect(route?.canActivate).toBeUndefined();
    expect(route?.component?.name).toBe('NoRoleWorkspacePageComponent');
  });

  it('no expone rutas propias para COMMUNITY_JUNIOR', () => {
    expect(PLATFORM_ROUTES.some((route) =>
      (route.data?.['roles'] as string[] | undefined)?.includes('COMMUNITY_JUNIOR')
    )).toBe(false);
  });
});
