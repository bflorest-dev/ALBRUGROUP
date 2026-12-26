package pe.albrugroup.lead_service.entity.response;

import pe.albrugroup.lead_service.entity.enums.EstadoCumplimientoSemana;

import java.time.LocalDate;
import java.util.List;

/**
 * Comision Semanal del asesor autenticado (mismo calculo que el tab de admin, solo su fila).
 * Semana operativa del proveedor: WIN sabado-viernes, CLARO viernes-jueves. Cuenta como venta la preventa
 * de la semana instalada dentro de la misma semana.
 */
public record MiComisionSemanalResponse(
        DashboardVentaResponse.ProveedorRef proveedor,
        LocalDate semanaInicio,
        LocalDate semanaFin,
        /** true si la semana aun no cierra: el pago puede subir con instalaciones pendientes. */
        boolean enCurso,
        /** Sin contrato el dia siguiente al cierre: el admin no lo incluye en la comision de la semana. */
        boolean excluidoPorBaja,
        LocalDate fechaBaja,
        int ventas,
        int pendientesInstalacion,
        int noCumplen,
        int totalPreventas,
        List<MiComisionMensualResponse.TramoContrato> tramos,
        int diasConContrato,
        boolean prorrateado,
        /** null si no tuvo contrato en la semana. */
        Double cuota,
        boolean cumpleCuota,
        int ventasParaCuota,
        int pagoPorVenta,
        int pago,
        List<Lead> leads
) {
    public record Lead(
            Long idLead,
            String nombreCliente,
            LocalDate fechaPreventa,
            LocalDate fechaInstalacion,
            EstadoCumplimientoSemana estado
    ) {
    }
}
