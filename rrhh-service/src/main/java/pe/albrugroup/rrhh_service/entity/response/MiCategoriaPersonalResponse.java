package pe.albrugroup.rrhh_service.entity.response;

import pe.albrugroup.rrhh_service.entity.enums.CategoriaPersonal;

/**
 * Categoria del contrato vigente del propio empleado (null si no tiene contrato vigente). Solo expone la
 * categoria: la usa "Mi horario" para elegir que balance mostrar (OPERATIVO = operacional, resto = marcacional).
 */
public record MiCategoriaPersonalResponse(CategoriaPersonal categoriaPersonal) {
}
