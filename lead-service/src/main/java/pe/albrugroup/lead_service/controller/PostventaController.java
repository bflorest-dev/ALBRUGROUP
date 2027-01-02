package pe.albrugroup.lead_service.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.albrugroup.lead_service.entity.enums.EstadoClientePostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoCredencialesPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoPagoPeriodoPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoServicioPostventa;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.request.LeadPromocionPostventaRequest;
import pe.albrugroup.lead_service.entity.request.LeadTipificacionPostventaRequest;
import pe.albrugroup.lead_service.entity.request.LeadTomaVentaRequest;
import pe.albrugroup.lead_service.entity.request.PageRequest;
import pe.albrugroup.lead_service.entity.response.CortePostventaResponse;
import pe.albrugroup.lead_service.entity.response.EventoResponse;
import pe.albrugroup.lead_service.entity.response.LeadDetalleResponse;
import pe.albrugroup.lead_service.entity.response.LeadPostventaBandejaResponse;
import pe.albrugroup.lead_service.entity.response.LeadPostventaBusquedaResponse;
import pe.albrugroup.lead_service.entity.response.PageResponse;
import pe.albrugroup.lead_service.service.EventoService;
import pe.albrugroup.lead_service.service.LeadService;
import pe.albrugroup.lead_service.service.PostventaBandejaService;
import pe.albrugroup.lead_service.service.CiclosPostventaService;
import pe.albrugroup.lead_service.entity.response.CiclosPostventaResponse;

import java.time.LocalDate;
import java.util.List;

@RestController @Validated
@RequiredArgsConstructor
@RequestMapping("/postventa")
public class PostventaController {

    private final LeadService leadService;
    private final EventoService eventoService;
    private final PostventaBandejaService postventaBandejaService;
    private final CiclosPostventaService ciclosPostventaService;

    @GetMapping("/bandeja") @PreAuthorize("hasAuthority('READ_LEADS_POSTVENTA')")
    public ResponseEntity<PageResponse<LeadPostventaBandejaResponse>> listarBandejaOperativaPostventa(
            @Valid @ModelAttribute PageRequest pageRequest,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate mesCorteBase,
            @RequestParam(required = false) Integer numeroCorteBase,
            @RequestParam(required = false) Integer ciclo,
            @RequestParam(defaultValue = "false") boolean agruparPorRecibo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaGestion,
            @RequestParam(required = false) String buscar,
            @RequestParam(required = false) List<EstadoClientePostventa> estadoCliente,
            @RequestParam(required = false) List<EstadoCredencialesPostventa> estadoCredenciales,
            @RequestParam(required = false) List<EstadoPagoPeriodoPostventa> estadoPago,
            @RequestParam(required = false) List<EstadoServicioPostventa> estadoServicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta
    ) {
        var leads = postventaBandejaService.listarBandeja(
                pageRequest, mesCorteBase, numeroCorteBase,
                buscar, estadoCliente, estadoCredenciales, estadoPago, estadoServicio,
                fechaDesde, fechaHasta, ciclo, fechaGestion, agruparPorRecibo
        );
        return ResponseEntity.status(HttpStatus.OK).body(leads);
    }

    @GetMapping("/cortes") @PreAuthorize("hasAuthority('READ_LEADS_POSTVENTA')")
    public ResponseEntity<List<CortePostventaResponse>> listarCortesPostventa() {
        return ResponseEntity.status(HttpStatus.OK).body(postventaBandejaService.listarCortes());
    }

    @GetMapping("/ciclos") @PreAuthorize("hasAuthority('READ_LEADS_POSTVENTA')")
    public ResponseEntity<CiclosPostventaResponse> listarCiclosPostventa(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaGestion
    ) {
        return ResponseEntity.ok(ciclosPostventaService.listar(fechaGestion));
    }

    @GetMapping("/buscar") @PreAuthorize("hasAuthority('READ_LEADS_POSTVENTA')")
    public ResponseEntity<LeadPostventaBusquedaResponse> buscarLeadPostventa(
            @RequestParam String buscar
    ) {
        var lead = postventaBandejaService.buscarLead(buscar);
        return ResponseEntity.status(HttpStatus.OK).body(lead);
    }

    // Gestion compartida de POSTVENTA: al gestionar, el lead queda asignado a este asesor (lock
    // transitorio). Si otro asesor ya lo tiene en gestion, el 409 pide confirmar el relevo; al
    // tipificar el lead se libera de nuevo al pool (ver tipificarLeadPostventa). Mismo patron que VENTA.
    @PatchMapping("/{idLead}/asignacion") @PreAuthorize("hasAuthority('ASSIGN_LEADS')")
    public ResponseEntity<Void> tomarLeadPostventa(
            @PathVariable Long idLead,
            @RequestBody(required = false) LeadTomaVentaRequest request
    ) {
        leadService.tomarLeadPostventaGestion(
                idLead,
                request != null && Boolean.TRUE.equals(request.getConfirmarReasignacion())
        );
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{idLead}/contacto") @PreAuthorize("hasAuthority('CONTACT_LEADS')")
    public ResponseEntity<Void> registrarContactoLeadPostventa(@PathVariable Long idLead) {
        leadService.registrarContactoPostventa(idLead);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{idLead}/detalle-asesor") @PreAuthorize("hasAuthority('READ_LEADS_POSTVENTA')")
    public ResponseEntity<LeadDetalleResponse> obtenerDetalleLeadPostventa(@PathVariable Long idLead) {
        var lead = leadService.obtenerDetalleLeadAsignado(idLead, Etapa.POSTVENTA);
        return ResponseEntity.status(HttpStatus.OK).body(lead);
    }

    @GetMapping("/{idLead}/detalle-consulta") @PreAuthorize("hasAuthority('READ_LEADS_POSTVENTA')")
    public ResponseEntity<LeadDetalleResponse> obtenerDetalleLeadPostventaConsulta(@PathVariable Long idLead) {
        var lead = leadService.obtenerDetalleLeadPostventaConsulta(idLead);
        return ResponseEntity.status(HttpStatus.OK).body(lead);
    }

    @GetMapping("/{idLead}/eventos") @PreAuthorize("hasAuthority('READ_EVENTOS_LEADS')")
    public ResponseEntity<PageResponse<EventoResponse>> listarEventosLeadPostventa(
            @PathVariable Long idLead,
            @Valid @ModelAttribute PageRequest pageRequest
    ) {
        var eventos = eventoService.listarPorLeadAsignado(idLead, Etapa.POSTVENTA, pageRequest);
        return ResponseEntity.status(HttpStatus.OK).body(eventos);
    }

    @PatchMapping("/{idLead}/promocion") @PreAuthorize("hasAuthority('ASSIGN_LEADS')")
    public ResponseEntity<Void> asignarPromocionPostventa(
            @PathVariable Long idLead,
            @Valid @RequestBody LeadPromocionPostventaRequest request
    ) {
        leadService.asignarPromocionPostventa(idLead, request.getIdPromocion(), request.getEtapa());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{idLead}/tipificacion") @PreAuthorize("hasAuthority('TYPIFY_LEADS')")
    public ResponseEntity<Void> tipificarLeadPostventa(
            @PathVariable Long idLead,
            @Valid @RequestBody LeadTipificacionPostventaRequest request
    ) {
        leadService.tipificarLeadPostventa(idLead, request);
        return ResponseEntity.noContent().build();
    }

}
