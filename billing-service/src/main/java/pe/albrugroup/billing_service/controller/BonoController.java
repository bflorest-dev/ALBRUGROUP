package pe.albrugroup.billing_service.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pe.albrugroup.billing_service.entity.request.AsignarBonosRequest;
import pe.albrugroup.billing_service.entity.request.BonoManualRequest;
import pe.albrugroup.billing_service.entity.response.BonoManualResponse;
import pe.albrugroup.billing_service.entity.response.BonoResponse;
import pe.albrugroup.billing_service.entity.response.EmpleadoBonoResponse;
import pe.albrugroup.billing_service.service.BonoAsignacionService;

import java.util.List;

@RestController
@Validated
@RequiredArgsConstructor
public class BonoController {

    private final BonoAsignacionService bonoAsignacionService;

    @GetMapping("/bonos")
    public List<BonoResponse> catalogo() {
        return bonoAsignacionService.listarCatalogo();
    }

    @GetMapping("/empleados/{idEmpleado}/bonos")
    public List<EmpleadoBonoResponse> asignaciones(@PathVariable Long idEmpleado) {
        return bonoAsignacionService.listarAsignaciones(idEmpleado);
    }

    @PutMapping("/empleados/{idEmpleado}/bonos")
    public List<EmpleadoBonoResponse> asignar(
            @PathVariable Long idEmpleado,
            @Valid @RequestBody AsignarBonosRequest request
    ) {
        return bonoAsignacionService.asignar(idEmpleado, request);
    }

    @PostMapping("/bonos-manuales")
    public BonoManualResponse registrarManual(@Valid @RequestBody BonoManualRequest request) {
        return bonoAsignacionService.registrarManual(request);
    }
}
