package pe.albrugroup.lead_service.entity.response;

import java.time.LocalDate;
import java.util.List;

/**
 * Comision Mensual de todos los asesores (tab de admin). Mismo calculo que "Mi comision" del asesor
 * ({@code ComisionCalculadora}); los montos ya vienen redondeados a 2 decimales por corte y los totales son
 * la suma de esos montos, igual que en "Mi comision".
 */
public record ComisionMensualAdminResponse(
        LocalDate mesComision,
        List<Corte> cortes,
        /** Asesores con ventas en los cortes pero sin contrato el dia 1 del mes siguiente: no aparecen en los cortes. */
        List<Excluido> excluidosPorBaja,
        List<Total> totalesWin,
        List<Total> totalesClaro
) {

    public record Corte(
            LocalDate mesCorteBase,
            Integer numeroCorteBase,
            String etiqueta,
            Integer mesAsistencia,
            Integer anioAsistencia,
            List<Asesor> asesoresWin,
            List<Asesor> asesoresClaro
    ) {
    }

    public record Asesor(
            Long idAsesor,
            String nombreAsesor,
            int ventasTotales,
            int ventasValidas,
            /** Modalidad con mas dias en el mes; null sin contrato. */
            String modalidad,
            List<MiComisionMensualResponse.TramoContrato> tramos,
            int diasMes,
            int diasConContrato,
            boolean prorrateado,
            /** Cuota prorrateada exacta; null si no hubo contrato en el mes. */
            Double cuotaEfectiva,
            boolean cumpleCuota,
            double factor,
            double comisionBruta,
            int faltas,
            int pctDsctoFaltas,
            /** Minutos de retraso del mes SIN tolerancia (en la web: "Tardanza"). */
            int minutosTardanza,
            int pctDsctoTardanzas,
            double comisionFinal
    ) {
    }

    public record Excluido(Long idAsesor, String nombreAsesor, LocalDate fechaBaja) {
    }

    /** Total del asesor en un proveedor: suma de sus cortes (montos redondeados). */
    public record Total(Long idAsesor, String nombreAsesor, double comisionBruta, double comisionFinal) {
    }
}
