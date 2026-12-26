package pe.albrugroup.lead_service.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Datos de otros servicios que necesita el calculo de comisiones: modalidad de contrato por dia (rrhh) y
 * detalle diario de asistencia (schedule). Autentica con el secreto compartido (X-Internal-Secret), no con
 * el JWT del usuario, porque el asesor no tiene READ_CONTRATOS ni READ_ASISTENCIAS_CUMPLIMIENTO. Por eso
 * quien llama decide a quien se consulta: "Mi comision" solo pide al empleado autenticado; los tabs de admin
 * piden a los asesores que ya devolvio la consulta de ventas (protegida por su propio permiso). Si falla, la
 * excepcion se propaga: no se calcula una comision sin descuentos o sin cuota en silencio.
 */
@Component
public class ComisionIntegracionClient {

    private static final String SECRET_HEADER = "X-Internal-Secret";
    /** Limite de ids de /contratos/internal/modalidades-mes (@Size max 500). */
    private static final int LOTE_RRHH = 500;
    private static final int LOTE_SCHEDULE = 200;

    private final RestClient rrhh;
    private final RestClient schedule;
    private final String internalSecret;

    public ComisionIntegracionClient(
            RestClient.Builder builder,
            @Value("${app.rrhh.base-url:http://rrhh-service:8082}") String rrhhBaseUrl,
            @Value("${app.schedule.base-url:http://schedule-service:8085}") String scheduleBaseUrl,
            @Value("${internal.shared-secret:}") String internalSecret
    ) {
        this.rrhh = builder.clone().baseUrl(rrhhBaseUrl).build();
        this.schedule = builder.clone().baseUrl(scheduleBaseUrl).build();
        this.internalSecret = internalSecret;
    }

    /** Modalidad por tramos del empleado en el mes; null si rrhh no devolvio al empleado. */
    public ModalidadMes modalidadMes(Long idEmpleado, YearMonth mes) {
        return modalidadesMes(List.of(idEmpleado), mes).get(idEmpleado);
    }

    /** Modalidad por tramos de cada empleado en el mes (bulk). Un empleado que rrhh no devolvio no esta en el mapa. */
    public Map<Long, ModalidadMes> modalidadesMes(Collection<Long> idsEmpleado, YearMonth mes) {
        Map<Long, ModalidadMes> resultado = new HashMap<>();
        for (List<Long> lote : lotes(idsEmpleado, LOTE_RRHH)) {
            List<ModalidadMes> resp = rrhh.get()
                    .uri(uri -> uri.path("/contratos/internal/modalidades-mes")
                            .queryParam("ids", lote.toArray())
                            .queryParam("anio", mes.getYear())
                            .queryParam("mes", mes.getMonthValue())
                            .build())
                    .header(SECRET_HEADER, internalSecret)
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<ModalidadMes>>() {});
            if (resp != null) {
                for (ModalidadMes m : resp) {
                    if (m != null && m.idEmpleado() != null) resultado.put(m.idEmpleado(), m);
                }
            }
        }
        return resultado;
    }

    /** Dias de cumplimiento del empleado en el rango (vacio si schedule no lo devolvio). */
    public List<DiaCumplimiento> cumplimiento(Long idEmpleado, LocalDate desde, LocalDate hasta) {
        return cumplimientos(List.of(idEmpleado), desde, hasta).getOrDefault(idEmpleado, List.of());
    }

    /** Dias de cumplimiento de cada empleado en el rango (bulk). Un empleado sin datos no esta en el mapa. */
    public Map<Long, List<DiaCumplimiento>> cumplimientos(Collection<Long> idsEmpleado, LocalDate desde, LocalDate hasta) {
        Map<Long, List<DiaCumplimiento>> resultado = new HashMap<>();
        for (List<Long> lote : lotes(idsEmpleado, LOTE_SCHEDULE)) {
            CumplimientoDetalle resp = schedule.post()
                    .uri("/asistencia/internal/cumplimiento/detalle")
                    .header(SECRET_HEADER, internalSecret)
                    .body(Map.of("empleadoIds", lote, "desde", desde, "hasta", hasta))
                    .retrieve()
                    .body(CumplimientoDetalle.class);
            if (resp != null && resp.empleados() != null) {
                for (CumplimientoEmpleado e : resp.empleados()) {
                    if (e != null && e.idEmpleado() != null) {
                        resultado.put(e.idEmpleado(), e.dias() == null ? List.of() : e.dias());
                    }
                }
            }
        }
        return resultado;
    }

    private static List<List<Long>> lotes(Collection<Long> ids, int tamano) {
        List<Long> unicos = ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        List<List<Long>> lotes = new ArrayList<>();
        for (int i = 0; i < unicos.size(); i += tamano) {
            lotes.add(unicos.subList(i, Math.min(i + tamano, unicos.size())));
        }
        return lotes;
    }

    public record ModalidadMes(Long idEmpleado, int diasMes, int diasConContrato, List<Tramo> tramos) {
        public record Tramo(String modalidad, LocalDate desde, LocalDate hasta, int dias) {
        }
    }

    public record CumplimientoDetalle(List<CumplimientoEmpleado> empleados) {
    }

    public record CumplimientoEmpleado(Long idEmpleado, List<DiaCumplimiento> dias) {
    }

    public record DiaCumplimiento(
            LocalDate fecha,
            Boolean laborable,
            Boolean salidaForzada,
            LocalTime horaEntradaAsistencia,
            Boolean tardanza,
            Integer minutosRetrasoDia,
            Integer minutosTardanzaDia
    ) {
    }
}
