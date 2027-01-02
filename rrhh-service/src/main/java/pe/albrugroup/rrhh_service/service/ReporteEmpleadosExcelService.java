package pe.albrugroup.rrhh_service.service;

import lombok.RequiredArgsConstructor;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;
import pe.albrugroup.rrhh_service.usecase.IEmpleado;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

@Service
@RequiredArgsConstructor
public class ReporteEmpleadosExcelService {
    private static final String[] HEADERS = {"Nombre de la Agencia", "Nombres", "Apellido Paterno", "Apellido Materno",
            "Correo Personal (Email)", "Celular Personal (Teléfono)", "Tipo de Documento", "Número Documento", "Dirección", "Fecha de Nacimiento"};
    private final IEmpleado empleadoService;

    public byte[] generar(String authHeader) {
        var empleados = empleadoService.listarReporteEmpleados(authHeader);
        try (var workbook = new SXSSFWorkbook(100); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Empleados");
            var headerStyle = workbook.createCellStyle();
            var font = workbook.createFont();
            font.setBold(true);
            headerStyle.setFont(font);
            var dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("dd/mm/yyyy"));
            var header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                var cell = header.createCell(i);
                cell.setCellValue(HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }
            int index = 1;
            for (var empleado : empleados) {
                var row = sheet.createRow(index++);
                String[] values = {empleado.nombreAgencia(), empleado.nombres(), empleado.apellidoPaterno(),
                        empleado.apellidoMaterno(), empleado.correoPersonal(), empleado.celularPersonal(),
                        empleado.tipoDocumento() == null ? null : empleado.tipoDocumento().name(),
                        empleado.numeroDocumento(), empleado.direccion()};
                for (int i = 0; i < values.length; i++) row.createCell(i).setCellValue(values[i] == null ? "" : values[i]);
                var date = row.createCell(9);
                if (empleado.fechaNacimiento() != null) {
                    date.setCellValue(empleado.fechaNacimiento());
                    date.setCellStyle(dateStyle);
                }
            }
            int[] widths = {27, 28, 24, 24, 36, 24, 22, 22, 45, 23};
            for (int i = 0; i < widths.length; i++) sheet.setColumnWidth(i, widths[i] * 256);
            sheet.createFreezePane(0, 1);
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo generar el reporte de empleados", exception);
        }
    }
}
