package pe.albrugroup.rrhh_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import pe.albrugroup.rrhh_service.entity.Empleado;
import pe.albrugroup.rrhh_service.entity.EmpresaContratista;
import pe.albrugroup.rrhh_service.entity.Persona;
import pe.albrugroup.rrhh_service.entity.enums.Banco;
import pe.albrugroup.rrhh_service.entity.enums.CategoriaPersonal;
import pe.albrugroup.rrhh_service.entity.enums.Distrito;
import pe.albrugroup.rrhh_service.entity.enums.EstadoOperativo;
import pe.albrugroup.rrhh_service.entity.enums.Origen;
import pe.albrugroup.rrhh_service.entity.enums.PuestoTrabajo;
import pe.albrugroup.rrhh_service.entity.request.PageRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.CerrarContratoRequest;
import pe.albrugroup.rrhh_service.entity.request.empleado.*;
import pe.albrugroup.rrhh_service.entity.Contrato;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoReporteAsistenciaResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoAntiguedadResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoSueldoResponse;
import pe.albrugroup.rrhh_service.entity.response.ReporteEmpleadoResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoIdentidadResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoRolResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleoResumenResponse;
import pe.albrugroup.rrhh_service.entity.response.PersonaResponse;
import pe.albrugroup.rrhh_service.exception.BadRequestException;
import pe.albrugroup.rrhh_service.entity.response.PageResponse;
import pe.albrugroup.rrhh_service.integration.auth.dto.UsuarioResponse;
import pe.albrugroup.rrhh_service.exception.ConflictException;
import pe.albrugroup.rrhh_service.exception.EmpleadoInactivoException;
import pe.albrugroup.rrhh_service.exception.NotFoundException;
import pe.albrugroup.rrhh_service.exception.UnprocessableEntityException;
import pe.albrugroup.rrhh_service.integration.auth.AuthServiceClient;
import pe.albrugroup.rrhh_service.integration.auth.dto.RegistrarUsuarioRequest;
import pe.albrugroup.rrhh_service.integration.schedule.ScheduleServiceClient;
import pe.albrugroup.rrhh_service.repository.ContratoRepository;
import pe.albrugroup.rrhh_service.repository.EmpresaContratistaRepository;
import pe.albrugroup.rrhh_service.repository.PersonaRepository;
import pe.albrugroup.rrhh_service.service.mapper.PersonaMapper;
import pe.albrugroup.rrhh_service.security.EmpresaContratistaContext;
import pe.albrugroup.rrhh_service.service.mapper.EmpleadoRolMapper;
import pe.albrugroup.rrhh_service.service.mapper.EmpleadoMapper;
import pe.albrugroup.rrhh_service.repository.EmpleadoRepository;
import pe.albrugroup.rrhh_service.repository.projection.EmpleadoRolProjection;
import pe.albrugroup.rrhh_service.usecase.IEmpleado;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Arrays;
import java.util.Locale;
import java.util.Comparator;
import java.util.HashMap;

@Service @Transactional
@RequiredArgsConstructor
public class EmpleadoService implements IEmpleado {

    private static final Set<String> ROLES_NO_REPORTABLES = Set.of("OJT", "FREELANCE", "MONITOR");

    private final EmpleadoRepository repository;
    private final ContratoRepository contratoRepository;
    private final EmpresaContratistaRepository empresaContratistaRepository;
    private final EmpleadoMapper mapper;
    private final EmpleadoRolMapper empleadoRolMapper;
    private final EventoService eventoService;
    private final PaginationService paginationService;
    private final AuthServiceClient authServiceClient;
    private final ScheduleServiceClient scheduleServiceClient;
    private final EmpresaContratistaContext empresaContratistaContext;
    private final PersonaRepository personaRepository;
    private final PersonaMapper personaMapper;

    /** Reutiliza la lista oficial de perfiles de prueba ya usada por planilla. */
    @Value("${billing.planilla.empleados-excluidos:}")
    private String empleadosExcluidosReportes;

    private static final Set<String> EMPLEADO_SORT_FIELDS = Set.of(
            "id",
            "createdAt",
            "updatedAt",
            "nombres",
            "apellidos",
            "numeroDocumento",
            "celularPersonal",
            "correoPersonal",
            "estadoOperativo"
    );

    /** Campos de orden publicos que viven en Persona. */
    private static final Map<String, String> EMPLEADO_SORT_ALIASES = Map.of(
            "nombres", "persona.nombres",
            "apellidos", "persona.apellidos",
            "numeroDocumento", "persona.numeroDocumento",
            "celularPersonal", "persona.celularPersonal",
            "correoPersonal", "persona.correoPersonal"
    );

    @Override
    public EmpleadoResponse darDeBajaEmpleado(Long idEmpleado, CerrarContratoRequest request, String authHeader) {
        Empleado empleado = repository.findById(idEmpleado)
                .orElseThrow(() -> new NotFoundException(Empleado.class, idEmpleado));
        if (empleado.getEstadoOperativo() == EstadoOperativo.INACTIVO) {
            throw new EmpleadoInactivoException(idEmpleado);
        }
        cerrarEmpleo(empleado, request.getFechaFin(), authHeader);
        return mapper.toResponse(empleado);
    }

    /** Cierra el contrato vigente de ESTE empleo, lo inactiva y notifica a auth/schedule post-commit. */
    private void cerrarEmpleo(Empleado empleado, LocalDate fechaFin, String authHeader) {
        Long idEmpleado = empleado.getId();
        ContratoFechaValidator.validarFechaCierre(null, fechaFin);
        contratoRepository.findContratoVigenteByEmpleadoId(idEmpleado, LocalDate.now())
                .ifPresent(contrato -> {
                    ContratoFechaValidator.validarFechaCierre(contrato.getFechaInicio(), fechaFin);
                    contrato.setFechaFin(fechaFin);
                });
        empleado.setEstadoOperativo(EstadoOperativo.INACTIVO);
        programarBajaPostCommit(authHeader, idEmpleado, fechaFin);
    }

    /**
     * La lista negra es de la PERSONA: bloquea nuevas contrataciones en cualquier empresa
     * y da de baja (hoy) todos sus empleos activos.
     */
    @Override
    public EmpleadoResponse listaNegraEmpleado(Long idEmpleado, Long responsableId, String authHeader) {
        Empleado empleado = repository.findById(idEmpleado)
                .orElseThrow(() -> new NotFoundException(Empleado.class, idEmpleado));
        Persona persona = empleado.getPersona();
        if (Boolean.TRUE.equals(persona.getListaNegra())) {
            throw new UnprocessableEntityException("Se encuentra en la Lista Negra", idEmpleado);
        }
        persona.setListaNegra(true);
        eventoService.registrarEventoListaNegra(empleado, responsableId);

        LocalDate hoy = LocalDate.now();
        for (Empleado empleo : repository.findByPersonaIdOrderByIdAsc(persona.getId())) {
            if (empleo.getEstadoOperativo() == EstadoOperativo.ACTIVO) {
                cerrarEmpleo(empleo, hoy, authHeader);
            }
        }
        return toResponseConEmpleos(empleado);
    }

    @Override @Transactional(readOnly = true)
    public PageResponse<EmpleadoResponse> getEmpleados(String q, String dni, String celular, Distrito distrito, Banco banco,
                                                       Long idEmpresaContratista, Origen origen, EstadoOperativo estado,
                                                       PageRequest pageRequest)
    {
        Long empresaEfectiva = resolverEmpresaEfectiva(idEmpresaContratista);
        EstadoOperativo estadoOperativo = estado != null ? estado : EstadoOperativo.ACTIVO;
        var empleados = repository
                .getEmpleados(q, dni, celular, distrito, banco, empresaEfectiva, origen, estadoOperativo,
                        paginationService.toPageable(pageRequest, EMPLEADO_SORT_FIELDS, EMPLEADO_SORT_ALIASES))
                .map(mapper::toResponse);
        return PageResponse.from(empleados);
    }
    @Override @Transactional(readOnly = true)
    public EmpleadoResponse getEmpleadoDocumento(String documento) {
        // Compatibilidad: una persona puede tener varios empleos. Se devuelve el activo
        // (o el mas reciente). Reemplazado por GET /personas/por-documento (Fase 3 de reworks/62).
        Persona persona = personaRepository.findByNumeroDocumento(normalizarTexto(documento))
                .orElseThrow(() -> new NotFoundException(Empleado.class, documento));
        List<Empleado> empleos = repository.findByPersonaIdOrderByIdAsc(persona.getId());
        Empleado empleado = empleos.stream()
                .filter(e -> e.getEstadoOperativo() == EstadoOperativo.ACTIVO)
                .findFirst()
                .orElseGet(() -> empleos.isEmpty() ? null : empleos.getLast());
        if (empleado == null) {
            throw new NotFoundException(Empleado.class, documento);
        }
        return toResponseConEmpleos(empleado);
    }

    @Override @Transactional(readOnly = true)
    public PersonaResponse getPersonaPorDocumento(String documento) {
        Persona persona = personaRepository.findByNumeroDocumento(normalizarTexto(documento))
                .orElseThrow(() -> new NotFoundException(Persona.class, documento));
        PersonaResponse response = personaMapper.toResponse(persona);
        response.setEmpleos(repository.findByPersonaIdOrderByIdAsc(persona.getId()).stream()
                .map(mapper::toResumen)
                .toList());
        return response;
    }

    @Override @Transactional(readOnly = true)
    public EmpleadoResponse getEmpleado(Long idEmpleado) {
        Empleado empleado = repository.findById(idEmpleado)
                .orElseThrow(() -> new NotFoundException(Empleado.class, idEmpleado));
        return toResponseConEmpleos(empleado);
    }

    private EmpleadoResponse toResponseConEmpleos(Empleado empleado) {
        EmpleadoResponse response = mapper.toResponse(empleado);
        if (empleado.getPersona() != null && empleado.getPersona().getId() != null) {
            List<EmpleoResumenResponse> otros = repository.findByPersonaIdOrderByIdAsc(empleado.getPersona().getId())
                    .stream()
                    .filter(e -> !e.getId().equals(empleado.getId()))
                    .map(mapper::toResumen)
                    .toList();
            response.setOtrosEmpleos(otros);
        }
        return response;
    }
    @Override @Transactional(readOnly = true)
    public PageResponse<EmpleadoResponse> getEmpleadoUniversal(String dato, PageRequest pageRequest) {
        var empleados = repository.busquedaUniversal(dato, paginationService.toPageable(pageRequest, EMPLEADO_SORT_FIELDS, EMPLEADO_SORT_ALIASES))
                .map(mapper::toResponse);
        return PageResponse.from(empleados);
    }

    @Override
    public void registrarEmpleados(List<RegistrarEmpleadoRequest> nuevosEmpleados, Long responsableId) {
        nuevosEmpleados.forEach(nuevoEmpleado -> registrarEmpleado(nuevoEmpleado, responsableId));
    }
    @Override
    /**
     * Registra un EMPLEO. Si el documento ya pertenece a una persona, se reutiliza
     * (sus datos personales se actualizan con los del alta) y se crea el empleo en la
     * empresa indicada. Una persona tiene a lo sumo un empleo por empresa.
     */
    public EmpleadoResponse registrarEmpleado(RegistrarEmpleadoRequest nuevoEmpleado, Long responsableId) {
        EmpresaContratista empresa = obtenerEmpresaContratistaRequerida(nuevoEmpleado.getIdEmpresaContratista());
        String numeroDocumento = normalizarTexto(nuevoEmpleado.getNumeroDocumento());
        if (numeroDocumento == null) {
            throw new BadRequestException("El numero de documento es obligatorio");
        }
        nuevoEmpleado.setNumeroDocumento(numeroDocumento);

        Persona persona = personaRepository.findByNumeroDocumento(numeroDocumento).orElse(null);
        if (persona != null) {
            if (Boolean.TRUE.equals(persona.getListaNegra())) {
                throw new UnprocessableEntityException("La persona se encuentra en la Lista Negra", persona.getId());
            }
            repository.findByPersonaIdAndEmpresaContratistaId(persona.getId(), empresa.getId())
                    .ifPresent(existente -> {
                        throw new ConflictException(
                                "La persona ya tiene un empleo en " + empresa.getNombre()
                                        + ". Registre un nuevo contrato en ese empleo.",
                                existente.getId()
                        );
                    });
            validarContactoPersonalUnico(nuevoEmpleado.getCelularPersonal(), nuevoEmpleado.getCorreoPersonal(), persona.getId());
            personaMapper.updateDesdeRegistro(nuevoEmpleado, persona);
        } else {
            validarContactoPersonalUnico(nuevoEmpleado.getCelularPersonal(), nuevoEmpleado.getCorreoPersonal(), null);
            persona = personaMapper.toEntity(nuevoEmpleado);
            persona.setListaNegra(false);
            persona = personaRepository.save(persona);
        }

        Empleado empleado = mapper.toEntity(nuevoEmpleado);
        empleado.setPersona(persona);
        empleado.setEmpresaContratista(empresa);
        empleado.setEstadoOperativo(EstadoOperativo.INACTIVO);
        Empleado empleadoRegistrado = repository.save(empleado);
        eventoService.registrarEventoRegistro(empleadoRegistrado, responsableId);
        return toResponseConEmpleos(empleadoRegistrado);
    }

    /** Celular y correo personal son unicos por PERSONA (idPersonaPropia se excluye). */
    private void validarContactoPersonalUnico(String celular, String correo, Long idPersonaPropia) {
        List<String> detalles = new ArrayList<>();
        String celularPersonal = normalizarTexto(celular);
        String correoPersonal = normalizarTexto(correo);
        Long excluir = idPersonaPropia == null ? -1L : idPersonaPropia;

        if (celularPersonal != null && personaRepository.existsByCelularPersonalAndIdNot(celularPersonal, excluir)) {
            detalles.add("El celular personal ingresado ya esta registrado.");
        }
        if (correoPersonal != null && personaRepository.existsByCorreoPersonalIgnoreCaseAndIdNot(correoPersonal, excluir)) {
            detalles.add("El correo personal ingresado ya esta registrado.");
        }
        if (!detalles.isEmpty()) {
            throw new ConflictException(
                    "No se pudo registrar el empleado porque hay datos repetidos",
                    null,
                    detalles
            );
        }
    }

    private void validarDocumentoUnico(String numeroDocumento, Long idPersonaPropia) {
        String documento = normalizarTexto(numeroDocumento);
        if (documento == null) {
            return;
        }
        personaRepository.findByNumeroDocumento(documento)
                .filter(otra -> !otra.getId().equals(idPersonaPropia))
                .ifPresent(otra -> {
                    throw new ConflictException(
                            "No se pudo actualizar porque hay datos repetidos",
                            null,
                            List.of("El numero de documento ingresado ya esta registrado.")
                    );
                });
    }

    private String normalizarTexto(String value) {
        if (value == null) {
            return null;
        }

        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    @Override
    public EmpleadoResponse actualizarDatosPersonales(Long idEmpleado,
                                                      DatosPersonalesRequest datosPersonales,
                                                      String authHeader) {
        Empleado empleado = repository.findById(idEmpleado)
                .orElseThrow(() -> new NotFoundException(Empleado.class, idEmpleado));
        Persona persona = empleado.getPersona();
        validarDocumentoUnico(datosPersonales.getNumeroDocumento(), persona.getId());
        personaMapper.updateDatosPersonales(datosPersonales, persona);
        // Los datos personales son de la persona: se sincronizan TODOS sus empleos con auth.
        repository.findByPersonaIdOrderByIdAsc(persona.getId())
                .forEach(empleo -> programarSyncDatosPersonalesPostCommit(empleo, authHeader));
        return toResponseConEmpleos(empleado);
    }

    private void programarSyncDatosPersonalesPostCommit(Empleado empleado, String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            return;
        }
        contratoRepository.findContratoVigenteByEmpleadoId(empleado.getId(), LocalDate.now())
                .ifPresent(contratoVigente -> {
                    String email = (empleado.getCorreoCorporativo() != null && !empleado.getCorreoCorporativo().isBlank())
                            ? empleado.getCorreoCorporativo()
                            : empleado.getCorreoPersonal();
                    RegistrarUsuarioRequest request = RegistrarUsuarioRequest.builder()
                            .empleadoId(empleado.getId())
                            .nombres(empleado.getNombres())
                            .apellidos(empleado.getApellidos())
                            .dni(empleado.getNumeroDocumento())
                            .email(email)
                            .dominioUsuario(empleado.getEmpresaContratista().getDominioUsuario())
                            .fechaIngresoEmpleado(contratoRepository
                                    .findPrimerInicioContratoByEmpleadoId(empleado.getId())
                                    .orElse(contratoVigente.getFechaInicio()))
                            .build();
                    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            authServiceClient.upsertUsuario(authHeader, request);
                        }
                    });
                });
    }
    @Override
    public EmpleadoResponse actualizarContactoUbicacion(Long idEmpleado,
                                                        DatosContactoUbicacionRequest datosContactoUbicacion) {
        Empleado empleado = repository.findById(idEmpleado)
                .orElseThrow(() -> new NotFoundException(Empleado.class, idEmpleado));
        Persona persona = empleado.getPersona();
        validarContactoPersonalUnico(datosContactoUbicacion.getCelularPersonal(),
                datosContactoUbicacion.getCorreoPersonal(), persona.getId());
        personaMapper.updateDatosContactoUbicacion(datosContactoUbicacion, persona);
        return toResponseConEmpleos(empleado);
    }
    @Override
    public EmpleadoResponse actualizarDatosFinancieros(Long idEmpleado,
                                                       DatosFinancierosRequest datosFinancieros) {
        Empleado empleado = repository.findById(idEmpleado)
                .orElseThrow(() -> new NotFoundException(Empleado.class, idEmpleado));
        mapper.updateDatosFinancieros(datosFinancieros, empleado);
        cambiarEmpresaSiCorresponde(empleado, datosFinancieros.getIdEmpresaContratista());
        return toResponseConEmpleos(empleado);
    }
    @Override
    public EmpleadoResponse actualizarContactoCorporativo(Long idEmpleado, DatosContactoCorporativoRequest datosCorporativos) {
        Empleado empleado = repository.findById(idEmpleado)
                .orElseThrow(() -> new NotFoundException(Empleado.class, idEmpleado));
        mapper.updateDatosContactoCorporativo(datosCorporativos, empleado);
        return mapper.toResponse(empleado);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoRolResponse> listarEmpleadosLight(List<CategoriaPersonal> categoriasPersonal,
                                                          List<PuestoTrabajo> puestosTrabajo,
                                                          List<Long> empleadoIds) {
        // Filtro por IDs (carga granular por categoria): si se pide un conjunto vacio,
        // devolvemos vacio en lugar de caer al listado completo.
        if (empleadoIds != null) {
            if (empleadoIds.isEmpty()) {
                return List.of();
            }
            return marcarReportabilidad(empleadoRolMapper.toResponseList(
                    contratoRepository.findEmpleadosActivosByIds(EstadoOperativo.ACTIVO, LocalDate.now(), empleadoIds)
            ));
        }

        List<EmpleadoRolProjection> raw;
        if (categoriasPersonal != null && !categoriasPersonal.isEmpty()) {
            raw = contratoRepository.findEmpleadosActivosByCategoriasPersonal(
                    EstadoOperativo.ACTIVO, LocalDate.now(), categoriasPersonal);
        } else if (puestosTrabajo != null && !puestosTrabajo.isEmpty()) {
            raw = contratoRepository.findEmpleadosActivosByPuestosTrabajo(
                    EstadoOperativo.ACTIVO, LocalDate.now(), puestosTrabajo);
        } else {
            raw = contratoRepository.findEmpleadosActivos(EstadoOperativo.ACTIVO, LocalDate.now());
        }
        return marcarReportabilidad(empleadoRolMapper.toResponseList(filtrarPorEmpresaScope(raw)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoIdentidadResponse> listarIdentidadEmpleados(List<Long> empleadoIds) {
        if (empleadoIds == null || empleadoIds.isEmpty()) {
            return List.of();
        }

        return repository.findAllById(empleadoIds).stream()
                .map(empleado -> EmpleadoIdentidadResponse.builder()
                        .idEmpleado(empleado.getId())
                        .nombres(empleado.getNombres())
                        .apellidos(empleado.getApellidos())
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoRolResponse> listarCapacitadores(String authHeader) {
        List<Long> ids = authServiceClient.listarEmpleadoIdsPorRol(authHeader, "CAPACITADOR");
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return empleadoRolMapper.toResponseList(
                contratoRepository.findEmpleadosActivosByIds(EstadoOperativo.ACTIVO, LocalDate.now(), ids)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoRolResponse> listarEmpleadosAsistencia(LocalDate desde, LocalDate hasta,
                                                                List<CategoriaPersonal> categoriasPersonal,
                                                                List<PuestoTrabajo> puestosTrabajo,
                                                                List<Long> empleadoIds) {
        if (empleadoIds != null) {
            if (empleadoIds.isEmpty()) {
                return List.of();
            }
            return marcarReportabilidad(empleadoRolMapper.toResponseList(
                    contratoRepository.findEmpleadosConContratoEnRangoByIds(desde, hasta, empleadoIds)
            ));
        }

        List<EmpleadoRolProjection> raw;
        if (categoriasPersonal != null && !categoriasPersonal.isEmpty()) {
            raw = contratoRepository.findEmpleadosConContratoEnRangoByCategoriasPersonal(
                    desde, hasta, categoriasPersonal);
        } else if (puestosTrabajo != null && !puestosTrabajo.isEmpty()) {
            raw = contratoRepository.findEmpleadosConContratoEnRangoByPuestosTrabajo(
                    desde, hasta, puestosTrabajo);
        } else {
            raw = contratoRepository.findEmpleadosConContratoEnRango(desde, hasta);
        }
        return marcarReportabilidad(empleadoRolMapper.toResponseList(filtrarPorEmpresaScope(raw)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoRolResponse> listarPersonalRecruitment() {
        List<PuestoTrabajo> puestosRecruitment = List.of(
                PuestoTrabajo.CAPACITADOR,
                PuestoTrabajo.RECLUTADOR,
                PuestoTrabajo.RRHH
        );

        return empleadoRolMapper.toResponseList(
                contratoRepository.findEmpleadosActivosByPuestosTrabajo(
                        EstadoOperativo.ACTIVO,
                        LocalDate.now(),
                        puestosRecruitment
                )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoReporteAsistenciaResponse> listarEmpleadosReporteAsistencia(int anio, int mes, String authHeader) {
        YearMonth periodo = YearMonth.of(anio, mes);
        LocalDate desde = periodo.atDay(1);
        LocalDate hasta = periodo.atEndOfMonth();

        Set<Long> empleadosNoReportables = idsEmpleadosExcluidosReportes();

        List<Contrato> contratos = contratoRepository.findContratosSolapadosConPeriodo(desde, hasta);

        Long empresaScope = empresaContratistaContext.isRestringido()
                ? empresaContratistaContext.getEmpresaContratistaId() : null;

        Map<Long, List<Contrato>> porEmpleado = new LinkedHashMap<>();
        for (Contrato c : contratos) {
            PuestoTrabajo puesto = c.getPuestoTrabajo();
            if (puesto != null && ROLES_NO_REPORTABLES.contains(puesto.name())) continue;
            Long idEmp = c.getEmpleado().getId();
            if (empleadosNoReportables.contains(idEmp)) continue;
            if (empresaScope != null) {
                var ec = c.getEmpleado().getEmpresaContratista();
                if (ec == null || !empresaScope.equals(ec.getId())) continue;
            }
            porEmpleado.computeIfAbsent(idEmp, k -> new ArrayList<>()).add(c);
        }

        List<EmpleadoReporteAsistenciaResponse> resultado = new ArrayList<>();

        for (var entry : porEmpleado.entrySet()) {
            Long idEmp = entry.getKey();
            List<Contrato> contratosEmp = entry.getValue();
            Contrato ultimoContrato = contratosEmp.get(contratosEmp.size() - 1);
            Empleado emp = ultimoContrato.getEmpleado();

            // Rango cubierto: union de todos los contratos intersectados con el mes
            LocalDate inicioCobertura = desde;
            LocalDate finCobertura = hasta;
            LocalDate primerInicio = contratosEmp.get(0).getFechaInicio();
            if (primerInicio != null && primerInicio.isAfter(desde)) {
                inicioCobertura = primerInicio;
            }
            LocalDate ultimoFin = ultimoContrato.getFechaFin();
            if (ultimoFin != null && ultimoFin.isBefore(hasta)) {
                finCobertura = ultimoFin;
            }
            int diasConsiderados = (int) ChronoUnit.DAYS.between(inicioCobertura, finCobertura) + 1;

            LocalDate fechaIngreso = contratoRepository.findPrimerInicioContratoByEmpleadoId(idEmp).orElse(null);
            LocalDate fechaBaja = (ultimoFin != null && emp.getEstadoOperativo() == EstadoOperativo.INACTIVO)
                    ? ultimoFin : null;

            String rolPrincipal = null;
            try {
                UsuarioResponse usuario = authServiceClient.getUsuarioPorEmpleadoId(authHeader, idEmp);
                if (usuario != null) {
                    rolPrincipal = usuario.getRolPrincipal();
                }
            } catch (Exception ignored) {
            }

            if (esRolNoReportable(rolPrincipal)) continue;

            resultado.add(EmpleadoReporteAsistenciaResponse.builder()
                    .idEmpleado(idEmp)
                    .nombreCompleto(emp.getNombres() + " " + emp.getApellidos())
                    .numeroDocumento(emp.getNumeroDocumento())
                    .rolPrincipal(rolPrincipal)
                    .modalidad(ultimoContrato.getModalidad() != null ? ultimoContrato.getModalidad().name() : null)
                    .fechaIngreso(fechaIngreso)
                    .fechaBaja(fechaBaja)
                    .diasConsiderados(Math.max(diasConsiderados, 0))
                    .empresaContratista(emp.getEmpresaContratista() != null ? emp.getEmpresaContratista().getNombre() : null)
                    .build());
        }

        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoAntiguedadResponse> listarReporteAntiguedad(String authHeader,
                                                                     String rolPrincipal,
                                                                     Integer anio,
                                                                     Integer mes) {
        LocalDate hoy = LocalDate.now();
        Set<Long> empleadosNoReportables = idsEmpleadosExcluidosReportes();
        List<EmpleadoRolProjection> activos = filtrarPorEmpresaScope(
                contratoRepository.findEmpleadosActivos(EstadoOperativo.ACTIVO, hoy));

        Map<Long, EmpleadoRolProjection> unicos = new LinkedHashMap<>();
        activos.forEach(item -> unicos.putIfAbsent(item.getIdEmpleado(), item));

        Map<Long, Empleado> empleados = new HashMap<>();
        repository.findAllById(unicos.keySet()).forEach(empleado -> empleados.put(empleado.getId(), empleado));

        List<EmpleadoAntiguedadResponse> resultado = new ArrayList<>();
        for (Long idEmpleado : unicos.keySet()) {
            if (empleadosNoReportables.contains(idEmpleado)) {
                continue;
            }
            Empleado empleado = empleados.get(idEmpleado);
            if (empleado == null) {
                continue;
            }

            String rolEmpleado = null;
            try {
                UsuarioResponse usuario = authServiceClient.getUsuarioPorEmpleadoId(authHeader, idEmpleado);
                if (usuario != null) {
                    rolEmpleado = usuario.getRolPrincipal();
                }
            } catch (Exception ignored) {
                // El reporte sigue siendo útil aunque Auth no tenga rol para un empleado.
            }

            if (esRolNoReportable(rolEmpleado)) {
                continue;
            }

            resultado.add(EmpleadoAntiguedadResponse.builder()
                    .idEmpleado(idEmpleado)
                    .fechaPrimerContrato(contratoRepository.findPrimerInicioContratoByEmpleadoId(idEmpleado).orElse(null))
                    .nombres(empleado.getNombres())
                    .apellidos(empleado.getApellidos())
                    .tipoDocumento(empleado.getTipoDocumento())
                    .numeroDocumento(empleado.getNumeroDocumento())
                    .rolPrincipal(rolEmpleado)
                    .build());
        }

        resultado.removeIf(item -> !coincideFiltrosAntiguedad(item, rolPrincipal, anio, mes));

        Comparator<EmpleadoAntiguedadResponse> porAntiguedad = Comparator
                .comparing(EmpleadoAntiguedadResponse::getFechaPrimerContrato,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(EmpleadoAntiguedadResponse::getApellidos,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(EmpleadoAntiguedadResponse::getNombres,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(EmpleadoAntiguedadResponse::getNumeroDocumento,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        resultado.sort(porAntiguedad);
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReporteEmpleadoResponse> listarReporteEmpleados(String authHeader) {
        Set<Long> excluidos = idsEmpleadosExcluidosReportes();
        var activos = filtrarPorEmpresaScope(contratoRepository.findEmpleadosActivos(EstadoOperativo.ACTIVO, LocalDate.now()));
        var ids = activos.stream().map(EmpleadoRolProjection::getIdEmpleado)
                .filter(id -> !excluidos.contains(id)).distinct().toList();
        List<ReporteEmpleadoResponse> resultado = new ArrayList<>();
        for (Empleado empleado : repository.findAllById(ids)) {
            String rol = null;
            try {
                var usuario = authServiceClient.getUsuarioPorEmpleadoId(authHeader, empleado.getId());
                if (usuario != null) rol = usuario.getRolPrincipal();
            } catch (Exception ignored) {
                // El empleado sigue siendo reportable si no tiene usuario en Auth.
            }
            if (esRolNoReportable(rol)) continue;
            var apellidos = separarApellidos(empleado.getApellidos());
            resultado.add(new ReporteEmpleadoResponse(empleado.getId(),
                    empleado.getEmpresaContratista().getNombre(), empleado.getNombres(),
                    apellidos.paterno(), apellidos.materno(), empleado.getCorreoPersonal(),
                    empleado.getCelularPersonal(), empleado.getTipoDocumento(), empleado.getNumeroDocumento(),
                    empleado.getDireccion(), empleado.getFechaNacimiento()));
        }
        resultado.sort(Comparator.comparing(ReporteEmpleadoResponse::nombreAgencia, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(ReporteEmpleadoResponse::apellidoPaterno, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(ReporteEmpleadoResponse::nombres, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        return resultado;
    }

    record ApellidosSeparados(String paterno, String materno) {}

    static ApellidosSeparados separarApellidos(String valor) {
        if (valor == null || valor.isBlank()) return new ApellidosSeparados(null, null);
        String[] palabras = valor.trim().split("\\s+");
        if (palabras.length == 1) return new ApellidosSeparados(palabras[0], null);
        Set<String> particulas = Set.of("de", "del", "la", "las", "los", "da", "dos", "van", "von", "san", "santa");
        int inicio = palabras.length - 1;
        while (inicio > 0 && particulas.contains(palabras[inicio - 1].toLowerCase(Locale.ROOT))) inicio--;
        if (inicio == 0) return new ApellidosSeparados(String.join(" ", palabras), null);
        return new ApellidosSeparados(String.join(" ", Arrays.copyOfRange(palabras, 0, inicio)),
                String.join(" ", Arrays.copyOfRange(palabras, inicio, palabras.length)));
    }

    private boolean coincideFiltrosAntiguedad(EmpleadoAntiguedadResponse empleado,
                                               String rolPrincipal,
                                               Integer anio,
                                               Integer mes) {
        if (rolPrincipal != null && !rolPrincipal.isBlank()) {
            boolean sinDato = "SIN_DATO".equalsIgnoreCase(rolPrincipal.trim())
                    || "SIN DATO".equalsIgnoreCase(rolPrincipal.trim());
            boolean coincideRol = sinDato
                    ? empleado.getRolPrincipal() == null || empleado.getRolPrincipal().isBlank()
                    : empleado.getRolPrincipal() != null
                    && empleado.getRolPrincipal().trim().equalsIgnoreCase(rolPrincipal.trim());
            if (!coincideRol) return false;
        }
        if (empleado.getFechaPrimerContrato() == null) {
            return anio == null && mes == null;
        }
        if (anio != null && empleado.getFechaPrimerContrato().getYear() != anio) return false;
        return mes == null || empleado.getFechaPrimerContrato().getMonthValue() == mes;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoSueldoResponse> listarReporteSueldos(String authHeader, String rolPrincipal) {
        LocalDate hoy = LocalDate.now();
        Set<Long> empleadosNoReportables = idsEmpleadosExcluidosReportes();
        List<EmpleadoRolProjection> activos = filtrarPorEmpresaScope(
                contratoRepository.findEmpleadosActivos(EstadoOperativo.ACTIVO, hoy));

        Map<Long, EmpleadoRolProjection> unicos = new LinkedHashMap<>();
        activos.forEach(item -> unicos.putIfAbsent(item.getIdEmpleado(), item));

        Map<Long, Empleado> empleados = new HashMap<>();
        repository.findAllById(unicos.keySet()).forEach(empleado -> empleados.put(empleado.getId(), empleado));

        List<EmpleadoSueldoResponse> resultado = new ArrayList<>();
        for (Long idEmpleado : unicos.keySet()) {
            if (empleadosNoReportables.contains(idEmpleado)) {
                continue;
            }

            Empleado empleado = empleados.get(idEmpleado);
            if (empleado == null) {
                continue;
            }

            Contrato contratoVigente = contratoRepository.findContratoVigenteByEmpleadoId(idEmpleado, hoy)
                    .orElse(null);
            if (contratoVigente == null) {
                continue;
            }

            String rolEmpleado = null;
            try {
                UsuarioResponse usuario = authServiceClient.getUsuarioPorEmpleadoId(authHeader, idEmpleado);
                if (usuario != null) {
                    rolEmpleado = usuario.getRolPrincipal();
                }
            } catch (Exception ignored) {
                // El reporte sigue siendo útil aunque Auth no tenga rol para un empleado.
            }

            if (esRolNoReportable(rolEmpleado) || !coincideFiltroRol(rolEmpleado, rolPrincipal)) {
                continue;
            }

            resultado.add(EmpleadoSueldoResponse.builder()
                    .idEmpleado(idEmpleado)
                    .sueldoContratoActual(contratoVigente.getSueldoBase())
                    .nombres(empleado.getNombres())
                    .apellidos(empleado.getApellidos())
                    .tipoDocumento(empleado.getTipoDocumento())
                    .numeroDocumento(empleado.getNumeroDocumento())
                    .rolPrincipal(rolEmpleado)
                    .build());
        }

        Comparator<EmpleadoSueldoResponse> porSueldo = Comparator
                .comparing(EmpleadoSueldoResponse::getSueldoContratoActual,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(EmpleadoSueldoResponse::getApellidos,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(EmpleadoSueldoResponse::getNombres,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(EmpleadoSueldoResponse::getNumeroDocumento,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
        resultado.sort(porSueldo);
        return resultado;
    }

    private boolean coincideFiltroRol(String rolEmpleado, String rolPrincipal) {
        if (rolPrincipal == null || rolPrincipal.isBlank()) {
            return true;
        }
        boolean sinDato = "SIN_DATO".equalsIgnoreCase(rolPrincipal.trim())
                || "SIN DATO".equalsIgnoreCase(rolPrincipal.trim());
        return sinDato
                ? rolEmpleado == null || rolEmpleado.isBlank()
                : rolEmpleado != null && rolEmpleado.trim().equalsIgnoreCase(rolPrincipal.trim());
    }

    private boolean esRolNoReportable(String rol) {
        return rol != null && ROLES_NO_REPORTABLES.contains(rol.trim().toUpperCase(Locale.ROOT));
    }

    private List<EmpleadoRolResponse> marcarReportabilidad(List<EmpleadoRolResponse> empleados) {
        Set<Long> empleadosNoReportables = idsEmpleadosExcluidosReportes();
        empleados.forEach(empleado -> empleado.setReportable(
                !empleadosNoReportables.contains(empleado.getIdEmpleado())
                        && !esRolNoReportable(empleado.getPuestoTrabajo() == null
                        ? null : empleado.getPuestoTrabajo().name())));
        return empleados;
    }

    private Set<Long> idsEmpleadosExcluidosReportes() {
        if (empleadosExcluidosReportes == null || empleadosExcluidosReportes.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(empleadosExcluidosReportes.split(","))
                .map(String::trim)
                .filter(valor -> !valor.isBlank())
                .map(Long::valueOf)
                .collect(java.util.stream.Collectors.toSet());
    }

    private void programarBajaPostCommit(String authHeader, Long idEmpleado, LocalDate fechaFin) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                authServiceClient.deshabilitarUsuario(authHeader, idEmpleado);
                scheduleServiceClient.notificarBajaEmpleado(authHeader, idEmpleado, fechaFin);
            }
        });
    }

    private EmpresaContratista obtenerEmpresaContratistaRequerida(Long idEmpresaContratista) {
        if (idEmpresaContratista == null) {
            throw new BadRequestException("La empresa contratista es obligatoria");
        }
        return empresaContratistaRepository.findById(idEmpresaContratista)
                .orElseThrow(() -> new NotFoundException(EmpresaContratista.class, idEmpresaContratista));
    }

    /**
     * La empresa define el empleo (y el dominio de su usuario). Solo se corrige mientras el
     * empleo no tenga contratos; con contratos, cambiar de empresa es crear un empleo nuevo.
     */
    private void cambiarEmpresaSiCorresponde(Empleado empleado, Long idEmpresaNueva) {
        if (idEmpresaNueva == null || idEmpresaNueva.equals(empleado.getEmpresaContratista().getId())) {
            return;
        }
        if (contratoRepository.existsByEmpleadoId(empleado.getId())) {
            throw new ConflictException(
                    "No se puede cambiar la empresa de un empleo con contratos. "
                            + "Registre un nuevo empleo en la otra empresa.",
                    empleado.getId()
            );
        }
        EmpresaContratista nueva = obtenerEmpresaContratistaRequerida(idEmpresaNueva);
        repository.findByPersonaIdAndEmpresaContratistaId(empleado.getPersona().getId(), nueva.getId())
                .ifPresent(existente -> {
                    throw new ConflictException(
                            "La persona ya tiene un empleo en " + nueva.getNombre(), existente.getId());
                });
        empleado.setEmpresaContratista(nueva);
    }

    private Long resolverEmpresaEfectiva(Long idEmpresaContratistaParam) {
        if (!empresaContratistaContext.isRestringido()) {
            return idEmpresaContratistaParam;
        }
        return empresaContratistaContext.getEmpresaContratistaId();
    }

    private List<EmpleadoRolProjection> filtrarPorEmpresaScope(List<EmpleadoRolProjection> empleados) {
        if (!empresaContratistaContext.isRestringido()) {
            return empleados;
        }
        Long idEmpresa = empresaContratistaContext.getEmpresaContratistaId();
        if (idEmpresa == null) {
            return List.of();
        }
        return empleados.stream()
                .filter(e -> idEmpresa.equals(e.getIdEmpresaContratista()))
                .toList();
    }
}
