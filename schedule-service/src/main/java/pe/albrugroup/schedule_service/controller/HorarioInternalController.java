package pe.albrugroup.schedule_service.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.albrugroup.schedule_service.entity.request.horario.SincronizarContratoHorarioRequest;
import pe.albrugroup.schedule_service.security.InternalRequestAuthorizer;
import pe.albrugroup.schedule_service.usecase.IHorario;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/horarios/internal")
public class HorarioInternalController {

    private static final String SECRET_HEADER = "X-Internal-Secret";

    private final IHorario horarioService;
    private final InternalRequestAuthorizer internalRequestAuthorizer;

    @PostMapping("/empleados/{idEmpleado}/contrato")
    @PreAuthorize("hasAuthority('SERVICE_INTERNAL')")
    public ResponseEntity<Void> sincronizarContrato(
            @RequestHeader(SECRET_HEADER) String internalSecret,
            @PathVariable @Positive Long idEmpleado,
            @Valid @RequestBody SincronizarContratoHorarioRequest request
    ) {
        internalRequestAuthorizer.requireValidSecret(internalSecret);
        horarioService.sincronizarContrato(idEmpleado, request);
        return ResponseEntity.noContent().build();
    }
}
