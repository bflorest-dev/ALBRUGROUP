package pe.albrugroup.lead_service.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import pe.albrugroup.lead_service.entity.enums.VistaExplorador;
import pe.albrugroup.lead_service.entity.request.ExploradorLeadsAlbRequest;
import pe.albrugroup.lead_service.entity.request.ExploradorLeadsRequest;
import pe.albrugroup.lead_service.entity.response.ExploradorColumnasResponse;
import pe.albrugroup.lead_service.entity.response.ExploradorCortesResponse;
import pe.albrugroup.lead_service.entity.response.ExploradorLeadsPageResponse;
import pe.albrugroup.lead_service.service.ExploradorLeadsService;

/**
 * Explorador de Leads del admin. Mismo permiso que la antigua Base de Leads (EXPORT_BASE_LEADS, solo
 * ADMINISTRADOR): expone datos personales de clientes y genera archivos para subir al sistema.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/explorador-leads")
public class ExploradorLeadsController {

    private final ExploradorLeadsService service;

    @GetMapping("/columnas")
    @PreAuthorize("hasAuthority('EXPORT_BASE_LEADS')")
    public ResponseEntity<ExploradorColumnasResponse> columnas(@RequestParam VistaExplorador vista) {
        return ResponseEntity.ok(service.columnas(vista));
    }

    @GetMapping("/cortes")
    @PreAuthorize("hasAuthority('EXPORT_BASE_LEADS')")
    public ResponseEntity<ExploradorCortesResponse> cortes(
            @RequestParam VistaExplorador vista, @RequestParam Long idProveedor) {
        return ResponseEntity.ok(service.cortes(vista, idProveedor));
    }

    @PostMapping("/buscar")
    @PreAuthorize("hasAuthority('EXPORT_BASE_LEADS')")
    public ResponseEntity<ExploradorLeadsPageResponse> buscar(@Valid @RequestBody ExploradorLeadsRequest request) {
        return ResponseEntity.ok(service.buscar(request));
    }

    @PostMapping("/export-excel")
    @PreAuthorize("hasAuthority('EXPORT_BASE_LEADS')")
    public ResponseEntity<byte[]> exportExcel(@Valid @RequestBody ExploradorLeadsRequest request) {
        // byte[] sincrono (no StreamingResponseBody): evita el re-dispatch async que llega anonimo.
        byte[] body = service.exportExcel(request);
        String nombre = service.nombreArchivo(request.getFilter()) + ".xlsx";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nombre + "\"")
                .body(body);
    }

    @PostMapping("/export-alb")
    @PreAuthorize("hasAuthority('EXPORT_BASE_LEADS')")
    public ResponseEntity<StreamingResponseBody> exportAlb(@Valid @RequestBody ExploradorLeadsAlbRequest request) {
        StreamingResponseBody body = service.exportAlb(request);
        String nombre = service.nombreArchivo(request.getFilter()) + ".zip";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nombre + "\"")
                .body(body);
    }
}
