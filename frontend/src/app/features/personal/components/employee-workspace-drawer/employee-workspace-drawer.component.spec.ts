import '@angular/compiler';
import { describe, expect, it } from 'vitest';
import {
  DAY_OFF_TYPE_OPTIONS,
  canOpenScheduleEditor,
  canEditScheduleForEmployee,
  canEditVigenteContract,
  canManageContractLifecycle,
  canViewContractSection,
  dayEditorViewFor,
  scopeCapabilitiesForRoles,
  resolveEmployeeContractAction
} from './employee-workspace-drawer.component';

describe('capacidades de ámbito del drawer de PERSONAL', () => {
  it('muestra únicamente equipos para roles de equipo', () => {
    expect(scopeCapabilitiesForRoles(['ASESOR_VENTAS'])).toEqual({ team: true, provider: false });
  });

  it('muestra únicamente proveedores para roles gestionados por proveedor', () => {
    expect(scopeCapabilitiesForRoles(['ASESOR_BACKOFFICE', 'MONITOR'])).toEqual({ team: false, provider: true });
  });

  it('muestra ambos controles para roles mixtos y uno por cada scope', () => {
    expect(scopeCapabilitiesForRoles(['ASESOR_VENTAS', 'ASESOR_POSTVENTA', 'SUPERVISOR_POSTVENTA']))
      .toEqual({ team: true, provider: true });
  });

  it('permite editar el contrato vigente a administrador y RRHH', () => {
    expect(canEditVigenteContract(['ADMINISTRADOR'], true)).toBe(true);
    expect(canEditVigenteContract(['RRHH'], true)).toBe(true);
    expect(canEditVigenteContract(['ADMINISTRADOR'], false)).toBe(false);
  });

  it('muestra la sección Contrato para administrador y RRHH', () => {
    expect(canViewContractSection('ADMINISTRADOR')).toBe(true);
    expect(canViewContractSection('RRHH')).toBe(true);
    expect(canViewContractSection(null)).toBe(false);
  });

  it('permite gestionar el ciclo de baja a administrador y RRHH', () => {
    expect(canManageContractLifecycle('ADMINISTRADOR')).toBe(true);
    expect(canManageContractLifecycle('RRHH')).toBe(true);
    expect(canManageContractLifecycle('RECLUTADOR')).toBe(false);
  });

  it('distingue el primer contrato de una recontratación por el historial contractual', () => {
    expect(resolveEmployeeContractAction('INACTIVO', false)).toBe('REGISTRAR_CONTRATO');
    expect(resolveEmployeeContractAction('INACTIVO', true)).toBe('RECONTRATAR');
    expect(resolveEmployeeContractAction('ACTIVO', false)).toBe('DAR_DE_BAJA');
  });

  it('permite al administrador editar un horario vigente aunque el contrato ya no esté vigente', () => {
    expect(canEditScheduleForEmployee('ADMINISTRADOR', true, false)).toBe(true);
    expect(canEditScheduleForEmployee('RRHH', true, false)).toBe(false);
    expect(canEditScheduleForEmployee('ADMINISTRADOR', false, false)).toBe(false);
  });

  it('permite abrir la creación del horario base cuando existe contrato', () => {
    expect(canOpenScheduleEditor('RRHH', false, true)).toBe(true);
    expect(canOpenScheduleEditor('ADMINISTRADOR', false, false)).toBe(false);
    expect(canOpenScheduleEditor('ADMINISTRADOR', true, false)).toBe(true);
    expect(canOpenScheduleEditor('RRHH', true, false)).toBe(false);
  });

  it('prioriza cambios propios antes de tratar un día liberado como jornada extra', () => {
    const day = (estado: string, cambios: Array<{ tipo: string; alcance: string | null }>) =>
      ({ estado, cambios } as Parameters<typeof dayEditorViewFor>[0]);

    expect(dayEditorViewFor(day('DIA_LIBRE', [{ tipo: 'DIA_NO_LABORABLE', alcance: 'EMPLEADO' }]))).toBe('editar-dia-opciones');
    expect(dayEditorViewFor(day('DIA_LIBRE', [{ tipo: 'DIA_NO_LABORABLE', alcance: 'GLOBAL' }]))).toBe('ajuste-jornada-extra');
    expect(dayEditorViewFor(day('CON_HORARIO', [{ tipo: 'EXCEPCION_HORARIO', alcance: 'EMPLEADO' }]))).toBe('editar-dia-opciones');
    expect(dayEditorViewFor(day('CON_HORARIO', []))).toBe('editar-dia');
  });

  it('expone las excepciones en el orden operativo y sin alcance global accidental', () => {
    expect(DAY_OFF_TYPE_OPTIONS.map((option) => option.value)).toEqual([
      'PERMISO', 'FERIADO', 'VACACIONES', 'DESCANSO_MEDICO'
    ]);
    expect(DAY_OFF_TYPE_OPTIONS.find((option) => option.value === 'FERIADO')?.appliesGlobally).toBe(true);
    expect(DAY_OFF_TYPE_OPTIONS.filter((option) => option.value !== 'FERIADO').every((option) => !option.appliesGlobally)).toBe(true);
  });

  it('mantiene el contrato de cálculo informado para permisos y rangos', () => {
    const permiso = DAY_OFF_TYPE_OPTIONS.find((option) => option.value === 'PERMISO');
    const vacaciones = DAY_OFF_TYPE_OPTIONS.find((option) => option.value === 'VACACIONES');

    expect(permiso?.effects).toEqual([
      'Evita sumar faltas', 'No reduce las horas objetivo', 'Reduce las horas programadas'
    ]);
    expect(permiso?.allowsRange).toBe(false);
    expect(vacaciones?.allowsRange).toBe(true);
  });
});
