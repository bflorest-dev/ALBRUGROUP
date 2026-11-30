package pe.albrugroup.schedule_service.entity.request.horario;

import jakarta.validation.constraints.NotNull;
import lombok.*;
import pe.albrugroup.schedule_service.entity.enums.Dia;

import java.time.LocalTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BloqueHorarioRequest {

    @NotNull(message = "dia es obligatorio")
    private Dia dia;

    @NotNull(message = "horaEntrada es obligatoria")
    private LocalTime horaEntrada;

    @NotNull(message = "horaSalida es obligatoria")
    private LocalTime horaSalida;

    private LocalTime inicioAlmuerzo;

    private LocalTime finAlmuerzo;

    @Builder.Default
    @NotNull(message = "laborable es obligatorio")
    private Boolean laborable = Boolean.TRUE;

    /**
     * Solo aplica a días de descanso (laborable=false). El descanso principal libera un día del
     * objetivo mensual; los secundarios no. Si el horario tiene un único descanso se marca
     * principal automáticamente en el backend.
     */
    @Builder.Default
    private Boolean descansoPrincipal = Boolean.FALSE;
}
