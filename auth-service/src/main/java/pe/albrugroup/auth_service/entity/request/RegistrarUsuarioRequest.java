package pe.albrugroup.auth_service.entity.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.*;

import java.time.LocalDate;

@Getter @Setter @Builder
@AllArgsConstructor @NoArgsConstructor
public class RegistrarUsuarioRequest {

    @NotNull(message = "EmpleadoID es obligatorio")
    private Long empleadoId;
    @NotBlank(message = "Nombres son obligatorios")
    private String nombres;
    @NotBlank(message = "Apellidos son obligatorios")
    private String apellidos;
    @NotBlank(message = "Dni es obligatorio")
    private String dni;
    @NotBlank(message = "Falta Email")
    @Email(message = "Email Invalido")
    private String email;
    @NotNull(message = "Fecha de ingreso del empleado es obligatoria")
    private LocalDate fechaIngresoEmpleado;
    /**
     * Dominio del username segun la empresa contratista del empleo (ej. "runa.pe").
     * Obligatorio al crear; si llega nulo en una actualizacion se conserva el dominio actual.
     */
    @Pattern(regexp = "^[a-z0-9-]+(\\.[a-z0-9-]+)+$", message = "Dominio de usuario invalido")
    private String dominioUsuario;
}


