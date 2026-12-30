package pe.albrugroup.schedule_service.service;

import org.junit.jupiter.api.Test;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleDiaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.MetricasAsistenciaResponse;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MetricasAsistenciaTest {

    @Test
    void distingueLosBalancesYCuentaSoloLosDeficitsDeCadaDiaHastaHoy() {
        LocalDate hoy = LocalDate.of(2026, 12, 5);
        var dias = List.of(
                dia(hoy.minusDays(4)).horaEntradaAsistencia(LocalTime.of(8, 10)).tardanza(true)
                        .minutosRetrasoDia(10).minutosTardanzaDia(6)
                        .minutosTrabajadosMarcacion(450).minutosTrabajados(420).build(),
                dia(hoy.minusDays(3)).horaEntradaAsistencia(LocalTime.of(8, 0))
                        .minutosTrabajadosMarcacion(540).minutosTrabajados(510).build(),
                dia(hoy.minusDays(2)).horaEntradaAsistencia(LocalTime.of(8, 10)).salidaForzada(true)
                        .tardanza(true).build(),
                dia(hoy.minusDays(1)).laborable(false).tipoDiaNoLaborable("PERMISO").build(),
                dia(hoy).build(),
                dia(hoy.plusDays(1)).build()
        );

        var metricas = MetricasAsistenciaResponse.desdeDias(dias, hoy);

        assertThat(metricas.presentes()).isEqualTo(2);
        assertThat(metricas.faltas()).isEqualTo(1);
        assertThat(metricas.faltasSinSalida()).isEqualTo(1);
        assertThat(metricas.tardanzas()).isEqualTo(1);
        assertThat(metricas.minutosTardanza()).isEqualTo(6);
        assertThat(metricas.permisos()).isEqualTo(1);
        assertThat(metricas.objetivo()).isEqualTo(6 * 480);
        assertThat(metricas.programadas()).isEqualTo(5 * 480);
        assertThat(metricas.marcacionales()).isEqualTo(990);
        assertThat(metricas.operativas()).isEqualTo(930);
        assertThat(metricas.balanceMarcacional()).isEqualTo(-990);
        assertThat(metricas.balanceOperacional()).isEqualTo(-1020);
    }

    private CumplimientoDetalleDiaResponse.CumplimientoDetalleDiaResponseBuilder dia(LocalDate fecha) {
        return CumplimientoDetalleDiaResponse.builder()
                .fecha(fecha).laborable(true).minutosObjetivoDia(480).minutosProgramadoDia(480);
    }
}
