package pe.albrugroup.lead_service.entity.response;

import java.util.List;
import java.util.Map;

/**
 * Pagina del Explorador. {@code content}: una fila por lead (clave = nombre de la columna,
 * mas "id"). {@code grupos}: conteo por valor de la columna de agrupacion (vacio si no se agrupa),
 * en el mismo orden en que aparecen las filas.
 */
public record ExploradorLeadsPageResponse(
        List<Map<String, Object>> content,
        long totalElements,
        int page,
        int size,
        List<Grupo> grupos
) {
    public record Grupo(String valor, long cantidad) {}
}
