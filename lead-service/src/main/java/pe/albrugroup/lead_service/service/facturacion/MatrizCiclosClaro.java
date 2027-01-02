package pe.albrugroup.lead_service.service.facturacion;

import pe.albrugroup.lead_service.exception.BadRequestException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** Matriz CLARO 2026: días nominales de pago, antes del ajuste de domingo. */
public final class MatrizCiclosClaro {
    private MatrizCiclosClaro() { }

    public record Regla(int desde, int hasta, int ciclo, int diaPago, int mesesHastaPago) {
        public LocalDate vencimiento(YearMonth mesPago) {
            LocalDate nominal = mesPago.atDay(Math.min(diaPago, mesPago.lengthOfMonth()));
            return nominal.getDayOfWeek() == DayOfWeek.SUNDAY ? nominal.plusDays(1) : nominal;
        }
    }

    public static final List<Regla> REGLAS = List.of(
            new Regla(28, 31, 1, 19, 0), new Regla(1, 2, 3, 21, 0),
            new Regla(3, 3, 4, 22, 0), new Regla(4, 4, 5, 23, 0),
            new Regla(5, 5, 6, 24, 0), new Regla(6, 7, 8, 26, 0),
            new Regla(8, 8, 9, 28, 0), new Regla(9, 10, 11, 29, 0),
            new Regla(11, 11, 12, 30, 0), new Regla(12, 13, 14, 1, 1),
            new Regla(14, 15, 16, 3, 1), new Regla(16, 17, 18, 5, 1),
            new Regla(18, 18, 19, 6, 1), new Regla(19, 19, 20, 8, 1),
            new Regla(20, 21, 22, 10, 1), new Regla(22, 23, 24, 12, 1),
            new Regla(24, 24, 25, 14, 1), new Regla(25, 25, 26, 15, 1),
            new Regla(26, 27, 28, 17, 1)
    );

    public static Regla desdeInstalacion(LocalDate instalacion) {
        if (instalacion == null) {
            throw new BadRequestException("La fecha de instalacion es obligatoria para calcular el ciclo CLARO");
        }
        int dia = instalacion.getDayOfMonth();
        return REGLAS.stream().filter(r -> dia >= r.desde && dia <= r.hasta).findFirst().orElseThrow();
    }

    public static Regla desdeCiclo(int ciclo) {
        return REGLAS.stream().filter(r -> r.ciclo == ciclo).findFirst()
                .orElseThrow(() -> new BadRequestException("Ciclo CLARO no valido: " + ciclo));
    }

    public static YearMonth primeraEmision(LocalDate instalacion) {
        desdeInstalacion(instalacion);
        return YearMonth.from(instalacion).plusMonths(instalacion.getDayOfMonth() >= 28 ? 1 : 0);
    }

    public static LocalDate emision(LocalDate instalacion, int numeroPeriodo) {
        if (numeroPeriodo < 1) {
            throw new BadRequestException("El numero de periodo debe ser positivo");
        }
        return primeraEmision(instalacion).plusMonths(numeroPeriodo - 1L)
                .atDay(desdeInstalacion(instalacion).ciclo());
    }

    public static LocalDate vencimiento(LocalDate instalacion, int numeroPeriodo) {
        Regla regla = desdeInstalacion(instalacion);
        return regla.vencimiento(YearMonth.from(emision(instalacion, numeroPeriodo)).plusMonths(regla.mesesHastaPago()));
    }

    /** Mes nominal: el traslado de domingo puede vencer realmente el mes siguiente. */
    public static YearMonth siguienteMesPago(Regla regla, LocalDate referencia) {
        YearMonth mes = YearMonth.from(referencia).minusMonths(1);
        while (regla.vencimiento(mes).isBefore(referencia)) {
            mes = mes.plusMonths(1);
        }
        return mes;
    }
}
