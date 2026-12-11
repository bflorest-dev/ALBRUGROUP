package pe.albrugroup.rrhh_service.entity.response;

import lombok.*;
import pe.albrugroup.rrhh_service.entity.enums.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Identidad de una persona y sus empleos (uno por empresa contratista). */
@Builder @Getter @Setter
@AllArgsConstructor @NoArgsConstructor
public class PersonaResponse {

    private Long id;
    private String nombres;
    private String apellidos;
    private Documento tipoDocumento;
    private String numeroDocumento;
    private Nacionalidad nacionalidad;
    private LocalDate fechaNacimiento;
    private EstadoCivil estadoCivil;
    private Boolean tieneHijos;
    private String celularPersonal;
    private String correoPersonal;
    private Distrito distrito;
    private String direccion;
    private Boolean listaNegra;
    @Builder.Default
    private List<EmpleoResumenResponse> empleos = new ArrayList<>();
}
