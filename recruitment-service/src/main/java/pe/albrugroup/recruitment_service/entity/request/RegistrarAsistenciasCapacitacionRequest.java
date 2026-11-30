package pe.albrugroup.recruitment_service.entity.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RegistrarAsistenciasCapacitacionRequest {

    @NotEmpty(message = "Debe enviar al menos un registro de asistencia")
    @Valid
    private List<AsistenciaCapacitacionRequest> registros;
}
