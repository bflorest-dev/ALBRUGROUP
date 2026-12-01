package pe.albrugroup.billing_service.entity.request;

import jakarta.validation.constraints.NotNull;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.util.List;

/**
 * Conjunto de bonos que debe tener asignado el empleado. Idempotente: los enviados quedan activos, los
 * demas se desactivan. Lista vacia = sin bonos.
 */
public record AsignarBonosRequest(
        @NotNull List<@NotNull TipoBono> tipos
) {
}
