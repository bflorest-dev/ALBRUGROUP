package pe.albrugroup.schedule_service.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.schedule_service.configuration.OperationalDateTime;
import pe.albrugroup.schedule_service.entity.Asistencia;
import pe.albrugroup.schedule_service.entity.PresenciaTramo;
import pe.albrugroup.schedule_service.entity.enums.OrigenPresencia;
import pe.albrugroup.schedule_service.entity.request.asistencia.PresenciaEventoRequest;
import pe.albrugroup.schedule_service.entity.response.asistencia.IntervaloPresenciaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.PresenciaGapResponse;
import pe.albrugroup.schedule_service.exception.ConflictException;
import pe.albrugroup.schedule_service.repository.AsistenciaRepository;
import pe.albrugroup.schedule_service.repository.PresenciaTramoRepository;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PresenciaTramoService {

    private static final long INACTIVITY_BACKDATE_MINUTES = 30;

    private final PresenciaTramoRepository presenciaTramoRepository;
    private final AsistenciaRepository asistenciaRepository;

    @Transactional
    public void procesarEvento(PresenciaEventoRequest request) {
        OrigenPresencia origen = OrigenPresencia.valueOf(request.origen());
        LocalDateTime timestamp = LocalDateTime.ofInstant(request.timestamp(), OperationalDateTime.ZONE);

        if ("CONECTADO".equals(request.tipo())) {
            registrarConexion(request.empleadoId(), timestamp, origen);
        } else if ("DESCONECTADO".equals(request.tipo())) {
            registrarDesconexion(request.empleadoId(), timestamp, origen);
        } else {
            log.warn("Tipo de evento de presencia desconocido: {}", request.tipo());
        }
    }

    private void registrarConexion(Long idEmpleado, LocalDateTime timestamp, OrigenPresencia origen) {
        LocalDate fecha = timestamp.toLocalDate();
        if (presenciaTramoRepository.findFirstByIdEmpleadoAndFechaAndFinIsNullOrderByIdDesc(idEmpleado, fecha).isPresent()) {
            return;
        }
        PresenciaTramo tramo = PresenciaTramo.builder()
                .idEmpleado(idEmpleado)
                .fecha(fecha)
                .inicio(timestamp)
                .origenInicio(origen)
                .build();
        presenciaTramoRepository.save(tramo);
    }

    private void registrarDesconexion(Long idEmpleado, LocalDateTime timestamp, OrigenPresencia origen) {
        LocalDate fecha = timestamp.toLocalDate();
        PresenciaTramo tramo = presenciaTramoRepository
                .findFirstByIdEmpleadoAndFechaAndFinIsNullOrderByIdDesc(idEmpleado, fecha)
                .orElse(null);
        if (tramo == null) {
            return;
        }

        String estadoActual = resolverEstadoAsistencia(idEmpleado, fecha);
        tramo.setEstadoAlDesconectar(estadoActual);
        tramo.setOrigenFin(origen);

        if (origen == OrigenPresencia.INACTIVIDAD && "ONLINE".equals(estadoActual)) {
            LocalDateTime finBackdated = timestamp.minusMinutes(INACTIVITY_BACKDATE_MINUTES);
            tramo.setFin(finBackdated.isBefore(tramo.getInicio()) ? tramo.getInicio() : finBackdated);
        } else {
            tramo.setFin(timestamp);
        }

        presenciaTramoRepository.save(tramo);
    }

    private String resolverEstadoAsistencia(Long idEmpleado, LocalDate fecha) {
        return asistenciaRepository.findByIdEmpleadoAndFecha(idEmpleado, fecha)
                .map(a -> a.getEstadoActual().name())
                .orElse("OFFLINE");
    }

    /**
     * Tiempos muertos del dia: huecos entre tramos de presencia consecutivos (el empleado se desconecto
     * y luego volvio). Cada hueco lleva el motivo de la desconexion (origenFin) y el estado al desconectar.
     */
    public List<PresenciaGapResponse> gapsDelDia(Long idEmpleado, LocalDate fecha) {
        List<PresenciaTramo> tramos = presenciaTramoRepository.findByIdEmpleadoAndFechaOrderByInicioAsc(idEmpleado, fecha);
        List<PresenciaGapResponse> gaps = new ArrayList<>();
        for (int i = 0; i < tramos.size() - 1; i++) {
            PresenciaTramo actual = tramos.get(i);
            PresenciaTramo siguiente = tramos.get(i + 1);
            if (actual.getFin() == null || siguiente.getInicio() == null
                    || !actual.getFin().isBefore(siguiente.getInicio())) {
                continue;
            }
            int minutos = (int) Duration.between(actual.getFin(), siguiente.getInicio()).toMinutes();
            if (minutos <= 0) {
                continue;
            }
            gaps.add(PresenciaGapResponse.builder()
                    .inicio(actual.getFin())
                    .fin(siguiente.getInicio())
                    .minutos(minutos)
                    .motivo(actual.getOrigenFin() != null ? actual.getOrigenFin().name() : null)
                    .estadoAlDesconectar(actual.getEstadoAlDesconectar())
                    .build());
        }
        return gaps;
    }

    /**
     * Huecos de presencia dentro de una ventana programada. Ademas de los huecos entre conexiones, incluye
     * el tiempo OFFLINE al inicio o al final de la ventana para que el calculo y el reporte no oculten
     * tardanzas, salidas anticipadas ni desconexiones sin un tramo siguiente.
     */
    public List<PresenciaGapResponse> gapsDentroDeVentana(Long idEmpleado, LocalDate fecha,
                                                           LocalDateTime windowStart, LocalDateTime windowEnd) {
        if (windowStart == null || windowEnd == null || !windowStart.isBefore(windowEnd)) {
            return List.of();
        }

        List<PresenciaTramo> tramos = presenciaTramoRepository.findByIdEmpleadoAndFechaOrderByInicioAsc(idEmpleado, fecha);
        List<PresenciaGapResponse> gaps = new ArrayList<>();
        List<PresenciaTramo> validos = tramos.stream()
                .filter(t -> t.getInicio() != null && t.getInicio().isBefore(windowEnd))
                .toList();

        if (validos.isEmpty()) {
            return List.of(gap(windowStart, windowEnd, "OFFLINE", "OFFLINE"));
        }

        PresenciaTramo primero = validos.get(0);
        if (windowStart.isBefore(primero.getInicio())) {
            LocalDateTime fin = primero.getInicio().isBefore(windowEnd) ? primero.getInicio() : windowEnd;
            if (windowStart.isBefore(fin)) {
                gaps.add(gap(windowStart, fin, "OFFLINE", "OFFLINE"));
            }
        }

        for (int i = 0; i < validos.size() - 1; i++) {
            PresenciaTramo actual = validos.get(i);
            PresenciaTramo siguiente = validos.get(i + 1);
            if (actual.getFin() == null || siguiente.getInicio() == null
                    || !actual.getFin().isBefore(siguiente.getInicio())) {
                continue;
            }
            LocalDateTime inicio = actual.getFin().isAfter(windowStart) ? actual.getFin() : windowStart;
            LocalDateTime fin = siguiente.getInicio().isBefore(windowEnd) ? siguiente.getInicio() : windowEnd;
            if (inicio.isBefore(fin)) {
                gaps.add(gap(inicio, fin,
                        actual.getOrigenFin() != null ? actual.getOrigenFin().name() : null,
                        actual.getEstadoAlDesconectar()));
            }
        }

        PresenciaTramo ultimo = validos.get(validos.size() - 1);
        if (ultimo.getFin() != null && ultimo.getFin().isBefore(windowEnd)) {
            LocalDateTime inicio = ultimo.getFin().isAfter(windowStart) ? ultimo.getFin() : windowStart;
            if (inicio.isBefore(windowEnd)) {
                gaps.add(gap(inicio, windowEnd, "OFFLINE", "OFFLINE"));
            }
        }
        return gaps;
    }

    private PresenciaGapResponse gap(LocalDateTime inicio, LocalDateTime fin, String motivo, String estado) {
        return PresenciaGapResponse.builder()
                .inicio(inicio)
                .fin(fin)
                .minutos((int) Duration.between(inicio, fin).toMinutes())
                .motivo(motivo)
                .estadoAlDesconectar(estado)
                .build();
    }

    /**
     * Intervalos de presencia real (conectado) del dia, en orden. Cada tramo abierto (fin == null) se
     * devuelve tal cual (fin nulo) para que el consumidor decida el corte (p. ej. "ahora"). Evidencia
     * autoritativa de la linea de Marcaciones del reporte.
     */
    public List<IntervaloPresenciaResponse> intervalosDelDia(Long idEmpleado, LocalDate fecha) {
        return presenciaTramoRepository.findByIdEmpleadoAndFechaOrderByInicioAsc(idEmpleado, fecha).stream()
                .filter(t -> t.getInicio() != null)
                .map(t -> IntervaloPresenciaResponse.builder().inicio(t.getInicio()).fin(t.getFin()).build())
                .toList();
    }

    /** true si el empleado tiene al menos un tramo de presencia registrado ese dia (fail-open si no). */
    public boolean tienePresencia(Long idEmpleado, LocalDate fecha) {
        return !presenciaTramoRepository.findByIdEmpleadoAndFechaOrderByInicioAsc(idEmpleado, fecha).isEmpty();
    }

    /**
     * Sustituye el cierre automatico de la presencia por el cierre manual informado por un administrador.
     * Solo se modifica el tramo final relacionado con la salida; los tramos anteriores permanecen intactos.
     */
    @Transactional
    public void registrarCierreManual(Long idEmpleado, LocalDate fecha,
                                      LocalDateTime salidaAnterior, LocalDateTime salidaManual) {
        List<PresenciaTramo> tramos = presenciaTramoRepository
                .findByIdEmpleadoAndFechaOrderByInicioAsc(idEmpleado, fecha);

        PresenciaTramo objetivo = null;
        for (int index = tramos.size() - 1; index >= 0; index--) {
            PresenciaTramo tramo = tramos.get(index);
            boolean cierreAutomatico = tramo.getOrigenFin() == OrigenPresencia.INACTIVIDAD
                    || tramo.getOrigenFin() == OrigenPresencia.AUTO_CIERRE;
            boolean coincideSalidaAnterior = salidaAnterior != null
                    && salidaAnterior.equals(tramo.getFin());
            if (cierreAutomatico && coincideSalidaAnterior) {
                objetivo = tramo;
                break;
            }
        }

        if (objetivo == null) {
            for (int index = tramos.size() - 1; index >= 0; index--) {
                PresenciaTramo tramo = tramos.get(index);
                if (tramo.getFin() == null) {
                    objetivo = tramo;
                    break;
                }
            }
        }

        if (objetivo == null) {
            for (int index = tramos.size() - 1; index >= 0; index--) {
                PresenciaTramo tramo = tramos.get(index);
                if (tramo.getOrigenFin() == OrigenPresencia.INACTIVIDAD
                        || tramo.getOrigenFin() == OrigenPresencia.AUTO_CIERRE) {
                    objetivo = tramo;
                    break;
                }
            }
        }

        if (objetivo == null) {
            return;
        }

        objetivo.setFin(salidaManual);
        objetivo.setOrigenFin(OrigenPresencia.CIERRE_MANUAL);
        presenciaTramoRepository.save(objetivo);
    }

    /**
     * Reabre el cierre manual asociado a la salida que se quiere revertir.
     *
     * <p>Una corrección administrativa puede existir sin un tramo de presencia
     * perfectamente asociado: por ejemplo, si la salida se editó después de que
     * la presencia ya se cerró o si la marcación fue creada administrativamente.
     * En ese caso no se inventa ni se altera otro tramo; el llamador puede
     * continuar corrigiendo la marcación principal.</p>
     *
     * @return {@code true} si se reabrió un tramo; {@code false} si no había un
     *         tramo compatible para reabrir
     */
    @Transactional
    public boolean reabrirCierreManual(Long idEmpleado, LocalDate fecha, LocalDateTime salida) {
        List<PresenciaTramo> tramos = presenciaTramoRepository
                .findByIdEmpleadoAndFechaOrderByInicioAsc(idEmpleado, fecha);
        long abiertos = tramos.stream().filter(tramo -> tramo.getFin() == null).count();
        if (abiertos > 0) {
            throw new ConflictException("Hay presencias abiertas antes de la corrección", fecha);
        }

        List<PresenciaTramo> candidatas = tramos.stream()
                .filter(tramo -> tramo.getFin() != null)
                .filter(tramo -> esCierreReaperturable(tramo))
                .filter(tramo -> Math.abs(Duration.between(tramo.getFin(), salida).toMillis()) <= 2_000)
                .toList();
        if (candidatas.size() > 1) {
            throw new ConflictException(
                    "Se esperaba una única presencia asociada a la salida manual, pero se encontraron "
                            + candidatas.size(),
                    fecha);
        }
        if (candidatas.isEmpty()) {
            log.warn("No se encontró presencia asociada para reabrir la salida del empleado {} en {}", idEmpleado, fecha);
            return false;
        }

        PresenciaTramo objetivo = candidatas.get(0);
        objetivo.setFin(null);
        objetivo.setOrigenFin(null);
        objetivo.setEstadoAlDesconectar(null);
        presenciaTramoRepository.save(objetivo);
        return true;
    }

    private boolean esCierreReaperturable(PresenciaTramo tramo) {
        if (tramo.getOrigenFin() == OrigenPresencia.CIERRE_MANUAL) {
            return "OFFLINE".equals(tramo.getEstadoAlDesconectar());
        }
        return tramo.getOrigenFin() == OrigenPresencia.INACTIVIDAD
                || tramo.getOrigenFin() == OrigenPresencia.AUTO_CIERRE;
    }

    /**
     * Minutos de la ventana [windowStart, windowEnd] efectivamente CUBIERTOS por tramos de presencia
     * (modelo de cobertura, no de brecha): solo cuenta el tiempo realmente conectado. Un tramo abierto
     * (fin == null) se considera cubierto hasta el fin de la ventana. Fail-open lo decide el llamador
     * via {@link #tienePresencia}: sin tramos, no llamar a este metodo (se acredita lo marcado).
     */
    public int minutosCubiertos(Long idEmpleado, LocalDate fecha,
                                LocalDateTime windowStart, LocalDateTime windowEnd) {
        if (windowStart == null || windowEnd == null || !windowStart.isBefore(windowEnd)) {
            return 0;
        }
        int total = 0;
        for (PresenciaTramo tramo : presenciaTramoRepository.findByIdEmpleadoAndFechaOrderByInicioAsc(idEmpleado, fecha)) {
            if (tramo.getInicio() == null) {
                continue;
            }
            LocalDateTime fin = tramo.getFin() != null ? tramo.getFin() : windowEnd;
            LocalDateTime inicio = tramo.getInicio().isAfter(windowStart) ? tramo.getInicio() : windowStart;
            LocalDateTime cierre = fin.isBefore(windowEnd) ? fin : windowEnd;
            if (inicio.isBefore(cierre)) {
                total += (int) Duration.between(inicio, cierre).toMinutes();
            }
        }
        return total;
    }

    /** true si el instante cae dentro de algun tramo de presencia (handoff/cierre coherente de extras). */
    public boolean estuvoConectadoEn(Long idEmpleado, LocalDate fecha, LocalDateTime instante) {
        if (instante == null) {
            return false;
        }
        return presenciaTramoRepository.findByIdEmpleadoAndFechaOrderByInicioAsc(idEmpleado, fecha).stream()
                .anyMatch(t -> t.getInicio() != null
                        && !instante.isBefore(t.getInicio())
                        && (t.getFin() == null || instante.isBefore(t.getFin())));
    }

    public int calcularMinutosBrechaPresencia(Long idEmpleado, LocalDate fecha,
                                               LocalDateTime windowStart, LocalDateTime windowEnd) {
        List<PresenciaTramo> tramos = presenciaTramoRepository
                .findByIdEmpleadoAndFechaOrderByInicioAsc(idEmpleado, fecha);

        if (tramos.isEmpty()) {
            return 0;
        }

        int totalGapMinutes = 0;

        for (int i = 0; i < tramos.size() - 1; i++) {
            PresenciaTramo current = tramos.get(i);
            PresenciaTramo next = tramos.get(i + 1);

            if (current.getFin() == null || next.getInicio() == null) {
                continue;
            }

            if (!"ONLINE".equals(current.getEstadoAlDesconectar())) {
                continue;
            }

            LocalDateTime gapStart = current.getFin().isBefore(windowStart) ? windowStart : current.getFin();
            LocalDateTime gapEnd = next.getInicio().isAfter(windowEnd) ? windowEnd : next.getInicio();

            if (gapStart.isBefore(gapEnd)) {
                totalGapMinutes += (int) Duration.between(gapStart, gapEnd).toMinutes();
            }
        }

        return totalGapMinutes;
    }
}
