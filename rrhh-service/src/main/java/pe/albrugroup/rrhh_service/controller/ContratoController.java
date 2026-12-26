package pe.albrugroup.rrhh_service.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import pe.albrugroup.rrhh_service.entity.request.PageRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.ActualizarContratoVigenteRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.RegistrarContratoRequest;
import pe.albrugroup.rrhh_service.entity.response.ContratoResponse;
import pe.albrugroup.rrhh_service.entity.response.MiCategoriaPersonalResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoBancoResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoPlanillaResponse;
import pe.albrugroup.rrhh_service.entity.response.ModalidadMesResponse;
import pe.albrugroup.rrhh_service.entity.response.PageResponse;
import pe.albrugroup.rrhh_service.security.UserSession;
import pe.albrugroup.rrhh_service.usecase.IContrato;

import java.util.List;
import java.time.YearMonth;

@RestController @Validated
@RequiredArgsConstructor
@Tag(name = "Contratos", description = "Gestion y registro de Contratos/Puestos de Trabajo")
@RequestMapping("/contratos")
public class ContratoController {

    private final IContrato contratoService;

    @Operation(summary = "Histórico de contratos por empleado",
            description = "Obtiene el listado completo de contratos registrados para un empleado.")
    @GetMapping("/{id}/historico") @PreAuthorize("hasAuthority('READ_CONTRATOS')")
    public ResponseEntity<PageResponse<ContratoResponse>> listarContratosEmpleado(
    @Parameter(description = "ID del empleado", example = "10")
            @PathVariable @Positive Long id,
            @Valid @ModelAttribute PageRequest pageRequest) {
        return ResponseEntity.ok(
                contratoService.listarContratosEmpleado(id, pageRequest)
        );
    }
    @Operation(summary = "Categoria de mi contrato vigente",
            description = "Devuelve solo la categoria (OPERATIVO/ESTRUCTURAL/MANTENIMIENTO) del contrato vigente del usuario autenticado.")
    @GetMapping("/mi-categoria") @PreAuthorize("isAuthenticated()")
    public ResponseEntity<MiCategoriaPersonalResponse> getMiCategoriaPersonal(@AuthenticationPrincipal UserSession user) {
        return ResponseEntity.ok(contratoService.getMiCategoriaPersonal(user.empleadoId()));
    }

    @Operation(summary = "Contrato vigente por empleado",
            description = "Devuelve el contrato vigente del empleado según la fecha actual.")
    @GetMapping("/{id}/vigente") @PreAuthorize("hasAuthority('READ_CONTRATOS')")
    public ResponseEntity<ContratoResponse> getContratoVigenteEmpleado(
            @Parameter(description = "ID del empleado", example = "10")
            @PathVariable @Positive Long id) {
        return ResponseEntity.ok(contratoService.getContratoVigente(id));
    }

    @Operation(summary = "Editar contrato vigente",
            description = "Actualiza el contrato vigente del empleado sin crear un nuevo registro historico.")
    @PutMapping("/{id}/vigente") @PreAuthorize("hasAuthority('UPDATE_CONTRATO_VIGENTE_ADMIN')")
    public ResponseEntity<ContratoResponse> actualizarContratoVigente(
            @Valid @RequestBody ActualizarContratoVigenteRequest request,
            @Parameter(description = "ID del empleado", example = "10")
            @PathVariable @Positive Long id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return ResponseEntity.ok(contratoService.actualizarContratoVigente(id, request, authHeader));
    }

    @Operation(summary = "Editar contrato",
            description = "Actualiza un contrato existente, vigente o histórico, sin crear un nuevo registro.")
    @PutMapping("/{id}") @PreAuthorize("hasAuthority('UPDATE_CONTRATOS')")
    public ResponseEntity<ContratoResponse> actualizarContrato(
            @Valid @RequestBody ActualizarContratoVigenteRequest request,
            @Parameter(description = "ID del contrato", example = "25")
            @PathVariable @Positive Long id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return ResponseEntity.ok(contratoService.actualizarContrato(id, request, authHeader));
    }

    @Operation(summary = "Modalidad contractual por mes (bulk)",
            description = "Para cada empleado devuelve los tramos de modalidad del mes segun su historial de contratos, "
                    + "con los dias que cubre cada uno. Base para prorratear metas por modalidad.")
    @GetMapping("/modalidades-mes") @PreAuthorize("hasAnyAuthority('READ_CONTRATOS', 'READ_MODALIDADES_CONTRATO')")
    public ResponseEntity<List<ModalidadMesResponse>> listarModalidadesMes(
            @RequestParam @Size(min = 1, max = 500) List<@Positive Long> ids,
            @RequestParam @Min(2000) @Max(2100) Integer anio,
            @RequestParam @Min(1) @Max(12) Integer mes) {
        return ResponseEntity.ok(contratoService.listarModalidadesMes(ids, YearMonth.of(anio, mes)));
    }

    /** Modalidad por tramos del mes para servicios internos (lead-service: "Mi comision" del asesor). */
    @GetMapping("/internal/modalidades-mes")
    @PreAuthorize("hasAuthority('SERVICE_INTERNAL')")
    public ResponseEntity<List<ModalidadMesResponse>> listarModalidadesMesInternal(
            @RequestParam @Size(min = 1, max = 500) List<@Positive Long> ids,
            @RequestParam @Min(2000) @Max(2100) Integer anio,
            @RequestParam @Min(1) @Max(12) Integer mes) {
        return ResponseEntity.ok(contratoService.listarModalidadesMes(ids, YearMonth.of(anio, mes)));
    }

    @GetMapping("/internal/billing/banco/{idEmpleado}")
    @PreAuthorize("hasAuthority('SERVICE_INTERNAL')")
    public ResponseEntity<EmpleadoBancoResponse> obtenerDatosBancarios(
            @PathVariable @Positive Long idEmpleado
    ) {
        return ResponseEntity.ok(contratoService.obtenerDatosBancarios(idEmpleado));
    }

    @GetMapping("/internal/billing/periodo")
    @PreAuthorize("hasAuthority('SERVICE_INTERNAL')")
    public ResponseEntity<List<EmpleadoPlanillaResponse>> listarEmpleadosPlanilla(
            @RequestParam Integer anio,
            @RequestParam Integer mes,
            @RequestParam(required = false) Long idEmpresaContratista
    ) {
        return ResponseEntity.ok(contratoService.listarEmpleadosPlanilla(YearMonth.of(anio, mes), idEmpresaContratista));
    }
    @Operation(summary = "Registrar contrato",
            description = "Registra un nuevo contrato para el empleado. Si existe un contrato vigente, se ajusta su fecha fin " +
                    "para evitar solapamientos. Si se envia idPostulacion, tambien se confirma la contratacion asociada en recruitment.")
    @PostMapping("/{id}/registrar") @PreAuthorize("hasAuthority('CREATE_CONTRATOS')")
    public ResponseEntity<ContratoResponse> registrarContrato(@Valid @RequestBody RegistrarContratoRequest request,
                                                @Parameter(description = "ID del empleado", example = "10")
                                                                 @PathVariable @Positive Long id,
                                                 @RequestHeader(value = "Authorization", required = false) String authHeader,
                                                 @AuthenticationPrincipal UserSession user) {
        var contrato = contratoService.registrarContrato(id, request, authHeader, user.empleadoId());
        return ResponseEntity.status(HttpStatus.CREATED).body(contrato);
    }
}
