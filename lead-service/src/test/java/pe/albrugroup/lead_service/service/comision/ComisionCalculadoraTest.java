package pe.albrugroup.lead_service.service.comision;

import org.junit.jupiter.api.Test;
import pe.albrugroup.lead_service.service.ComisionIntegracionClient.DiaCumplimiento;
import pe.albrugroup.lead_service.service.ComisionIntegracionClient.ModalidadMes;
import pe.albrugroup.lead_service.service.ComisionIntegracionClient.ModalidadMes.Tramo;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.FaltasTardanzas;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.ResultadoMensual;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.ResultadoSemanal;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reglas de comision (unica fuente: admin y "Mi comision" usan esta clase). Los valores esperados salieron de
 * ejecutar las funciones originales del front de admin ({@code calcularComisionAsesor}, {@code calcularAsesor},
 * {@code resumirFaltasTardanzas}) sobre estos mismos casos, antes de mover el calculo al backend.
 */
class ComisionCalculadoraTest {

    private static final double EPS = 1e-6;

    private static Tramo t(String mod, String desde, String hasta, int dias) {
        return new Tramo(mod, LocalDate.parse(desde), LocalDate.parse(hasta), dias);
    }

    private static ModalidadMes mes(int diasMes, int diasConContrato, Tramo... tramos) {
        return new ModalidadMes(1L, diasMes, diasConContrato, List.of(tramos));
    }

    private static ResultadoMensual mensual(int totales, int validas, int faltas, int retraso, ModalidadMes m) {
        return ComisionCalculadora.calcularMensual(totales, validas, m,
                new FaltasTardanzas(faltas, faltas, 0, 0, retraso, 0));
    }

    private static void assertMensual(ResultadoMensual r, Double cuota, boolean cumple, double factor, double bruta,
                                      int pF, int pT, double fin, String modalidad, boolean prorrateado) {
        if (cuota == null) assertNull(r.cuota()); else assertEquals(cuota, r.cuota(), EPS);
        assertEquals(cumple, r.cumpleCuota());
        assertEquals(factor, r.factor(), EPS);
        assertEquals(bruta, r.comisionBruta(), EPS);
        assertEquals(pF, r.pctDsctoFaltas());
        assertEquals(pT, r.pctDsctoTardanzas());
        assertEquals(fin, r.comisionFinal(), EPS);
        assertEquals(modalidad, r.modalidad());
        assertEquals(prorrateado, r.prorrateado());
    }

    @Test
    void mensualFullTimeMesCompleto() {
        assertMensual(mensual(85, 70, 0, 0, mes(30, 30, t("FULL_TIME", "2026-11-01", "2026-11-30", 30))),
                60.0, true, 10, 700, 0, 0, 700, "FULL_TIME", false);
    }

    @Test
    void mensualCambioPartTimeAFullTime() {
        assertMensual(mensual(52, 40, 2, 95, mes(31, 31,
                        t("PART_TIME", "2026-10-01", "2026-10-10", 10), t("FULL_TIME", "2026-10-11", "2026-10-31", 21))),
                50.322581, true, 5, 200, 25, 10, 130, "FULL_TIME", true);
    }

    @Test
    void mensualMedioMesConDescuentoTotal() {
        assertMensual(mensual(25, 25, 4, 210, mes(30, 15, t("SEMI_FULL", "2026-11-16", "2026-11-30", 15))),
                20.0, true, 5, 125, 100, 50, 0, "SEMI_FULL", true);
    }

    @Test
    void mensualSinLlegarACuota() {
        assertMensual(mensual(79, 79, 0, 59, mes(30, 30, t("SUPER_FULL", "2026-11-01", "2026-11-30", 30))),
                80.0, false, 0, 0, 0, 0, 0, "SUPER_FULL", false);
    }

    @Test
    void mensualProrrateoConDecimales() {
        assertMensual(mensual(51, 33, 1, 60, mes(31, 31,
                        t("PART_TIME", "2026-10-01", "2026-10-20", 20), t("SUPER_FULL", "2026-10-21", "2026-10-31", 11))),
                47.741935, true, 5, 165, 10, 5, 140.25, "PART_TIME", true);
    }

    @Test
    void mensualIngresoTardioConCambio() {
        assertMensual(mensual(44, 30, 3, 200, mes(31, 25,
                        t("SEMI_FULL", "2026-10-07", "2026-10-15", 9), t("FULL_TIME", "2026-10-16", "2026-10-31", 16))),
                42.580645, true, 5, 150, 50, 50, 0, "FULL_TIME", true);
    }

    @Test
    void mensualSinContrato() {
        assertMensual(mensual(40, 40, 0, 0, mes(31, 0)), null, false, 0, 0, 0, 0, 0, null, false);
    }

    private static ResultadoSemanal semanal(int ventas, String inicio, String fin, Map<YearMonth, ModalidadMes> meses) {
        LocalDate desde = LocalDate.parse(inicio);
        LocalDate hasta = LocalDate.parse(fin);
        Map<LocalDate, String> porDia = new HashMap<>();
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) {
            String mod = ComisionCalculadora.modalidadEnDia(meses.get(YearMonth.from(d)), d);
            if (mod != null) porDia.put(d, mod);
        }
        return ComisionCalculadora.calcularSemanal(ventas, desde, hasta, porDia);
    }

    private static void assertSemanal(ResultadoSemanal r, Double cuota, boolean cumple, int pago, int dias,
                                      boolean prorrateado, int tramos) {
        if (cuota == null) assertNull(r.cuota()); else assertEquals(cuota, r.cuota(), EPS);
        assertEquals(cumple, r.cumpleCuota());
        assertEquals(pago, r.pago());
        assertEquals(dias, r.diasConContrato());
        assertEquals(prorrateado, r.prorrateado());
        assertEquals(tramos, r.tramos().size());
    }

    @Test
    void semanalFullTimeCompleta() {
        assertSemanal(semanal(21, "2026-12-12", "2026-12-18",
                        Map.of(YearMonth.of(2026, 12), mes(31, 31, t("FULL_TIME", "2026-12-01", "2026-12-31", 31)))),
                21.0, true, 147, 7, false, 1);
    }

    @Test
    void semanalCambioDeModalidad() {
        assertSemanal(semanal(18, "2026-12-12", "2026-12-18", Map.of(YearMonth.of(2026, 12), mes(31, 31,
                        t("PART_TIME", "2026-12-01", "2026-12-14", 14), t("FULL_TIME", "2026-12-15", "2026-12-31", 17)))),
                18.0, true, 126, 7, true, 2);
    }

    @Test
    void semanalIngresoAMitadDeSemana() {
        assertSemanal(semanal(11, "2026-12-12", "2026-12-18",
                        Map.of(YearMonth.of(2026, 12), mes(31, 17, t("SEMI_FULL", "2026-12-14", "2026-12-30", 17)))),
                11.428571, false, 0, 5, true, 1);
    }

    @Test
    void semanalQueCruzaDeMes() {
        assertSemanal(semanal(25, "2026-11-28", "2026-12-04", Map.of(
                        YearMonth.of(2026, 11), mes(30, 30, t("SUPER_FULL", "2026-11-01", "2026-11-30", 30)),
                        YearMonth.of(2026, 12), mes(31, 31, t("SUPER_FULL", "2026-12-01", "2026-12-31", 31)))),
                25.0, true, 175, 7, false, 1);
    }

    private static DiaCumplimiento dia(String fecha, boolean laborable, boolean forzada, String entrada,
                                       boolean tardanza, Integer retraso, Integer tard) {
        return new DiaCumplimiento(LocalDate.parse(fecha), laborable, forzada,
                entrada == null ? null : LocalTime.parse(entrada), tardanza, retraso, tard);
    }

    @Test
    void faltasYTardanzasConLasReglasDeAsistencia() {
        FaltasTardanzas r = ComisionCalculadora.resumirFaltasTardanzas(List.of(
                dia("2026-11-02", true, false, "09:07", true, 7, 3),
                dia("2026-11-03", true, true, "09:00", false, 0, 0),
                dia("2026-11-04", true, false, null, false, null, null),
                dia("2026-11-05", false, false, null, false, null, null),
                dia("2026-11-06", true, false, "09:03", false, 3, 0),
                dia("2026-11-20", true, false, null, false, null, null),
                dia("2026-11-25", true, false, null, false, null, null)
        ), LocalDate.parse("2026-11-20"));
        assertEquals(new FaltasTardanzas(2, 1, 1, 1, 10, 3), r);
    }

    @Test
    void bajaMensualSinContratoElDia1DelMesSiguiente() {
        YearMonth dic = YearMonth.of(2026, 12);
        assertFalse(ComisionCalculadora.excluidoPorBajaMensual(null, dic), "rrhh no lo devolvio: no se excluye");
        assertFalse(ComisionCalculadora.excluidoPorBajaMensual(
                mes(31, 31, t("FULL_TIME", "2026-12-01", "2026-12-31", 31)), dic));
        assertTrue(ComisionCalculadora.excluidoPorBajaMensual(
                mes(31, 10, t("FULL_TIME", "2026-12-05", "2026-12-14", 10)), dic), "reingreso despues del dia 1");
        assertTrue(ComisionCalculadora.excluidoPorBajaMensual(mes(31, 0), dic));
        assertEquals(LocalDate.parse("2026-11-20"), ComisionCalculadora.ultimoDiaConContrato(java.util.Arrays.asList(
                mes(30, 20, t("PART_TIME", "2026-11-01", "2026-11-20", 20)),
                null,
                mes(31, 0))));
    }

    @Test
    void bajaSemanalSinContratoElDiaSiguienteAlCierre() {
        LocalDate inicio = LocalDate.parse("2026-11-27");
        LocalDate fin = inicio.plusDays(6);
        Map<YearMonth, ModalidadMes> porMes = new HashMap<>();
        porMes.put(YearMonth.of(2026, 11), mes(30, 30, t("SEMI_FULL", "2026-11-01", "2026-11-30", 30)));
        porMes.put(YearMonth.of(2026, 12), mes(31, 2, t("SEMI_FULL", "2026-12-01", "2026-12-02", 2)));
        Map<LocalDate, String> dias = ComisionCalculadora.modalidadPorDia(porMes, inicio, fin.plusDays(1));
        assertTrue(ComisionCalculadora.excluidoPorBajaSemanal(dias, fin));
        assertEquals(LocalDate.parse("2026-12-02"), ComisionCalculadora.fechaBajaSemanal(dias));

        porMes.put(YearMonth.of(2026, 12), mes(31, 31, t("SEMI_FULL", "2026-12-01", "2026-12-31", 31)));
        Map<LocalDate, String> sigue = ComisionCalculadora.modalidadPorDia(porMes, inicio, fin.plusDays(1));
        assertFalse(ComisionCalculadora.excluidoPorBajaSemanal(sigue, fin));
    }

    @Test
    void ventasValidasYVentasParaCuota() {
        assertEquals(3, ComisionCalculadora.ventasValidasMensual("WIN", 3, 9));
        assertEquals(9, ComisionCalculadora.ventasValidasMensual("CLARO", 3, 9));
        assertEquals(0, ComisionCalculadora.ventasParaCuota(null, false, 5));
        assertEquals(0, ComisionCalculadora.ventasParaCuota(14.0, true, 20));
        assertEquals(10, ComisionCalculadora.ventasParaCuota(14.285714, false, 5));
    }
}
