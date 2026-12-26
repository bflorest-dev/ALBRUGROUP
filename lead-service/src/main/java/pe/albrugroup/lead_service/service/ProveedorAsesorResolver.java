package pe.albrugroup.lead_service.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import pe.albrugroup.lead_service.configuration.CurrentUser;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.ProveedorRef;
import pe.albrugroup.lead_service.exception.ForbiddenException;
import pe.albrugroup.lead_service.repository.EquipoProveedorRepository;
import pe.albrugroup.lead_service.security.EquipoFilterInterceptor;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Proveedor que gestiona el asesor autenticado: el de su equipo activo (header {@code X-Equipo-Id} si es uno
 * de sus equipos) o, sin header, el de sus equipos. Regla de negocio: un asesor gestiona UN solo proveedor;
 * si por configuracion resultara mas de uno se toma el primero por nombre (determinista). Sin proveedor →
 * 403 explicito en vez de mostrar datos vacios que parezcan reales.
 */
@Component
@RequiredArgsConstructor
public class ProveedorAsesorResolver {

    private final CurrentUser currentUser;
    private final EquipoProveedorRepository equipoProveedorRepository;
    private final HttpServletRequest request;

    public ProveedorRef resolver() {
        List<Long> equipos = currentUser.equipos();
        if (equipos == null || equipos.isEmpty()) {
            throw new ForbiddenException("No tienes un equipo asignado. Contacta a tu supervisor.");
        }
        Long activo = equipoActivoHeader();
        List<Long> efectivos = activo != null && equipos.contains(activo) ? List.of(activo) : equipos;
        return equipoProveedorRepository.findByIdEquipoIn(efectivos).stream()
                .map(ep -> ep.getProveedor())
                .filter(Objects::nonNull)
                .distinct()
                .sorted(Comparator.comparing(pr -> pr.getNombre(), Comparator.nullsLast(String::compareTo)))
                .map(pr -> new ProveedorRef(pr.getId(), pr.getNombre()))
                .findFirst()
                .orElseThrow(() -> new ForbiddenException(
                        "Tu equipo no tiene un proveedor asignado. Contacta a tu supervisor."));
    }

    private Long equipoActivoHeader() {
        String raw = request.getHeader(EquipoFilterInterceptor.HEADER_EQUIPO);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
