package pe.albrugroup.schedule_service.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import pe.albrugroup.schedule_service.entity.Horario;
import pe.albrugroup.schedule_service.entity.HorarioDetalle;
import pe.albrugroup.schedule_service.entity.enums.Dia;
import pe.albrugroup.schedule_service.entity.request.horario.BloqueHorarioRequest;
import pe.albrugroup.schedule_service.entity.response.horario.TramoJornadaResponse;
import pe.albrugroup.schedule_service.exception.ConflictException;
import pe.albrugroup.schedule_service.repository.EmpleadoPersonaRepository;
import pe.albrugroup.schedule_service.repository.HorarioRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Una persona puede tener varios empleos (uno por empresa contratista), cada uno con su horario.
 * Los horarios de sus empleos NO pueden cruzarse en dia y hora: evita pagar dos veces la misma hora
 * (reworks/62.AddPersonaEmpleoMultiempresa.md).
 *
 * Alcance:
 * - Horario base (registrar / reemplazar / corregir): compara el patron semanal contra los horarios
 *   base de los otros empleos en las fechas que comparten.
 * - Jornada puntual (excepcion con horas): compara contra la jornada efectiva de los otros empleos
 *   en esa fecha (incluye sus excepciones y ajustes).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CruceEmpleosValidator {

    private final EmpleadoPersonaRepository empleadoPersonaRepository;
    private final HorarioRepository horarioRepository;
    private final JornadaEfectivaResolver jornadaResolver;

    public void validarHorarioBase(Long idEmpleado, LocalDate fechaInicio, LocalDate fechaFin,
                                   List<BloqueHorarioRequest> bloques) {
        List<Long> otrosEmpleos = otrosEmpleos(idEmpleado);
        if (otrosEmpleos.isEmpty() || bloques == null) {
            return;
        }
        for (Long otroEmpleo : otrosEmpleos) {
            for (Horario otro : horarioRepository.findSolapamientos(otroEmpleo, fechaInicio, fechaFin, null)) {
                LocalDate desde = max(fechaInicio, otro.getFechaInicio());
                LocalDate hasta = minNullable(fechaFin, otro.getFechaFin());
                Set<Dia> diasCompartidos = diasEnRango(desde, hasta);
                for (BloqueHorarioRequest bloque : bloques) {
                    if (!Boolean.TRUE.equals(bloque.getLaborable()) || !diasCompartidos.contains(bloque.getDia())) {
                        continue;
                    }
                    for (HorarioDetalle detalle : otro.getDetalles()) {
                        if (detalle.getDia() == bloque.getDia()
                                && Boolean.TRUE.equals(detalle.getLaborable())
                                && seCruzan(bloque.getHoraEntrada(), bloque.getHoraSalida(),
                                detalle.getHoraEntrada(), detalle.getHoraSalida())) {
                            throw new ConflictException(
                                    "El horario se cruza con el de otro empleo de la misma persona (empleado "
                                            + otroEmpleo + ") el " + bloque.getDia() + ": "
                                            + detalle.getHoraEntrada() + "-" + detalle.getHoraSalida(),
                                    otroEmpleo
                            );
                        }
                    }
                }
            }
        }
    }

    public void validarJornadaPuntual(Long idEmpleado, LocalDate fecha, LocalTime horaEntrada, LocalTime horaSalida) {
        if (horaEntrada == null || horaSalida == null) {
            return;
        }
        validarTramo(idEmpleado, fecha, fecha.atTime(horaEntrada), fecha.atTime(horaSalida));
    }

    /** Tramo puntual (ajuste de jornada) contra la jornada efectiva de los otros empleos ese dia operativo. */
    public void validarTramo(Long idEmpleado, LocalDate fecha, LocalDateTime inicio, LocalDateTime fin) {
        if (inicio == null || fin == null) {
            return;
        }
        List<Long> otrosEmpleos = otrosEmpleos(idEmpleado);
        for (Long otroEmpleo : otrosEmpleos) {
            jornadaResolver.resolverSiExiste(otroEmpleo, fecha).ifPresent(jornada -> {
                List<TramoJornadaResponse> tramos = jornada.getTramos() == null ? List.of() : jornada.getTramos();
                for (TramoJornadaResponse tramo : tramos) {
                    if (inicio.isBefore(tramo.getFin()) && tramo.getInicio().isBefore(fin)) {
                        throw new ConflictException(
                                "La jornada se cruza con la de otro empleo de la misma persona (empleado "
                                        + otroEmpleo + ") el " + fecha + ": "
                                        + tramo.getInicio().toLocalTime() + "-" + tramo.getFin().toLocalTime(),
                                otroEmpleo
                        );
                    }
                }
            });
        }
    }

    private List<Long> otrosEmpleos(Long idEmpleado) {
        if (idEmpleado == null) {
            return List.of();
        }
        if (!empleadoPersonaRepository.existsById(idEmpleado)) {
            log.warn("Empleo {} sin persona en empleado_persona: no se valida cruce entre empleos", idEmpleado);
            return List.of();
        }
        return empleadoPersonaRepository.findOtrosEmpleosDeLaPersona(idEmpleado);
    }

    static boolean seCruzan(LocalTime inicioA, LocalTime finA, LocalTime inicioB, LocalTime finB) {
        return inicioA.isBefore(finB) && inicioB.isBefore(finA);
    }

    /** Dias de la semana presentes en [desde, hasta] (hasta nulo = abierto). */
    static Set<Dia> diasEnRango(LocalDate desde, LocalDate hasta) {
        Set<Dia> dias = EnumSet.noneOf(Dia.class);
        for (int i = 0; i < 7; i++) {
            LocalDate fecha = desde.plusDays(i);
            if (hasta != null && fecha.isAfter(hasta)) {
                break;
            }
            dias.add(JornadaEfectivaResolver.mapearDia(fecha.getDayOfWeek()));
        }
        return dias;
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDate minNullable(LocalDate a, LocalDate b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isBefore(b) ? a : b;
    }
}
