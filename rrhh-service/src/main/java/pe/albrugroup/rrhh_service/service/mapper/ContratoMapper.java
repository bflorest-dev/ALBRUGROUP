package pe.albrugroup.rrhh_service.service.mapper;

import org.mapstruct.*;
import pe.albrugroup.rrhh_service.entity.Contrato;
import pe.albrugroup.rrhh_service.entity.request.contrato.ActualizarContratoVigenteRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.RegistrarContratoRequest;
import pe.albrugroup.rrhh_service.entity.response.ContratoResponse;

@Mapper(componentModel = "spring")
public interface ContratoMapper {

    Contrato toEntity(RegistrarContratoRequest request);
    @Mapping(source = "empleado.id", target = "idEmpleado")
    ContratoResponse toResponse(Contrato entity);

    @Mapping(target = "puestoTrabajo", ignore = true)
    @Mapping(target = "sueldoBase", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateContrato(ActualizarContratoVigenteRequest request, @MappingTarget Contrato entity);

}
