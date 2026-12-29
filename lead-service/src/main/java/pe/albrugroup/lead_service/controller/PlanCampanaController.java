package pe.albrugroup.lead_service.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import pe.albrugroup.lead_service.entity.request.PlanCampanaRequest;
import pe.albrugroup.lead_service.entity.response.PlanCampanaResponse;
import pe.albrugroup.lead_service.service.CatalogoProveedorScopeService;
import pe.albrugroup.lead_service.service.PlanCampanaService;

import java.util.List;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/plan-campanas")
public class PlanCampanaController {

    private final PlanCampanaService service;
    private final CatalogoProveedorScopeService scopeService;

    @GetMapping @PreAuthorize("hasAuthority('READ_PLANES')")
    public ResponseEntity<List<PlanCampanaResponse>> listar(
            @RequestParam(required = false) Long idProveedor,
            @RequestParam(defaultValue = "false") boolean incluirInactivas
    ) {
        return ResponseEntity.ok(scopeService.filtrarLectura(
                service.listar(idProveedor, incluirInactivas), PlanCampanaResponse::getIdProveedor));
    }

    @PostMapping @PreAuthorize("hasAuthority('CREATE_PLANES')")
    public ResponseEntity<PlanCampanaResponse> crear(@Valid @RequestBody PlanCampanaRequest request) {
        scopeService.validarGestion(request.getIdProveedor());
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(request));
    }

    @PutMapping("/{idPlanCampana}") @PreAuthorize("hasAuthority('UPDATE_PLANES')")
    public ResponseEntity<PlanCampanaResponse> actualizar(
            @PathVariable Long idPlanCampana,
            @Valid @RequestBody PlanCampanaRequest request
    ) {
        scopeService.validarGestion(service.idProveedorDe(idPlanCampana));
        return ResponseEntity.ok(service.actualizar(idPlanCampana, request));
    }
}
