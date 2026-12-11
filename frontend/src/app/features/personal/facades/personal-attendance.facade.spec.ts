import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { AttendanceService } from '../../../core/services/attendance.service';
import { OperationalGateService } from '../../../core/services/operational-gate.service';
import { RrhhAsistenciaService } from '../../rrhh/asistencia/services/rrhh-asistencia.service';
import { CumplimientoDetalleDiaResponse } from '../../../shared/models/schedule/cumplimiento-response';
import { ReporteDiaResponse } from '../../../shared/models/schedule/reporte-dia-response';
import { PersonalAttendanceFacade } from './personal-attendance.facade';

function day(overrides: Partial<CumplimientoDetalleDiaResponse>): CumplimientoDetalleDiaResponse {
  return {
    fecha: '2026-09-01',
    laborable: true,
    tipoDiaNoLaborable: null,
    motivoDiaNoLaborable: null,
    horaEntradaEstablecida: '09:00:00',
    horaEntradaAsistencia: '09:10:00',
    horaSalidaEstablecida: '18:00:00',
    horaSalidaAsistencia: '17:00:00',
    salidaForzada: false,
    jornadaCerrada: true,
    marcacionEditadaAdministrativamente: false,
    marcacionEditadaPor: null,
    marcacionEditadaAt: null,
    minutosObjetivoDia: 540,
    minutosProgramadoDia: 540,
    minutosTrabajados: 450,
    minutosTrabajadosMarcacion: 480,
    minutosBalance: -90,
    minutosServiciosAcumulados: 0,
    excedioServicios: false,
    tardanza: true,
    minutosRetrasoDia: 10,
    minutosTardanzaDia: 6,
    inicioAlmuerzoProgramado: '13:00:00',
    finAlmuerzoProgramado: '14:00:00',
    almuerzoRealInicio: null,
    almuerzoRealFin: null,
    minutosExtra: 60,
    minutosCompensados: 0,
    tramos: [],
    ...overrides
  };
}

describe('PersonalAttendanceFacade', () => {
  function setup(reviewService: unknown, attendanceService: unknown, canDisplay = true) {
    TestBed.configureTestingModule({
      providers: [
        PersonalAttendanceFacade,
        { provide: RrhhAsistenciaService, useValue: reviewService },
        { provide: AttendanceService, useValue: attendanceService },
        {
          provide: OperationalGateService,
          useValue: { createGate: () => ({ canDisplayOperationalData: () => canDisplay, blockedMessage: () => 'Marca ONLINE para continuar.' }) }
        }
      ]
    });
    return TestBed.inject(PersonalAttendanceFacade);
  }

  it('carga el mes y deriva métricas sin convertir el balance en positivo', async () => {
    const reviewService = {
      getCumplimientoDetalle: vi.fn(() => of({
        empleados: [{ idEmpleado: 42, dias: [
          day({ fecha: '2026-09-01' }),
          day({ fecha: '2026-09-02', horaEntradaAsistencia: null, horaSalidaAsistencia: null, tardanza: false, minutosBalance: 0, minutosTrabajados: 0, minutosTrabajadosMarcacion: 0 }),
          day({ fecha: '2026-09-03', laborable: false, horaEntradaAsistencia: null, horaSalidaAsistencia: null, minutosBalance: 0, minutosObjetivoDia: 0, minutosTrabajados: 0, minutosTrabajadosMarcacion: 0 })
        ] }]
      }))
    };
    const facade = setup(reviewService, { getReporteDia: vi.fn() });

    await facade.initialize(42);

    expect(facade.days()).toHaveLength(3);
    // Schedule-service entrega ambos enfoques; el facade suma los dos y sus dos balances, sin decidir contrato.
    expect(facade.metrics()).toEqual({
      presentes: 1, faltas: 1, tardanzas: 1,
      feriados: 0, descansosMedicos: 0, permisos: 0, vacaciones: 0, descansoBase: 1,
      faltasCompletas: 1, faltasSinSalida: 0, minutosRetraso: 10, minutosTardanza: 6,
      objetivo: 1080, programadas: 1080,
      marcacionales: 480, operativas: 450,
      balanceMarcacional: -600, balanceOperacional: -630
    });
  });

  it('recarga el mes al volver a abrir la pestaña del mismo empleado', async () => {
    const getCumplimientoDetalle = vi.fn(() => of({ empleados: [{ idEmpleado: 42, dias: [day({})] }] }));
    const facade = setup({ getCumplimientoDetalle }, { getReporteDia: vi.fn() });

    await facade.initialize(42);
    await facade.open(42);

    expect(getCumplimientoDetalle).toHaveBeenCalledTimes(2);
  });

  it('expande un día, guarda el reporte y reutiliza el cache al abrirlo nuevamente', async () => {
    const report = { idEmpleado: 42, fecha: '2026-09-01' } as ReporteDiaResponse;
    const getReporteDia = vi.fn(() => of(report));
    const facade = setup(
      { getCumplimientoDetalle: vi.fn(() => of({ empleados: [{ idEmpleado: 42, dias: [day({})] }] })) },
      { getReporteDia }
    );

    await facade.initialize(42);
    await facade.toggleDay('2026-09-01');
    expect(facade.dayReport()).toBe(report);
    expect(getReporteDia).toHaveBeenCalledTimes(1);

    await facade.toggleDay('2026-09-01');
    await facade.toggleDay('2026-09-01');
    expect(facade.dayReport()).toBe(report);
    expect(getReporteDia).toHaveBeenCalledTimes(1);
  });

  it('expone el error del mes y permite reintentar', async () => {
    const getCumplimientoDetalle = vi.fn()
      .mockReturnValueOnce(throwError(() => new Error('fallo')))
      .mockReturnValueOnce(of({ empleados: [{ idEmpleado: 42, dias: [day({})] }] }));
    const facade = setup({ getCumplimientoDetalle }, { getReporteDia: vi.fn() });

    await facade.initialize(42);
    expect(facade.error()).toBe('fallo');

    await facade.retry();
    expect(facade.error()).toBe('');
    expect(facade.days()).toHaveLength(1);
  });

  it('actualiza el mes seleccionado sin reinicializar al empleado', async () => {
    const getCumplimientoDetalle = vi.fn(() => of({ empleados: [{ idEmpleado: 42, dias: [day({})] }] }));
    const facade = setup({ getCumplimientoDetalle }, { getReporteDia: vi.fn() });

    await facade.initialize(42);
    facade.setMonth('2026-09');
    await facade.refresh();

    expect(facade.selectedMonth()).toBe('2026-09');
    expect(getCumplimientoDetalle).toHaveBeenLastCalledWith({
      empleadoIds: [42],
      desde: '2026-09-01',
      hasta: '2026-09-30'
    });
    expect(facade.days()).toHaveLength(1);
  });

  it('cierra el detalle después de guardar una corrección desde el lápiz', async () => {
    const date = '2026-09-01';
    const getCumplimientoDetalle = vi.fn(() => of({ empleados: [{ idEmpleado: 42, dias: [day({ fecha: date })] }] }));
    const corregirMarcaciones = vi.fn(() => of({ idEmpleado: 42, fecha: date } as ReporteDiaResponse));
    const facade = setup(
      { getCumplimientoDetalle },
      { getReporteDia: vi.fn(), corregirMarcaciones }
    );

    await facade.initialize(42);
    facade.expandedDay.set(date);
    facade.editingDay.set(date);

    await facade.saveMarcaciones(date, { marcaciones: [], comentario: null });

    expect(corregirMarcaciones).toHaveBeenCalledOnce();
    expect(facade.editingDay()).toBeNull();
    expect(facade.expandedDay()).toBeNull();
  });

  it('usa el POST administrativo para crear una marcación cuando no hay marcas reales', async () => {
    const date = '2026-09-01';
    const getCumplimientoDetalle = vi.fn(() => of({ empleados: [{ idEmpleado: 42, dias: [day({ fecha: date, horaEntradaAsistencia: null, horaSalidaAsistencia: null })] }] }));
    const crearMarcacionAdministrativa = vi.fn(() => of({ idEmpleado: 42, fecha: date } as ReporteDiaResponse));
    const facade = setup(
      { getCumplimientoDetalle },
      { getReporteDia: vi.fn(), crearMarcacionAdministrativa }
    );

    await facade.initialize(42);
    facade.expandedDay.set(date);
    facade.editingDay.set(date);

    const request = {
      entrada: `${date}T08:00:00`,
      salida: `${date}T16:00:00`,
      almuerzoInicio: `${date}T13:00:00`,
      almuerzoFin: `${date}T14:00:00`,
      comentario: null
    };
    await facade.createMarcacionAdministrativa(date, request);

    expect(crearMarcacionAdministrativa).toHaveBeenCalledWith(42, date, request);
    expect(facade.editingDay()).toBeNull();
    expect(facade.expandedDay()).toBeNull();
  });

  it('usa el endpoint de reapertura solo cuando el editor marca la salida para eliminar', async () => {
    const date = '2026-09-01';
    const getCumplimientoDetalle = vi.fn(() => of({ empleados: [{ idEmpleado: 42, dias: [day({ fecha: date })] }] }));
    const reabrirSalidaMarcacion = vi.fn(() => of({ idEmpleado: 42, fecha: date } as ReporteDiaResponse));
    const corregirMarcaciones = vi.fn(() => of({ idEmpleado: 42, fecha: date } as ReporteDiaResponse));
    const facade = setup(
      { getCumplimientoDetalle },
      { getReporteDia: vi.fn(), reabrirSalidaMarcacion, corregirMarcaciones }
    );

    await facade.initialize(42);
    facade.expandedDay.set(date);
    facade.editingDay.set(date);

    await facade.saveMarcaciones(date, {
      marcaciones: [],
      comentario: 'Salida registrada por error',
      reabrirSalida: true
    });

    expect(reabrirSalidaMarcacion).toHaveBeenCalledWith(42, date, {
      comentario: 'Salida registrada por error'
    });
    expect(corregirMarcaciones).not.toHaveBeenCalled();
    expect(facade.editingDay()).toBeNull();
    expect(facade.expandedDay()).toBeNull();
  });
});
