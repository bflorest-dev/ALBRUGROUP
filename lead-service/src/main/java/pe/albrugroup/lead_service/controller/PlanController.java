package pe.albrugroup.lead_service.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import pe.albrugroup.lead_service.entity.enums.ComposicionServiciosPlan;
import pe.albrugroup.lead_service.entity.request.AdicionalRequest;
import pe.albrugroup.lead_service.entity.request.PlanRequest;
import pe.albrugroup.lead_service.entity.request.PlanUpdateRequest;
import pe.albrugroup.lead_service.entity.response.AdicionalResponse;
import pe.albrugroup.lead_service.entity.response.PlanResponse;
import pe.albrugroup.lead_service.entity.response.ServiciosProveedorResponse;
import pe.albrugroup.lead_service.service.CatalogoEquipoService;
import pe.albrugroup.lead_service.service.CatalogoProveedorScopeService;
import pe.albrugroup.lead_service.service.PlanService;

import java.util.List;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/planes")
public class PlanController {

    private final PlanService service;
    private final CatalogoEquipoService catalogoEquipoService;
    private final CatalogoProveedorScopeService scopeService;
    
    @PostMapping("/adicionales") @PreAuthorize("hasAuthority('CREATE_ADICIONALES')")
    public ResponseEntity<AdicionalResponse> registrarAdicional(@Valid @RequestBody AdicionalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registrarAdicional(request));
    }

    @PostMapping @PreAuthorize("hasAuthority('CREATE_PLANES')")
    public ResponseEntity<PlanResponse> registrarPlan(@Valid @RequestBody PlanRequest request) {
        scopeService.validarGestion(request.getIdProveedor());
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registrarPlan(request));
    }

    @GetMapping @PreAuthorize("hasAuthority('READ_PLANES')")
    public ResponseEntity<List<PlanResponse>> listarPlanes(
            @RequestParam(required = false) Long idProveedor,
            @RequestParam(defaultValue = "false") boolean soloVigentes
    ) {
        return ResponseEntity.ok(catalogoEquipoService.listarPlanesVisibles(idProveedor, soloVigentes));
    }

    @GetMapping("/oferta") @PreAuthorize("hasAuthority('READ_PLANES')")
    public ResponseEntity<List<PlanResponse>> listarPlanesOferta(
            @RequestParam Long idProveedor,
            @RequestParam(required = false) Long idZona,
            @RequestParam(defaultValue = "false") boolean ignorarZona,
            @RequestParam(required = false) Boolean tienePrecioPromocional,
            @RequestParam(required = false) Boolean tieneVelocidadPromocional,
            @RequestParam(required = false) Boolean tienePromocionInterna,
            @RequestParam(required = false) ComposicionServiciosPlan tipoServicio,
            @RequestParam(required = false) Long idPlanCampana,
            @RequestParam(defaultValue = "false") boolean soloRegular,
            @RequestParam(required = false) Integer cantidadServicios
    ) {
        return ResponseEntity.ok(catalogoEquipoService.listarPlanesOfertaVisibles(
                idProveedor,
                idZona,
                ignorarZona,
                tienePrecioPromocional,
                tieneVelocidadPromocional,
                tienePromocionInterna,
                tipoServicio,
                idPlanCampana,
                soloRegular,
                cantidadServicios
        ));
    }

    @GetMapping("/adicionales") @PreAuthorize("hasAuthority('READ_ADICIONALES')")
    public ResponseEntity<List<AdicionalResponse>> listarAdicionales(@RequestParam Long idProveedor) {
        scopeService.validarLectura(idProveedor);
        return ResponseEntity.ok(service.listarAdicionales(idProveedor));
    }

    @GetMapping("/servicios") @PreAuthorize("hasAuthority('READ_PLANES')")
    public ResponseEntity<ServiciosProveedorResponse> listarServicios(@RequestParam Long idProveedor) {
        scopeService.validarLectura(idProveedor);
        return ResponseEntity.ok(service.listarServicios(idProveedor));
    }

    @PutMapping("/{idPlan}") @PreAuthorize("hasAuthority('UPDATE_PLANES')")
    public ResponseEntity<PlanResponse> actualizarPlan(
            @PathVariable Long idPlan,
            @Valid @RequestBody PlanUpdateRequest request
    ) {
        scopeService.validarGestionPlan(idPlan);
        return ResponseEntity.ok(service.actualizarPlan(idPlan, request));
    }

    @DeleteMapping("/{idPlan}") @PreAuthorize("hasAuthority('DELETE_PLANES')")
    public ResponseEntity<PlanResponse> desactivarPlan(@PathVariable Long idPlan) {
        scopeService.validarGestionPlan(idPlan);
        return ResponseEntity.ok(service.desactivarPlan(idPlan));
    }
}
