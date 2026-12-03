package pe.albrugroup.schedule_service.service;

import pe.albrugroup.schedule_service.entity.Asistencia;
import pe.albrugroup.schedule_service.entity.AsistenciaTramo;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Presencia por marcaciones: tiempo entre la marca de ingreso y la de salida del dia,
 * sumando los tramos archivados de un dia partido. Es la base "fisica" de asistencia,
 * independiente del tiempo productivo/conectado que vive en {@code minutosTrabajados}.
 *
 * - bruta: ventana ingreso->salida REAL (incluye almuerzo), sin topar. La usa billing.
 * - brutaTopada: ventana ingreso->salida recortada a la ventana PROGRAMADA del dia
 *   (entrada/salida programadas). El ingreso temprano y la salida tardia NO cuentan:
 *   solo la tardanza (ingreso real posterior al programado) reduce la ventana. Las horas
 *   extra/exceso las gestiona el admin, no inflan el marcacional.
 * - neta: brutaTopada menos el almuerzo PROGRAMADO del dia (se asume tomado, marque o no;
 *   ver reworks/38.ConceptosMetricasAsistencia.md §2). Es el concepto "marcacionales".
 */
public final class PresenciaMarcacion {

    private PresenciaMarcacion() {
    }

    public static int bruta(Asistencia asistencia, List<AsistenciaTramo> tramosArchivados) {
        int total = asistencia == null
                ? 0
                : minutosEntre(asistencia.getFechaHoraIngreso(), asistencia.getFechaHoraSalida());
        if (tramosArchivados != null) {
            for (AsistenciaTramo tramo : tramosArchivados) {
                total += minutosEntre(tramo.getFechaHoraIngreso(), tramo.getFechaHoraSalida());
            }
        }
        return total;
    }

    /**
     * Descuento de almuerzo por el horario PROGRAMADO del dia, NO por lo marcado: si el
     * segmento tiene almuerzo asignado se asume tomado exactamente en esos minutos y se
     * descuenta siempre, marque o no el empleado. Las incidencias (mas/menos almuerzo,
     * jornada mas corta) las corrige el admin reprogramando el dia.
     * Ver reworks/38.ConceptosMetricasAsistencia.md (§2).
     */
    public static int almuerzoProgramado(Asistencia asistencia, List<AsistenciaTramo> tramosArchivados) {
        int total = asistencia == null
                ? 0
                : minutosEntreHoras(asistencia.getInicioAlmuerzoProgramado(), asistencia.getFinAlmuerzoProgramado());
        if (tramosArchivados != null) {
            for (AsistenciaTramo tramo : tramosArchivados) {
                total += minutosEntreHoras(tramo.getInicioAlmuerzoProgramado(), tramo.getFinAlmuerzoProgramado());
            }
        }
        return total;
    }

    /**
     * Ventana ingreso->salida recortada a la ventana PROGRAMADA del dia: el ingreso se topa
     * al inicio en {@code entradaProgramada} y la salida al tope en {@code salidaProgramada},
     * asi la entrada temprana y la salida tardia no inflan el valor; solo la tardanza lo reduce.
     * Si falta algun programado, ese extremo no se topa (se usa la marca real).
     */
    public static int brutaTopada(Asistencia asistencia, List<AsistenciaTramo> tramosArchivados) {
        int total = asistencia == null
                ? 0
                : minutosEntreTopado(asistencia.getFechaHoraIngreso(), asistencia.getFechaHoraSalida(),
                        asistencia.getEntradaProgramada(), asistencia.getSalidaProgramada());
        if (tramosArchivados != null) {
            for (AsistenciaTramo tramo : tramosArchivados) {
                total += minutosEntreTopado(tramo.getFechaHoraIngreso(), tramo.getFechaHoraSalida(),
                        tramo.getEntradaProgramada(), tramo.getSalidaProgramada());
            }
        }
        return total;
    }

    public static int neta(Asistencia asistencia, List<AsistenciaTramo> tramosArchivados) {
        return Math.max(brutaTopada(asistencia, tramosArchivados) - almuerzoProgramado(asistencia, tramosArchivados), 0);
    }

    private static int minutosEntre(LocalDateTime inicio, LocalDateTime fin) {
        if (inicio == null || fin == null || !fin.isAfter(inicio)) {
            return 0;
        }
        return (int) Duration.between(inicio, fin).toMinutes();
    }

    /**
     * Minutos entre ingreso y salida tras topar cada extremo a la ventana programada.
     * El programado (LocalTime) se ancla a la fecha de la marca correspondiente, de modo
     * que un dia que cruza medianoche se topa en el dia natural de cada marca.
     */
    private static int minutosEntreTopado(LocalDateTime ingreso, LocalDateTime salida,
                                          LocalTime entradaProgramada, LocalTime salidaProgramada) {
        if (ingreso == null || salida == null) {
            return 0;
        }
        LocalDateTime inicio = entradaProgramada == null
                ? ingreso
                : maxDateTime(ingreso, ingreso.toLocalDate().atTime(entradaProgramada));
        LocalDateTime fin = salidaProgramada == null
                ? salida
                : minDateTime(salida, salida.toLocalDate().atTime(salidaProgramada));
        return minutosEntre(inicio, fin);
    }

    private static LocalDateTime maxDateTime(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDateTime minDateTime(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }

    private static int minutosEntreHoras(LocalTime inicio, LocalTime fin) {
        if (inicio == null || fin == null || !fin.isAfter(inicio)) {
            return 0;
        }
        return (int) Duration.between(inicio, fin).toMinutes();
    }
}
