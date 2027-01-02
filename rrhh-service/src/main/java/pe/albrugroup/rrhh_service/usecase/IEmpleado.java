package pe.albrugroup.rrhh_service.usecase;

import pe.albrugroup.rrhh_service.entity.enums.Banco;
import pe.albrugroup.rrhh_service.entity.enums.CategoriaPersonal;
import pe.albrugroup.rrhh_service.entity.enums.Distrito;
import pe.albrugroup.rrhh_service.entity.enums.EstadoOperativo;
import pe.albrugroup.rrhh_service.entity.enums.Origen;
import pe.albrugroup.rrhh_service.entity.enums.PuestoTrabajo;
import pe.albrugroup.rrhh_service.entity.request.PageRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.CerrarContratoRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.*;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoReporteAsistenciaResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoAntiguedadResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoSueldoResponse;
import pe.albrugroup.rrhh_service.entity.response.ReporteEmpleadoResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoIdentidadResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoRolResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoResponse;
import pe.albrugroup.rrhh_service.entity.response.PersonaResponse;
import pe.albrugroup.rrhh_service.entity.response.PageResponse;

import java.util.List;
import java.time.LocalDate;

public interface IEmpleado {

    PageResponse<EmpleadoResponse> getEmpleados(String q, String dni, String celular, Distrito distrito, Banco banco,
                                                Long idEmpresaContratista, Origen origen, EstadoOperativo estado,
                                                PageRequest pageRequest);
    PageResponse<EmpleadoResponse> getEmpleadoUniversal(String dato, PageRequest pageRequest);
    EmpleadoResponse getEmpleadoDocumento(String documento);
    EmpleadoResponse getEmpleado(Long idEmpleado);
    PersonaResponse getPersonaPorDocumento(String documento);
    EmpleadoResponse registrarEmpleado(RegistrarEmpleadoRequest nuevoEmpleado, Long responsableId);
    void registrarEmpleados(List<RegistrarEmpleadoRequest> nuevosEmpleados, Long responsableId);
    EmpleadoResponse actualizarDatosPersonales(Long idEmpleado, DatosPersonalesRequest datosPersonales, String authHeader);
    EmpleadoResponse actualizarContactoUbicacion(Long idEmpleado, DatosContactoUbicacionRequest datosContactoUbicacion);
    EmpleadoResponse actualizarDatosFinancieros(Long idEmpleado, DatosFinancierosRequest datosFinancieros);
    EmpleadoResponse actualizarContactoCorporativo(Long idEmpleado, DatosContactoCorporativoRequest datosCorporativos);
    EmpleadoResponse listaNegraEmpleado(Long idEmpleado, Long responsableId, String authHeader);
    EmpleadoResponse darDeBajaEmpleado(Long idEmpleado, CerrarContratoRequest request, String authHeader);
    List<EmpleadoRolResponse> listarEmpleadosLight(List<CategoriaPersonal> categoriasPersonal,
                                                   List<PuestoTrabajo> puestosTrabajo,
                                                   List<Long> empleadoIds);
    List<EmpleadoIdentidadResponse> listarIdentidadEmpleados(List<Long> empleadoIds);
    List<EmpleadoRolResponse> listarCapacitadores(String authHeader);
    List<EmpleadoRolResponse> listarEmpleadosAsistencia(LocalDate desde, LocalDate hasta,
                                                         List<CategoriaPersonal> categoriasPersonal,
                                                         List<PuestoTrabajo> puestosTrabajo,
                                                         List<Long> empleadoIds);
    List<EmpleadoRolResponse> listarPersonalRecruitment();
    List<EmpleadoReporteAsistenciaResponse> listarEmpleadosReporteAsistencia(int anio, int mes, String authHeader);
    List<EmpleadoAntiguedadResponse> listarReporteAntiguedad(String authHeader,
                                                              String rolPrincipal,
                                                              Integer anio,
                                                              Integer mes);
    List<EmpleadoSueldoResponse> listarReporteSueldos(String authHeader, String rolPrincipal);
    List<ReporteEmpleadoResponse> listarReporteEmpleados(String authHeader);
}
