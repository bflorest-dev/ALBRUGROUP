package pe.albrugroup.lead_service.service;

import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.entity.response.ReporteConversionVentasResponse;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.repository.ReporteConversionVentasQueryRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReporteConversionVentasService {

    private static final ZoneId ZONA_OPERATIVA = ZoneId.of("America/Lima");
    private static final String[] HEADERS = {
            "Proveedor", "Asesor", "Leads gestionados", "Preventas válidas",
            "Ventas", "Comisionados", "% Gestionados → preventas", "% Preventas → ventas",
            "% Ventas → comisionados"
    };

    private final ReporteConversionVentasQueryRepository queryRepository;

    @Value("${billing.planilla.empleados-excluidos:900001,900002,900003,900004,900005,900006,900007,900008,900009,900010,900011,900012,900013,900014,900015,900016,900017,900018,900019,900020,900021,900022,900023,900024,900025,900026,900027,900028,900029,900030,900031,900032,900033,900034,900035,900036,900037,900038,900039,900040,950001,950007,950009,950047}")
    private String empleadosExcluidosReportes;

    @Transactional(readOnly = true)
    public ReporteConversionVentasResponse obtener(Integer anio, Integer mes) {
        YearMonth periodo = resolverPeriodo(anio, mes);
        LocalDate desdeDate = periodo.atDay(1);
        LocalDate hastaDate = periodo.plusMonths(1).atDay(1);
        Instant desde = desdeDate.atStartOfDay(ZONA_OPERATIVA).toInstant();
        Instant hasta = hastaDate.atStartOfDay(ZONA_OPERATIVA).toInstant();

        List<Long> excluidos = idsExcluidos();
        List<Object[]> raw = queryRepository.consultar(desde, hasta, desdeDate, hastaDate, excluidos);
        List<ReporteConversionVentasResponse.Fila> filas = raw.stream()
                .map(this::mapFila)
                .toList();

        long gestionados = filas.stream().mapToLong(ReporteConversionVentasResponse.Fila::gestionados).sum();
        long preventas = filas.stream().mapToLong(ReporteConversionVentasResponse.Fila::preventas).sum();
        long ventas = filas.stream().mapToLong(ReporteConversionVentasResponse.Fila::ventas).sum();
        long comisionados = filas.stream().mapToLong(ReporteConversionVentasResponse.Fila::comisionados).sum();

        return new ReporteConversionVentasResponse(
                periodo.getYear(),
                periodo.getMonthValue(),
                desdeDate,
                hastaDate.minusDays(1),
                new ReporteConversionVentasResponse.Resumen(
                        gestionados,
                        preventas,
                        ventas,
                        comisionados,
                        porcentaje(preventas, gestionados),
                        porcentaje(ventas, preventas),
                        porcentaje(comisionados, ventas)
                ),
                filas
        );
    }

    @Transactional(readOnly = true)
    public byte[] exportarExcel(Integer anio, Integer mes, Long idProveedor) {
        ReporteConversionVentasResponse reporte = filtrarPorProveedor(obtener(anio, mes), idProveedor);
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Conversión ventas");
            sheet.trackAllColumnsForAutoSizing();
            CellStyle headerStyle = headerStyle(workbook);
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                var cell = header.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }
            int index = 1;
            for (var fila : reporte.filas()) {
                Row row = sheet.createRow(index++);
                row.createCell(0).setCellValue(text(fila.nombreProveedor()));
                row.createCell(1).setCellValue(text(fila.nombreAsesor()));
                row.createCell(2).setCellValue(fila.gestionados());
                row.createCell(3).setCellValue(fila.preventas());
                row.createCell(4).setCellValue(fila.ventas());
                row.createCell(5).setCellValue(fila.comisionados());
                row.createCell(6).setCellValue(percent(fila.porcentajeGestionadosAPreventas()));
                row.createCell(7).setCellValue(percent(fila.porcentajePreventasAVentas()));
                row.createCell(8).setCellValue(percent(fila.porcentajeVentasAComisionados()));
            }
            for (int i = 0; i < HEADERS.length; i++) sheet.autoSizeColumn(i);
            workbook.write(output);
            output.flush();
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo generar el reporte de conversión de ventas", exception);
        }
    }

    private ReporteConversionVentasResponse.Fila mapFila(Object[] row) {
        long gestionados = number(row[4]);
        long preventas = number(row[5]);
        long ventas = number(row[6]);
        long comisionados = number(row[7]);
        return new ReporteConversionVentasResponse.Fila(
                row[0] == null ? null : ((Number) row[0]).longValue(),
                row[1] == null ? null : ((Number) row[1]).longValue(),
                text(row[2]),
                text(row[3]),
                gestionados,
                preventas,
                ventas,
                comisionados,
                porcentaje(preventas, gestionados),
                porcentaje(ventas, preventas),
                porcentaje(comisionados, ventas)
        );
    }

    private ReporteConversionVentasResponse filtrarPorProveedor(
            ReporteConversionVentasResponse reporte,
            Long idProveedor
    ) {
        if (idProveedor == null) return reporte;
        List<ReporteConversionVentasResponse.Fila> filas = reporte.filas().stream()
                .filter(fila -> idProveedor.equals(fila.idProveedor()))
                .toList();
        long gestionados = filas.stream().mapToLong(ReporteConversionVentasResponse.Fila::gestionados).sum();
        long preventas = filas.stream().mapToLong(ReporteConversionVentasResponse.Fila::preventas).sum();
        long ventas = filas.stream().mapToLong(ReporteConversionVentasResponse.Fila::ventas).sum();
        long comisionados = filas.stream().mapToLong(ReporteConversionVentasResponse.Fila::comisionados).sum();
        return new ReporteConversionVentasResponse(
                reporte.anio(),
                reporte.mes(),
                reporte.desde(),
                reporte.hasta(),
                new ReporteConversionVentasResponse.Resumen(
                        gestionados,
                        preventas,
                        ventas,
                        comisionados,
                        porcentaje(preventas, gestionados),
                        porcentaje(ventas, preventas),
                        porcentaje(comisionados, ventas)
                ),
                filas
        );
    }

    private YearMonth resolverPeriodo(Integer anio, Integer mes) {
        if (anio == null && mes == null) {
            ZonedDateTime ahora = Instant.now().atZone(ZONA_OPERATIVA);
            return YearMonth.from(ahora);
        }
        if (anio == null || mes == null || mes < 1 || mes > 12 || anio < 2000 || anio > 2200) {
            throw new BadRequestException("El periodo debe indicar un año y un mes validos");
        }
        return YearMonth.of(anio, mes);
    }

    private List<Long> idsExcluidos() {
        if (empleadosExcluidosReportes == null || empleadosExcluidosReportes.isBlank()) return List.of(-1L);
        List<Long> ids = Arrays.stream(empleadosExcluidosReportes.split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .map(value -> {
                    try { return Long.valueOf(value); }
                    catch (NumberFormatException exception) { return null; }
                })
                .filter(value -> value != null)
                .toList();
        return ids.isEmpty() ? List.of(-1L) : ids;
    }

    private BigDecimal porcentaje(long numerador, long denominador) {
        if (denominador == 0) return null;
        return BigDecimal.valueOf(numerador)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominador), 2, RoundingMode.HALF_UP);
    }

    private long number(Object value) { return value == null ? 0L : ((Number) value).longValue(); }
    private String text(Object value) { return value == null || value.toString().isBlank() ? "Sin dato" : value.toString(); }
    private double percent(BigDecimal value) { return value == null ? 0d : value.doubleValue(); }

    private CellStyle headerStyle(SXSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }
}
