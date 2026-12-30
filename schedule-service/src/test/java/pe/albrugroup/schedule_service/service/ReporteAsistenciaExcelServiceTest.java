package pe.albrugroup.schedule_service.service;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import pe.albrugroup.schedule_service.entity.request.asistencia.EmpleadoExportInfo;
import pe.albrugroup.schedule_service.entity.request.asistencia.ExportReporteAsistenciaRequest;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleDiaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleEmpleadoResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoResumenEmpleadoResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoResumenResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.MetricasAsistenciaResponse;
import pe.albrugroup.schedule_service.usecase.IAsistencia;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ReporteAsistenciaExcelServiceTest {

    @Test
    void exportaBalancesNegativosComoDuracionesQueExcelPuedeSumar() throws Exception {
        var fecha = LocalDate.of(2026, 12, 1);
        var dia = CumplimientoDetalleDiaResponse.builder().fecha(fecha).build();
        var resumenResponse = CumplimientoResumenResponse.builder()
                .empleados(List.of(CumplimientoResumenEmpleadoResponse.builder().idEmpleado(1L).build()))
                .build();
        var detalle = CumplimientoDetalleResponse.builder()
                .empleados(List.of(CumplimientoDetalleEmpleadoResponse.builder().idEmpleado(1L).dias(List.of(dia))
                        .metricas(new MetricasAsistenciaResponse(
                                1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 480, 480, 360, 300, -42, -1742))
                        .build()))
                .build();
        var asistencia = (IAsistencia) Proxy.newProxyInstance(
                IAsistencia.class.getClassLoader(),
                new Class<?>[]{IAsistencia.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getCumplimientoResumen" -> resumenResponse;
                    case "getCumplimientoDetalle" -> detalle;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var request = new ExportReporteAsistenciaRequest(fecha, fecha,
                List.of(new EmpleadoExportInfo(1L, "Empleado de prueba", "", "", "")));

        var resultado = new ByteArrayOutputStream();
        new ReporteAsistenciaExcelService(asistencia).generarExcel(request).writeTo(resultado);

        try (var excel = new XSSFWorkbook(new ByteArrayInputStream(resultado.toByteArray()))) {
            assertThat(excel.isDate1904()).isTrue();
            var resumen = excel.getSheet("Resumen");
            assertThat(resumen.getCTWorksheet().getAutoFilter().getRef()).isEqualTo("A1:P2");
            var fila = resumen.getRow(1);
            var marcacional = fila.getCell(11);
            var operacional = fila.getCell(12);
            assertThat(marcacional.getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(operacional.getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(marcacional.getCellStyle().getDataFormatString()).contains("[h]");
            assertThat(operacional.getCellStyle().getDataFormatString()).isEqualTo(marcacional.getCellStyle().getDataFormatString());
            assertThat(marcacional.getNumericCellValue() * 1440).isCloseTo(-42, within(0.000001));
            assertThat(operacional.getNumericCellValue() * 1440).isCloseTo(-1742, within(0.000001));
            var suma = resumen.createRow(2).createCell(11);
            suma.setCellFormula("SUM(L2:M2)");
            assertThat(excel.getCreationHelper().createFormulaEvaluator().evaluate(suma).getNumberValue() * 1440)
                    .isCloseTo(-1784, within(0.000001));
            assertThat(excel.getSheet("Detalle").getRow(1).getCell(2).getStringCellValue()).isEqualTo("01/12/2026");
        }
    }
}
