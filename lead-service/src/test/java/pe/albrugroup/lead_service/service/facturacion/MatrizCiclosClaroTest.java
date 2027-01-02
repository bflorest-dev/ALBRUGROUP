package pe.albrugroup.lead_service.service.facturacion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pe.albrugroup.lead_service.exception.BadRequestException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import static org.assertj.core.api.Assertions.*;

class MatrizCiclosClaroTest {
    @Test
    void cubreCadaDiaConElCicloDeLaMatrizEntregada() {
        int[] esperado = {3,3,4,5,6,8,8,9,11,11,12,14,14,16,16,18,18,19,20,22,22,24,24,25,26,28,28,1,1,1,1};
        for (int dia = 1; dia <= 31; dia++) {
            assertThat(MatrizCiclosClaro.desdeInstalacion(LocalDate.of(2026, 1, dia)).ciclo())
                    .as("instalacion dia %s", dia).isEqualTo(esperado[dia - 1]);
        }
        assertThat(MatrizCiclosClaro.REGLAS).extracting(MatrizCiclosClaro.Regla::ciclo).doesNotHaveDuplicates().hasSize(19);
    }

    @ParameterizedTest
    @CsvSource({
        "2026-12-28,1,2027-01-01,2027-01-19",
        "2026-12-31,2,2027-02-01,2027-02-19",
        "2026-11-14,1,2026-11-16,2026-12-03",
        "2026-02-11,1,2026-02-12,2026-02-28",
        "2028-02-11,1,2028-02-12,2028-02-29",
        "2028-04-11,1,2028-04-12,2028-05-01",
        "2028-04-11,2,2028-05-12,2028-05-30",
        "2027-01-09,2,2027-02-11,2027-03-01",
        "2026-01-09,3,2026-03-11,2026-03-30",
        "2026-04-12,1,2026-04-14,2026-05-01",
        "2026-04-19,1,2026-04-20,2026-05-08",
        "2026-04-24,1,2026-04-25,2026-05-14"
    })
    void calculaFechasSinDeriva(String instalacion, int n, String emision, String pago) {
        LocalDate fecha = LocalDate.parse(instalacion);
        assertThat(MatrizCiclosClaro.emision(fecha,n)).isEqualTo(LocalDate.parse(emision));
        assertThat(MatrizCiclosClaro.vencimiento(fecha,n)).isEqualTo(LocalDate.parse(pago));
    }

    @Test
    void calendarioCompletoNormalYBisiestoNoEmiteVencimientosInvalidos() {
        for (int year : new int[]{2026,2027,2028}) {
            for (int month=1; month<=12; month++) {
                YearMonth mes = YearMonth.of(year,month);
                for (int day=1; day<=mes.lengthOfMonth(); day++) {
                    LocalDate instalacion=mes.atDay(day);
                    for (int n=1;n<=13;n++) {
                        LocalDate pago=MatrizCiclosClaro.vencimiento(instalacion,n);
                        assertThat(pago).isAfterOrEqualTo(MatrizCiclosClaro.emision(instalacion,n));
                        assertThat(pago.getDayOfWeek()).isNotEqualTo(DayOfWeek.SUNDAY);
                    }
                }
            }
        }
    }

    @Test
    void unDomingoTrasladadoDeAbrilSeMantieneEnLaVentanaDeAbril() {
        var regla = MatrizCiclosClaro.desdeCiclo(12);
        assertThat(MatrizCiclosClaro.siguienteMesPago(regla, LocalDate.of(2028,5,1)))
                .isEqualTo(YearMonth.of(2028,4));
    }

    @Test
    void rechazaCiclosYPeriodosNoValidos() {
        assertThatThrownBy(() -> MatrizCiclosClaro.desdeCiclo(2)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> MatrizCiclosClaro.emision(LocalDate.of(2026,1,1),0)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> MatrizCiclosClaro.desdeInstalacion(null)).isInstanceOf(BadRequestException.class);
    }
}
