package pe.albrugroup.lead_service.entity.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ReporteConversionVentasResponse(
        Integer anio,
        Integer mes,
        LocalDate desde,
        LocalDate hasta,
        Resumen resumen,
        List<Fila> filas
) {

    public record Resumen(
            long gestionados,
            long preventas,
            long ventas,
            long comisionados,
            BigDecimal porcentajeGestionadosAPreventas,
            BigDecimal porcentajePreventasAVentas,
            BigDecimal porcentajeVentasAComisionados
    ) { }

    public record Fila(
            Long idAsesor,
            Long idProveedor,
            String nombreProveedor,
            String nombreAsesor,
            long gestionados,
            long preventas,
            long ventas,
            long comisionados,
            BigDecimal porcentajeGestionadosAPreventas,
            BigDecimal porcentajePreventasAVentas,
            BigDecimal porcentajeVentasAComisionados
    ) { }
}
