import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import type { EstadoAsistencia } from '../../shared/models/schedule/estado-asistencia';
import { AttendanceFacade } from '../facades/attendance.facade';
import { SessionService } from './session.service';
import { OperationalGateService } from './operational-gate.service';

describe('OperationalGateService para RRHH', () => {
  const activeRole = signal('RRHH');
  const currentStatus = signal<EstadoAsistencia>('SERVICIOS');
  const statusConfirmed = signal(true);
  const isOperational = signal(false);

  let gateService: OperationalGateService;

  beforeEach(() => {
    activeRole.set('RRHH');
    currentStatus.set('SERVICIOS');
    statusConfirmed.set(true);
    isOperational.set(false);

    TestBed.configureTestingModule({
      providers: [
        OperationalGateService,
        {
          provide: AttendanceFacade,
          useValue: {
            currentStatus: currentStatus.asReadonly(),
            statusConfirmed: statusConfirmed.asReadonly(),
            isOperational: isOperational.asReadonly(),
            attendanceDetail: signal(null).asReadonly()
          }
        },
        {
          provide: SessionService,
          useValue: {
            getActiveRole: () => activeRole()
          }
        }
      ]
    });

    gateService = TestBed.inject(OperationalGateService);
  });

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it.each(['ALMUERZO', 'SERVICIOS', 'PAUSA_ACTIVA', 'CAPACITACION'] as EstadoAsistencia[])
    ('permite a RRHH operar en estado %s', (status) => {
      currentStatus.set(status);
      statusConfirmed.set(true);

      expect(gateService.canActivateOperationalData()).toBe(true);
      expect(gateService.canMutateOperationalData()).toBe(true);
      expect(gateService.createGate('test').canDisplayOperationalData()).toBe(true);
    });

  it('bloquea a RRHH cuando el estado confirmado es OFFLINE', () => {
    currentStatus.set('OFFLINE');
    statusConfirmed.set(true);

    expect(gateService.canActivateOperationalData()).toBe(false);
    expect(gateService.canMutateOperationalData()).toBe(false);
  });

  it('mantiene bloqueado el gate mientras la asistencia aun no fue confirmada', () => {
    currentStatus.set('SERVICIOS');
    statusConfirmed.set(false);

    expect(gateService.canActivateOperationalData()).toBe(false);
  });

  it('mantiene la regla ONLINE para los roles operativos restantes', () => {
    activeRole.set('ASESOR_VENTAS');
    currentStatus.set('SERVICIOS');
    isOperational.set(false);
    expect(gateService.canActivateOperationalData()).toBe(false);

    isOperational.set(true);
    expect(gateService.canActivateOperationalData()).toBe(true);
  });

  it('no altera el bypass de los roles siempre operativos', () => {
    activeRole.set('ADMINISTRADOR');
    currentStatus.set('OFFLINE');
    statusConfirmed.set(false);

    expect(gateService.canActivateOperationalData()).toBe(true);
  });
});
