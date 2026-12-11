package pe.albrugroup.rrhh_service.service.mapper;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import pe.albrugroup.rrhh_service.entity.Empleado;
import pe.albrugroup.rrhh_service.entity.request.empleado.*;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleoResumenResponse;

/**
 * Mapea el EMPLEO. Los datos personales se leen via los delegados de {@link Empleado}
 * y se escriben con {@link PersonaMapper}.
 */
@Mapper(componentModel = "spring")
public interface EmpleadoMapper {

    /** Solo los campos propios del empleo (origen, financieros). */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "persona", ignore = true)
    @Mapping(target = "contratos", ignore = true)
    @Mapping(target = "empresaContratista", ignore = true)
    @Mapping(target = "estadoOperativo", ignore = true)
    @Mapping(target = "compania", ignore = true)
    @Mapping(target = "celularCorporativo", ignore = true)
    @Mapping(target = "correoCorporativo", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Empleado toEntity(RegistrarEmpleadoRequest request);

    @Mapping(target = "idEmpresaContratista", source = "empresaContratista.id")
    @Mapping(target = "empresaContratista", source = "empresaContratista.nombre")
    @Mapping(target = "otrosEmpleos", ignore = true)
    EmpleadoResponse toResponse(Empleado entity);

    @Mapping(target = "idEmpleado", source = "id")
    @Mapping(target = "idEmpresaContratista", source = "empresaContratista.id")
    @Mapping(target = "empresaContratista", source = "empresaContratista.nombre")
    EmpleoResumenResponse toResumen(Empleado entity);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "persona", ignore = true)
    @Mapping(target = "contratos", ignore = true)
    @Mapping(target = "empresaContratista", ignore = true)
    @Mapping(target = "estadoOperativo", ignore = true)
    @Mapping(target = "compania", ignore = true)
    @Mapping(target = "origen", ignore = true)
    @Mapping(target = "celularCorporativo", ignore = true)
    @Mapping(target = "correoCorporativo", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateDatosFinancieros(DatosFinancierosRequest request, @MappingTarget Empleado entity);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "persona", ignore = true)
    @Mapping(target = "contratos", ignore = true)
    @Mapping(target = "empresaContratista", ignore = true)
    @Mapping(target = "estadoOperativo", ignore = true)
    @Mapping(target = "compania", ignore = true)
    @Mapping(target = "origen", ignore = true)
    @Mapping(target = "banco", ignore = true)
    @Mapping(target = "cuentaBancaria", ignore = true)
    @Mapping(target = "cuentaInterbancaria", ignore = true)
    @Mapping(target = "cuentaPropia", ignore = true)
    @Mapping(target = "parentesco", ignore = true)
    @Mapping(target = "celularTransferencia", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateDatosContactoCorporativo(DatosContactoCorporativoRequest request, @MappingTarget Empleado entity);
}
