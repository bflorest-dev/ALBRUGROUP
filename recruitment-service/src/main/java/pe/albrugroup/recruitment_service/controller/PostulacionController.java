package pe.albrugroup.recruitment_service.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.albrugroup.recruitment_service.entity.enums.EstadoBandejaPostulacion;
import pe.albrugroup.recruitment_service.entity.enums.EstadoPostulacion;
import pe.albrugroup.recruitment_service.entity.enums.Etapa;
import pe.albrugroup.recruitment_service.entity.enums.Negocio;
import pe.albrugroup.recruitment_service.entity.request.ConfirmarContratacionRequest;
import pe.albrugroup.recruitment_service.entity.request.DarBajaPostulacionRequest;
import pe.albrugroup.recruitment_service.entity.request.ActualizarClasificacionPostulacionRequest;
import pe.albrugroup.recruitment_service.entity.request.ActualizarDatosPostulanteRequest;
import pe.albrugroup.recruitment_service.entity.request.ActualizarDatosOperativosPostulacionRequest;
import pe.albrugroup.recruitment_service.entity.request.AsignarOfertaPostulacionRequest;
import pe.albrugroup.recruitment_service.entity.request.AltaMetaPostulacionRequest;
import pe.albrugroup.recruitment_service.entity.request.PageRequest;
import pe.albrugroup.recruitment_service.entity.request.PostulacionRequest;
import pe.albrugroup.recruitment_service.entity.request.RegistrarContactoPostulacionRequest;
import pe.albrugroup.recruitment_service.entity.request.TipificarPostulacionRequest;

import java.time.LocalDate;
import pe.albrugroup.recruitment_service.entity.response.PageResponse;
import pe.albrugroup.recruitment_service.entity.response.ContactoPostulacionResponse;
import pe.albrugroup.recruitment_service.entity.response.PostulacionResponse;
import pe.albrugroup.recruitment_service.entity.response.ResumenReclutadorResponse;
import pe.albrugroup.recruitment_service.entity.response.ResumenSupervisorResponse;
import pe.albrugroup.recruitment_service.service.PostulacionService;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/postulaciones")
public class PostulacionController {

    private final PostulacionService postulacionService;

    @PostMapping
    @PreAuthorize("hasAuthority('CREATE_POSTULACIONES')")
    public ResponseEntity<PostulacionResponse> registrarPostulacion(@Valid @RequestBody PostulacionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(postulacionService.registrarPostulacion(request));
    }

    @PostMapping("/rapida-meta")
    @PreAuthorize("hasAuthority('CREATE_POSTULACIONES')")
    public ResponseEntity<PostulacionResponse> registrarPostulacionRapidaMeta(
            @Valid @RequestBody AltaMetaPostulacionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(postulacionService.registrarPostulacionRapidaMeta(request));
    }

    @PutMapping("/{idPostulacion}")
    @PreAuthorize("hasAuthority('UPDATE_POSTULACIONES')")
    public ResponseEntity<PostulacionResponse> editarPostulacion(
            @PathVariable @Positive Long idPostulacion,
            @Valid @RequestBody PostulacionRequest request
    ) {
        return ResponseEntity.ok(postulacionService.editarPostulacion(idPostulacion, request));
    }

    @PutMapping("/{idPostulacion}/datos-postulante")
    @PreAuthorize("hasAuthority('UPDATE_DATOS_POSTULANTE')")
    public ResponseEntity<PostulacionResponse> actualizarDatosPostulante(
            @PathVariable @Positive Long idPostulacion,
            @Valid @RequestBody ActualizarDatosPostulanteRequest request
    ) {
        return ResponseEntity.ok(postulacionService.actualizarDatosPostulante(idPostulacion, request));
    }

    @PatchMapping("/{idPostulacion}/datos-operativos")
    @PreAuthorize("hasAuthority('UPDATE_POSTULACIONES')")
    public ResponseEntity<PostulacionResponse> actualizarDatosOperativos(
            @PathVariable @Positive Long idPostulacion,
            @Valid @RequestBody ActualizarDatosOperativosPostulacionRequest request
    ) {
        return ResponseEntity.ok(postulacionService.actualizarDatosOperativos(idPostulacion, request));
    }

    @PatchMapping("/{idPostulacion}/clasificacion")
    @PreAuthorize("hasAuthority('UPDATE_CLASIFICACION_POSTULACIONES')")
    public ResponseEntity<PostulacionResponse> actualizarClasificacion(
            @PathVariable @Positive Long idPostulacion,
            @Valid @RequestBody ActualizarClasificacionPostulacionRequest request
    ) {
        return ResponseEntity.ok(postulacionService.actualizarClasificacion(idPostulacion, request));
    }

    @PatchMapping("/{idPostulacion}/oferta")
    @PreAuthorize("hasAuthority('ASSIGN_OFERTA_POSTULACION')")
    public ResponseEntity<PostulacionResponse> asignarOferta(
            @PathVariable @Positive Long idPostulacion,
            @Valid @RequestBody AsignarOfertaPostulacionRequest request
    ) {
        return ResponseEntity.ok(postulacionService.asignarOferta(idPostulacion, request));
    }

    @PostMapping("/{idPostulacion}/contactos")
    @PreAuthorize("hasAuthority('CREATE_CONTACTO_POSTULACION')")
    public ResponseEntity<ContactoPostulacionResponse> registrarContacto(
            @PathVariable @Positive Long idPostulacion,
            @Valid @RequestBody RegistrarContactoPostulacionRequest request
    ) {
        return ResponseEntity.ok(postulacionService.registrarContacto(idPostulacion, request));
    }

    @PostMapping("/{idPostulacion}/tipificacion")
    @PreAuthorize("hasAuthority('TYPIFY_POSTULACIONES')")
    public ResponseEntity<PostulacionResponse> tipificarPostulacion(
            @PathVariable @Positive Long idPostulacion,
            @Valid @RequestBody TipificarPostulacionRequest request
    ) {
        return ResponseEntity.ok(postulacionService.tipificarPostulacion(idPostulacion, request));
    }

    @PostMapping("/{idPostulacion}/baja")
    @PreAuthorize("hasAuthority('CLOSE_POSTULACIONES')")
    public ResponseEntity<PostulacionResponse> darDeBaja(
            @PathVariable @Positive Long idPostulacion,
            @Valid @RequestBody DarBajaPostulacionRequest request
    ) {
        return ResponseEntity.ok(postulacionService.darDeBaja(idPostulacion, request));
    }

    @GetMapping("/bandeja/supervisor")
    @PreAuthorize("hasAuthority('READ_POSTULACIONES_SUPERVISOR')")
    public ResponseEntity<PageResponse<PostulacionResponse>> listarBandejaSupervisor(
            @RequestParam(required = false) Etapa etapa,
            @RequestParam(required = false) EstadoPostulacion estado,
            @RequestParam(required = false) EstadoBandejaPostulacion estadoBandeja,
            @RequestParam(defaultValue = "false") boolean soloListaNegra,
            @RequestParam(required = false) String buscar,
            @RequestParam Negocio negocio,
            @Valid @ModelAttribute PageRequest pageRequest
    ) {
        return ResponseEntity.ok(postulacionService.listarBandejaSupervisor(etapa, estado, estadoBandeja, soloListaNegra, buscar, negocio, pageRequest));
    }

    @GetMapping("/resumen-supervisor")
    @PreAuthorize("hasAuthority('READ_POSTULACIONES_SUPERVISOR')")
    public ResponseEntity<ResumenSupervisorResponse> obtenerResumenSupervisor(
            @RequestParam Negocio negocio
    ) {
        return ResponseEntity.ok(postulacionService.obtenerResumenSupervisor(negocio));
    }

    @GetMapping("/resumen-reclutador")
    @PreAuthorize("hasAuthority('READ_POSTULACIONES_RECLUTAMIENTO')")
    public ResponseEntity<ResumenReclutadorResponse> obtenerResumenReclutador(
            @RequestParam Negocio negocio
    ) {
        return ResponseEntity.ok(postulacionService.obtenerResumenReclutador(negocio));
    }

    @GetMapping("/{idPostulacion}")
    @PreAuthorize("hasAuthority('READ_POSTULACION')")
    public ResponseEntity<PostulacionResponse> obtenerPostulacion(@PathVariable @Positive Long idPostulacion) {
        return ResponseEntity.ok(postulacionService.obtenerPostulacion(idPostulacion));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('READ_POSTULACIONES')")
    public ResponseEntity<PageResponse<PostulacionResponse>> listarPostulaciones(
            @RequestParam(required = false) Etapa etapa,
            @RequestParam(required = false) EstadoPostulacion estado,
            @RequestParam(required = false) EstadoBandejaPostulacion estadoBandeja,
            @Valid @ModelAttribute PageRequest pageRequest
    ) {
        return ResponseEntity.ok(postulacionService.listarPostulaciones(etapa, estado, estadoBandeja, pageRequest));
    }

    @GetMapping("/bandeja/reclutamiento")
    @PreAuthorize("hasAuthority('READ_POSTULACIONES_RECLUTAMIENTO')")
    public ResponseEntity<PageResponse<PostulacionResponse>> listarBandejaReclutamiento(
            @RequestParam(required = false) EstadoBandejaPostulacion estadoBandeja,
            @RequestParam(required = false) Long idTipificacion,
            @RequestParam Negocio negocio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(defaultValue = "false") boolean incluirHistoricos,
            @RequestParam(defaultValue = "false") boolean soloListaNegra,
            @RequestParam(required = false) String buscar,
            @Valid @ModelAttribute PageRequest pageRequest
    ) {
        return ResponseEntity.ok(postulacionService.listarBandejaReclutamiento(
                estadoBandeja, idTipificacion, negocio, fechaDesde, fechaHasta, incluirHistoricos, soloListaNegra, buscar, pageRequest));
    }

    @GetMapping("/bandeja/capacitacion")
    @PreAuthorize("hasAuthority('READ_POSTULACIONES_CAPACITACION')")
    public ResponseEntity<PageResponse<PostulacionResponse>> listarBandejaCapacitacion(
            @RequestParam(required = false) Boolean sinGrupo,
            @RequestParam Negocio negocio,
            @Valid @ModelAttribute PageRequest pageRequest
    ) {
        return ResponseEntity.ok(postulacionService.listarBandejaCapacitacion(sinGrupo, negocio, pageRequest));
    }

    @GetMapping("/bandeja/contratacion")
    @PreAuthorize("hasAuthority('READ_POSTULACIONES')")
    public ResponseEntity<PageResponse<PostulacionResponse>> listarBandejaContratacion(
            @Valid @ModelAttribute PageRequest pageRequest
    ) {
        return ResponseEntity.ok(postulacionService.listarBandejaContratacion(pageRequest));
    }

    @PostMapping("/{idPostulacion}/confirmar-contratacion")
    @PreAuthorize("hasAuthority('CONFIRM_CONTRATACION_POSTULACIONES')")
    public ResponseEntity<PostulacionResponse> confirmarContratacion(
            @PathVariable @Positive Long idPostulacion,
            @Valid @RequestBody ConfirmarContratacionRequest request
    ) {
        return ResponseEntity.ok(postulacionService.confirmarContratacion(idPostulacion, request));
    }
}
