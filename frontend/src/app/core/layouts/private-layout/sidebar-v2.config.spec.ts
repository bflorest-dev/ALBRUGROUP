import { describe, expect, it } from 'vitest';
import { ROLE_HOME_ROUTES } from '../../constants/role.constants';
import { sidebarDomainsForRole } from './sidebar-v2.config';

describe('sidebar V2 role configuration', () => {
  it.each(Object.keys(ROLE_HOME_ROUTES))(
    'habilita la navegación V2 para %s',
    (role) => {
      expect(sidebarDomainsForRole(role).length).toBeGreaterThan(0);
    }
  );

  it.each(Object.keys(ROLE_HOME_ROUTES))('mantiene identificadores de dominio únicos para %s', (role) => {
    const ids = sidebarDomainsForRole(role).map((domain) => domain.id);
    expect(new Set(ids).size).toBe(ids.length);
  });

  it('mantiene navegación V2 para roles desconocidos', () => {
    expect(sidebarDomainsForRole('ROL_NO_CONFIGURADO')).toEqual([
      expect.objectContaining({ id: 'workspace' })
    ]);
  });

  it('mantiene navegación genérica para COMMUNITY_JUNIOR sin agregar tabs de negocio', () => {
    expect(sidebarDomainsForRole('COMMUNITY_JUNIOR')).toEqual([
      expect.objectContaining({ id: 'workspace', label: 'Espacio de trabajo' })
    ]);
  });

  it('mantiene un dominio genérico para usuarios sin rol', () => {
    expect(sidebarDomainsForRole(null)).toEqual([
      expect.objectContaining({ id: 'workspace', label: 'Espacio de trabajo' })
    ]);
  });

  it('trata MONITOR con el mismo sidebar de backoffice', () => {
    expect(sidebarDomainsForRole('MONITOR')).toEqual(sidebarDomainsForRole('ASESOR_BACKOFFICE'));
  });

  it('define el contexto de supervisión GTR sin reutilizar la navegación operativa', () => {
    expect(sidebarDomainsForRole('SUPERVISOR_GTR')).toEqual([
      expect.objectContaining({ id: 'workspace', label: 'Supervisión GTR' }),
      expect.objectContaining({ id: 'insights', label: 'Métricas' })
    ]);
  });

  it('define un dominio propio para que ADMINISTRADOR navegue el flujo de reclutamiento', () => {
    expect(sidebarDomainsForRole('ADMINISTRADOR')).toEqual([
      expect.objectContaining({ id: 'overview' }),
      expect.objectContaining({ id: 'operation' }),
      expect.objectContaining({ id: 'people' }),
      expect.objectContaining({ id: 'recruitment', label: 'Reclutamiento' }),
      expect.objectContaining({ id: 'system' })
    ]);
  });
});
