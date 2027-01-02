package pe.albrugroup.rrhh_service.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import pe.albrugroup.rrhh_service.entity.enums.Banco;
import pe.albrugroup.rrhh_service.entity.enums.CategoriaPersonal;
import pe.albrugroup.rrhh_service.entity.enums.Distrito;
import pe.albrugroup.rrhh_service.entity.enums.EstadoOperativo;
import pe.albrugroup.rrhh_service.entity.enums.Origen;
import pe.albrugroup.rrhh_service.entity.enums.PuestoTrabajo;
import pe.albrugroup.rrhh_service.entity.request.PageRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.CerrarContratoRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.DatosContactoCorporativoRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.DatosContactoUbicacionRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.DatosFinancierosRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.DatosPersonalesRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.RegistrarEmpleadoRequest;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoReporteAsistenciaResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoAntiguedadResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoSueldoResponse;
import pe.albrugroup.rrhh_service.entity.response.ReporteEmpleadoResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoIdentidadResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoRolResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoResponse;
import pe.albrugroup.rrhh_service.entity.response.PageResponse;
import pe.albrugroup.rrhh_service.security.UserSession;
import pe.albrugroup.rrhh_service.service.EmpleadoAntiguedadExcelService;
import pe.albrugroup.rrhh_service.service.EmpleadoSueldoExcelService;
import pe.albrugroup.rrhh_service.service.ReporteEmpleadosExcelService;
import pe.albrugroup.rrhh_service.usecase.IEmpleado;

import java.time.LocalDate;
import java.util.List;

@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "Empleados", description = "Gestion y registro de empleados")
@RequestMapping("/empleados")
public class EmpleadoController {

    private final IEmpleado empleadoService;
    private final EmpleadoAntiguedadExcelService empleadoAntiguedadExcelService;
    private final EmpleadoSueldoExcelService empleadoSueldoExcelService;
    private final ReporteEmpleadosExcelService reporteEmpleadosExcelService;

    @PatchMapping("/{id}/lista-negra")
    @PreAuthorize("hasAuthority('BLACKLIST_EMPLEADO')")
    @Operation(summary = "Lista negra", description = "Marca a la PERSONA en lista negra y da de baja todos sus empleos activos.")
    public ResponseEntity<EmpleadoResponse> marcarListaNegra(@PathVariable @Positive Long id,
                                                             @AuthenticationPrincipal UserSession user,
                                                             @RequestHeader(value = "Authorization", required = false) String authHeader) {
        var emplado = empleadoService.listaNegraEmpleado(id, user.empleadoId(), authHeader);
        return ResponseEntity.ok(emplado);
    }

    @PostMapping("/{id}/baja")
    @PreAuthorize("hasAuthority('CANCEL_CONTRATOS')")
    @Operation(summary = "Dar de baja a empleado", description = "Cierra contrato vigente, desactiva perfil, deshabilita acceso y notifica cierre de sesion activa.")
    public ResponseEntity<EmpleadoResponse> darDeBaja(
            @PathVariable @Positive Long id,
            @Valid @RequestBody CerrarContratoRequest request,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        var empleado = empleadoService.darDeBajaEmpleado(id, request, authHeader);
        return ResponseEntity.ok(empleado);
    }

    @Operation(summary = "Listado de Empleados",
            description = "Obtiene empleados con filtros opcionales por texto libre, documento, celular, distrito, banco, empresa contratista, " +
                    "estado operativo y paginacion.")
    @GetMapping
    @PreAuthorize("hasAuthority('READ_EMPLEADOS')")
    public ResponseEntity<PageResponse<EmpleadoResponse>> getEmpleados(
            @Parameter(description = "Texto libre para busqueda en multiples campos", example = "Perez")
            @RequestParam(required = false) String q,
            @Parameter(description = "Numero de documento (DNI u otro)", example = "12345678")
            @RequestParam(required = false) String dni,
            @Parameter(description = "Celular personal", example = "999888777")
            @RequestParam(required = false) String celular,
            @Parameter(description = "Distrito del empleado", schema = @Schema(implementation = Distrito.class))
            @RequestParam(required = false) Distrito distrito,
            @Parameter(description = "Banco para el pago", schema = @Schema(implementation = Banco.class))
            @RequestParam(required = false) Banco banco,
            @Parameter(description = "ID de la empresa contratista", example = "1")
            @RequestParam(required = false) @Positive Long idEmpresaContratista,
            @Parameter(description = "Origen del empleado", schema = @Schema(implementation = Origen.class))
            @RequestParam(required = false) Origen origen,
            @Parameter(description = "Estado operativo del empleado", schema = @Schema(implementation = EstadoOperativo.class))
            @RequestParam(required = false) EstadoOperativo estado,
            @Valid @ModelAttribute PageRequest pageRequest
    ) {
        return ResponseEntity.ok(
                empleadoService.getEmpleados(q, dni, celular, distrito, banco, idEmpresaContratista, origen, estado, pageRequest)
        );
    }

    @Operation(
            summary = "Busqueda universal de empleados",
            description = "Busca empleados por un dato unico (documento, nombres, apellidos, celular o correo) con paginacion."
    )
    @GetMapping("/{dato}/universal")
    @PreAuthorize("hasAuthority('READ_EMPLEADOS')")
    public ResponseEntity<PageResponse<EmpleadoResponse>> obtenerEmpleadoFiltroUniversal(
            @Parameter(description = "Dato universal para busqueda (documento, nombres, apellidos, celular o correo)", example = "Juan")
            @PathVariable String dato,
            @Valid @ModelAttribute PageRequest pageRequest) {
        return ResponseEntity.ok(
                empleadoService.getEmpleadoUniversal(dato, pageRequest)
        );
    }

    @Operation(
            summary = "Listar empleados vigentes de forma ligera",
            description = "Devuelve empleados activos con contrato vigente a la fecha actual. Permite filtrar por categoria contractual, " +
                    "por el puesto legado durante la transicion o por IDs. La prioridad es IDs, categoria y puesto legado."
    )
    @GetMapping("/light")
    @PreAuthorize("hasAuthority('READ_EMPLEADOS')")
    public ResponseEntity<List<EmpleadoRolResponse>> listarEmpleadosLight(
            @RequestParam(required = false) List<CategoriaPersonal> categoriasPersonal,
            @Deprecated(forRemoval = true)
            @RequestParam(required = false) List<PuestoTrabajo> puestosTrabajo,
            @Parameter(description = "IDs de empleado para carga granular; si se envia, prevalece sobre puestosTrabajo")
            @RequestParam(required = false) List<Long> empleadoIds
    ) {
        return ResponseEntity.ok(empleadoService.listarEmpleadosLight(categoriasPersonal, puestosTrabajo, empleadoIds));
    }

    @Operation(
            summary = "Resolver identidad de empleados",
            description = "Devuelve nombres y apellidos por ID, incluyendo empleados con contratos históricos, para trazabilidad."
    )
    @GetMapping("/identidad")
    @PreAuthorize("hasAnyAuthority('READ_EMPLEADOS', 'READ_HISTORIAL_POSTULANTES', 'READ_POSTULACIONES_SUPERVISOR')")
    public ResponseEntity<List<EmpleadoIdentidadResponse>> listarIdentidadEmpleados(
            @RequestParam List<Long> empleadoIds
    ) {
        return ResponseEntity.ok(empleadoService.listarIdentidadEmpleados(empleadoIds));
    }

    @Operation(
            summary = "Listar capacitadores por rol de acceso",
            description = "Devuelve empleados activos con contrato vigente cuyo usuario tiene asignado el rol CAPACITADOR."
    )
    @GetMapping("/capacitadores")
    @PreAuthorize("hasAuthority('READ_PERSONAL_RECRUITMENT')")
    public ResponseEntity<List<EmpleadoRolResponse>> listarCapacitadores(
            @RequestHeader(value = org.springframework.http.HttpHeaders.AUTHORIZATION, required = false) String authHeader
    ) {
        return ResponseEntity.ok(empleadoService.listarCapacitadores(authHeader));
    }

    @Operation(
            summary = "Listar empleados para asistencia por periodo",
            description = "Devuelve empleados con contrato que se solapa con el rango consultado, incluyendo bajas históricas. " +
                    "La prioridad de filtros es IDs, categoria contractual y puesto legado."
    )
    @GetMapping("/asistencia")
    @PreAuthorize("hasAuthority('READ_EMPLEADOS')")
    public ResponseEntity<List<EmpleadoRolResponse>> listarEmpleadosAsistencia(
            @RequestParam LocalDate desde,
            @RequestParam LocalDate hasta,
            @RequestParam(required = false) List<CategoriaPersonal> categoriasPersonal,
            @Deprecated(forRemoval = true)
            @RequestParam(required = false) List<PuestoTrabajo> puestosTrabajo,
            @RequestParam(required = false) List<Long> empleadoIds
    ) {
        if (hasta.isBefore(desde)) {
            throw new IllegalArgumentException("El rango de asistencia es inválido.");
        }
        return ResponseEntity.ok(empleadoService.listarEmpleadosAsistencia(
                desde, hasta, categoriasPersonal, puestosTrabajo, empleadoIds));
    }

    @Operation(
            summary = "Listar personal activo para recruitment",
            description = "Devuelve empleados activos con contrato vigente cuyo puesto de trabajo es CAPACITADOR, RECLUTADOR o RRHH."
    )
    @GetMapping("/personal-recruitment")
    @PreAuthorize("hasAuthority('READ_PERSONAL_RECRUITMENT')")
    public ResponseEntity<List<EmpleadoRolResponse>> listarPersonalRecruitment() {
        return ResponseEntity.ok(empleadoService.listarPersonalRecruitment());
    }

    @Operation(
            summary = "Obtener empleado por numero de documento",
            description = "Devuelve la informacion del empleado asociado al numero de documento."
    )
    @GetMapping("/{documento}/numero-documento")
    @PreAuthorize("hasAuthority('READ_EMPLEADOS')")
    public ResponseEntity<EmpleadoResponse> getEmpleadoNumeroDocumento(
            @Parameter(description = "Numero de documento del empleado", example = "12345678")
            @PathVariable @Positive String documento) {
        return ResponseEntity.ok(empleadoService.getEmpleadoDocumento(documento));
    }

    @Operation(summary = "Obtener empleo", description = "Devuelve el empleo con sus otros empleos (otras empresas) de la misma persona.")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('READ_EMPLEADOS')")
    public ResponseEntity<EmpleadoResponse> getEmpleado(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(empleadoService.getEmpleado(id));
    }

    @Operation(summary = "Registrar empleado",
            description = "Registra un nuevo empleado a partir de datos personales, de contacto, financieros y corporativos.")
    @PostMapping
    @PreAuthorize("hasAuthority('CREATE_EMPLEADOS')")
    public ResponseEntity<EmpleadoResponse> registrarEmpleado(@RequestBody RegistrarEmpleadoRequest request,
                                                              @AuthenticationPrincipal UserSession user) {
        var empleado = empleadoService.registrarEmpleado(request, user.empleadoId());
        return ResponseEntity.status(HttpStatus.CREATED).body(empleado);
    }

    @Operation(summary = "Actualizar datos personales",
            description = "Actualiza nombres, apellidos, documento, estado civil, fecha de nacimiento y datos personales del empleado.")
    @PatchMapping("/{id}/datos-personales")
    @PreAuthorize("hasAuthority('UPDATE_EMPLEADOS')")
    public ResponseEntity<EmpleadoResponse> actulizarDatosPersonales(@RequestBody DatosPersonalesRequest request,
                                                                     @Parameter(description = "ID del empleado", example = "10")
                                                                     @PathVariable @Positive Long id,
                                                                     @RequestHeader(value = "Authorization", required = false) String authHeader) {
        var empleado = empleadoService.actualizarDatosPersonales(id, request, authHeader);
        return ResponseEntity.ok(empleado);
    }

    @Operation(summary = "Actualizar datos de contacto y ubicacion",
            description = "Actualiza celular, correo, direccion y distrito del empleado.")
    @PatchMapping("/{id}/datos-contacto-ubicacion")
    @PreAuthorize("hasAuthority('UPDATE_EMPLEADOS')")
    public ResponseEntity<EmpleadoResponse> actulizarDatosContactoUbicacion(@RequestBody DatosContactoUbicacionRequest request,
                                                                            @Parameter(description = "ID del empleado", example = "10")
                                                                            @PathVariable @Positive Long id) {
        var empleado = empleadoService.actualizarContactoUbicacion(id, request);
        return ResponseEntity.ok(empleado);
    }

    @Operation(summary = "Actualizar datos financieros",
            description = "Actualiza banco, cuenta bancaria, CCI y datos financieros del empleado.")
    @PatchMapping("/{id}/datos-financieros")
    @PreAuthorize("hasAuthority('UPDATE_EMPLEADOS')")
    public ResponseEntity<EmpleadoResponse> actualizarDatosFinancieros(@RequestBody DatosFinancierosRequest request,
                                                                       @Parameter(description = "ID del empleado", example = "10")
                                                                       @PathVariable @Positive Long id) {
        var empleado = empleadoService.actualizarDatosFinancieros(id, request);
        return ResponseEntity.ok(empleado);
    }

    @Operation(summary = "Actualizar datos corporativos",
            description = "Actualiza el correo y celular corporativo, y demas datos de contacto corporativo del empleado.")
    @PatchMapping("/{id}/datos-corporativos")
    @PreAuthorize("hasAuthority('UPDATE_EMPLEADOS')")
    public ResponseEntity<EmpleadoResponse> actualizarDatosCorporativos(@RequestBody DatosContactoCorporativoRequest request,
                                                                        @Parameter(description = "ID del empleado", example = "10")
                                                                        @PathVariable @Positive Long id) {
        var empleado = empleadoService.actualizarContactoCorporativo(id, request);
        return ResponseEntity.ok(empleado);
    }

    @Operation(summary = "Reporte de asistencia mensual",
            description = "Devuelve metadata de empleados con contrato vigente en el periodo para cruzar con el resumen de schedule-service.")
    @GetMapping("/reporte-asistencia")
    @PreAuthorize("hasAuthority('READ_ASISTENCIAS_CUMPLIMIENTO')")
    public ResponseEntity<List<EmpleadoReporteAsistenciaResponse>> listarEmpleadosReporteAsistencia(
            @RequestParam @Min(2000) Integer anio,
            @RequestParam @Min(1) @Max(12) Integer mes,
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        return ResponseEntity.ok(empleadoService.listarEmpleadosReporteAsistencia(anio, mes, authHeader));
    }

    @GetMapping("/reportes/empleados")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','RRHH') and hasAuthority('EXPORT_REPORTE_ASISTENCIA')")
    public ResponseEntity<List<ReporteEmpleadoResponse>> listarReporteEmpleados(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return ResponseEntity.ok(empleadoService.listarReporteEmpleados(authHeader));
    }

    @GetMapping("/reportes/empleados/export-excel")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','RRHH') and hasAuthority('EXPORT_REPORTE_ASISTENCIA')")
    public ResponseEntity<byte[]> exportarReporteEmpleados(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"reporte-empleados-" + LocalDate.now() + ".xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(reporteEmpleadosExcelService.generar(authHeader));
    }

    @Operation(summary = "Reporte de antigüedad",
            description = "Lista empleados activos ordenados por la fecha de su primer contrato.")
    @GetMapping("/reportes/antiguedad")
    @PreAuthorize("hasAuthority('EXPORT_REPORTE_ASISTENCIA')")
    public ResponseEntity<List<EmpleadoAntiguedadResponse>> listarReporteAntiguedad(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(required = false) String rolPrincipal,
            @RequestParam(required = false) @Min(2000) Integer anio,
            @RequestParam(required = false) @Min(1) @Max(12) Integer mes) {
        return ResponseEntity.ok(empleadoService.listarReporteAntiguedad(authHeader, rolPrincipal, anio, mes));
    }

    @Operation(summary = "Exportar reporte de antigüedad",
            description = "Descarga en Excel los empleados activos ordenados por su primer contrato.")
    @GetMapping("/reportes/antiguedad/export-excel")
    @PreAuthorize("hasAuthority('EXPORT_REPORTE_ASISTENCIA')")
    public ResponseEntity<byte[]> exportarReporteAntiguedad(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(required = false) String rolPrincipal,
            @RequestParam(required = false) @Min(2000) Integer anio,
            @RequestParam(required = false) @Min(1) @Max(12) Integer mes) {
        String filename = "reporte-antiguedad-" + LocalDate.now() + ".xlsx";
        byte[] body = empleadoAntiguedadExcelService.generarExcel(authHeader, rolPrincipal, anio, mes);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(body);
    }

    @Operation(summary = "Reporte de sueldos",
            description = "Lista empleados activos ordenados por el sueldo de su contrato vigente. Disponible solo para ADMINISTRADOR.")
    @GetMapping("/reportes/sueldos")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<EmpleadoSueldoResponse>> listarReporteSueldos(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(required = false) String rolPrincipal) {
        return ResponseEntity.ok(empleadoService.listarReporteSueldos(authHeader, rolPrincipal));
    }

    @Operation(summary = "Exportar reporte de sueldos",
            description = "Descarga en Excel los empleados activos ordenados por el sueldo de su contrato vigente.")
    @GetMapping("/reportes/sueldos/export-excel")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<byte[]> exportarReporteSueldos(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(required = false) String rolPrincipal) {
        String filename = "reporte-sueldos-" + LocalDate.now() + ".xlsx";
        byte[] body = empleadoSueldoExcelService.generarExcel(authHeader, rolPrincipal);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(body);
    }
}
