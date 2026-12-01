package pe.albrugroup.billing_service.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.albrugroup.billing_service.entity.request.PagoRequest;
import pe.albrugroup.billing_service.entity.response.PagoResponse;
import pe.albrugroup.billing_service.service.PagoService;

import java.util.List;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/pagos")
public class PagoController {

    private final PagoService pagoService;

    @GetMapping
    public List<PagoResponse> listar(
            @RequestParam @Min(2000) Integer anio,
            @RequestParam @Min(1) @Max(12) Integer mes
    ) {
        return pagoService.listarPagos(anio, mes);
    }

    @PostMapping
    public PagoResponse registrar(@Valid @RequestBody PagoRequest request) {
        return pagoService.registrarPago(request);
    }

    @DeleteMapping
    public void anular(
            @RequestParam Long idEmpleado,
            @RequestParam @Min(2000) Integer anio,
            @RequestParam @Min(1) @Max(12) Integer mes
    ) {
        pagoService.anularPago(idEmpleado, anio, mes);
    }
}
