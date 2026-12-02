import '@angular/compiler';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { AdminRrhhService } from './admin-rrhh.service';

describe('AdminRrhhService', () => {
  it('consulta empresas contratistas activas por defecto', () => {
    TestBed.configureTestingModule({
      providers: [AdminRrhhService, provideHttpClient(), provideHttpClientTesting()]
    });

    const service = TestBed.inject(AdminRrhhService);
    const http = TestBed.inject(HttpTestingController);

    service.listarEmpresasContratistas().subscribe();

    const httpRequest = http.expectOne((pending) => pending.url.endsWith('/rrhh/empresas-contratistas'));
    expect(httpRequest.request.method).toBe('GET');
    expect(httpRequest.request.params.get('activo')).toBe('true');
    httpRequest.flush([]);
    http.verify();
  });

  it('envía la fecha de fin al dar de baja un empleado', () => {
    TestBed.configureTestingModule({
      providers: [AdminRrhhService, provideHttpClient(), provideHttpClientTesting()]
    });

    const service = TestBed.inject(AdminRrhhService);
    const http = TestBed.inject(HttpTestingController);
    const request = { fechaFin: '2026-09-30' };

    service.darDeBaja(42, request).subscribe();

    const httpRequest = http.expectOne((pending) => pending.url.endsWith('/rrhh/empleados/42/baja'));
    expect(httpRequest.request.method).toBe('POST');
    expect(httpRequest.request.body).toEqual(request);
    httpRequest.flush({ id: 42 });
    http.verify();
  });

  it('actualiza un contrato por su id', () => {
    TestBed.configureTestingModule({
      providers: [AdminRrhhService, provideHttpClient(), provideHttpClientTesting()]
    });

    const service = TestBed.inject(AdminRrhhService);
    const http = TestBed.inject(HttpTestingController);
    const request = {
      categoriaPersonal: 'ESTRUCTURAL' as const,
      regimen: 'PLANILLA',
      modalidad: 'FULL_TIME',
      sueldoBase: 1500,
      fechaInicio: '2026-01-01',
      fechaFin: '2026-06-30'
    };

    service.actualizarContrato(18, request).subscribe();

    const httpRequest = http.expectOne((pending) => pending.url.endsWith('/rrhh/contratos/18'));
    expect(httpRequest.request.method).toBe('PUT');
    expect(httpRequest.request.body).toEqual(request);
    httpRequest.flush({ id: 18 });
    http.verify();
  });
});
