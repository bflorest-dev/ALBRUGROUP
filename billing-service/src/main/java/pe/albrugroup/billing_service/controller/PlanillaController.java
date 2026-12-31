package pe.albrugroup.billing_service.controller;

import org.springframework.web.bind.annotation.PutMapping;
import pe.albrugroup.billing_service.entity.request.LiquidacionHorasRequest;
import pe.albrugroup.billing_service.entity.response.LiquidacionHorasResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.albrugroup.billing_service.entity.request.AdelantoSueldoRequest;
import pe.albrugroup.billing_service.entity.request.BonoAdicionalRequest;
import pe.albrugroup.billing_service.entity.request.MatrizPlanillaRequest;
import pe.albrugroup.billing_service.entity.response.AdelantoSueldoResponse;
import pe.albrugroup.billing_service.entity.response.BonoAdicionalResponse;
import pe.albrugroup.billing_service.entity.response.MatrizPlanillaResponse;
import pe.albrugroup.billing_service.entity.response.PlanillaAjustesResponse;
import pe.albrugroup.billing_service.entity.response.PlanillaGeneralResponse;
import pe.albrugroup.billing_service.entity.response.ResumenPagoEmpleadoResponse;
import pe.albrugroup.billing_service.service.MatrizPlanillaService;
import pe.albrugroup.billing_service.service.PlanillaService;

@RestController @Validated
@RequiredArgsConstructor
@RequestMapping
public class PlanillaController {

    private final PlanillaService planillaService;
    private final MatrizPlanillaService matrizPlanillaService;

    @PostMapping("/planillas/calcular")
    public PlanillaGeneralResponse calcular(
            @RequestParam @Min(2000) Integer anio,
            @RequestParam @Min(1) @Max(12) Integer mes,
            @RequestParam @Positive Long idEmpresaContratista,
            @RequestParam(defaultValue = "false") boolean proyeccion
    ) {
        return planillaService.calcular(anio, mes, idEmpresaContratista, proyeccion);
    }

    @GetMapping("/planillas")
    public PlanillaGeneralResponse obtener(
            @RequestParam @Min(2000) Integer anio,
            @RequestParam @Min(1) @Max(12) Integer mes,
            @RequestParam @Positive Long idEmpresaContratista
    ) {
        return planillaService.obtener(anio, mes, idEmpresaContratista);
    }

    /** Todas las planillas del periodo (una por empresa contratista). */
    @GetMapping("/planillas/periodo")
    public List<PlanillaGeneralResponse> listarPeriodo(
            @RequestParam @Min(2000) Integer anio,
            @RequestParam @Min(1) @Max(12) Integer mes
    ) {
        return planillaService.listarPeriodo(anio, mes);
    }

    @PostMapping("/planillas/{id}/aprobar")
    public PlanillaGeneralResponse aprobar(@PathVariable Long id) {
        return planillaService.aprobar(id);
    }

    @GetMapping("/planillas/{id}/ajustes")
    public PlanillaAjustesResponse ajustes(@PathVariable Long id) {
        return planillaService.obtenerAjustes(id);
    }

    @GetMapping("/planillas/{idPlanilla}/empleados/{idEmpleado}/resumen")
    public ResumenPagoEmpleadoResponse resumenPago(
            @PathVariable Long idPlanilla,
            @PathVariable Long idEmpleado
    ) {
        return planillaService.obtenerResumenPago(idPlanilla, idEmpleado);
    }

    @GetMapping("/matriz-planilla/activa")
    public MatrizPlanillaResponse matrizActiva() {
        return matrizPlanillaService.obtenerActivaResponse();
    }

    @PostMapping("/matriz-planilla")
    public MatrizPlanillaResponse crearMatriz(@Valid @RequestBody MatrizPlanillaRequest request) {
        return matrizPlanillaService.crearNuevaVersion(request);
    }

    @PostMapping("/adelantos")
    public AdelantoSueldoResponse registrarAdelanto(@Valid @RequestBody AdelantoSueldoRequest request) {
        return planillaService.registrarAdelanto(request);
    }

    /** Rework 70: base de horas con que se liquida el mes del empleado (OPERACIONAL / ESTRUCTURAL / NINGUNO). */
    @PutMapping("/planillas/liquidacion-horas")
    public LiquidacionHorasResponse elegirBaseHoras(@Valid @RequestBody LiquidacionHorasRequest request) {
        return planillaService.elegirBaseHoras(request);
    }

    @PostMapping("/bonos-adicionales")
    public BonoAdicionalResponse registrarBonoAdicional(@Valid @RequestBody BonoAdicionalRequest request) {
        return planillaService.registrarBonoAdicional(request);
    }
}
