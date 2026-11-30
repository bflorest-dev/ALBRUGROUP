package pe.albrugroup.recruitment_service.entity.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.albrugroup.recruitment_service.entity.enums.EstadoAsistenciaCapacitacion;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AsistenciaCapacitacionResponse {

    private Long id;
    private Long idPostulacion;
    private LocalDate fecha;
    private EstadoAsistenciaCapacitacion estado;
    private String observacion;
    private Long idEmpleadoRegistrador;
    private Instant createdAt;
    private Instant updatedAt;
}
