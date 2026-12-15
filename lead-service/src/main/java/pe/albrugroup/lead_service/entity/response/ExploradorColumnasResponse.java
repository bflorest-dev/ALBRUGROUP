package pe.albrugroup.lead_service.entity.response;

import java.util.List;

/** Catalogo de columnas de una vista, agrupado por significado, mas las de por defecto. */
public record ExploradorColumnasResponse(
        List<GrupoColumnas> grupos,
        List<String> porDefecto,
        String ordenPorDefecto
) {
    public record GrupoColumnas(String grupo, String label, List<Columna> columnas) {}

    public record Columna(String key, String label, String tipo, boolean agrupable) {}
}
