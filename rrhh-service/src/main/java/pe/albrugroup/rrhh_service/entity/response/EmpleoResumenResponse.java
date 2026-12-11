package pe.albrugroup.rrhh_service.entity.response;

import lombok.*;
import pe.albrugroup.rrhh_service.entity.enums.EstadoOperativo;

/** Resumen de un empleo (persona x empresa contratista). */
@Builder @Getter @Setter
@AllArgsConstructor @NoArgsConstructor
public class EmpleoResumenResponse {

    private Long idEmpleado;
    private Long idEmpresaContratista;
    private String empresaContratista;
    private EstadoOperativo estadoOperativo;
}
