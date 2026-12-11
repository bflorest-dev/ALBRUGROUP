package pe.albrugroup.rrhh_service.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import pe.albrugroup.rrhh_service.entity.response.PersonaResponse;
import pe.albrugroup.rrhh_service.usecase.IEmpleado;

@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "Personas", description = "Identidad de personas y sus empleos por empresa contratista")
@RequestMapping("/personas")
public class PersonaController {

    private final IEmpleado empleadoService;

    @Operation(summary = "Buscar persona por documento",
            description = "Devuelve los datos personales y los empleos (uno por empresa) de la persona. "
                    + "Se usa en el alta para detectar si el DNI ya existe.")
    @GetMapping("/por-documento/{documento}")
    @PreAuthorize("hasAuthority('READ_EMPLEADOS')")
    public ResponseEntity<PersonaResponse> getPorDocumento(@PathVariable String documento) {
        return ResponseEntity.ok(empleadoService.getPersonaPorDocumento(documento));
    }
}
