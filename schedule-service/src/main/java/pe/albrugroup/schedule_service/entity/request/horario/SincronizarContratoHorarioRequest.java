package pe.albrugroup.schedule_service.entity.request.horario;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.albrugroup.schedule_service.entity.enums.ModalidadContrato;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SincronizarContratoHorarioRequest {

    @NotNull
    private Long idContrato;

    @NotNull
    private ModalidadContrato modalidad;

    @NotNull
    private LocalDate fechaInicio;

    private LocalDate fechaFin;

    /** Persona del empleo (rrhh). Mantiene empleado_persona para validar cruces entre empleos. */
    private Long idPersona;

    @AssertTrue(message = "La fechaFin no puede ser anterior a fechaInicio")
    public boolean isRangoValido() {
        return fechaInicio == null || fechaFin == null || !fechaFin.isBefore(fechaInicio);
    }
}
