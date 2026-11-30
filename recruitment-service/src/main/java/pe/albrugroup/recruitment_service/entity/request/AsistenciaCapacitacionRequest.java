package pe.albrugroup.recruitment_service.entity.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.albrugroup.recruitment_service.entity.enums.EstadoAsistenciaCapacitacion;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AsistenciaCapacitacionRequest {

    @NotNull(message = "La postulación de asistencia es obligatoria")
    private Long idPostulacion;

    @NotNull(message = "La fecha de asistencia es obligatoria")
    private LocalDate fecha;

    @NotNull(message = "El estado de asistencia es obligatorio")
    private EstadoAsistenciaCapacitacion estado;

    private String observacion;
}
