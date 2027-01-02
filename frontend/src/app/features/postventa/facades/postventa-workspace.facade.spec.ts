// @vitest-environment jsdom
import '@angular/compiler';
import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { BrowserTestingModule, platformBrowserTesting } from '@angular/platform-browser/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { of, Subject } from 'rxjs';
import { ConfirmationService, MessageService } from 'primeng/api';
import { PostventaWorkspaceFacade } from './postventa-workspace.facade';
import { PostventaLeadService } from '../services/postventa-lead.service';
import { CurrentUserProviderScopeService } from '../../../core/services/current-user-provider-scope.service';
import { OperationalGateService } from '../../../core/services/operational-gate.service';
import { SessionService } from '../../../core/services/session.service';
import { PresenceService } from '../../../core/services/presence.service';
import { BrowserSessionService } from '../../../core/services/browser-session.service';
import { LeadRealtimeService } from '../../preventa/services/lead-realtime.service';

try { TestBed.initTestEnvironment(BrowserTestingModule, platformBrowserTesting()); } catch { /* Angular builder inicializa el entorno. */ }

const page = (id = 1, pago = 'PAGADA', total = 1) => ({
  page: 0, size: 12, totalPages: 1, totalElements: total,
  content: [{ idLead: id, ciclo: 16, numeroReciboGestion: 5, numeroPeriodoVigente: 2, estadoPago: pago }]
});

describe('Bandeja postventa por ciclo y semáforos', () => {
  let facade: PostventaWorkspaceFacade;
  let api: { listarCiclos: ReturnType<typeof vi.fn>; listarCortes: ReturnType<typeof vi.fn>; listarBandeja: ReturnType<typeof vi.fn> };
  let activeId: ReturnType<typeof signal<number | null>>;

  beforeEach(() => {
    activeId = signal<number | null>(2);
    api = {
      listarCiclos: vi.fn(() => of({ fechaGestion: '2027-01-02', proveedores: [{
        idProveedor: 2, proveedor: 'CLARO', tipoRegla: 'CLARO', cicloSugerido: 16,
        ciclos: [{ ciclo: 1, proximoVencimiento: '2027-01-19' }, { ciclo: 16, proximoVencimiento: '2027-01-04' }]
      }] })),
      listarBandeja: vi.fn(() => of(page())),
      listarCortes: vi.fn(() => of([{ mesCorteBase: '2026-12-01', numeroCorteBase: 2 }, { mesCorteBase: '2026-12-01', numeroCorteBase: 1 }]))
    };
    TestBed.configureTestingModule({ providers: [
      PostventaWorkspaceFacade,
      { provide: PostventaLeadService, useValue: api },
      { provide: CurrentUserProviderScopeService, useValue: { activeId, proveedorActivo: () => ({ id: 2, nombre: 'CLARO' }), load: vi.fn() } },
      { provide: OperationalGateService, useValue: {
        currentStatus: () => 'ONLINE', isConfirmedOffline: () => false,
        createGate: () => ({ canDisplayOperationalData: signal(true), canMutateOperationalData: signal(true),
          blockedMessage: () => '', canActivateOperationalData: () => false, hasActivatedOperationalData: () => false,
          clearActivation: vi.fn(), markActivated: vi.fn() })
      } },
      { provide: SessionService, useValue: { getActiveRole: () => 'ADMINISTRADOR', getPrimaryRole: () => 'ADMINISTRADOR', getSession: () => null } },
      { provide: PresenceService, useValue: {} },
      { provide: BrowserSessionService, useValue: {} },
      { provide: LeadRealtimeService, useValue: {} },
      { provide: MessageService, useValue: { add: vi.fn() } },
      { provide: ConfirmationService, useValue: {} }
    ] });
    facade = TestBed.inject(PostventaWorkspaceFacade);
  });
  afterEach(() => TestBed.resetTestingModule());

  it('elige el ciclo sugerido sin filtrar por semana de instalación', async () => {
    await facade.loadCiclos(true);
    await facade.loadBoard(0);
    expect(facade.selectedCicloValue()).toBe(16);
    expect(api.listarBandeja).toHaveBeenLastCalledWith(expect.objectContaining({
      ciclo: 16, agruparPorRecibo: true, fechaGestion: '2027-01-02', fechaDesde: null, fechaHasta: null
    }));
    expect(facade.rows()[0].reciboGroupLabel).toBe('Recibo 5');
    expect(facade.rows()[0].numeroPeriodoVigente).toBe(2);
  });

  it('WIN conserva cortes mensuales, combina semáforos y restaura el corte después de buscar', async () => {
    activeId.set(1);
    api.listarCiclos.mockReturnValue(of({ fechaGestion: '2027-01-02', proveedores: [{
      idProveedor: 1, proveedor: 'WIN', tipoRegla: 'WIN', cicloSugerido: null,
      ciclos: [{ ciclo: 2, proximoVencimiento: '2027-01-28' }, { ciclo: 1, proximoVencimiento: '2027-01-28' }]
    }] }));
    await facade.loadCiclos(true);
    expect(facade.selectedCicloValue()).toBeNull();
    expect(facade.selectedFiltroLabel()).toBe('Todos los cortes');
    expect(facade.corteOptions().map(o => o.label)).toEqual(['Todos los cortes', 'DIC 2 · 2026', 'DIC 1 · 2026']);
    await facade.changeCorte('2026-12-01|2');
    await facade.onSemaforoSelectionChange({ parents: ['BAJA', 'VENCIDA'], children: [] });
    expect(api.listarBandeja).toHaveBeenLastCalledWith(expect.objectContaining({ ciclo: null,
      mesCorteBase: '2026-12-01', numeroCorteBase: 2, estadoCliente: ['BAJA'], estadoPago: ['VENCIDA'] }));
    facade.searchInput.set('40095627');
    await facade.buscar();
    expect(api.listarBandeja).toHaveBeenLastCalledWith(expect.objectContaining({ mesCorteBase: null, numeroCorteBase: null,
      estadoCliente: ['BAJA'], estadoPago: ['VENCIDA'] }));
    await facade.limpiarBusqueda();
    expect(api.listarBandeja).toHaveBeenLastCalledWith(expect.objectContaining({ mesCorteBase: '2026-12-01', numeroCorteBase: 2 }));
    await facade.limpiarSemaforos();
    expect(facade.selectedCorteValue()).toBe('2026-12-01|2');
  });

  it('conserva ciclo con OR dentro de Estado/Pago y AND entre grupos', async () => {
    await facade.loadCiclos(true);
    await facade.onSemaforoSelectionChange({ parents: ['ACTIVO', 'BAJA', 'PAGADA', 'VENCIDA'], children: [] });
    expect(api.listarBandeja).toHaveBeenLastCalledWith(expect.objectContaining({
      ciclo: 16, estadoCliente: ['ACTIVO', 'BAJA'], estadoPago: ['VENCIDA', 'PAGADA'], pageNumber: 0
    }));
    await facade.limpiarSemaforos();
    expect(facade.selectedCicloValue()).toBe(16);
    expect(api.listarCortes).not.toHaveBeenCalled();
    expect(facade.semaforoFilterCount()).toBe(0);
  });

  it('el cambio de semáforo durante carga lanza otra consulta y descarta la respuesta vieja', async () => {
    const anterior = new Subject<ReturnType<typeof page>>();
    const nueva = new Subject<ReturnType<typeof page>>();
    api.listarBandeja.mockReturnValueOnce(anterior).mockReturnValueOnce(nueva);
    const pendienteAnterior = facade.loadBoard(0);
    const pendienteNueva = facade.onSemaforoSelectionChange({ parents: ['PAGADA'], children: [] });
    expect(api.listarBandeja).toHaveBeenCalledTimes(2);
    nueva.next(page(22, 'PAGADA', 4)); nueva.complete();
    await pendienteNueva;
    anterior.next(page(11, 'VENCIDA', 17)); anterior.complete();
    await pendienteAnterior;
    expect(facade.rows().map((row) => row.idLead)).toEqual([22]);
    expect(facade.totalRows()).toBe(4);
    expect(facade.loadingBoard()).toBe(false);
  });

  it('todos los ciclos no activa un filtro temporal oculto y buscar permite encontrar otro ciclo', async () => {
    await facade.loadCiclos(true);
    await facade.changeCiclo(null);
    expect(api.listarBandeja).toHaveBeenLastCalledWith(expect.objectContaining({ ciclo: null, fechaDesde: null }));
    await facade.changeCiclo(16);
    facade.searchInput.set('40095627');
    await facade.buscar();
    expect(api.listarBandeja).toHaveBeenLastCalledWith(expect.objectContaining({ ciclo: null, buscar: '40095627', agruparPorRecibo: true }));
    await facade.limpiarBusqueda();
    expect(api.listarBandeja).toHaveBeenLastCalledWith(expect.objectContaining({ ciclo: 16, buscar: null }));
  });
});
