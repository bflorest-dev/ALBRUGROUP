package pe.albrugroup.rrhh_service.integration.schedule;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import pe.albrugroup.rrhh_service.entity.enums.Modalidad;
import pe.albrugroup.rrhh_service.exception.AuthServiceException;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ScheduleServiceClient {

    @Qualifier("scheduleRestTemplate")
    private final RestTemplate scheduleRestTemplate;

    @org.springframework.beans.factory.annotation.Value("${internal.shared-secret:}")
    private String internalSecret;

    public void notificarBajaEmpleado(String authHeader, Long empleadoId, LocalDate fechaFin) {
        HttpEntity<Map<String, LocalDate>> entity = new HttpEntity<>(Map.of("fechaFin", fechaFin), buildHeaders(authHeader));
        try {
            scheduleRestTemplate.exchange(
                    "/bajas/empleado/{empleadoId}",
                    HttpMethod.POST,
                    entity,
                    Void.class,
                    empleadoId
            );
        } catch (RestClientResponseException e) {
            throw AuthServiceException.from(e);
        }
    }

    public void sincronizarContrato(Long empleadoId,
                                    Long idPersona,
                                    Long contratoId,
                                    Modalidad modalidad,
                                    LocalDate fechaInicio,
                                    LocalDate fechaFin) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("idContrato", contratoId);
        payload.put("idPersona", idPersona);
        payload.put("modalidad", modalidad.name());
        payload.put("fechaInicio", fechaInicio);
        payload.put("fechaFin", fechaFin);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, buildHeaders(null));
        try {
            scheduleRestTemplate.exchange(
                    "/horarios/internal/empleados/{empleadoId}/contrato",
                    HttpMethod.POST,
                    entity,
                    Void.class,
                    empleadoId
            );
        } catch (RestClientResponseException e) {
            throw AuthServiceException.from(e);
        }
    }

    private HttpHeaders buildHeaders(String authHeader) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (authHeader != null && !authHeader.isBlank()) {
            headers.set(HttpHeaders.AUTHORIZATION, authHeader);
        }
        if (internalSecret != null && !internalSecret.isBlank()) {
            headers.set("X-Internal-Secret", internalSecret);
        }
        return headers;
    }
}
