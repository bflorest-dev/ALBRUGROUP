package pe.albrugroup.rrhh_service.integration.auth.dto;

import lombok.*;

import java.time.LocalDate;

@Getter @Setter @Builder
@AllArgsConstructor @NoArgsConstructor
public class RegistrarUsuarioRequest {
    private Long empleadoId;
    private String nombres;
    private String apellidos;
    private String dni;
    private String email;
    /** Dominio del username segun la empresa del empleo, ej. "runa.pe". */
    private String dominioUsuario;
    private LocalDate fechaIngresoEmpleado;
}
