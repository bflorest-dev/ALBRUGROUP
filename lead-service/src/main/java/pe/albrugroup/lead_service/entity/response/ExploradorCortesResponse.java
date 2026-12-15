package pe.albrugroup.lead_service.entity.response;

import java.time.LocalDate;
import java.util.List;

/** Cortes disponibles para POSTVENTA / COBRANZA de un proveedor, con su cantidad de leads. */
public record ExploradorCortesResponse(List<Corte> cortes, long sinCorte) {
    public record Corte(LocalDate mesCorteBase, Integer numeroCorteBase, long cantidad) {}
}
