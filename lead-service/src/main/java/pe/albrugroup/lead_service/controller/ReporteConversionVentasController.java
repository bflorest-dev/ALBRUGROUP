package pe.albrugroup.lead_service.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.albrugroup.lead_service.entity.response.ReporteConversionVentasResponse;
import pe.albrugroup.lead_service.service.ReporteConversionVentasService;

@RestController
@RequiredArgsConstructor
@RequestMapping("/reportes/conversion-ventas")
public class ReporteConversionVentasController {

    private final ReporteConversionVentasService service;

    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<ReporteConversionVentasResponse> obtener(
            @RequestParam(required = false) Integer anio,
            @RequestParam(required = false) Integer mes
    ) {
        return ResponseEntity.ok(service.obtener(anio, mes));
    }

    @GetMapping("/export-excel")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<byte[]> exportarExcel(
            @RequestParam(required = false) Integer anio,
            @RequestParam(required = false) Integer mes,
            @RequestParam(required = false) Long idProveedor
    ) {
        byte[] archivo = service.exportarExcel(anio, mes, idProveedor);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("reporte-conversion-ventas.xlsx")
                .build());
        return new ResponseEntity<>(archivo, headers, org.springframework.http.HttpStatus.OK);
    }
}
