package pe.albrugroup.rrhh_service.service;

import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.springframework.stereotype.Service;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoAntiguedadResponse;
import pe.albrugroup.rrhh_service.usecase.IEmpleado;

import java.time.format.DateTimeFormatter;
import java.io.ByteArrayOutputStream;
import java.util.List;

@Service
@RequiredArgsConstructor
public class EmpleadoAntiguedadExcelService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String[] HEADERS = {
            "Fecha primer contrato", "Nombres", "Apellidos", "Tipo documento",
            "Número de documento", "Rol principal"
    };

    private final IEmpleado empleadoService;

    public byte[] generarExcel(String authHeader, String rolPrincipal, Integer anio, Integer mes) {
        List<EmpleadoAntiguedadResponse> empleados = empleadoService.listarReporteAntiguedad(
                authHeader, rolPrincipal, anio, mes);
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100);
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
                SXSSFSheet sheet = workbook.createSheet("Antigüedad");
                sheet.trackAllColumnsForAutoSizing();
                CellStyle headerStyle = crearHeaderStyle(workbook);

                Row header = sheet.createRow(0);
                for (int i = 0; i < HEADERS.length; i++) {
                    var cell = header.createCell(i);
                    cell.setCellValue(HEADERS[i]);
                    cell.setCellStyle(headerStyle);
                }

                int rowIndex = 1;
                for (EmpleadoAntiguedadResponse empleado : empleados) {
                    Row row = sheet.createRow(rowIndex++);
                    row.createCell(0).setCellValue(empleado.getFechaPrimerContrato() == null
                            ? "" : empleado.getFechaPrimerContrato().format(DATE_FORMAT));
                    row.createCell(1).setCellValue(safe(empleado.getNombres()));
                    row.createCell(2).setCellValue(safe(empleado.getApellidos()));
                    row.createCell(3).setCellValue(empleado.getTipoDocumento() == null
                            ? "" : empleado.getTipoDocumento().name());
                    row.createCell(4).setCellValue(safe(empleado.getNumeroDocumento()));
                    row.createCell(5).setCellValue(safe(empleado.getRolPrincipal()));
                }

                for (int i = 0; i < HEADERS.length; i++) {
                    sheet.autoSizeColumn(i);
                }
                workbook.write(outputStream);
                outputStream.flush();
                return outputStream.toByteArray();
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("No se pudo generar el reporte de antigüedad", exception);
        }
    }

    private CellStyle crearHeaderStyle(SXSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
