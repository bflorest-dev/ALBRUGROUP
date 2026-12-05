import { TestBed } from '@angular/core/testing';
import { FormBuilder } from '@angular/forms';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { OperationalGateService } from '../../../core/services/operational-gate.service';
import { SessionService } from '../../../core/services/session.service';
import { AdminRrhhService } from '../../admin/services/admin-rrhh.service';
import { ContratoResponse } from '../../../shared/models/rrhh/contrato-response';
import { HorarioResponse } from '../../../shared/models/schedule/horario-response';
import { PersonalScheduleFacade } from './personal-schedule.facade';

function schedule(id: number, fechaInicio: string, fechaFin: string | null = null): HorarioResponse {
  return {
    id,
    idEmpleado: 10,
    idContrato: 20,
    modalidad: 'FULL_TIME',
    horasObjetivoSemanal: 48,
    horasObjetivoMensual: 192,
    minutosAlmuerzo: 60,
    minutosServicios: 0,
    fechaInicio,
    fechaFin,
    compensable: true,
    detalles: [
      { id: id * 10 + 1, dia: 'LUNES', horaEntrada: '09:00', horaSalida: '18:00', inicioAlmuerzo: '13:00', finAlmuerzo: '14:00', laborable: true, descansoPrincipal: false },
      { id: id * 10 + 2, dia: 'DOMINGO', horaEntrada: '', horaSalida: '', inicioAlmuerzo: '', finAlmuerzo: '', laborable: false, descansoPrincipal: true }
    ],
    excepciones: []
  };
}

const contract = { id: 20, modalidad: 'FULL_TIME' } as ContratoResponse;

function today(): string {
  const date = new Date();
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

describe('PersonalScheduleFacade', () => {
  it('clasifica y expone el historial del horario', async () => {
    const current = schedule(1, '2020-01-01');
    const previous = schedule(2, '2019-01-01', '2019-12-31');
    const future = schedule(3, '2999-01-01');
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [current, previous, future] })),
      registrarHorario: vi.fn()
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => false } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, current);
    await facade.loadHistory();

    expect(facade.historyItems().map((item) => item.label)).toEqual(['Actual', 'Anterior', 'Futuro']);
    expect(facade.historyItems()[0].range).toBe('09:00–18:00');
  });

  it('registra un horario nuevo cuando el empleado todavía no tiene uno', async () => {
    const created = schedule(5, '2026-09-24');
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [] })),
      registrarHorario: vi.fn(() => of(created))
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => false } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, null);
    expect(await facade.save()).toBe(true);
    expect(service.registrarHorario).toHaveBeenCalledTimes(1);
    expect(facade.schedule()?.id).toBe(5);
  });

  it('usa el horario vigente como referencia al agregar un horario futuro', () => {
    const current = schedule(1, '2020-01-01');
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [current] }))
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => false } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, current);
    facade.openFutureSchedule();

    const details = facade.form.getRawValue().detalles;
    expect(details.find((detail) => detail.dia === 'LUNES')).toMatchObject({
      horaEntrada: '09:00',
      horaSalida: '18:00',
      inicioAlmuerzo: '13:00',
      finAlmuerzo: '14:00',
      laborable: 'true'
    });
    expect(details.find((detail) => detail.dia === 'DOMINGO')).toMatchObject({
      laborable: 'false'
    });
  });

  it('permite a RRHH crear desde hoy y usa el alta normal', async () => {
    const current = schedule(1, '2020-01-01');
    const created = schedule(2, today());
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [current] })),
      registrarHorario: vi.fn(() => of(created)),
      reemplazarHorario: vi.fn()
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => false } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, current);
    facade.openFutureSchedule();
    facade.form.controls.fechaInicio.setValue(today());

    expect(await facade.save()).toBe(true);
    expect(service.registrarHorario).toHaveBeenCalledWith(
      expect.objectContaining({ idEmpleado: 10, idContrato: 20, fechaInicio: today() })
    );
    expect(service.reemplazarHorario).not.toHaveBeenCalled();
  });

  it('bloquea a RRHH si intenta crear un horario con fecha pasada', async () => {
    const current = schedule(1, '2020-01-01');
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [current] })),
      registrarHorario: vi.fn(),
      reemplazarHorario: vi.fn()
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => false } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, current);
    facade.openFutureSchedule();
    facade.form.controls.fechaInicio.setValue('2020-01-01');

    expect(await facade.save()).toBe(false);
    expect(facade.error()).toBe('RRHH solo puede crear un horario nuevo desde hoy o una fecha futura.');
    expect(service.registrarHorario).not.toHaveBeenCalled();
    expect(service.reemplazarHorario).not.toHaveBeenCalled();
  });

  it('bloquea el guardado cuando el gate operativo no permite modificar', async () => {
    const service = { listarHistoricoHorarios: vi.fn(() => of({ content: [] })) };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => false, blockedMessage: () => 'Marca ONLINE para continuar.' }) } },
        { provide: SessionService, useValue: { hasRole: () => false } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, null);

    expect(await facade.save()).toBe(false);
    expect(facade.error()).toBe('Marca ONLINE para continuar.');
  });

  it('bloquea una correccion retroactiva para RRHH antes de llamar al backend', async () => {
    const current = schedule(1, '2020-01-01');
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [current] })),
      corregirHorario: vi.fn()
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => false } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, current);

    expect(await facade.save()).toBe(false);
    expect(facade.error()).toBe('Solo ADMINISTRADOR puede aplicar correcciones retroactivas.');
    expect(service.corregirHorario).not.toHaveBeenCalled();
  });

  it('usa PATCH para mover hacia atras la fecha del horario vigente', async () => {
    const current = schedule(1, '2020-01-01');
    const corrected = schedule(1, '2019-12-01');
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [current] })),
      corregirHorario: vi.fn(() => of(corrected)),
      reemplazarHorario: vi.fn()
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => true } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, current);
    facade.form.controls.fechaInicio.setValue('2019-12-01');

    expect(await facade.save()).toBe(true);
    expect(service.corregirHorario).toHaveBeenCalledWith(
      current.id,
      expect.objectContaining({ fechaInicio: '2019-12-01', correccionRetroactiva: true })
    );
    expect(service.reemplazarHorario).not.toHaveBeenCalled();
  });

  it('permite al administrador corregir un horario existente sin contrato vigente', async () => {
    const current = schedule(1, '2020-01-01');
    const corrected = schedule(1, '2019-12-01');
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [current] })),
      corregirHorario: vi.fn(() => of(corrected)),
      reemplazarHorario: vi.fn()
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => true } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, null, current);
    facade.form.controls.fechaInicio.setValue('2019-12-01');

    expect(await facade.save()).toBe(true);
    expect(service.corregirHorario).toHaveBeenCalledWith(
      current.id,
      expect.objectContaining({ fechaInicio: '2019-12-01', correccionRetroactiva: true })
    );
  });

  it('pide confirmar si el cambio retroactivo debe corregir o crear una nueva vigencia', async () => {
    const current = schedule(1, '2020-01-01');
    const replaced = schedule(2, '2020-01-10');
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [current] })),
      corregirHorario: vi.fn(),
      reemplazarHorario: vi.fn(() => of(replaced))
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => true } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, current);
    facade.form.controls.fechaInicio.setValue('2020-01-10');

    expect(await facade.save()).toBe(false);
    expect(facade.saveDecisionVisible()).toBe(true);
    expect(service.reemplazarHorario).not.toHaveBeenCalled();
    expect(service.corregirHorario).not.toHaveBeenCalled();

    expect(await facade.confirmSaveDecision('reemplazar')).toBe(true);
    expect(service.reemplazarHorario).toHaveBeenCalledWith(
      current.id,
      expect.objectContaining({ fechaInicio: '2020-01-10', correccionRetroactiva: true })
    );
    expect(service.corregirHorario).not.toHaveBeenCalled();
  });

  it('permite elegir corregir la misma version en vez de crear otra', async () => {
    const current = schedule(1, '2020-01-01');
    const corrected = schedule(1, '2020-01-10');
    const service = {
      listarHistoricoHorarios: vi.fn(() => of({ content: [current] })),
      corregirHorario: vi.fn(() => of(corrected)),
      reemplazarHorario: vi.fn()
    };
    TestBed.configureTestingModule({
      providers: [
        FormBuilder,
        PersonalScheduleFacade,
        { provide: AdminRrhhService, useValue: service },
        { provide: OperationalGateService, useValue: { createGate: () => ({ canMutateOperationalData: () => true, blockedMessage: () => '' }) } },
        { provide: SessionService, useValue: { hasRole: () => true } }
      ]
    });

    const facade = TestBed.inject(PersonalScheduleFacade);
    facade.initialize(10, contract, current);
    facade.form.controls.fechaInicio.setValue('2020-01-10');

    expect(await facade.save()).toBe(false);
    expect(await facade.confirmSaveDecision('corregir')).toBe(true);
    expect(service.corregirHorario).toHaveBeenCalledWith(
      current.id,
      expect.objectContaining({ fechaInicio: '2020-01-10', correccionRetroactiva: true })
    );
    expect(service.reemplazarHorario).not.toHaveBeenCalled();
  });
});
