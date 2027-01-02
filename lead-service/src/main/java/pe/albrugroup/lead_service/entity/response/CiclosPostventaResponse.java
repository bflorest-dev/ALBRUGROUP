package pe.albrugroup.lead_service.entity.response;

import pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion;
import java.time.LocalDate;
import java.util.List;

public record CiclosPostventaResponse(LocalDate fechaGestion, List<ProveedorCiclos> proveedores) {
    public record ProveedorCiclos(Long idProveedor, String proveedor, TipoReglaFacturacion tipoRegla,
                                 Integer cicloSugerido, List<Ciclo> ciclos) { }
    public record Ciclo(int ciclo, int diaVencimientoNominal, LocalDate proximoVencimiento) { }
}
