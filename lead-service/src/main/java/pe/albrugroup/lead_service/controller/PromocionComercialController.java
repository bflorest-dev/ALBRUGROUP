package pe.albrugroup.lead_service.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.request.PromocionComercialRequest;
import pe.albrugroup.lead_service.entity.response.PromocionComercialResponse;
import pe.albrugroup.lead_service.service.CatalogoProveedorScopeService;
import pe.albrugroup.lead_service.service.PromocionComercialService;

import java.util.List;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/promociones")
public class PromocionComercialController {

    private final PromocionComercialService service;
    private final CatalogoProveedorScopeService scopeService;

    @PostMapping @PreAuthorize("hasAuthority('CREATE_PROMOCIONES')")
    public ResponseEntity<PromocionComercialResponse> registrarPromocion(
            @Valid @RequestBody PromocionComercialRequest request
    ) {
        scopeService.validarGestion(request.getIdProveedor());
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registrarPromocion(request));
    }

    @PutMapping("/{idPromocion}") @PreAuthorize("hasAuthority('CREATE_PROMOCIONES')")
    public ResponseEntity<PromocionComercialResponse> editarPromocion(
            @PathVariable Long idPromocion,
            @Valid @RequestBody PromocionComercialRequest request
    ) {
        scopeService.validarGestionPromocion(idPromocion);
        scopeService.validarGestion(request.getIdProveedor());
        return ResponseEntity.ok(service.editarPromocion(idPromocion, request));
    }

    @GetMapping @PreAuthorize("hasAuthority('READ_PROMOCIONES')")
    public ResponseEntity<List<PromocionComercialResponse>> listarPromociones(
            @RequestParam(required = false) Long idProveedor,
            @RequestParam(required = false) Long idZona,
            @RequestParam(required = false) Long idPlan,
            @RequestParam(required = false) Etapa etapa
    ) {
        // La lista cacheada se devuelve completa; el scope por proveedor se aplica en memoria.
        return ResponseEntity.ok(scopeService.filtrarLectura(
                service.listarPromociones(idProveedor, idZona, idPlan, etapa),
                PromocionComercialResponse::getIdProveedor));
    }

    @DeleteMapping("/{idPromocion}") @PreAuthorize("hasAuthority('DELETE_PROMOCIONES')")
    public ResponseEntity<PromocionComercialResponse> desactivarPromocion(@PathVariable Long idPromocion) {
        scopeService.validarGestionPromocion(idPromocion);
        return ResponseEntity.ok(service.desactivarPromocion(idPromocion));
    }
}
