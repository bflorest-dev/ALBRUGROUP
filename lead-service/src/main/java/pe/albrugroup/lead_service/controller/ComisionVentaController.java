package pe.albrugroup.lead_service.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.albrugroup.lead_service.entity.response.ComisionMensualAdminResponse;
import pe.albrugroup.lead_service.entity.response.ComisionSemanalAdminResponse;
import pe.albrugroup.lead_service.entity.response.ComisionVentaResponse;
import pe.albrugroup.lead_service.entity.response.ComisionVentaDetalleResponse;
import pe.albrugroup.lead_service.entity.response.MiComisionMensualResponse;
import pe.albrugroup.lead_service.entity.response.MiComisionSemanalResponse;
import pe.albrugroup.lead_service.service.ComisionAdminService;
import pe.albrugroup.lead_service.service.ComisionVentaService;
import pe.albrugroup.lead_service.service.MiComisionService;

import java.time.LocalDate;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/comisiones")
public class ComisionVentaController {

    private final ComisionVentaService comisionVentaService;
    private final MiComisionService miComisionService;
    private final ComisionAdminService comisionAdminService;

    @GetMapping("/ventas-por-corte")
    @PreAuthorize("hasAuthority('READ_POSTVENTA_GESTION_MENSUAL')")
    public ResponseEntity<ComisionVentaResponse> obtenerVentasPorCorte(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate mesComision,
            @RequestParam(required = false, defaultValue = "WIN") String proveedor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaLimiteMorosidad
    ) {
        return ResponseEntity.ok(comisionVentaService.calcularVentasPorCorte(mesComision, proveedor, fechaLimiteMorosidad));
    }

    @GetMapping("/ventas-por-corte/detalle")
    @PreAuthorize("hasAuthority('READ_POSTVENTA_GESTION_MENSUAL')")
    public ResponseEntity<ComisionVentaDetalleResponse> obtenerDetalleVentasPorCorte(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate mesCorteBase,
            @RequestParam Integer numeroCorte,
            @RequestParam(defaultValue = "WIN") String proveedor,
            @RequestParam Long idAsesor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaLimiteMorosidad,
            @RequestParam(defaultValue = "TODOS") String estado,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "12") int pageSize
    ) {
        return ResponseEntity.ok(comisionVentaService.listarDetalleVentasPorCorte(
                mesCorteBase, numeroCorte, proveedor, idAsesor, fechaLimiteMorosidad,
                estado, pageNumber, pageSize));
    }

    /**
     * Comision Mensual calculada de todos los asesores (tab "Comision Mensual" de admin). Mismo calculo que
     * /mi-comision/mensual. mesComision: cualquier dia del mes; default el actual.
     */
    @GetMapping("/mensual")
    @PreAuthorize("hasAuthority('READ_POSTVENTA_GESTION_MENSUAL')")
    public ResponseEntity<ComisionMensualAdminResponse> obtenerComisionMensual(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate mesComision,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaLimiteMorosidad
    ) {
        return ResponseEntity.ok(comisionAdminService.mensual(mesComision, fechaLimiteMorosidad));
    }

    /**
     * Comision Semanal calculada de los asesores de un proveedor (tab "Comision Semanal" de admin). Mismo
     * permiso y scoping que /venta/preventa-instalacion. fecha: cualquier dia de la semana; default la actual.
     */
    @GetMapping("/semanal")
    @PreAuthorize("hasAuthority('READ_DASHBOARD_VENTA')")
    public ResponseEntity<ComisionSemanalAdminResponse> obtenerComisionSemanal(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam Long idProveedor
    ) {
        return ResponseEntity.ok(comisionAdminService.semanal(fecha, idProveedor));
    }

    /** Comision Mensual del asesor autenticado (self-scoped por token). mesComision: cualquier dia del mes; default el actual. */
    @GetMapping("/mi-comision/mensual")
    @PreAuthorize("hasAuthority('READ_COMISION_SELF')")
    public ResponseEntity<MiComisionMensualResponse> obtenerMiComisionMensual(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate mesComision
    ) {
        return ResponseEntity.ok(miComisionService.mensual(mesComision));
    }

    /** Comision Semanal del asesor autenticado. fecha: cualquier dia de la semana; default la semana en curso. */
    @GetMapping("/mi-comision/semanal")
    @PreAuthorize("hasAuthority('READ_COMISION_SELF')")
    public ResponseEntity<MiComisionSemanalResponse> obtenerMiComisionSemanal(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha
    ) {
        return ResponseEntity.ok(miComisionService.semanal(fecha));
    }
}
