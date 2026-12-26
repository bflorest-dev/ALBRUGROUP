package pe.albrugroup.rrhh_service.usecase;

import org.springframework.stereotype.Component;
import pe.albrugroup.rrhh_service.entity.request.PageRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.ActualizarContratoVigenteRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.RegistrarContratoRequest;
import pe.albrugroup.rrhh_service.entity.response.ContratoResponse;
import pe.albrugroup.rrhh_service.entity.response.MiCategoriaPersonalResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoBancoResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoPlanillaResponse;
import pe.albrugroup.rrhh_service.entity.response.ModalidadMesResponse;
import pe.albrugroup.rrhh_service.entity.response.PageResponse;

import java.time.YearMonth;
import java.util.List;

public interface IContrato {

    PageResponse<ContratoResponse> listarContratosEmpleado(Long idEmpleado, PageRequest pageRequest);
    ContratoResponse getContratoVigente(Long idEmpleado);
    MiCategoriaPersonalResponse getMiCategoriaPersonal(Long idEmpleado);
    ContratoResponse actualizarContratoVigente(Long idEmpleado, ActualizarContratoVigenteRequest request, String authHeader);
    ContratoResponse actualizarContrato(Long contratoId, ActualizarContratoVigenteRequest request, String authHeader);

    ContratoResponse registrarContrato(Long idEmpleado, RegistrarContratoRequest nuevoContrato, String authHeader, Long responsableId);
    void registrarContratos(List<Long> idEmpleados, List<RegistrarContratoRequest> nuevosContratosVigentes, String authHeader, Long responsableId);
    List<EmpleadoPlanillaResponse> listarEmpleadosPlanilla(YearMonth periodo, Long idEmpresaContratista);
    EmpleadoBancoResponse obtenerDatosBancarios(Long idEmpleado);
    List<ModalidadMesResponse> listarModalidadesMes(List<Long> idEmpleados, YearMonth periodo);
}
