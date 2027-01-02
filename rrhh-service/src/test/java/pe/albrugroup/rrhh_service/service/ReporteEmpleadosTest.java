package pe.albrugroup.rrhh_service.service;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import pe.albrugroup.rrhh_service.entity.enums.Documento;
import pe.albrugroup.rrhh_service.entity.response.ReporteEmpleadoResponse;
import pe.albrugroup.rrhh_service.usecase.IEmpleado;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReporteEmpleadosTest {
    @Test
    void separaApellidosYConservaValoresIncompletos() {
        assertThat(EmpleadoService.separarApellidos("Tito Ccoicca"))
                .isEqualTo(new EmpleadoService.ApellidosSeparados("Tito", "Ccoicca"));
        assertThat(EmpleadoService.separarApellidos("Ramírez de la Cruz"))
                .isEqualTo(new EmpleadoService.ApellidosSeparados("Ramírez", "de la Cruz"));
        assertThat(EmpleadoService.separarApellidos("San Martín"))
                .isEqualTo(new EmpleadoService.ApellidosSeparados("San Martín", null));
        assertThat(EmpleadoService.separarApellidos(null))
                .isEqualTo(new EmpleadoService.ApellidosSeparados(null, null));
    }

    @Test
    void exportaDiezColumnasConDocumentoComoTextoYFechaExcel() throws Exception {
        IEmpleado empleados = mock(IEmpleado.class);
        var fila = new ReporteEmpleadoResponse(1L, "Agencia", "Ana", "Tito", "Ccoicca", "ana@example.com",
                "099999999", Documento.DNI, "07263166", "Calle", LocalDate.of(1990, 5, 12));
        when(empleados.listarReporteEmpleados("Bearer test")).thenReturn(List.of(fila));
        byte[] archivo = new ReporteEmpleadosExcelService(empleados).generar("Bearer test");
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(archivo))) {
            var hoja = libro.getSheet("Empleados");
            assertThat(hoja.getRow(0).getLastCellNum()).isEqualTo((short) 10);
            assertThat(hoja.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Nombre de la Agencia");
            assertThat(hoja.getRow(1).getCell(7).getStringCellValue()).isEqualTo("07263166");
            assertThat(hoja.getRow(1).getCell(5).getStringCellValue()).isEqualTo("099999999");
            assertThat(hoja.getRow(1).getCell(9).getLocalDateTimeCellValue().toLocalDate())
                    .isEqualTo(LocalDate.of(1990, 5, 12));
        }
    }
}
