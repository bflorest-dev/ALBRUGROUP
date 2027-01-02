package pe.albrugroup.rrhh_service.entity.response;

import pe.albrugroup.rrhh_service.entity.enums.Documento;
import java.time.LocalDate;

public record ReporteEmpleadoResponse(
        Long idEmpleado, String nombreAgencia, String nombres, String apellidoPaterno,
        String apellidoMaterno, String correoPersonal, String celularPersonal,
        Documento tipoDocumento, String numeroDocumento, String direccion, LocalDate fechaNacimiento) {
}
