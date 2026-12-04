package pe.albrugroup.recruitment_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.recruitment_service.configuration.CurrentUser;
import pe.albrugroup.recruitment_service.entity.AsistenciaCapacitacion;
import pe.albrugroup.recruitment_service.entity.GrupoCapacitacion;
import pe.albrugroup.recruitment_service.entity.GrupoCapacitacionDetalle;
import pe.albrugroup.recruitment_service.entity.Postulacion;
import pe.albrugroup.recruitment_service.entity.Tipificacion;
import pe.albrugroup.recruitment_service.entity.enums.Accion;
import pe.albrugroup.recruitment_service.entity.enums.EstadoAsistenciaCapacitacion;
import pe.albrugroup.recruitment_service.entity.enums.EstadoBandejaPostulacion;
import pe.albrugroup.recruitment_service.entity.enums.EstadoCapacitacionPostulante;
import pe.albrugroup.recruitment_service.entity.enums.EstadoGrupoCapacitacion;
import pe.albrugroup.recruitment_service.entity.enums.EstadoPostulacion;
import pe.albrugroup.recruitment_service.entity.enums.Etapa;
import pe.albrugroup.recruitment_service.entity.enums.Negocio;
import pe.albrugroup.recruitment_service.entity.enums.PuestoObjetivo;
import pe.albrugroup.recruitment_service.entity.request.ActualizarDetalleGrupoCapacitacionRequest;
import pe.albrugroup.recruitment_service.entity.request.ActualizarResultadoCapacitacionRequest;
import pe.albrugroup.recruitment_service.entity.request.AgregarPostulacionGrupoCapacitacionRequest;
import pe.albrugroup.recruitment_service.entity.request.AsistenciaCapacitacionRequest;
import pe.albrugroup.recruitment_service.entity.request.GrupoCapacitacionRequest;
import pe.albrugroup.recruitment_service.entity.request.PageRequest;
import pe.albrugroup.recruitment_service.entity.request.RegistrarAsistenciasCapacitacionRequest;
import pe.albrugroup.recruitment_service.entity.response.AsistenciaCapacitacionResponse;
import pe.albrugroup.recruitment_service.entity.response.GrupoCapacitacionDetalleResponse;
import pe.albrugroup.recruitment_service.entity.response.GrupoCapacitacionResponse;
import pe.albrugroup.recruitment_service.entity.response.PageResponse;
import pe.albrugroup.recruitment_service.entity.response.PostulacionResponse;
import pe.albrugroup.recruitment_service.exception.BadRequestException;
import pe.albrugroup.recruitment_service.exception.ConflictException;
import pe.albrugroup.recruitment_service.exception.NotFoundException;
import pe.albrugroup.recruitment_service.repository.GrupoCapacitacionDetalleRepository;
import pe.albrugroup.recruitment_service.repository.GrupoCapacitacionRepository;
import pe.albrugroup.recruitment_service.repository.AsistenciaCapacitacionRepository;
import pe.albrugroup.recruitment_service.repository.GestionReclutamientoRepository;
import pe.albrugroup.recruitment_service.repository.PostulacionRepository;
import pe.albrugroup.recruitment_service.repository.SubtipificacionRepository;
import pe.albrugroup.recruitment_service.repository.TipificacionRepository;
import pe.albrugroup.recruitment_service.service.mapper.GrupoCapacitacionMapper;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@Transactional
@RequiredArgsConstructor
public class GrupoCapacitacionService {

    private static final Set<EstadoGrupoCapacitacion> ESTADOS_GRUPO_OPERATIVO = Set.of(
            EstadoGrupoCapacitacion.ABIERTO,
            EstadoGrupoCapacitacion.EN_CURSO
    );

    private static final Set<String> GRUPO_SORT_FIELDS = Set.of(
            "id", "codigo", "turno", "sala", "fechaInicio", "fechaFin", "estado", "createdAt"
    );

    private final GrupoCapacitacionRepository grupoCapacitacionRepository;
    private final GrupoCapacitacionDetalleRepository detalleRepository;
    private final AsistenciaCapacitacionRepository asistenciaRepository;
    private final GestionReclutamientoRepository gestionReclutamientoRepository;
    private final PostulacionRepository postulacionRepository;
    private final TipificacionRepository tipificacionRepository;
    private final SubtipificacionRepository subtipificacionRepository;
    private final GrupoCapacitacionMapper grupoCapacitacionMapper;
    private final EventoService eventoService;
    private final PaginationService paginationService;
    private final PostulacionRealtimeNotifier postulacionRealtimeNotifier;
    private final GrupoCapacitacionRealtimeNotifier grupoCapacitacionRealtimeNotifier;
    private final GrupoCapacitacionLifecycleService grupoCapacitacionLifecycleService;
    private final CurrentUser currentUser;

    public GrupoCapacitacionResponse crearGrupo(GrupoCapacitacionRequest request) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        if (!request.getFechaInicio().isAfter(LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE))) {
            throw new BadRequestException("La fecha de inicio debe ser futura para mantener el grupo disponible");
        }
        validarCodigoGrupoUnico(request.getCodigo());

        GrupoCapacitacion grupo = grupoCapacitacionMapper.toEntity(request);
        grupo.setFechaFin(calcularFechaFin(request.getFechaInicio()));
        grupo.setEstado(EstadoGrupoCapacitacion.ABIERTO);

        GrupoCapacitacion grupoGuardado = grupoCapacitacionRepository.save(grupo);
        grupoCapacitacionRealtimeNotifier.publishAfterCommit(
                "REGISTRO_GRUPO_CAPACITACION",
                "CAPACITACION",
                grupoGuardado
        );
        return grupoCapacitacionMapper.toResponse(grupoGuardado);
    }

    public PageResponse<GrupoCapacitacionResponse> listarGrupos(
            EstadoGrupoCapacitacion estado,
            Negocio negocio,
            PageRequest pageRequest
    ) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        org.springframework.data.domain.Pageable pageable = paginationService.toPageable(
                pageRequest, GRUPO_SORT_FIELDS
        );
        Page<GrupoCapacitacion> gruposPagina;
        if (estado != null && estado != EstadoGrupoCapacitacion.ABIERTO) {
            gruposPagina = Page.empty(pageable);
        } else {
            gruposPagina = grupoCapacitacionRepository
                    .findByEstadoInAndNegocioAndFechaInicioGreaterThanEqualOrderByFechaInicioAscTurnoAscCreatedAtAsc(
                            ESTADOS_GRUPO_OPERATIVO,
                            negocio,
                            LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE).minusDays(1),
                            pageable
                    );
        }

        Page<GrupoCapacitacionResponse> grupos = gruposPagina
                .map(this::mapearGrupoVisible);
        return PageResponse.from(grupos);
    }

    public java.util.List<GrupoCapacitacionResponse> listarAgenda(LocalDate desde, LocalDate hasta, Negocio negocio) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        return grupoCapacitacionRepository
                .findByFechaInicioBetweenAndNegocioOrderByFechaInicioAscTurnoAsc(desde, hasta, negocio)
                .stream()
                .map(this::mapearGrupoVisible)
                .toList();
    }

    public GrupoCapacitacionResponse obtenerGrupo(Long idGrupoCapacitacion, Negocio negocio) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        return mapearGrupoVisible(obtenerGrupoConDetalles(idGrupoCapacitacion, negocio));
    }

    public GrupoCapacitacionDetalleResponse agregarPostulacion(
            Long idGrupoCapacitacion,
            AgregarPostulacionGrupoCapacitacionRequest request,
            Negocio negocio
    ) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        GrupoCapacitacion grupo = obtenerGrupoConDetalles(idGrupoCapacitacion, negocio);
        Postulacion postulacion = obtenerPostulacion(request.getIdPostulacion());
        validarPostulacionGestionable(postulacion);
        Etapa etapaAnterior = postulacion.getEtapa();
        EstadoPostulacion estadoAnterior = postulacion.getEstado();
        EstadoBandejaPostulacion estadoBandejaAnterior = postulacion.getEstadoBandeja();

        validarGrupoOperativo(grupo);
        validarNegocioCompatible(grupo, postulacion);
        validarPostulacionAptaParaCapacitacion(postulacion);
        validarPostulacionSinGrupoPrevio(postulacion.getId());

        GrupoCapacitacionDetalle detalle = GrupoCapacitacionDetalle.builder()
                .grupoCapacitacion(grupo)
                .postulacion(postulacion)
                .estadoCapacitacion(EstadoCapacitacionPostulante.ASIGNADO)
                .fechaAsignacion(fechaAsignacionEfectiva(grupo))
                .build();

        GrupoCapacitacionDetalle detalleGuardado = detalleRepository.save(detalle);
        eventoService.registrarEvento(
                postulacion,
                Accion.ASIGNACION_GRUPO_CAPACITACION,
                null,
                null,
                null,
                null,
                null,
                "Asignado al grupo de capacitacion " + grupo.getCodigo()
        );

        postulacionRealtimeNotifier.publishAfterCommit(
                "ASIGNACION_GRUPO_CAPACITACION",
                "CAPACITACION",
                postulacion,
                etapaAnterior,
                estadoAnterior,
                estadoBandejaAnterior,
                grupo.getId(),
                postulacion.getPuestoObjetivo()
        );
        grupoCapacitacionRealtimeNotifier.publishAfterCommit(
                "ACTUALIZACION_GRUPO_CAPACITACION",
                "CAPACITACION",
                grupo
        );

        return grupoCapacitacionMapper.toResponse(detalleGuardado);
    }

    public java.util.List<GrupoCapacitacionDetalleResponse> agregarPostulaciones(
            Long idGrupoCapacitacion,
            java.util.List<Long> idsPostulaciones,
            Negocio negocio
    ) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        return idsPostulaciones.stream()
                .map(id -> agregarPostulacion(
                        idGrupoCapacitacion,
                        AgregarPostulacionGrupoCapacitacionRequest.builder().idPostulacion(id).build(),
                        negocio
                ))
                .toList();
    }

    public void retirarPostulacion(Long idGrupoCapacitacion, Long idPostulacion, Negocio negocio) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        GrupoCapacitacion grupo = obtenerGrupoConDetalles(idGrupoCapacitacion, negocio);
        GrupoCapacitacionDetalle detalle = detalleRepository
                .findByGrupoCapacitacionIdAndPostulacionId(idGrupoCapacitacion, idPostulacion)
                .orElseThrow(() -> new NotFoundException(
                        "No existe un detalle de capacitacion para la postulacion indicada en el grupo enviado"
                ));
        validarGrupoOperativo(grupo);

        Postulacion postulacion = detalle.getPostulacion();
        validarPostulacionActivaParaGestionDeGrupo(postulacion);
        Etapa etapaAnterior = postulacion.getEtapa();
        EstadoPostulacion estadoAnterior = postulacion.getEstado();
        EstadoBandejaPostulacion estadoBandejaAnterior = postulacion.getEstadoBandeja();

        // El postulante permanece aprobado en etapa CAPACITACION; al quedarse sin detalle
        // reaparece en la bandeja de aprobados sin grupo (no vuelve a RECLUTAMIENTO).
        detalleRepository.delete(detalle);

        eventoService.registrarEvento(
                postulacion,
                Accion.RETIRO_GRUPO_CAPACITACION,
                null, null, null, null, null,
                "Retirado del grupo de capacitacion " + grupo.getCodigo()
        );

        postulacionRealtimeNotifier.publishAfterCommit(
                "RETIRO_GRUPO_CAPACITACION",
                "CAPACITACION",
                postulacion,
                etapaAnterior,
                estadoAnterior,
                estadoBandejaAnterior,
                null,
                postulacion.getPuestoObjetivo()
        );
        grupoCapacitacionRealtimeNotifier.publishAfterCommit(
                "ACTUALIZACION_GRUPO_CAPACITACION",
                "CAPACITACION",
                grupo
        );
    }

    public java.util.List<GrupoCapacitacionDetalleResponse> trasladarPostulaciones(
            Long idGrupoDestino,
            Long idGrupoOrigen,
            java.util.List<Long> idsPostulaciones,
            Negocio negocio
    ) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        if (idGrupoOrigen.equals(idGrupoDestino)) {
            throw new BadRequestException("El grupo de origen y el de destino no pueden ser el mismo");
        }
        GrupoCapacitacion origen = obtenerGrupoConDetalles(idGrupoOrigen, negocio);
        GrupoCapacitacion destino = obtenerGrupoConDetalles(idGrupoDestino, negocio);
        validarGrupoOperativo(origen);
        validarGrupoOperativo(destino);

        java.util.List<GrupoCapacitacionDetalleResponse> resultados = new java.util.ArrayList<>();
        for (Long idPostulacion : idsPostulaciones) {
            GrupoCapacitacionDetalle detalle = detalleRepository
                    .findByGrupoCapacitacionIdAndPostulacionId(idGrupoOrigen, idPostulacion)
                    .orElseThrow(() -> new NotFoundException(
                            "La postulacion " + idPostulacion + " no pertenece al grupo de origen indicado"
                    ));
            Postulacion postulacion = detalle.getPostulacion();
            validarPostulacionActivaParaGestionDeGrupo(postulacion);
            if (detalle.getEstadoCapacitacion() == EstadoCapacitacionPostulante.RETIRADO) {
                throw new ConflictException("La postulacion ya fue retirada del grupo y no puede trasladarse");
            }
            validarNegocioCompatible(destino, postulacion);
            Etapa etapaAnterior = postulacion.getEtapa();
            EstadoPostulacion estadoAnterior = postulacion.getEstado();
            EstadoBandejaPostulacion estadoBandejaAnterior = postulacion.getEstadoBandeja();

            detalle.setGrupoCapacitacion(destino);
            detalle.setEstadoCapacitacion(EstadoCapacitacionPostulante.ASIGNADO);
            detalle.setFechaAsignacion(fechaAsignacionEfectiva(destino));
            GrupoCapacitacionDetalle detalleGuardado = detalleRepository.save(detalle);

            eventoService.registrarEvento(
                    postulacion,
                    Accion.TRASLADO_GRUPO_CAPACITACION,
                    null, null, null, null, null,
                    "Trasladado del grupo " + origen.getCodigo() + " al grupo " + destino.getCodigo()
            );
            postulacionRealtimeNotifier.publishAfterCommit(
                    "TRASLADO_GRUPO_CAPACITACION",
                    "CAPACITACION",
                    postulacion,
                    etapaAnterior,
                    estadoAnterior,
                    estadoBandejaAnterior,
                    destino.getId(),
                    postulacion.getPuestoObjetivo()
            );
            resultados.add(grupoCapacitacionMapper.toResponse(detalleGuardado));
        }

        grupoCapacitacionRealtimeNotifier.publishAfterCommit(
                "ACTUALIZACION_GRUPO_CAPACITACION", "CAPACITACION", origen);
        grupoCapacitacionRealtimeNotifier.publishAfterCommit(
                "ACTUALIZACION_GRUPO_CAPACITACION", "CAPACITACION", destino);
        return resultados;
    }

    public GrupoCapacitacionResponse reprogramarGrupo(Long idGrupoCapacitacion, LocalDate nuevaFechaInicio, Negocio negocio) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        GrupoCapacitacion grupo = obtenerGrupoConDetalles(idGrupoCapacitacion, negocio);
        validarGrupoAbiertoParaActualizacion(grupo);

        LocalDate fechaAnterior = grupo.getFechaInicio();
        if (!nuevaFechaInicio.isAfter(LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE))) {
            throw new BadRequestException("La nueva fecha de inicio debe ser futura");
        }
        if (!nuevaFechaInicio.equals(fechaAnterior)) {
            grupo.setFechaInicio(nuevaFechaInicio);
            grupo.setFechaFin(calcularFechaFin(nuevaFechaInicio));

            // Las fechas de asignacion siguen al nuevo inicio; se registra la reprogramacion en la
            // traza de cada postulante asignado (la traza es por postulacion). Grupo sin postulantes
            // solo cambia de fecha, sin evento.
            for (GrupoCapacitacionDetalle detalle : grupo.getDetalles()) {
                detalle.setFechaAsignacion(nuevaFechaInicio);
                eventoService.registrarEvento(
                        detalle.getPostulacion(),
                        Accion.REPROGRAMACION_GRUPO_CAPACITACION,
                        null, null, null, null, null,
                        "Reprogramado el grupo " + grupo.getCodigo() + " del " + fechaAnterior + " al " + nuevaFechaInicio
                );
            }

            grupoCapacitacionRepository.save(grupo);
            grupoCapacitacionRealtimeNotifier.publishAfterCommit(
                    "ACTUALIZACION_GRUPO_CAPACITACION", "CAPACITACION", grupo);
        }

        return grupoCapacitacionMapper.toResponse(grupo);
    }

    public GrupoCapacitacionDetalleResponse actualizarDetalle(
            Long idGrupoCapacitacion,
            Long idPostulacion,
            ActualizarDetalleGrupoCapacitacionRequest request,
            Negocio negocio
    ) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        GrupoCapacitacion grupo = obtenerGrupoConDetalles(idGrupoCapacitacion, negocio);
        validarGrupoAbiertoParaActualizacion(grupo);
        GrupoCapacitacionDetalle detalle = detalleRepository.findByGrupoCapacitacionIdAndPostulacionId(idGrupoCapacitacion, idPostulacion)
                .orElseThrow(() -> new NotFoundException(
                        "No existe un detalle de capacitacion para la postulacion indicada en el grupo enviado"
                ));
        Postulacion postulacion = detalle.getPostulacion();
        validarPostulacionGestionable(postulacion);
        Etapa etapaAnterior = postulacion.getEtapa();
        EstadoPostulacion estadoAnterior = postulacion.getEstado();
        EstadoBandejaPostulacion estadoBandejaAnterior = postulacion.getEstadoBandeja();

        validarActualizacionDetalle(request);

        if (request.getEstadoCapacitacion() != null) {
            detalle.setEstadoCapacitacion(request.getEstadoCapacitacion());
        }
        if (request.getFechaResultado() != null) {
            detalle.setFechaResultado(request.getFechaResultado());
        }
        if (request.getIdEmpleadoContratado() != null) {
            detalle.setIdEmpleadoContratado(request.getIdEmpleadoContratado());
        }
        if (request.getFechaContratacion() != null) {
            detalle.setFechaContratacion(request.getFechaContratacion());
        }
        if (request.getCumplioTresMeses() != null) {
            detalle.setCumplioTresMeses(request.getCumplioTresMeses());
        }
        if (request.getFechaCumplioTresMeses() != null) {
            detalle.setFechaCumplioTresMeses(request.getFechaCumplioTresMeses());
        }

        GrupoCapacitacionDetalle detalleGuardado = detalleRepository.save(detalle);
        registrarEventoResultadoCapacitacion(detalleGuardado, detalleGuardado.getMotivoResultado(), detalleGuardado.getObservacionResultado());
        postulacionRealtimeNotifier.publishAfterCommit(
                "ACTUALIZACION_DETALLE_CAPACITACION",
                "CAPACITACION",
                postulacion,
                etapaAnterior,
                estadoAnterior,
                estadoBandejaAnterior,
                detalleGuardado.getGrupoCapacitacion().getId(),
                postulacion.getPuestoObjetivo()
        );
        grupoCapacitacionRealtimeNotifier.publishAfterCommit(
                "ACTUALIZACION_GRUPO_CAPACITACION",
                "CAPACITACION",
                detalleGuardado.getGrupoCapacitacion()
        );
        return grupoCapacitacionMapper.toResponse(detalleGuardado);
    }

    public GrupoCapacitacionDetalleResponse actualizarResultadoCapacitacion(
            Long idGrupoCapacitacion,
            Long idPostulacion,
            ActualizarResultadoCapacitacionRequest request,
            Negocio negocio
    ) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        GrupoCapacitacion grupo = obtenerGrupoConDetalles(idGrupoCapacitacion, negocio);
        validarGrupoParaResultado(grupo);

        if (request.getEstadoCapacitacion() != EstadoCapacitacionPostulante.APROBADO
                && request.getEstadoCapacitacion() != EstadoCapacitacionPostulante.DESAPROBADO) {
            throw new BadRequestException("El resultado final solo puede ser APROBADO o DESAPROBADO");
        }

        GrupoCapacitacionDetalle detalle = detalleRepository
                .findByGrupoCapacitacionIdAndPostulacionId(idGrupoCapacitacion, idPostulacion)
                .orElseThrow(() -> new NotFoundException(
                        "No existe un detalle de capacitacion para la postulacion indicada en el grupo enviado"
                ));

        Postulacion postulacion = detalle.getPostulacion();
        validarPostulacionGestionable(postulacion);
        if (detalle.getEstadoCapacitacion() == EstadoCapacitacionPostulante.RETIRADO) {
            throw new ConflictException("El participante fue retirado y no admite un veredicto final");
        }
        if (detalle.getIdEmpleadoContratado() != null) {
            throw new ConflictException("El participante ya tiene una contratación confirmada");
        }
        if (detalle.getEstadoCapacitacion() == EstadoCapacitacionPostulante.APROBADO
                || detalle.getEstadoCapacitacion() == EstadoCapacitacionPostulante.DESAPROBADO) {
            if (detalle.getEstadoCapacitacion() != request.getEstadoCapacitacion()) {
                throw new ConflictException("El veredicto final de este participante ya fue registrado");
            }
            return grupoCapacitacionMapper.toResponse(detalle);
        }

        validarAsistenciasCompletas(detalle, grupo);
        long faltas = asistenciaRepository.countByDetalleIdAndEstado(
                detalle.getId(), EstadoAsistenciaCapacitacion.NO_ASISTIO
        );

        EstadoCapacitacionPostulante resultado = request.getEstadoCapacitacion();
        String motivo = normalizarTexto(request.getMotivo());
        if (faltas > 1) {
            resultado = EstadoCapacitacionPostulante.DESAPROBADO;
            motivo = "FALTAS";
        }
        if (resultado == EstadoCapacitacionPostulante.DESAPROBADO) {
            validarMotivoDesaprobacion(motivo);
        } else {
            motivo = null;
        }

        Etapa etapaAnterior = postulacion.getEtapa();
        EstadoPostulacion estadoAnterior = postulacion.getEstado();
        EstadoBandejaPostulacion estadoBandejaAnterior = postulacion.getEstadoBandeja();

        detalle.setEstadoCapacitacion(resultado);
        detalle.setMotivoResultado(motivo);
        detalle.setObservacionResultado(normalizarTexto(request.getObservacion()));
        detalle.setFechaResultado(LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE));

        if (resultado == EstadoCapacitacionPostulante.APROBADO) {
            postulacion.setEtapa(Etapa.CONTRATACION);
            postulacion.setEstado(EstadoPostulacion.EN_PROCESO);
            postulacion.setEstadoBandeja(EstadoBandejaPostulacion.EN_GESTION);
        } else {
            postulacion.setEstado(EstadoPostulacion.CERRADA);
            postulacion.setEstadoBandeja(EstadoBandejaPostulacion.RECHAZADO);
        }

        GrupoCapacitacionDetalle detalleGuardado = detalleRepository.save(detalle);
        registrarEventoResultadoCapacitacion(detalleGuardado, motivo, request.getObservacion());
        postulacionRepository.save(postulacion);
        postulacionRealtimeNotifier.publishAfterCommit(
                "ACTUALIZACION_DETALLE_CAPACITACION",
                "CAPACITACION",
                postulacion,
                etapaAnterior,
                estadoAnterior,
                estadoBandejaAnterior,
                grupo.getId(),
                postulacion.getPuestoObjetivo()
        );
        grupoCapacitacionRealtimeNotifier.publishAfterCommit(
                "ACTUALIZACION_GRUPO_CAPACITACION", "CAPACITACION", grupo
        );
        return grupoCapacitacionMapper.toResponse(detalleGuardado);
    }

    private void registrarEventoResultadoCapacitacion(
            GrupoCapacitacionDetalle detalle,
            String motivo,
            String observacion
    ) {
        if (detalle.getEstadoCapacitacion() == EstadoCapacitacionPostulante.APROBADO) {
            eventoService.registrarEvento(
                    detalle.getPostulacion(),
                    Accion.APROBACION_CAPACITACION,
                    null,
                    null,
                    null,
                    "APROBADO",
                    null,
                    normalizarObservacionEvento(
                            "Aprobado en el grupo de capacitacion " + detalle.getGrupoCapacitacion().getCodigo(),
                            observacion
                    )
            );
        }

        if (detalle.getEstadoCapacitacion() == EstadoCapacitacionPostulante.DESAPROBADO) {
            eventoService.registrarEvento(
                    detalle.getPostulacion(),
                    Accion.DESAPROBACION_CAPACITACION,
                    null,
                    null,
                    null,
                    "DESAPROBADO",
                    motivo,
                    normalizarObservacionEvento(
                            "Desaprobado en el grupo de capacitacion " + detalle.getGrupoCapacitacion().getCodigo(),
                            observacion
                    )
            );
        }
    }

    private GrupoCapacitacion obtenerGrupoConDetalles(Long idGrupoCapacitacion, Negocio negocio) {
        GrupoCapacitacion grupo = grupoCapacitacionRepository.findWithDetallesById(idGrupoCapacitacion)
                .orElseThrow(() -> new NotFoundException(GrupoCapacitacion.class, idGrupoCapacitacion));
        if (negocio != null && grupo.getNegocio() != negocio) {
            throw new BadRequestException("El grupo de capacitacion no pertenece al negocio activo");
        }
        return grupo;
    }

    private GrupoCapacitacionResponse mapearGrupoVisible(GrupoCapacitacion grupo) {
        return grupoCapacitacionMapper.toResumenResponse(grupo);
    }

    private void validarNegocioCompatible(GrupoCapacitacion grupo, Postulacion postulacion) {
        if (grupo.getNegocio() != postulacion.getNegocio()) {
            throw new BadRequestException("La postulacion y el grupo deben pertenecer al mismo negocio");
        }
    }

    private Postulacion obtenerPostulacion(Long idPostulacion) {
        return postulacionRepository.findById(idPostulacion)
                .orElseThrow(() -> new NotFoundException(Postulacion.class, idPostulacion));
    }

    private void validarCodigoGrupoUnico(String codigo) {
        if (grupoCapacitacionRepository.existsByCodigo(codigo)) {
            throw new ConflictException("Ya existe un grupo de capacitacion con el codigo indicado");
        }
    }

    private LocalDate calcularFechaFin(LocalDate fechaInicio) {
        return fechaInicio.plusWeeks(1);
    }

    private void validarGrupoOperativo(GrupoCapacitacion grupo) {
        LocalDate limiteInicio = LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE).minusDays(1);
        if (!ESTADOS_GRUPO_OPERATIVO.contains(grupo.getEstado())
                || grupo.getFechaInicio() == null
                || grupo.getFechaInicio().isBefore(limiteInicio)) {
            throw new ConflictException(
                    "El grupo solo admite asignaciones, movimientos y retiros desde un día antes de su inicio"
            );
        }
    }

    private void validarGrupoAbiertoParaActualizacion(GrupoCapacitacion grupo) {
        if (grupo.getEstado() != EstadoGrupoCapacitacion.ABIERTO || !grupo.getFechaInicio().isAfter(
                LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE)
        )) {
            throw new ConflictException("Los datos administrativos solo se pueden actualizar antes del inicio del grupo");
        }
    }

    public List<AsistenciaCapacitacionResponse> listarAsistencias(Long idGrupoCapacitacion, Negocio negocio) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        obtenerGrupoConDetalles(idGrupoCapacitacion, negocio);
        return asistenciaRepository.findByDetalleGrupoCapacitacionIdOrderByFechaAsc(idGrupoCapacitacion)
                .stream()
                .map(this::toAsistenciaResponse)
                .toList();
    }

    public List<AsistenciaCapacitacionResponse> registrarAsistencias(
            Long idGrupoCapacitacion,
            RegistrarAsistenciasCapacitacionRequest request,
            Negocio negocio
    ) {
        grupoCapacitacionLifecycleService.sincronizarEstados();
        GrupoCapacitacion grupo = obtenerGrupoConDetalles(idGrupoCapacitacion, negocio);
        validarGrupoParaAsistencia(grupo);

        LocalDate hoy = LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE);
        Set<String> claves = new HashSet<>();
        List<AsistenciaCapacitacionResponse> respuestas = new java.util.ArrayList<>();

        for (AsistenciaCapacitacionRequest requestItem : request.getRegistros()) {
            String clave = requestItem.getIdPostulacion() + "|" + requestItem.getFecha();
            if (!claves.add(clave)) {
                throw new BadRequestException("No se puede enviar más de una asistencia para la misma postulación y fecha");
            }

            GrupoCapacitacionDetalle detalle = detalleRepository
                    .findByGrupoCapacitacionIdAndPostulacionId(idGrupoCapacitacion, requestItem.getIdPostulacion())
                    .orElseThrow(() -> new NotFoundException(
                            "No existe un participante con la postulación indicada en el grupo enviado"
                    ));
            validarDetalleEditableParaAsistencia(detalle);

            LocalDate desde = fechaInicioEfectiva(detalle);
            if (requestItem.getFecha().isBefore(desde)
                    || requestItem.getFecha().isAfter(grupo.getFechaFin())
                    || requestItem.getFecha().isAfter(hoy)
                    || !esDiaCapacitacion(requestItem.getFecha())) {
                throw new ConflictException(
                        "La fecha de asistencia debe ser de lunes a sábado, estar dentro del periodo del participante y no puede ser futura"
                );
            }

            AsistenciaCapacitacion asistencia = asistenciaRepository
                    .findByDetalleIdAndFecha(detalle.getId(), requestItem.getFecha())
                    .orElseGet(() -> AsistenciaCapacitacion.builder()
                            .detalle(detalle)
                            .fecha(requestItem.getFecha())
                            .build());
            boolean cambio = asistencia.getId() == null
                    || asistencia.getEstado() != requestItem.getEstado()
                    || !java.util.Objects.equals(asistencia.getObservacion(), normalizarObservacion(requestItem.getObservacion()));

            asistencia.setEstado(requestItem.getEstado());
            asistencia.setObservacion(normalizarObservacion(requestItem.getObservacion()));
            asistencia.setIdEmpleadoRegistrador(currentUser.empleadoID());
            AsistenciaCapacitacion guardada = asistenciaRepository.save(asistencia);

            if (cambio) {
                eventoService.registrarEvento(
                        detalle.getPostulacion(),
                        Accion.ASISTENCIA_CAPACITACION,
                        null,
                        null,
                        null,
                        "ASISTENCIA_CAPACITACION",
                        requestItem.getEstado().name(),
                        "Asistencia del " + requestItem.getFecha() + ": " + requestItem.getEstado().name()
                );
            }

            postulacionRealtimeNotifier.publishAfterCommit(
                    "ASISTENCIA_CAPACITACION",
                    "CAPACITACION",
                    detalle.getPostulacion(),
                    detalle.getPostulacion().getEtapa(),
                    detalle.getPostulacion().getEstado(),
                    detalle.getPostulacion().getEstadoBandeja(),
                    grupo.getId(),
                    detalle.getPostulacion().getPuestoObjetivo()
            );
            respuestas.add(toAsistenciaResponse(guardada));
        }

        grupoCapacitacionRealtimeNotifier.publishAfterCommit(
                "ACTUALIZACION_ASISTENCIA_CAPACITACION",
                "CAPACITACION",
                grupo
        );
        return respuestas;
    }

    private void validarGrupoParaAsistencia(GrupoCapacitacion grupo) {
        LocalDate hoy = LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE);
        if (grupo.getEstado() == EstadoGrupoCapacitacion.ANULADO
                || grupo.getFechaInicio() == null
                || grupo.getFechaFin() == null
                || grupo.getFechaInicio().isAfter(hoy)) {
            throw new ConflictException("La asistencia solo puede registrarse durante el periodo de capacitacion");
        }
        if (grupo.getEstado() != EstadoGrupoCapacitacion.EN_CURSO
                && grupo.getEstado() != EstadoGrupoCapacitacion.CERRADO) {
            throw new ConflictException("El grupo no está disponible para registrar asistencia");
        }
    }

    private void validarGrupoParaResultado(GrupoCapacitacion grupo) {
        LocalDate hoy = LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE);
        if (grupo.getEstado() == EstadoGrupoCapacitacion.ANULADO
                || grupo.getFechaFin() == null
                || hoy.isBefore(grupo.getFechaFin())) {
            throw new ConflictException("El veredicto final estará disponible desde el último día de capacitación");
        }
        if (grupo.getEstado() != EstadoGrupoCapacitacion.EN_CURSO
                && grupo.getEstado() != EstadoGrupoCapacitacion.CERRADO) {
            throw new ConflictException("El grupo no está disponible para registrar el veredicto final");
        }
    }

    private void validarDetalleEditableParaAsistencia(GrupoCapacitacionDetalle detalle) {
        validarPostulacionGestionable(detalle.getPostulacion());
        if (detalle.getEstadoCapacitacion() == EstadoCapacitacionPostulante.RETIRADO
                || detalle.getEstadoCapacitacion() == EstadoCapacitacionPostulante.APROBADO
                || detalle.getEstadoCapacitacion() == EstadoCapacitacionPostulante.DESAPROBADO
                || detalle.getIdEmpleadoContratado() != null
                || detalle.getPostulacion().getEstado() == EstadoPostulacion.FINALIZADA) {
            throw new ConflictException("Este participante ya no admite cambios de asistencia");
        }
    }

    private void validarAsistenciasCompletas(GrupoCapacitacionDetalle detalle, GrupoCapacitacion grupo) {
        LocalDate desde = fechaInicioEfectiva(detalle);
        LocalDate hasta = grupo.getFechaFin();
        Set<LocalDate> fechasAplicables = new HashSet<>();
        for (LocalDate fecha = desde; !fecha.isAfter(hasta); fecha = fecha.plusDays(1)) {
            if (esDiaCapacitacion(fecha)) {
                fechasAplicables.add(fecha);
            }
        }
        Set<LocalDate> fechasRegistradas = asistenciaRepository
                .findByDetalleIdAndFechaBetween(detalle.getId(), desde, hasta)
                .stream()
                .map(AsistenciaCapacitacion::getFecha)
                .filter(this::esDiaCapacitacion)
                .collect(java.util.stream.Collectors.toSet());
        if (!fechasRegistradas.containsAll(fechasAplicables)) {
            throw new ConflictException("Registra la asistencia de todos los días aplicables antes de evaluar");
        }
    }

    private boolean esDiaCapacitacion(LocalDate fecha) {
        return fecha.getDayOfWeek() != java.time.DayOfWeek.SUNDAY;
    }

    private LocalDate fechaInicioEfectiva(GrupoCapacitacionDetalle detalle) {
        LocalDate inicioGrupo = detalle.getGrupoCapacitacion().getFechaInicio();
        LocalDate fechaAsignacion = detalle.getFechaAsignacion();
        if (inicioGrupo == null) {
            throw new ConflictException("El grupo no tiene una fecha de inicio válida");
        }
        return fechaAsignacion == null || fechaAsignacion.isBefore(inicioGrupo) ? inicioGrupo : fechaAsignacion;
    }

    private LocalDate fechaAsignacionEfectiva(GrupoCapacitacion grupo) {
        LocalDate hoy = LocalDate.now(GrupoCapacitacionLifecycleService.LIMA_ZONE);
        return grupo.getFechaInicio().isAfter(hoy) ? grupo.getFechaInicio() : hoy;
    }

    private void validarMotivoDesaprobacion(String motivo) {
        if (motivo == null) {
            throw new BadRequestException("El motivo es obligatorio para desaprobar al participante");
        }
        Tipificacion tipificacion = tipificacionRepository
                .findByEtapaAndCodigo(Etapa.CAPACITACION, "DESAPROBADO")
                .orElseThrow(() -> new ConflictException("No existe el catálogo de motivos de desaprobación de capacitación"));
        if (subtipificacionRepository.findByTipificacionIdAndCodigo(tipificacion.getId(), motivo).isEmpty()) {
            throw new BadRequestException("El motivo no corresponde al resultado DESAPROBADO");
        }
    }

    private String normalizarTexto(String texto) {
        if (texto == null) {
            return null;
        }
        String normalizado = texto.trim();
        return normalizado.isBlank() ? null : normalizado;
    }

    private String normalizarObservacion(String observacion) {
        return normalizarTexto(observacion);
    }

    private String normalizarObservacionEvento(String prefijo, String observacion) {
        String texto = normalizarTexto(observacion);
        return texto == null ? prefijo : prefijo + ". " + texto;
    }

    private AsistenciaCapacitacionResponse toAsistenciaResponse(AsistenciaCapacitacion asistencia) {
        return AsistenciaCapacitacionResponse.builder()
                .id(asistencia.getId())
                .idPostulacion(asistencia.getDetalle().getPostulacion().getId())
                .fecha(asistencia.getFecha())
                .estado(asistencia.getEstado())
                .observacion(asistencia.getObservacion())
                .idEmpleadoRegistrador(asistencia.getIdEmpleadoRegistrador())
                .createdAt(asistencia.getCreatedAt())
                .updatedAt(asistencia.getUpdatedAt())
                .build();
    }

    private void validarPostulacionAptaParaCapacitacion(Postulacion postulacion) {
        validarPostulacionActivaParaGestionDeGrupo(postulacion);
        if (postulacion.getEtapa() == Etapa.RECLUTAMIENTO) {
            boolean aprobada = gestionReclutamientoRepository.findById(postulacion.getId())
                    .map(g -> "APROBADO".equals(g.getResultadoEvaluacion()))
                    .orElse(false);
            if (!aprobada) {
                throw new BadRequestException("Solo se pueden asignar postulaciones aprobadas en reclutamiento");
            }
            postulacion.setEtapa(Etapa.CAPACITACION);
            postulacionRepository.save(postulacion);
            return;
        }
        if (postulacion.getEtapa() != Etapa.CAPACITACION) {
            throw new BadRequestException("Solo se pueden agregar postulaciones aprobadas a capacitacion");
        }

        if (postulacion.getPuestoObjetivo() != PuestoObjetivo.ASESOR_VENTAS) {
            throw new BadRequestException("Solo se pueden agregar postulaciones del puesto objetivo ASESOR_VENTAS");
        }
    }

    private void validarPostulacionActivaParaGestionDeGrupo(Postulacion postulacion) {
        validarPostulacionGestionable(postulacion);
        if (postulacion.getEstado() == EstadoPostulacion.CERRADA
                || postulacion.getEstado() == EstadoPostulacion.FINALIZADA
                || postulacion.getEstadoBandeja() == EstadoBandejaPostulacion.NO_INTERESADO) {
            throw new ConflictException("La postulacion está cerrada y no puede permanecer ni volver a un grupo de capacitacion");
        }
    }

    private void validarPostulacionGestionable(Postulacion postulacion) {
        if (Boolean.TRUE.equals(postulacion.getPostulante().getEsListaNegra())) {
            throw new ConflictException("El postulante está marcado como lista negra y no admite operaciones de capacitación.");
        }
    }

    private void validarPostulacionSinGrupoPrevio(Long idPostulacion) {
        if (detalleRepository.existsByPostulacionId(idPostulacion)) {
            throw new ConflictException("La postulacion indicada ya fue asignada a un grupo de capacitacion");
        }
    }

    private void validarActualizacionDetalle(ActualizarDetalleGrupoCapacitacionRequest request) {
        if (request.getFechaContratacion() != null && request.getIdEmpleadoContratado() == null) {
            throw new BadRequestException("No se puede registrar fecha de contratacion sin idEmpleadoContratado");
        }

        if (Boolean.TRUE.equals(request.getCumplioTresMeses()) && request.getIdEmpleadoContratado() == null) {
            throw new BadRequestException("No se puede marcar cumplimiento de tres meses sin idEmpleadoContratado");
        }
    }
}
