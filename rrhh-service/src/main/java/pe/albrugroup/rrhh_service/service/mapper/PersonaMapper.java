package pe.albrugroup.rrhh_service.service.mapper;

import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import pe.albrugroup.rrhh_service.entity.Persona;
import pe.albrugroup.rrhh_service.entity.request.empleado.DatosContactoUbicacionRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.DatosPersonalesRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.RegistrarEmpleadoRequest;
import pe.albrugroup.rrhh_service.entity.response.PersonaResponse;

@Mapper(componentModel = "spring")
public interface PersonaMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "empleos", ignore = true)
    @Mapping(target = "listaNegra", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Persona toEntity(RegistrarEmpleadoRequest request);

    /** Actualiza la persona con los datos personales/contacto del alta de un nuevo empleo. */
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "empleos", ignore = true)
    @Mapping(target = "listaNegra", ignore = true)
    @Mapping(target = "numeroDocumento", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateDesdeRegistro(RegistrarEmpleadoRequest request, @MappingTarget Persona persona);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "empleos", ignore = true)
    @Mapping(target = "listaNegra", ignore = true)
    @Mapping(target = "celularPersonal", ignore = true)
    @Mapping(target = "correoPersonal", ignore = true)
    @Mapping(target = "distrito", ignore = true)
    @Mapping(target = "direccion", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateDatosPersonales(DatosPersonalesRequest request, @MappingTarget Persona persona);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "empleos", ignore = true)
    @Mapping(target = "listaNegra", ignore = true)
    @Mapping(target = "nombres", ignore = true)
    @Mapping(target = "apellidos", ignore = true)
    @Mapping(target = "tipoDocumento", ignore = true)
    @Mapping(target = "numeroDocumento", ignore = true)
    @Mapping(target = "nacionalidad", ignore = true)
    @Mapping(target = "fechaNacimiento", ignore = true)
    @Mapping(target = "estadoCivil", ignore = true)
    @Mapping(target = "tieneHijos", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateDatosContactoUbicacion(DatosContactoUbicacionRequest request, @MappingTarget Persona persona);

    @Mapping(target = "empleos", ignore = true)
    PersonaResponse toResponse(Persona persona);
}
