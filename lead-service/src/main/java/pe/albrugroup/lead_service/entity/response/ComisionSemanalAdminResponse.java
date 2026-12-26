package pe.albrugroup.lead_service.entity.response;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Comision Semanal de todos los asesores de un proveedor (tab de admin). Mismo calculo que "Mi comision"
 * del asesor ({@code ComisionCalculadora}). Semana operativa: WIN sabado-viernes, CLARO viernes-jueves.
 */
public record ComisionSemanalAdminResponse(
        DashboardVentaResponse.ProveedorRef proveedor,
        LocalDate semanaInicio,
        LocalDate semanaFin,
        boolean enCurso,
        /** Cuota semanal por modalidad (para mostrar la regla). */
        Map<String, Integer> cuotasPorModalidad,
        int pagoPorVenta,
        /** Asesores con al menos una venta misma semana, sin los excluidos por baja; ordenados por pago. */
        List<Asesor> asesores,
        List<Excluido> excluidosPorBaja,
        /** Ventas misma semana sin asesor de preventa: no se comisionan. */
        int ventasSinAsesor,
        int totalVentas,
        int totalPago,
        int asesoresQueCumplen
) {

    public record Asesor(
            Long idAsesor,
            String nombreAsesor,
            int ventas,
            List<MiComisionMensualResponse.TramoContrato> tramos,
            int diasConContrato,
            boolean prorrateado,
            /** Cuota prorrateada exacta; null si no tuvo contrato en la semana. */
            Double cuota,
            boolean cumpleCuota,
            int pago
    ) {
    }

    public record Excluido(Long idAsesor, String nombreAsesor, LocalDate fechaBaja) {
    }
}
