package pe.albrugroup.schedule_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.schedule_service.configuration.CurrentUser;
import pe.albrugroup.schedule_service.configuration.OperationalDateTime;
import pe.albrugroup.schedule_service.entity.ExcepcionHorario;
import pe.albrugroup.schedule_service.entity.Horario;
import pe.albrugroup.schedule_service.entity.HorarioDetalle;
import pe.albrugroup.schedule_service.entity.PoliticaModalidad;
import pe.albrugroup.schedule_service.entity.request.PageRequest;
import pe.albrugroup.schedule_service.entity.request.horario.BloqueHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.FinalizarHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.RegistrarExcepcionHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.RegistrarHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.ReemplazarHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.CorregirHorarioRequest;
import pe.albrugroup.schedule_service.entity.request.horario.CerrarHorarioEmpleadoRequest;
import pe.albrugroup.schedule_service.entity.request.horario.SincronizarContratoHorarioRequest;
import pe.albrugroup.schedule_service.entity.enums.ModalidadContrato;
import pe.albrugroup.schedule_service.entity.enums.TipoExcepcionHorario;
import pe.albrugroup.schedule_service.entity.response.PageResponse;
import pe.albrugroup.schedule_service.entity.response.horario.ExcepcionHorarioResponse;
import pe.albrugroup.schedule_service.entity.response.horario.HorarioMesResponse;
import pe.albrugroup.schedule_service.entity.response.horario.HorarioMesVigenciaResponse;
import pe.albrugroup.schedule_service.entity.response.horario.HorarioResponse;
import pe.albrugroup.schedule_service.exception.BadRequestException;
import pe.albrugroup.schedule_service.exception.ConflictException;
import pe.albrugroup.schedule_service.exception.ForbiddenException;
import pe.albrugroup.schedule_service.exception.NotFoundException;
import pe.albrugroup.schedule_service.repository.ExcepcionHorarioRepository;
import pe.albrugroup.schedule_service.repository.AsistenciaRepository;
import pe.albrugroup.schedule_service.repository.AjusteJornadaRepository;
import pe.albrugroup.schedule_service.repository.HorarioRepository;
import pe.albrugroup.schedule_service.repository.EmpleadoPersonaRepository;
import pe.albrugroup.schedule_service.entity.EmpleadoPersona;
import pe.albrugroup.schedule_service.service.mapper.HorarioMapper;
import pe.albrugroup.schedule_service.usecase.IHorario;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class HorarioService implements IHorario {

    private final HorarioRepository horarioRepository;
    private final ExcepcionHorarioRepository excepcionHorarioRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final AjusteJornadaRepository ajusteJornadaRepository;
    private final PoliticaModalidadService politicaModalidadService;
    private final PaginationService paginationService;
    private final HorarioMapper mapper;
    private final CurrentUser currentUser;
    private final AttendanceRealtimeNotifier attendanceRealtimeNotifier;
    private final MarcacionService marcacionService;
    private final JornadaEfectivaResolver jornadaResolver;
    private final CruceEmpleosValidator cruceEmpleosValidator;
    private final EmpleadoPersonaRepository empleadoPersonaRepository;

    @Override
    @Transactional
    public HorarioResponse registrarHorario(RegistrarHorarioRequest request) {
        validarFechaInicioParaRegistro(request);
        validarDiasDuplicados(request.getDetalles().stream().map(detalle -> detalle.getDia()).toList());
        normalizarAlmuerzoPorModalidad(request.getModalidad(), request.getDetalles());
        validarDescansoPrincipal(request.getDetalles());
        cruceEmpleosValidator.validarHorarioBase(
                request.getIdEmpleado(), request.getFechaInicio(), null, request.getDetalles());
        HorarioResponse horarioCorregido = resolverSolapamientosParaRegistro(request);
        if (horarioCorregido != null) {
            return horarioCorregido;
        }
        validarSolapamiento(request.getIdEmpleado(), request.getFechaInicio(), null, null);

        Horario horario = mapper.toEntity(request);
        PoliticaModalidad politica = politicaModalidadService.getPolitica(request.getModalidad());
        politicaModalidadService.aplicarPolitica(horario, politica);
        horario.setDetalles(request.getDetalles().stream().map(mapper::toDetalle).toList());
        horario.getDetalles().forEach(detalle -> detalle.setHorario(horario));

        Horario savedHorario = horarioRepository.save(horario);
        attendanceRealtimeNotifier.publishAfterCommit(
                "HORARIO_AFECTADO",
                "HORARIO",
                savedHorario.getIdEmpleado(),
                savedHorario.getFechaInicio(),
                null
        );
        return mapper.toResponse(savedHorario);
    }

    private HorarioResponse resolverSolapamientosParaRegistro(RegistrarHorarioRequest request) {
        List<Horario> solapados = horarioRepository.findSolapamientos(
                request.getIdEmpleado(),
                request.getFechaInicio(),
                null,
                null
        );

        if (solapados.isEmpty()) {
            return null;
        }

        validarSinAsistenciaParaCorreccion(request.getIdEmpleado(), request.getFechaInicio());

        List<Horario> mismaFechaInicio = solapados.stream()
                .filter(horario -> horario.getFechaInicio().isEqual(request.getFechaInicio()))
                .toList();

        if (!mismaFechaInicio.isEmpty()) {
            throw new ConflictException(
                    "Ya existe un horario que empieza en la fecha indicada",
                    request.getFechaInicio()
            );
        }

        cerrarHorariosAnterioresSolapados(solapados, null, request.getFechaInicio());
        horarioRepository.flush();
        return null;
    }

    private void cerrarHorariosAnterioresSolapados(List<Horario> horarios, Long excludeId, LocalDate fechaInicioNuevo) {
        for (Horario horario : horarios) {
            if (excludeId != null && horario.getId().equals(excludeId)) {
                continue;
            }

            if (!horario.getFechaInicio().isBefore(fechaInicioNuevo)) {
                throw new ConflictException(
                        "El horario provocaria solapamiento con un horario futuro",
                        horario.getId()
                );
            }

            horario.setFechaFin(fechaInicioNuevo.minusDays(1));
            horarioRepository.save(horario);
        }
    }

    private HorarioResponse corregirHorarioBaseMismaFecha(Horario horario, RegistrarHorarioRequest request) {
        validarSinAsistenciaParaCorreccion(request.getIdEmpleado(), request.getFechaInicio());

        horario.setIdContrato(request.getIdContrato());
        horario.setFechaFin(null);
        horario.setCompensable(request.getCompensable());

        PoliticaModalidad politica = politicaModalidadService.getPolitica(request.getModalidad());
        politicaModalidadService.aplicarPolitica(horario, politica);

        horario.getDetalles().clear();
        horarioRepository.flush();
        request.getDetalles().stream()
                .map(mapper::toDetalle)
                .forEach(detalle -> {
                    detalle.setHorario(horario);
                    horario.getDetalles().add(detalle);
                });

        Horario savedHorario = horarioRepository.save(horario);
        attendanceRealtimeNotifier.publishAfterCommit(
                "HORARIO_CORREGIDO",
                "HORARIO",
                savedHorario.getIdEmpleado(),
                savedHorario.getFechaInicio(),
                null
        );
        return mapper.toResponse(savedHorario);
    }

    private void validarSinAsistenciaParaCorreccion(Long idEmpleado, LocalDate fecha) {
        if (asistenciaRepository.existsByIdEmpleadoAndFechaAndFechaHoraIngresoIsNotNull(idEmpleado, fecha)) {
            throw new ConflictException(
                    "No se puede corregir el horario base porque ya existe una entrada registrada para esa fecha",
                    fecha
            );
        }
    }

    private void validarFechaInicioParaRegistro(RegistrarHorarioRequest request) {
        LocalDate hoy = OperationalDateTime.today();
        LocalDate fechaInicio = request.getFechaInicio();

        if (fechaInicio.isBefore(hoy) && currentUser.roles().contains("RRHH")) {
            throw new ForbiddenException(
                    "RRHH solo puede registrar un horario nuevo desde hoy o una fecha futura"
            );
        }

        if (fechaInicio.isEqual(hoy)
                && asistenciaRepository.existsByIdEmpleadoAndFechaAndFechaHoraIngresoIsNotNull(
                request.getIdEmpleado(), fechaInicio)) {
            throw new ConflictException(
                    "No se puede registrar un horario desde hoy porque el empleado ya tiene una entrada registrada",
                    fechaInicio
            );
        }
    }

    @Override
    @Transactional
    public HorarioResponse reemplazarHorario(Long idHorario, ReemplazarHorarioRequest request) {
        Horario actual = getHorarioById(idHorario);
        boolean correccionRetroactiva = validarCorreccionRetroactiva(
                request.getCorreccionRetroactiva(),
                request.getFechaInicio(),
                !request.getFechaInicio().isEqual(actual.getFechaInicio())
        );
        if (!request.getFechaInicio().isAfter(actual.getFechaInicio())) {
            throw new BadRequestException("La nueva fechaInicio debe ser posterior al horario actual");
        }

        // Guard: no reemplazar sobre días ya marcados. Si el empleado ya tiene asistencia en la fecha nueva
        // o posteriores, arrancar ahí dejaría la marca vieja bajo el horario nuevo (incoherencia). El nuevo
        // horario debe iniciar en una fecha sin marcaciones (p. ej. mañana si ya marcó hoy).
        if (!correccionRetroactiva && asistenciaRepository.existsByIdEmpleadoAndFechaGreaterThanEqual(
                actual.getIdEmpleado(), request.getFechaInicio())) {
            throw new ConflictException(
                    "El empleado ya tiene asistencia registrada en esa fecha o posteriores. "
                            + "El nuevo horario solo puede aplicar desde una fecha sin marcaciones (por ejemplo, mañana).",
                    request.getFechaInicio());
        }

        actual.setFechaFin(request.getFechaInicio().minusDays(1));
        horarioRepository.save(actual);

        validarSolapamiento(actual.getIdEmpleado(), request.getFechaInicio(), null, actual.getId());
        validarDiasDuplicados(request.getDetalles().stream().map(detalle -> detalle.getDia()).toList());
        normalizarAlmuerzoPorModalidad(request.getModalidad(), request.getDetalles());
        validarDescansoPrincipal(request.getDetalles());
        cruceEmpleosValidator.validarHorarioBase(
                actual.getIdEmpleado(), request.getFechaInicio(), null, request.getDetalles());

        Horario nuevo = Horario.builder()
                .idEmpleado(actual.getIdEmpleado())
                .idContrato(actual.getIdContrato())
                .fechaInicio(request.getFechaInicio())
                .compensable(request.getCompensable())
                .build();
        PoliticaModalidad politica = politicaModalidadService.getPolitica(request.getModalidad());
        politicaModalidadService.aplicarPolitica(nuevo, politica);
        nuevo.setDetalles(request.getDetalles().stream().map(mapper::toDetalle).toList());
        nuevo.getDetalles().forEach(detalle -> detalle.setHorario(nuevo));

        Horario savedHorario = horarioRepository.save(nuevo);
        horarioRepository.flush();
        reconciliarAsistenciasAfectadas(
                savedHorario.getIdEmpleado(),
                request.getFechaInicio(),
                fechaFinParaReconciliacion(savedHorario)
        );
        attendanceRealtimeNotifier.publishAfterCommit(
                "HORARIO_AFECTADO",
                "HORARIO",
                savedHorario.getIdEmpleado(),
                savedHorario.getFechaInicio(),
                null
        );
        return mapper.toResponse(savedHorario);
    }

    @Override
    @Transactional
    public HorarioResponse corregirHorario(Long idHorario, CorregirHorarioRequest request) {
        Horario horario = getHorarioById(idHorario);
        LocalDate fechaInicioAnterior = horario.getFechaInicio();
        LocalDate fechaAplicada = request.getFechaInicio() != null
                ? request.getFechaInicio()
                : horario.getFechaInicio();
        boolean mueveFechaInicio = request.getFechaInicio() != null
                && !request.getFechaInicio().isEqual(horario.getFechaInicio());
        boolean correccionRetroactiva = validarCorreccionRetroactiva(
                request.getCorreccionRetroactiva(),
                fechaAplicada,
                mueveFechaInicio
        );

        if (!correccionRetroactiva && asistenciaRepository.existsByIdHorarioAndFechaHoraIngresoIsNotNull(idHorario)) {
            throw new ConflictException(
                    "El horario ya tiene marcaciones reales. Usa una excepcion puntual para un dia especifico o un reemplazo para un cambio estructural",
                    idHorario
            );
        }

        validarDiasDuplicados(request.getDetalles().stream().map(detalle -> detalle.getDia()).toList());
        normalizarAlmuerzoPorModalidad(request.getModalidad(), request.getDetalles());
        validarDescansoPrincipal(request.getDetalles());
        cruceEmpleosValidator.validarHorarioBase(
                horario.getIdEmpleado(), fechaAplicada, horario.getFechaFin(), request.getDetalles());
        reprogramarFechaInicioSiCorresponde(horario, request.getFechaInicio(), correccionRetroactiva);

        horario.setCompensable(request.getCompensable());
        PoliticaModalidad politica = politicaModalidadService.getPolitica(request.getModalidad());
        politicaModalidadService.aplicarPolitica(horario, politica);

        horario.getDetalles().clear();
        horarioRepository.flush();
        request.getDetalles().stream()
                .map(mapper::toDetalle)
                .forEach(detalle -> {
                    detalle.setHorario(horario);
                    horario.getDetalles().add(detalle);
                });

        Horario savedHorario = horarioRepository.save(horario);
        horarioRepository.flush();
        LocalDate fechaInicioAfectada = fechaInicioAnterior.isBefore(savedHorario.getFechaInicio())
                ? fechaInicioAnterior
                : savedHorario.getFechaInicio();
        reconciliarAsistenciasAfectadas(
                savedHorario.getIdEmpleado(),
                fechaInicioAfectada,
                fechaFinParaReconciliacion(savedHorario)
        );
        attendanceRealtimeNotifier.publishAfterCommit(
                "HORARIO_CORREGIDO",
                "HORARIO",
                savedHorario.getIdEmpleado(),
                savedHorario.getFechaInicio(),
                null
        );
        return mapper.toResponse(savedHorario);
    }

    @Override
    @Transactional
    public void eliminarHorario(Long idHorario) {
        Horario horario = horarioRepository.findByIdForUpdate(idHorario)
                .orElseThrow(() -> new NotFoundException(Horario.class, idHorario));

        Horario vigente = horarioRepository.findHorarioVigente(
                horario.getIdEmpleado(),
                OperationalDateTime.today()
        ).orElse(null);
        if (vigente != null && vigente.getId().equals(idHorario)) {
            throw new ConflictException("No se puede eliminar el horario vigente", idHorario);
        }

        if (horarioRepository.countByIdEmpleado(horario.getIdEmpleado()) <= 1) {
            throw new ConflictException("No se puede eliminar el unico horario del empleado", idHorario);
        }

        if (asistenciaRepository.existsByIdHorario(idHorario)) {
            throw new ConflictException("No se puede eliminar un horario que tiene asistencias asociadas", idHorario);
        }
        if (ajusteJornadaRepository.existsByHorarioId(idHorario)) {
            throw new ConflictException("No se puede eliminar un horario que tiene ajustes de jornada asociados", idHorario);
        }

        // Las excepciones son dependencias propias del horario y se eliminan junto con él
        // mediante cascade + orphanRemoval. No deben impedir borrar una versión histórica.
        horarioRepository.delete(horario);
        attendanceRealtimeNotifier.publishAfterCommit(
                "HORARIO_AFECTADO",
                "HORARIO",
                horario.getIdEmpleado(),
                horario.getFechaInicio(),
                null
        );
    }

    private void reprogramarFechaInicioSiCorresponde(
            Horario horario,
            LocalDate nuevaFechaInicio,
            boolean correccionRetroactiva
    ) {
        if (nuevaFechaInicio == null || nuevaFechaInicio.isEqual(horario.getFechaInicio())) {
            return;
        }

        if (horario.getFechaFin() != null && nuevaFechaInicio.isAfter(horario.getFechaFin())) {
            throw new BadRequestException("fechaInicio no puede ser posterior a fechaFin", nuevaFechaInicio);
        }

        if (!correccionRetroactiva && asistenciaRepository.existsByIdEmpleadoAndFechaGreaterThanEqual(
                horario.getIdEmpleado(), nuevaFechaInicio)) {
            throw new ConflictException(
                    "No se puede mover el inicio del horario porque ya existe asistencia registrada en esa fecha o posteriores",
                    nuevaFechaInicio
            );
        }

        List<Horario> solapados = horarioRepository.findSolapamientos(
                horario.getIdEmpleado(),
                nuevaFechaInicio,
                horario.getFechaFin(),
                horario.getId()
        );

        for (Horario solapado : solapados) {
            if (solapado.getFechaInicio().isEqual(nuevaFechaInicio)) {
                throw new ConflictException(
                        "Ya existe otro horario que empieza en la fecha indicada",
                        nuevaFechaInicio
                );
            }

            if (!solapado.getFechaInicio().isBefore(nuevaFechaInicio)) {
                throw new ConflictException(
                        "El horario provocaria solapamiento con un horario futuro",
                        solapado.getId()
                );
            }

            solapado.setFechaFin(nuevaFechaInicio.minusDays(1));
            horarioRepository.save(solapado);
        }

        if (nuevaFechaInicio.isAfter(horario.getFechaInicio())) {
            cubrirDiasLiberadosAlAtrasarInicio(horario, nuevaFechaInicio);
        }

        horario.setFechaInicio(nuevaFechaInicio);
        horarioRepository.flush();
    }

    /**
     * Mover el inicio de un horario hacia adelante libera los dias [inicioAnterior, nuevoInicio-1].
     * Si el horario previo terminaba justo antes, se extiende para cubrirlos (sin huecos). Si no hay
     * horario previo contiguo y esos dias tienen asistencia, se rechaza: quedarian sin horario.
     */
    private void cubrirDiasLiberadosAlAtrasarInicio(Horario horario, LocalDate nuevaFechaInicio) {
        LocalDate diaAnterior = horario.getFechaInicio().minusDays(1);
        Horario previo = horarioRepository.findHorarioVigente(horario.getIdEmpleado(), diaAnterior)
                .filter(h -> !h.getId().equals(horario.getId()))
                .filter(h -> diaAnterior.equals(h.getFechaFin()))
                .orElse(null);
        if (previo != null) {
            previo.setFechaFin(nuevaFechaInicio.minusDays(1));
            horarioRepository.save(previo);
            return;
        }
        boolean hayAsistenciaLiberada = !asistenciaRepository.findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(
                horario.getIdEmpleado(), horario.getFechaInicio(), nuevaFechaInicio.minusDays(1)).isEmpty();
        if (hayAsistenciaLiberada) {
            throw new ConflictException(
                    "Mover el inicio dejaria dias con asistencia sin horario. Para un cambio desde una fecha usa un reemplazo de horario",
                    nuevaFechaInicio
            );
        }
    }

    private void reconciliarAsistenciasAfectadas(Long idEmpleado, LocalDate desde, LocalDate hasta) {
        marcacionService.sincronizarAsistenciasConJornadaEfectiva(idEmpleado, desde, hasta);
    }

    private LocalDate fechaFinParaReconciliacion(Horario horario) {
        LocalDate hoy = OperationalDateTime.today();
        return horario.getFechaFin() == null || horario.getFechaFin().isAfter(hoy)
                ? hoy
                : horario.getFechaFin();
    }

    private boolean validarCorreccionRetroactiva(
            Boolean solicitada,
            LocalDate fechaInicio,
            boolean mueveFechaInicio
    ) {
        boolean solicitadaRetroactiva = Boolean.TRUE.equals(solicitada);
        boolean fechaHastaHoy = fechaInicio != null && !fechaInicio.isAfter(OperationalDateTime.today());

        if (mueveFechaInicio && fechaHastaHoy && !currentUser.roles().contains("ADMINISTRADOR")) {
            throw new ForbiddenException("Solo ADMINISTRADOR puede aplicar correcciones retroactivas");
        }

        if (!solicitadaRetroactiva) {
            if (mueveFechaInicio && fechaHastaHoy) {
                throw new ForbiddenException("La correccion retroactiva requiere autorizacion de ADMINISTRADOR");
            }
            return false;
        }

        if (!currentUser.roles().contains("ADMINISTRADOR")) {
            throw new ForbiddenException("Solo ADMINISTRADOR puede aplicar correcciones retroactivas");
        }
        if (fechaInicio == null || fechaInicio.isAfter(OperationalDateTime.today())) {
            throw new BadRequestException("La correccion retroactiva solo puede aplicar hasta hoy", fechaInicio);
        }
        return true;
    }

    @Override
    @Transactional
    public HorarioResponse finalizarHorario(Long idHorario, FinalizarHorarioRequest request) {
        Horario horario = getHorarioById(idHorario);
        if (request.getFechaFin().isBefore(horario.getFechaInicio())) {
            throw new BadRequestException("fechaFin no puede ser anterior a fechaInicio");
        }
        // Extender el fin no puede pisar al horario siguiente.
        validarSolapamiento(horario.getIdEmpleado(), horario.getFechaInicio(), request.getFechaFin(), horario.getId());

        LocalDate finAnterior = horario.getFechaFin();
        horario.setFechaFin(request.getFechaFin());
        Horario savedHorario = horarioRepository.save(horario);
        horarioRepository.flush();

        // Los dias entre el fin anterior y el nuevo cambian de horario (o quedan sin el): reconciliar sus
        // asistencias y recalcular el snapshot de los meses cerrados afectados. Sin esto, extender un
        // horario para cubrir un hueco deja la asistencia y el resumen mensual calculados con el hueco.
        LocalDate hoy = OperationalDateTime.today();
        LocalDate nuevoFin = request.getFechaFin();
        LocalDate desde = (finAnterior == null ? nuevoFin : minDate(finAnterior, nuevoFin)).plusDays(1);
        LocalDate hasta = finAnterior == null ? hoy : minDate(hoy, finAnterior.isAfter(nuevoFin) ? finAnterior : nuevoFin);
        if (!desde.isAfter(hasta)) {
            reconciliarAsistenciasAfectadas(savedHorario.getIdEmpleado(), desde, hasta);
        }
        attendanceRealtimeNotifier.publishAfterCommit(
                "HORARIO_AFECTADO",
                "HORARIO",
                savedHorario.getIdEmpleado(),
                request.getFechaFin(),
                null
        );
        return mapper.toResponse(savedHorario);
    }

    @Override
    @Transactional
    public ExcepcionHorarioResponse registrarExcepcion(Long idHorario, RegistrarExcepcionHorarioRequest request) {
        Horario horario = getHorarioById(idHorario);
        validarCambioCompleto(request);
        validarCambioCompletoNoPisaDiaLiberado(horario, request);
        validarFechaDentroDeVigencia(horario, request.getFecha());
        validarCruceExcepcion(horario, request);
        excepcionHorarioRepository.findByHorarioIdAndFecha(idHorario, request.getFecha())
                .ifPresent(value -> {
                    throw new ConflictException("Ya existe una excepcion para esta fecha", request.getFecha());
                });

        ExcepcionHorario excepcion = mapper.toExcepcion(request);
        excepcion.setHorario(horario);
        ExcepcionHorario savedExcepcion = excepcionHorarioRepository.save(excepcion);
        marcacionService.sincronizarAsistenciaConJornadaEfectiva(
                horario.getIdEmpleado(), savedExcepcion.getFecha());
        attendanceRealtimeNotifier.publishAfterCommit(
                "EXCEPCION_HORARIO_AFECTADA",
                "EXCEPCION",
                horario.getIdEmpleado(),
                savedExcepcion.getFecha(),
                null
        );
        return mapper.toResponse(savedExcepcion);
    }

    @Override
    @Transactional
    public ExcepcionHorarioResponse actualizarExcepcion(Long idHorario, Long idExcepcion, RegistrarExcepcionHorarioRequest request) {
        Horario horario = getHorarioById(idHorario);
        validarCambioCompleto(request);
        validarCambioCompletoNoPisaDiaLiberado(horario, request);
        validarFechaDentroDeVigencia(horario, request.getFecha());
        validarCruceExcepcion(horario, request);
        ExcepcionHorario excepcion = getExcepcionById(idHorario, idExcepcion);

        excepcionHorarioRepository.findByHorarioIdAndFecha(idHorario, request.getFecha())
                .filter(value -> !value.getId().equals(idExcepcion))
                .ifPresent(value -> {
                    throw new ConflictException("Ya existe una excepcion para esta fecha", request.getFecha());
                });

        LocalDate fechaAnterior = excepcion.getFecha();
        mapper.updateExcepcion(request, excepcion);
        ExcepcionHorario savedExcepcion = excepcionHorarioRepository.save(excepcion);
        marcacionService.sincronizarAsistenciaConJornadaEfectiva(
                horario.getIdEmpleado(), fechaAnterior);
        if (!fechaAnterior.equals(savedExcepcion.getFecha())) {
            marcacionService.sincronizarAsistenciaConJornadaEfectiva(
                    horario.getIdEmpleado(), savedExcepcion.getFecha());
        }
        attendanceRealtimeNotifier.publishAfterCommit(
                "EXCEPCION_HORARIO_AFECTADA",
                "EXCEPCION",
                horario.getIdEmpleado(),
                savedExcepcion.getFecha(),
                null
        );
        return mapper.toResponse(savedExcepcion);
    }

    /**
     * Un CAMBIO_COMPLETO reemplaza la jornada base del día. No puede usarse sobre un día LIBERADO (descanso
     * del horario, o feriado/vacaciones/descanso médico/permiso de calendario): eso lo convertiría en
     * laborable y le quitaría el estado liberado (objetivo y pago). Para registrar trabajo en un día liberado
     * se usa una jornada extraordinaria (tramo extra), que conserva el liberado y lo paga como horas extra.
     */
    private void validarCambioCompletoNoPisaDiaLiberado(Horario horario, RegistrarExcepcionHorarioRequest request) {
        if (request.getTipo() != TipoExcepcionHorario.CAMBIO_COMPLETO) {
            return;
        }
        if (jornadaResolver.esDiaLiberadoBase(horario, request.getFecha())) {
            throw new BadRequestException(
                    "Este día es un descanso o día liberado. Para registrar trabajo usa 'Habilitar jornada en día libre' (jornada extraordinaria), que conserva el día liberado y lo paga como horas extra");
        }
    }

    /** Una excepcion con horas (cambio completo, ampliacion, compensacion) no puede cruzarse con otro empleo. */
    private void validarCruceExcepcion(Horario horario, RegistrarExcepcionHorarioRequest request) {
        if (request.getTipo() == TipoExcepcionHorario.DIA_LIBRE || Boolean.FALSE.equals(request.getLaborable())) {
            return;
        }
        cruceEmpleosValidator.validarJornadaPuntual(
                horario.getIdEmpleado(), request.getFecha(), request.getHoraEntrada(), request.getHoraSalida());
    }

    private void validarCambioCompleto(RegistrarExcepcionHorarioRequest request) {
        if (request.getTipo() != TipoExcepcionHorario.CAMBIO_COMPLETO) {
            return;
        }
        if (request.getMotivo() == null || request.getMotivo().trim().isEmpty()) {
            throw new BadRequestException("Indica el motivo del cambio de horario");
        }
        if (request.getHoraEntrada() == null || request.getHoraSalida() == null) {
            throw new BadRequestException("Para cambiar la jornada debes indicar la hora de entrada y de salida");
        }
        if (Boolean.FALSE.equals(request.getLaborable())) {
            throw new BadRequestException("Un cambio completo debe marcar el día como laborable");
        }
        if (!request.getHoraSalida().isAfter(request.getHoraEntrada())) {
            throw new BadRequestException("La hora de salida debe ser posterior a la hora de entrada");
        }
        boolean almuerzoIncompleto = (request.getInicioAlmuerzo() == null) != (request.getFinAlmuerzo() == null);
        if (almuerzoIncompleto) {
            throw new BadRequestException("Indica el inicio y el fin del almuerzo, o deja ambos vacíos");
        }
        if (request.getInicioAlmuerzo() != null) {
            if (!request.getFinAlmuerzo().isAfter(request.getInicioAlmuerzo())) {
                throw new BadRequestException("La hora de fin del almuerzo debe ser posterior a su inicio");
            }
            if (request.getInicioAlmuerzo().isBefore(request.getHoraEntrada())
                    || request.getFinAlmuerzo().isAfter(request.getHoraSalida())) {
                throw new BadRequestException("El almuerzo debe estar dentro del horario de trabajo");
            }
        }
    }

    @Override
    @Transactional
    public void eliminarExcepcion(Long idHorario, Long idExcepcion) {
        ExcepcionHorario excepcion = getExcepcionById(idHorario, idExcepcion);
        Long idEmpleado = excepcion.getHorario().getIdEmpleado();
        LocalDate fecha = excepcion.getFecha();
        excepcionHorarioRepository.delete(excepcion);
        marcacionService.sincronizarAsistenciaConJornadaEfectiva(idEmpleado, fecha);
        attendanceRealtimeNotifier.publishAfterCommit(
                "EXCEPCION_HORARIO_AFECTADA",
                "EXCEPCION",
                idEmpleado,
                fecha,
                null
        );
    }

    @Override
    @Transactional(readOnly = true)
    public HorarioMesResponse getHorarioMes(Integer anio, Integer mes) {
        Long idEmpleado = currentUser.empleadoID();
        YearMonth periodo = resolvePeriodoMensual(anio, mes);
        LocalDate desde = periodo.atDay(1);
        LocalDate hasta = periodo.atEndOfMonth();

        List<HorarioMesVigenciaResponse> vigencias = horarioRepository.findHorariosEnRango(idEmpleado, desde, hasta)
                .stream()
                .map(horario -> HorarioMesVigenciaResponse.builder()
                        .idHorario(horario.getId())
                        .modalidad(horario.getModalidadContrato())
                        .horasObjetivoSemanal(horario.getHorasObjetivoSemanal())
                        .horasObjetivoMensual(horario.getHorasObjetivoMensual())
                        .minutosAlmuerzo(horario.getMinutosAlmuerzo())
                        .minutosServicios(horario.getMinutosServicios())
                        .fechaInicio(horario.getFechaInicio())
                        .fechaFin(horario.getFechaFin())
                        .desdeAplicacion(maxDate(desde, horario.getFechaInicio()))
                        .hastaAplicacion(minDate(hasta, horario.getFechaFin()))
                        .compensable(horario.getCompensable())
                        .detallesBase(horario.getDetalles().stream().map(mapper::toResponse).toList())
                        .modificaciones(horario.getExcepciones().stream()
                                .filter(excepcion -> !excepcion.getFecha().isBefore(desde) && !excepcion.getFecha().isAfter(hasta))
                                .map(mapper::toResponse)
                                .toList())
                        .build())
                .toList();

        return HorarioMesResponse.builder()
                .idEmpleado(idEmpleado)
                .anio(periodo.getYear())
                .mes(periodo.getMonthValue())
                .vigencias(vigencias)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public HorarioResponse getHorarioVigente(Long idEmpleado, LocalDate fecha) {
        LocalDate consulta = OperationalDateTime.resolveDate(fecha);
        return mapper.toResponse(horarioRepository.findHorarioVigente(idEmpleado, consulta)
                .orElseThrow(() -> new NotFoundException("Horario vigente no encontrado", idEmpleado)));
    }

    @Override
    @Transactional
    public HorarioResponse cerrarHorarioEmpleado(Long idEmpleado, CerrarHorarioEmpleadoRequest request) {
        LocalDate fechaFin = request != null && request.getFechaFin() != null
                ? request.getFechaFin()
                : OperationalDateTime.today();
        Horario horario = horarioRepository.findHorarioVigente(idEmpleado, fechaFin)
                .orElseGet(() -> horarioRepository.findByIdEmpleado(
                                idEmpleado,
                                org.springframework.data.domain.PageRequest.of(
                                        0, 1, org.springframework.data.domain.Sort.by("fechaInicio").descending()))
                        .stream().findFirst().orElse(null));
        if (horario == null) {
            return null;
        }
        if (horario.getFechaFin() != null && !horario.getFechaFin().isAfter(fechaFin)) {
            return mapper.toResponse(horario);
        }
        if (fechaFin.isBefore(horario.getFechaInicio())) {
            throw new BadRequestException("La fecha de cierre no puede ser anterior al inicio del horario");
        }
        horario.setFechaFin(fechaFin);
        return mapper.toResponse(horarioRepository.save(horario));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<HorarioResponse> listarHistorico(Long idEmpleado, PageRequest pageRequest) {
        Pageable pageable = paginationService.buildPageable(pageRequest, Set.of("fechaInicio", "fechaFin", "createdAt"));
        return PageResponse.from(horarioRepository.findByIdEmpleado(idEmpleado, pageable).map(mapper::toResponse));
    }

    /**
     * Actualiza la politica contractual de los tramos de horario que coinciden con un contrato.
     * Si el contrato empieza dentro de una vigencia existente, conserva el tramo anterior y lo
     * separa en la fecha efectiva; no cambia los bloques de trabajo definidos por RRHH.
     */
    @Override
    @Transactional
    public void sincronizarContrato(Long idEmpleado, SincronizarContratoHorarioRequest request) {
        if (request.getFechaFin() != null && request.getFechaFin().isBefore(request.getFechaInicio())) {
            throw new BadRequestException("La fechaFin no puede ser anterior a fechaInicio");
        }

        if (request.getIdPersona() != null) {
            EmpleadoPersona mapa = empleadoPersonaRepository.findById(idEmpleado)
                    .orElseGet(() -> EmpleadoPersona.builder().idEmpleado(idEmpleado).build());
            mapa.setIdPersona(request.getIdPersona());
            empleadoPersonaRepository.save(mapa);
        }

        PoliticaModalidad nuevaPolitica = politicaModalidadService.getPolitica(request.getModalidad());
        List<Horario> horarios = horarioRepository.findHorariosDesde(idEmpleado, request.getFechaInicio());
        Set<LocalDate> iniciosExistentes = horarios.stream()
                .map(Horario::getFechaInicio)
                .collect(java.util.stream.Collectors.toSet());

        for (Horario horario : horarios) {
            if (request.getFechaFin() != null && horario.getFechaInicio().isAfter(request.getFechaFin())) {
                break;
            }

            LocalDate fechaFinHorario = horario.getFechaFin();
            LocalDate fechaFinTramoNuevo = minNullable(fechaFinHorario, request.getFechaFin());
            boolean requiereTramoPosterior = request.getFechaFin() != null
                    && (fechaFinHorario == null || fechaFinHorario.isAfter(request.getFechaFin()));

            if (horario.getFechaInicio().isBefore(request.getFechaInicio())) {
                Horario tramoNuevo = copiarHorario(
                        horario,
                        request.getFechaInicio(),
                        fechaFinTramoNuevo,
                        request.getIdContrato()
                );
                politicaModalidadService.aplicarPolitica(tramoNuevo, nuevaPolitica);

                Horario tramoPosterior = requiereTramoPosterior
                        && !iniciosExistentes.contains(request.getFechaFin().plusDays(1))
                        ? copiarHorario(horario, request.getFechaFin().plusDays(1), fechaFinHorario, horario.getIdContrato())
                        : null;

                horario.setFechaFin(request.getFechaInicio().minusDays(1));
                horarioRepository.save(horario);
                horarioRepository.save(tramoNuevo);
                if (tramoPosterior != null) {
                    horarioRepository.save(tramoPosterior);
                    iniciosExistentes.add(tramoPosterior.getFechaInicio());
                }
                iniciosExistentes.add(tramoNuevo.getFechaInicio());
                continue;
            }

            Horario tramoPosterior = requiereTramoPosterior
                    && !iniciosExistentes.contains(request.getFechaFin().plusDays(1))
                    ? copiarHorario(horario, request.getFechaFin().plusDays(1), fechaFinHorario, horario.getIdContrato())
                    : null;

            if (requiereTramoPosterior) {
                horario.setFechaFin(request.getFechaFin());
            }
            horario.setIdContrato(request.getIdContrato());
            politicaModalidadService.aplicarPolitica(horario, nuevaPolitica);
            horarioRepository.save(horario);
            if (tramoPosterior != null) {
                horarioRepository.save(tramoPosterior);
                iniciosExistentes.add(tramoPosterior.getFechaInicio());
            }
        }

        horarioRepository.flush();
        LocalDate hoy = OperationalDateTime.today();
        LocalDate hastaReconciliacion = request.getFechaFin() == null
                ? hoy
                : minDate(request.getFechaFin(), hoy);
        if (!request.getFechaInicio().isAfter(hastaReconciliacion)) {
            reconciliarAsistenciasAfectadas(idEmpleado, request.getFechaInicio(), hastaReconciliacion);
        }
        attendanceRealtimeNotifier.publishAfterCommit(
                "HORARIO_AFECTADO",
                "CONTRATO",
                idEmpleado,
                request.getFechaInicio(),
                null
        );
    }

    private Horario copiarHorario(Horario origen, LocalDate fechaInicio, LocalDate fechaFin, Long idContrato) {
        Horario copia = Horario.builder()
                .idEmpleado(origen.getIdEmpleado())
                .idContrato(idContrato)
                .modalidadContrato(origen.getModalidadContrato())
                .politicaModalidad(origen.getPoliticaModalidad())
                .horasObjetivoSemanal(origen.getHorasObjetivoSemanal())
                .horasObjetivoMensual(origen.getHorasObjetivoMensual())
                .minutosAlmuerzo(origen.getMinutosAlmuerzo())
                .minutosServicios(origen.getMinutosServicios())
                .fechaInicio(fechaInicio)
                .fechaFin(fechaFin)
                .compensable(origen.getCompensable())
                .build();

        origen.getDetalles().forEach(detalle -> copia.getDetalles().add(HorarioDetalle.builder()
                .horario(copia)
                .dia(detalle.getDia())
                .horaEntrada(detalle.getHoraEntrada())
                .horaSalida(detalle.getHoraSalida())
                .inicioAlmuerzo(detalle.getInicioAlmuerzo())
                .finAlmuerzo(detalle.getFinAlmuerzo())
                .laborable(detalle.getLaborable())
                .descansoPrincipal(detalle.getDescansoPrincipal())
                .build()));

        origen.getExcepciones().stream()
                .filter(excepcion -> !excepcion.getFecha().isBefore(fechaInicio))
                .filter(excepcion -> fechaFin == null || !excepcion.getFecha().isAfter(fechaFin))
                .forEach(excepcion -> copia.getExcepciones().add(ExcepcionHorario.builder()
                        .horario(copia)
                        .fecha(excepcion.getFecha())
                        .tipo(excepcion.getTipo())
                        .horaEntrada(excepcion.getHoraEntrada())
                        .horaSalida(excepcion.getHoraSalida())
                        .inicioAlmuerzo(excepcion.getInicioAlmuerzo())
                        .finAlmuerzo(excepcion.getFinAlmuerzo())
                        .laborable(excepcion.getLaborable())
                        .motivo(excepcion.getMotivo())
                        .creadoPor(excepcion.getCreadoPor())
                        .build()));
        return copia;
    }

    @Transactional(readOnly = true)
    public Horario getHorarioById(Long idHorario) {
        return horarioRepository.findById(idHorario)
                .orElseThrow(() -> new NotFoundException(Horario.class, idHorario));
    }

    private void validarSolapamiento(Long idEmpleado, LocalDate fechaInicio, LocalDate fechaFin, Long excludeId) {
        if (horarioRepository.existsSolapamiento(idEmpleado, fechaInicio, fechaFin, excludeId)) {
            throw new ConflictException("Existe un horario solapado para el empleado", idEmpleado);
        }
    }

    private void validarFechaDentroDeVigencia(Horario horario, LocalDate fecha) {
        if (fecha.isBefore(horario.getFechaInicio()) || (horario.getFechaFin() != null && fecha.isAfter(horario.getFechaFin()))) {
            throw new BadRequestException("La fecha de la excepcion no esta dentro de la vigencia del horario", fecha);
        }
    }

    private void validarDiasDuplicados(List<?> dias) {
        if (new HashSet<>(dias).size() != dias.size()) {
            throw new BadRequestException("No se puede repetir el dia en los detalles del horario");
        }
    }

    /**
     * Normaliza y valida el descanso principal del horario base. El descanso principal es el único
     * descanso que libera un día del objetivo mensual; los secundarios no liberan (las horas se
     * siguen debiendo). Reglas:
     * - Un día laborable no puede ser descanso principal.
     * - El horario debe tener al menos un día de descanso.
     * - Con un único descanso, se marca principal automáticamente.
     * - Con varios descansos, debe venir exactamente uno marcado como principal.
     * Muta la lista recibida (normaliza nulos y autoasigna el principal único) antes del mapeo.
     */
    private void validarDescansoPrincipal(List<BloqueHorarioRequest> detalles) {
        detalles.stream()
                .filter(detalle -> detalle.getDescansoPrincipal() == null)
                .forEach(detalle -> detalle.setDescansoPrincipal(Boolean.FALSE));

        boolean laborablePrincipal = detalles.stream()
                .anyMatch(detalle -> Boolean.TRUE.equals(detalle.getLaborable())
                        && Boolean.TRUE.equals(detalle.getDescansoPrincipal()));
        if (laborablePrincipal) {
            throw new BadRequestException("Un día laborable no puede marcarse como descanso principal");
        }

        List<BloqueHorarioRequest> descansos = detalles.stream()
                .filter(detalle -> Boolean.FALSE.equals(detalle.getLaborable()))
                .toList();

        if (descansos.isEmpty()) {
            throw new BadRequestException("El horario debe tener al menos un día de descanso");
        }

        if (descansos.size() == 1) {
            descansos.get(0).setDescansoPrincipal(Boolean.TRUE);
            return;
        }

        long principales = descansos.stream()
                .filter(detalle -> Boolean.TRUE.equals(detalle.getDescansoPrincipal()))
                .count();
        if (principales != 1) {
            throw new BadRequestException(
                    "Con varios descansos debes indicar exactamente un descanso principal");
        }
    }

    /**
     * Almuerzo POR DÍA, desacoplado de la modalidad: cada día decide si lleva un período de almuerzo o no.
     * No se fuerza nada por modalidad; solo se rechaza el par a medias (un día con inicio pero sin fin, o
     * viceversa), que sería un dato inconsistente.
     */
    private void normalizarAlmuerzoPorModalidad(ModalidadContrato modalidad, List<BloqueHorarioRequest> detalles) {
        List<String> inconsistentes = detalles.stream()
                .filter(detalle -> (detalle.getInicioAlmuerzo() == null) != (detalle.getFinAlmuerzo() == null))
                .map(detalle -> detalle.getDia().name())
                .toList();

        if (!inconsistentes.isEmpty()) {
            throw new BadRequestException(
                    "Cada día debe tener inicio y fin de almuerzo, o ninguno de los dos",
                    modalidad,
                    inconsistentes
            );
        }
    }

    private ExcepcionHorario getExcepcionById(Long idHorario, Long idExcepcion) {
        return excepcionHorarioRepository.findById(idExcepcion)
                .filter(value -> value.getHorario().getId().equals(idHorario))
                .orElseThrow(() -> new NotFoundException(ExcepcionHorario.class, idExcepcion));
    }

    private YearMonth resolvePeriodoMensual(Integer anio, Integer mes) {
        if (anio == null && mes == null) {
            return OperationalDateTime.currentMonth();
        }
        if (anio == null || mes == null) {
            throw new BadRequestException("anio y mes deben enviarse juntos");
        }
        return YearMonth.of(anio, mes);
    }

    private LocalDate maxDate(LocalDate left, LocalDate right) {
        return left.isAfter(right) ? left : right;
    }

    private LocalDate minDate(LocalDate left, LocalDate right) {
        if (right == null) {
            return left;
        }
        return left.isBefore(right) ? left : right;
    }

    private LocalDate minNullable(LocalDate left, LocalDate right) {
        if (left == null) {
            return right;
        }
        return minDate(left, right);
    }
}
