package pe.albrugroup.lead_service.service.comision;

import pe.albrugroup.lead_service.service.ComisionIntegracionClient.DiaCumplimiento;
import pe.albrugroup.lead_service.service.ComisionIntegracionClient.ModalidadMes;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Calculo puro de Comision Mensual y Comision Semanal: UNICA fuente del calculo. La usan los tabs de admin
 * ({@code ComisionAdminService}) y "Mi comision" del asesor ({@code MiComisionService}); el frontend solo
 * muestra lo que devuelve el backend. Nacio como port 1:1 del calculo que vivia en los facades de admin
 * (admin-comision-venta.facade.ts / preventa-instalacion.facade.ts, ya eliminado).
 * La matriz es la de reworks/MatrizComicionesMensuales.txt. Un cambio de regla se hace SOLO aca.
 */
public final class ComisionCalculadora {

    private ComisionCalculadora() {
    }

    // ── Matriz mensual ──

    public record Tier(int desde, Integer hasta, double factor) {
    }

    public record ModalidadConfig(int cuota, List<Tier> tiers) {
    }

    record PenalidadFaltas(int faltas, int descuento) {
    }

    record PenalidadTardanzas(int desdeMin, Integer hastaMin, int descuento) {
    }

    public static final Map<String, ModalidadConfig> MATRIZ_MENSUAL = Map.of(
            "PART_TIME", new ModalidadConfig(30, List.of(
                    new Tier(30, 40, 5), new Tier(41, 50, 7), new Tier(51, 60, 10), new Tier(61, null, 15))),
            "SEMI_FULL", new ModalidadConfig(40, List.of(
                    new Tier(40, 50, 5), new Tier(51, 60, 7), new Tier(61, 70, 10), new Tier(71, null, 15))),
            "FULL_TIME", new ModalidadConfig(60, List.of(
                    new Tier(60, 70, 5), new Tier(71, 80, 7), new Tier(81, 90, 10), new Tier(91, null, 15))),
            "SUPER_FULL", new ModalidadConfig(80, List.of(
                    new Tier(80, 90, 5), new Tier(91, 100, 7), new Tier(101, 110, 10), new Tier(111, null, 15)))
    );

    private static final List<PenalidadFaltas> PENALIDAD_FALTAS = List.of(
            new PenalidadFaltas(1, 10), new PenalidadFaltas(2, 25),
            new PenalidadFaltas(3, 50), new PenalidadFaltas(4, 100));

    private static final List<PenalidadTardanzas> PENALIDAD_TARDANZAS = List.of(
            new PenalidadTardanzas(60, 80, 5), new PenalidadTardanzas(80, 100, 10),
            new PenalidadTardanzas(100, 120, 15), new PenalidadTardanzas(120, 140, 20),
            new PenalidadTardanzas(140, 160, 25), new PenalidadTardanzas(160, 180, 30),
            new PenalidadTardanzas(180, 200, 35), new PenalidadTardanzas(200, null, 50));

    // ── Reglas semanales ──

    public static final Map<String, Integer> CUOTA_SEMANAL = Map.of(
            "PART_TIME", 14, "SEMI_FULL", 16, "FULL_TIME", 21, "SUPER_FULL", 25);

    public static final int PAGO_POR_VENTA_SEMANAL = 7;

    public static final int DIAS_SEMANA = 7;

    // ── Faltas y tardanzas ──

    public record FaltasTardanzas(int faltas, int faltasCompletas, int faltasSinSalida,
                                  int tardanzas, int minutosRetraso, int minutosTardanza) {
    }

    /**
     * Reglas del tab Asistencia de /app/personal: dias no laborables no cuentan; salida forzada = falta;
     * laborable pasado sin entrada = falta; hoy sin entrada todavia no es falta.
     */
    public static FaltasTardanzas resumirFaltasTardanzas(List<DiaCumplimiento> dias, LocalDate hoy) {
        int completas = 0;
        int sinSalida = 0;
        int tardanzas = 0;
        int retraso = 0;
        int tardanza = 0;
        for (DiaCumplimiento d : dias) {
            if (!Boolean.TRUE.equals(d.laborable())) continue;
            if (Boolean.TRUE.equals(d.salidaForzada())) {
                sinSalida++;
            } else if (d.horaEntradaAsistencia() != null) {
                if (Boolean.TRUE.equals(d.tardanza())) tardanzas++;
                retraso += Math.max(d.minutosRetrasoDia() == null ? 0 : d.minutosRetrasoDia(), 0);
                tardanza += Math.max(d.minutosTardanzaDia() == null ? 0 : d.minutosTardanzaDia(), 0);
            } else if (d.fecha() != null && d.fecha().isBefore(hoy)) {
                completas++;
            }
        }
        return new FaltasTardanzas(completas + sinSalida, completas, sinSalida, tardanzas, retraso, tardanza);
    }

    // ── Mensual ──

    public record TierEfectivo(double desde, double factor) {
    }

    public record MetaEfectiva(double cuota, List<TierEfectivo> tiers) {
    }

    public record ResultadoMensual(
            int ventasTotales,
            int ventasValidas,
            String modalidad,
            boolean prorrateado,
            Double cuota,
            boolean cumpleCuota,
            double factor,
            List<TierEfectivo> tiers,
            double comisionBruta,
            int faltas,
            int pctDsctoFaltas,
            int minutosTardanza,
            int pctDsctoTardanzas,
            double montoDescuento,
            double comisionFinal
    ) {
    }

    /**
     * @param ventasValidas WIN: ventas Lima del corte; CLARO: todas las zonas del corte (lo decide quien llama).
     */
    public static ResultadoMensual calcularMensual(int ventasTotales, int ventasValidas,
                                                   ModalidadMes modMes, FaltasTardanzas asistencia) {
        int faltas = asistencia == null ? 0 : asistencia.faltas();
        // En comisiones la "tardanza" es el RETRASO crudo, sin tolerancia (decision del negocio).
        int minutosTardanza = asistencia == null ? 0 : asistencia.minutosRetraso();
        List<ModalidadMes.Tramo> tramos = modMes == null || modMes.tramos() == null ? List.of() : modMes.tramos();
        String modalidad = modalidadPredominante(tramos);
        MetaEfectiva meta = modMes == null ? null : metaProrrateada(modMes);

        if (modalidad == null || meta == null) {
            return new ResultadoMensual(ventasTotales, ventasValidas, null, false, null, false, 0, List.of(),
                    0, faltas, 0, minutosTardanza, 0, 0, 0);
        }

        boolean prorrateado = tramos.size() > 1 || modMes.diasConContrato() < modMes.diasMes();
        boolean cumpleCuota = ventasTotales >= meta.cuota();
        double factor = cumpleCuota ? resolverFactor(ventasTotales, meta.tiers()) : 0;
        double bruta = ventasValidas * factor;
        int pctFaltas = resolverDescuentoFaltas(faltas);
        int pctTardanzas = resolverDescuentoTardanzas(minutosTardanza);
        double descuento = bruta * (pctFaltas + pctTardanzas) / 100.0;
        double finalNeto = Math.max(bruta - descuento, 0);
        return new ResultadoMensual(ventasTotales, ventasValidas, modalidad, prorrateado, meta.cuota(), cumpleCuota,
                factor, meta.tiers(), bruta, faltas, pctFaltas, minutosTardanza, pctTardanzas,
                Math.min(descuento, bruta), finalNeto);
    }

    /**
     * Prorrateo por dias calendario: cada umbral (cuota y "desde" de cada tramo) se pondera por los dias de cada
     * modalidad ÷ dias del mes; los dias sin contrato pesan 0. El factor se promedia solo entre dias con
     * contrato. Tramos emparejados por posicion; si una modalidad tiene menos, el faltante es inalcanzable.
     */
    static MetaEfectiva metaProrrateada(ModalidadMes modMes) {
        if (modMes.diasMes() <= 0 || modMes.diasConContrato() <= 0) return null;
        Map<String, Double> pesos = new LinkedHashMap<>();
        for (ModalidadMes.Tramo t : modMes.tramos()) {
            if (!MATRIZ_MENSUAL.containsKey(t.modalidad())) {
                throw new IllegalStateException("Modalidad de contrato sin matriz de comision: " + t.modalidad());
            }
            pesos.merge(t.modalidad(), (double) t.dias() / modMes.diasMes(), Double::sum);
        }
        double pesoTotal = (double) modMes.diasConContrato() / modMes.diasMes();

        double cuota = 0;
        int nTiers = 0;
        for (Map.Entry<String, Double> e : pesos.entrySet()) {
            ModalidadConfig cfg = MATRIZ_MENSUAL.get(e.getKey());
            cuota += cfg.cuota() * e.getValue();
            nTiers = Math.max(nTiers, cfg.tiers().size());
        }

        List<TierEfectivo> tiers = new ArrayList<>();
        for (int i = 0; i < nTiers; i++) {
            double desde = 0;
            double factor = 0;
            for (Map.Entry<String, Double> e : pesos.entrySet()) {
                List<Tier> ordenados = MATRIZ_MENSUAL.get(e.getKey()).tiers().stream()
                        .sorted(Comparator.comparingInt(Tier::desde)).toList();
                Tier tier = i < ordenados.size() ? ordenados.get(i) : null;
                desde += (tier != null ? tier.desde() : Double.POSITIVE_INFINITY) * e.getValue();
                factor += (tier != null ? tier.factor() : 0) * (e.getValue() / pesoTotal);
            }
            tiers.add(new TierEfectivo(redondear6(desde), redondear6(factor)));
        }
        return new MetaEfectiva(redondear6(cuota), tiers);
    }

    static String modalidadPredominante(List<ModalidadMes.Tramo> tramos) {
        Map<String, Integer> dias = new LinkedHashMap<>();
        for (ModalidadMes.Tramo t : tramos) dias.merge(t.modalidad(), t.dias(), Integer::sum);
        String mejor = null;
        for (Map.Entry<String, Integer> e : dias.entrySet()) {
            if (mejor == null || e.getValue() > dias.get(mejor)) mejor = e.getKey();
        }
        return mejor;
    }

    /** Tramo alcanzado = el de umbral de entrada mas alto que las ventas cubren. */
    static double resolverFactor(int ventas, List<TierEfectivo> tiers) {
        double factor = 0;
        for (TierEfectivo t : tiers) {
            if (ventas >= t.desde()) factor = t.factor();
        }
        return factor;
    }

    static int resolverDescuentoFaltas(int faltas) {
        if (faltas <= 0) return 0;
        return PENALIDAD_FALTAS.stream()
                .sorted(Comparator.comparingInt(PenalidadFaltas::faltas).reversed())
                .filter(p -> faltas >= p.faltas())
                .map(PenalidadFaltas::descuento)
                .findFirst()
                .orElse(0);
    }

    static int resolverDescuentoTardanzas(int minutos) {
        if (minutos <= 0) return 0;
        for (PenalidadTardanzas t : PENALIDAD_TARDANZAS) {
            if (minutos >= t.desdeMin() && (t.hastaMin() == null || minutos < t.hastaMin())) {
                return t.descuento();
            }
        }
        return 0;
    }

    // ── Semanal ──

    public record TramoSemana(String modalidad, LocalDate desde, LocalDate hasta, int dias) {
    }

    public record ResultadoSemanal(
            int ventas,
            List<TramoSemana> tramos,
            int diasConContrato,
            boolean prorrateado,
            Double cuota,
            boolean cumpleCuota,
            int pago
    ) {
    }

    /**
     * Cuota prorrateada por dias calendario: Σ cuota(modalidad del dia) / 7. Dias sin contrato pesan 0. Las
     * ventas no se prorratean. Si llega a la cuota: S/7 por venta "misma semana".
     */
    public static ResultadoSemanal calcularSemanal(int ventas, LocalDate inicio, LocalDate fin,
                                                   Map<LocalDate, String> modalidadPorDia) {
        List<TramoSemana> tramos = new ArrayList<>();
        double suma = 0;
        int diasConContrato = 0;
        for (LocalDate dia = inicio; !dia.isAfter(fin); dia = dia.plusDays(1)) {
            String mod = modalidadPorDia.get(dia);
            if (mod == null) continue;
            Integer cuotaDia = CUOTA_SEMANAL.get(mod);
            if (cuotaDia == null) {
                throw new IllegalStateException("Modalidad de contrato sin cuota semanal: " + mod);
            }
            diasConContrato++;
            suma += cuotaDia;
            TramoSemana ultimo = tramos.isEmpty() ? null : tramos.get(tramos.size() - 1);
            if (ultimo != null && ultimo.modalidad().equals(mod) && ultimo.hasta().plusDays(1).equals(dia)) {
                tramos.set(tramos.size() - 1, new TramoSemana(mod, ultimo.desde(), dia, ultimo.dias() + 1));
            } else {
                tramos.add(new TramoSemana(mod, dia, dia, 1));
            }
        }
        Double cuota = diasConContrato > 0 ? redondear6(suma / DIAS_SEMANA) : null;
        boolean cumple = cuota != null && ventas >= cuota;
        boolean prorrateado = tramos.size() > 1 || (diasConContrato > 0 && diasConContrato < DIAS_SEMANA);
        return new ResultadoSemanal(ventas, tramos, diasConContrato, prorrateado, cuota, cumple,
                cumple ? ventas * PAGO_POR_VENTA_SEMANAL : 0);
    }

    // ── Reglas compartidas por admin y "Mi comision" ──

    /** WIN: solo ventas Lima del corte; CLARO: todas las zonas del corte. */
    public static int ventasValidasMensual(String proveedor, int ventasLima, int ventasCorte) {
        return "WIN".equals(proveedor) ? ventasLima : ventasCorte;
    }

    /**
     * Baja mensual: sin contrato el dia 1 del mes siguiente al de comision = no comisiona ese mes (se haya ido
     * antes o dentro del mes). Si rrhh no devolvio al empleado ({@code modSiguiente == null}) no se excluye.
     */
    public static boolean excluidoPorBajaMensual(ModalidadMes modSiguiente, YearMonth mesSiguiente) {
        return modSiguiente != null
                && (modSiguiente.tramos() == null
                || modSiguiente.tramos().stream().noneMatch(t -> mesSiguiente.atDay(1).equals(t.desde())));
    }

    /** Ultimo dia con contrato visto en los meses dados; null si no hay tramos. */
    public static LocalDate ultimoDiaConContrato(Collection<ModalidadMes> meses) {
        return meses.stream()
                .filter(Objects::nonNull)
                .flatMap(m -> m.tramos() == null ? Stream.empty() : m.tramos().stream())
                .map(ModalidadMes.Tramo::hasta)
                .filter(Objects::nonNull)
                .max(LocalDate::compareTo)
                .orElse(null);
    }

    /** Modalidad por dia entre {@code desde} y {@code hasta} (inclusive); los dias sin contrato no estan. */
    public static Map<LocalDate, String> modalidadPorDia(Map<YearMonth, ModalidadMes> modalidadesPorMes,
                                                         LocalDate desde, LocalDate hasta) {
        Map<LocalDate, String> resultado = new LinkedHashMap<>();
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) {
            String mod = modalidadEnDia(modalidadesPorMes.get(YearMonth.from(d)), d);
            if (mod != null) resultado.put(d, mod);
        }
        return resultado;
    }

    /** Baja semanal: sin contrato el dia siguiente al cierre = no comisiona la semana. */
    public static boolean excluidoPorBajaSemanal(Map<LocalDate, String> modalidadPorDia, LocalDate finSemana) {
        return !modalidadPorDia.containsKey(finSemana.plusDays(1));
    }

    /** Ultimo dia con contrato entre el inicio de la semana y el dia siguiente al cierre. */
    public static LocalDate fechaBajaSemanal(Map<LocalDate, String> modalidadPorDia) {
        return modalidadPorDia.keySet().stream().max(LocalDate::compareTo).orElse(null);
    }

    /** Ventas que faltan para llegar a la cuota (0 si ya llego o no hay cuota). */
    public static int ventasParaCuota(Double cuota, boolean cumpleCuota, int ventas) {
        return cuota == null || cumpleCuota ? 0 : (int) Math.ceil(cuota - ventas);
    }

    /** Modalidad vigente en el dia segun los tramos del mes; null si no tenia contrato. */
    public static String modalidadEnDia(ModalidadMes modMes, LocalDate dia) {
        if (modMes == null || modMes.tramos() == null) return null;
        return modMes.tramos().stream()
                .filter(t -> !dia.isBefore(t.desde()) && !dia.isAfter(t.hasta()))
                .map(ModalidadMes.Tramo::modalidad)
                .findFirst()
                .orElse(null);
    }

    static double redondear6(double n) {
        return Math.round(n * 1e6) / 1e6;
    }

    public static double redondear2(double n) {
        return Math.round(n * 100) / 100.0;
    }
}
