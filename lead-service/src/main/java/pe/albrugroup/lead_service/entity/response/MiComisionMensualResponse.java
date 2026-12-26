package pe.albrugroup.lead_service.entity.response;

import java.time.LocalDate;
import java.util.List;

/**
 * Comision Mensual del asesor autenticado (mismo calculo que el tab de admin, solo su fila).
 * El mes de comision M paga dos cortes: (M-2) Corte 2 y (M-1) Corte 1; cada corte usa la asistencia y el
 * contrato de su mes base.
 */
public record MiComisionMensualResponse(
        LocalDate mesComision,
        String etiqueta,
        /** true si el mes de comision es el actual: la validez de ventas (morosidad) aun puede cambiar. */
        boolean estimado,
        /** Sin contrato el dia 1 del mes siguiente: el admin no lo incluye en la comision de este mes. */
        boolean excluidoPorBaja,
        LocalDate fechaBaja,
        double comisionBruta,
        double comisionFinal,
        List<Corte> cortes
) {
    public record Corte(
            LocalDate mesCorteBase,
            int numeroCorte,
            String etiqueta,
            String proveedor,
            /** Que ventas valen para el monto: WIN solo Lima, CLARO todas las zonas. */
            String criterioVentasValidas,
            int anioAsistencia,
            int mesAsistencia,
            int ventasTotales,
            int ventasValidas,
            String modalidad,
            List<TramoContrato> tramos,
            int diasMes,
            int diasConContrato,
            boolean prorrateado,
            /** null si no tuvo contrato en el mes del corte. */
            Double cuota,
            boolean cumpleCuota,
            /** Ventas que le faltan para la cuota (0 si ya cumple). */
            int ventasParaCuota,
            double factor,
            List<Tramo> tramosFactor,
            /** Proximo tramo de factor y cuantas ventas le faltan; null si ya esta en el ultimo. */
            Tramo siguienteTramo,
            Integer ventasParaSiguienteTramo,
            double comisionBruta,
            int faltas,
            int pctDsctoFaltas,
            int minutosTardanza,
            int pctDsctoTardanzas,
            double montoDescuento,
            double comisionFinal
    ) {
    }

    public record TramoContrato(String modalidad, LocalDate desde, LocalDate hasta, int dias) {
    }

    public record Tramo(double desde, double factor) {
    }
}
