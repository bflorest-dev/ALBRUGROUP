package pe.albrugroup.rrhh_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.rrhh_service.entity.Contrato;
import pe.albrugroup.rrhh_service.entity.Empleado;
import pe.albrugroup.rrhh_service.entity.enums.CategoriaPersonal;
import pe.albrugroup.rrhh_service.entity.enums.EstadoOperativo;
import pe.albrugroup.rrhh_service.entity.enums.PuestoTrabajo;
import pe.albrugroup.rrhh_service.entity.request.PageRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.ActualizarContratoVigenteRequest;
import pe.albrugroup.rrhh_service.entity.request.contrato.RegistrarContratoRequest;
import pe.albrugroup.rrhh_service.entity.response.ContratoResponse;
import pe.albrugroup.rrhh_service.entity.response.MiCategoriaPersonalResponse;
import pe.albrugroup.rrhh_service.entity.response.ContratoPlanillaResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoBancoResponse;
import pe.albrugroup.rrhh_service.entity.response.EmpleadoPlanillaResponse;
import pe.albrugroup.rrhh_service.entity.response.ModalidadMesResponse;
import pe.albrugroup.rrhh_service.entity.response.PageResponse;
import pe.albrugroup.rrhh_service.exception.*;
import pe.albrugroup.rrhh_service.integration.auth.AuthServiceClient;
import pe.albrugroup.rrhh_service.integration.auth.dto.RegistrarUsuarioRequest;
import pe.albrugroup.rrhh_service.integration.recruitment.RecruitmentServiceClient;
import pe.albrugroup.rrhh_service.integration.recruitment.dto.ConfirmarContratacionRequest;
import pe.albrugroup.rrhh_service.integration.schedule.ScheduleServiceClient;
import pe.albrugroup.rrhh_service.service.mapper.ContratoMapper;
import pe.albrugroup.rrhh_service.repository.ContratoRepository;
import pe.albrugroup.rrhh_service.repository.EmpleadoRepository;
import pe.albrugroup.rrhh_service.usecase.IContrato;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

@Service
@Transactional
@RequiredArgsConstructor
public class ContratoService implements IContrato {

    private final ContratoRepository contratoRepository;
    private final EmpleadoRepository empleadoRepository;
    private final ContratoMapper mapper;
    private final AuthServiceClient authServiceClient;
    private final RecruitmentServiceClient recruitmentServiceClient;
    private final ScheduleServiceClient scheduleServiceClient;
    private final EventoService eventoService;
    private final PaginationService paginationService;

    @Value("${billing.planilla.empleados-excluidos:}")
    private String empleadosExcluidosPlanilla;

    private static final Set<String> CONTRATO_SORT_FIELDS = Set.of(
            "id",
            "createdAt",
            "updatedAt",
            "fechaInicio",
            "fechaFin",
            "sueldoBase"
    );

    @Transactional(readOnly = true) @Override
    public PageResponse<ContratoResponse> listarContratosEmpleado(Long idEmpleado, PageRequest pageRequest) {
        var contratos = contratoRepository
                .findByEmpleadoId(idEmpleado, paginationService.toPageable(pageRequest, CONTRATO_SORT_FIELDS))
                .map(mapper::toResponse);
        return PageResponse.from(contratos);
    }
    @Transactional(readOnly = true) @Override
    public ContratoResponse getContratoVigente(Long idEmpleado) {
        Contrato contrato = contratoRepository
                .findContratoVigenteByEmpleadoId(idEmpleado, LocalDate.now())
                .orElseThrow(() -> new NotFoundException(Contrato.class, idEmpleado));
        return mapper.toResponse(contrato);
    }

    @Transactional(readOnly = true) @Override
    public MiCategoriaPersonalResponse getMiCategoriaPersonal(Long idEmpleado) {
        return new MiCategoriaPersonalResponse(contratoRepository
                .findContratoVigenteByEmpleadoId(idEmpleado, LocalDate.now())
                .map(Contrato::getCategoriaPersonal)
                .orElse(null));
    }

    @Override
    public ContratoResponse actualizarContratoVigente(Long idEmpleado,
                                                      ActualizarContratoVigenteRequest request,
                                                      String authHeader) {
        normalizarCategoriaPersonal(request);
        validarPuestoContratable(request.getPuestoTrabajo());

        LocalDate hoy = LocalDate.now();
        Contrato contrato = contratoRepository
                .findContratoVigenteByEmpleadoId(idEmpleado, hoy)
                .orElseThrow(() -> new NotFoundException(Contrato.class, idEmpleado));

        return actualizarContratoEncontrado(idEmpleado, contrato, request, hoy, true, authHeader);
    }

    @Override
    public ContratoResponse actualizarContrato(Long contratoId,
                                               ActualizarContratoVigenteRequest request,
                                               String authHeader) {
        normalizarCategoriaPersonal(request);
        validarPuestoContratable(request.getPuestoTrabajo());

        LocalDate hoy = LocalDate.now();
        Contrato contrato = contratoRepository.findById(contratoId)
                .orElseThrow(() -> new NotFoundException(Contrato.class, contratoId));
        boolean contratoVigente = esContratoVigente(contrato, hoy);
        return actualizarContratoEncontrado(contrato.getEmpleado().getId(), contrato, request, hoy, contratoVigente, authHeader);
    }

    private ContratoResponse actualizarContratoEncontrado(Long idEmpleado,
                                                          Contrato contrato,
                                                          ActualizarContratoVigenteRequest request,
                                                          LocalDate hoy,
                                                          boolean contratoVigente,
                                                          String authHeader) {
        if (contratoVigente) {
            validarVigenciaContratoEditado(request.getFechaInicio(), request.getFechaFin(), hoy);
        } else {
            validarVigenciaContratoHistorico(request.getFechaInicio(), request.getFechaFin(), hoy);
        }

        List<Contrato> contratosSolapados = request.getFechaFin() == null
                ? contratoRepository.findContratosSolapadosExceptoIdSinFechaFin(
                        idEmpleado,
                        contrato.getId(),
                        request.getFechaInicio()
                )
                : contratoRepository.findContratosSolapadosExceptoId(
                        idEmpleado,
                        contrato.getId(),
                        request.getFechaInicio(),
                        request.getFechaFin()
                );

        if (contratoVigente) {
            ajustarContratosAnteriores(contratosSolapados, request.getFechaInicio(), request.getFechaFin());
        } else if (!contratosSolapados.isEmpty()) {
            throw conflictoDeSolapamiento(request.getFechaInicio(), request.getFechaFin());
        }

        mapper.updateContrato(request, contrato);
        Contrato contratoGuardado = contratoRepository.save(contrato);
        scheduleServiceClient.sincronizarContrato(
                idEmpleado,
                idPersonaDe(contrato),
                contrato.getId(),
                request.getModalidad(),
                request.getFechaInicio(),
                request.getFechaFin()
        );
        sincronizarFechaIngresoAuth(contratoGuardado, authHeader);
        return mapper.toResponse(contratoGuardado);
    }

    /**
     * Al editar fechas de un contrato puede cambiar el primer inicio del empleo, que auth usa como
     * fecha de ingreso (limite de metricas visibles). Se reenvia siempre el MIN(fecha_inicio) del empleo.
     * Solo para empleos ACTIVOS: el upsert de auth reactiva al usuario y no debe hacerlo con un
     * empleado dado de baja al corregir un contrato historico. Va dentro de la transaccion, igual que
     * la sincronizacion con schedule: si auth falla, la edicion se revierte.
     */
    private void sincronizarFechaIngresoAuth(Contrato contrato, String authHeader) {
        Empleado empleado = contrato.getEmpleado();
        if (empleado == null || empleado.getEstadoOperativo() != EstadoOperativo.ACTIVO
                || authHeader == null || authHeader.isBlank()) {
            return;
        }
        LocalDate fechaIngreso = contratoRepository.findPrimerInicioContratoByEmpleadoId(empleado.getId())
                .orElse(contrato.getFechaInicio());
        registrarUsuarioAuth(empleado, authHeader, fechaIngreso);
    }

    private static Long idPersonaDe(Contrato contrato) {
        return contrato.getEmpleado() == null ? null : contrato.getEmpleado().getIdPersona();
    }

    private boolean esContratoVigente(Contrato contrato, LocalDate hoy) {
        return !contrato.getFechaInicio().isAfter(hoy)
                && (contrato.getFechaFin() == null || !contrato.getFechaFin().isBefore(hoy));
    }

    private void ajustarContratosAnteriores(List<Contrato> contratosSolapados,
                                            LocalDate fechaInicioNueva,
                                            LocalDate fechaFinNueva) {
        if (contratosSolapados.isEmpty()) {
            return;
        }

        boolean hayContratoPosterior = contratosSolapados.stream()
                .anyMatch(contrato -> !contrato.getFechaInicio().isBefore(fechaInicioNueva));
        if (hayContratoPosterior) {
            throw conflictoDeSolapamiento(fechaInicioNueva, fechaFinNueva);
        }

        LocalDate fechaFinAnterior = fechaInicioNueva.minusDays(1);
        contratosSolapados.forEach(contrato -> contrato.setFechaFin(fechaFinAnterior));
    }

    private ConflictException conflictoDeSolapamiento(LocalDate fechaInicio,
                                                      LocalDate fechaFin) {
        return new ConflictException(
                "El rango de fechas [" + fechaInicio + " - " + fechaFin
                        + "] se solapa con un contrato existente."
        );
    }

    @Override @Transactional
    public ContratoResponse registrarContrato(Long idEmpleado, RegistrarContratoRequest nuevoContrato, String authHeader, Long responsableId) {
        validarAuthorizationRequerida(authHeader);
        normalizarCategoriaPersonal(nuevoContrato);
        validarPuestoContratable(nuevoContrato);
        Empleado empleado = empleadoRepository.findById(idEmpleado)
                .orElseThrow(() -> new NotFoundException(Empleado.class, idEmpleado));
        validarDatosCompletosEmpleado(empleado);

        LocalDate fechaInicioNuevo = nuevoContrato.getFechaInicio();
        LocalDate fechaFinNuevo = nuevoContrato.getFechaFin();
        validarNoHayConflictosDeContrato(idEmpleado, fechaInicioNuevo, fechaFinNuevo);

        LocalDate fechaCierreAnterior = fechaInicioNuevo.minusDays(1);
        contratoRepository.findContratoVigenteByEmpleadoId(idEmpleado, fechaInicioNuevo)
                .ifPresent(contrato -> contrato.setFechaFin(fechaCierreAnterior));

        empleado.setEstadoOperativo(EstadoOperativo.ACTIVO);
        Contrato contrato = mapper.toEntity(nuevoContrato);
        contrato.setEmpleado(empleado);

        Contrato contratoGuardado = contratoRepository.save(contrato);
        ContratoResponse contratoResponse = mapper.toResponse(contratoGuardado);
        scheduleServiceClient.sincronizarContrato(
                idEmpleado,
                idPersonaDe(contrato),
                contrato.getId(),
                nuevoContrato.getModalidad(),
                nuevoContrato.getFechaInicio(),
                nuevoContrato.getFechaFin()
        );
        LocalDate fechaIngresoEmpleado = resolverFechaIngresoEmpleado(idEmpleado, fechaInicioNuevo);
        eventoService.registrarEventoContratacion(empleado, responsableId);
        programarSincronizacionExternaPostCommit(empleado, nuevoContrato, authHeader, fechaIngresoEmpleado);
        return contratoResponse;
    }

    private void validarPuestoContratable(RegistrarContratoRequest nuevoContrato) {
        validarPuestoContratable(nuevoContrato.getPuestoTrabajo());
    }

    private void validarPuestoContratable(PuestoTrabajo puestoTrabajo) {
        if (puestoTrabajo == PuestoTrabajo.OJT) {
            throw new BadRequestException("El puesto OJT solo puede crearse mediante el seeder operativo OJT");
        }
    }

    private void normalizarCategoriaPersonal(RegistrarContratoRequest nuevoContrato) {
        nuevoContrato.setCategoriaPersonal(resolverCategoriaPersonal(
                nuevoContrato.getCategoriaPersonal(),
                nuevoContrato.getPuestoTrabajo()
        ));
    }

    private void normalizarCategoriaPersonal(ActualizarContratoVigenteRequest request) {
        request.setCategoriaPersonal(resolverCategoriaPersonal(
                request.getCategoriaPersonal(),
                request.getPuestoTrabajo()
        ));
    }

    private CategoriaPersonal resolverCategoriaPersonal(CategoriaPersonal categoriaPersonal,
                                                         PuestoTrabajo puestoTrabajo) {
        CategoriaPersonal categoriaDerivada = CategoriaPersonal.desdePuestoTrabajo(puestoTrabajo);
        if (categoriaPersonal == null) {
            if (categoriaDerivada == null) {
                throw new BadRequestException("La categoria de personal es obligatoria");
            }
            return categoriaDerivada;
        }
        if (categoriaDerivada != null && categoriaPersonal != categoriaDerivada) {
            throw new BadRequestException("La categoria de personal no corresponde al puesto de trabajo legado");
        }
        return categoriaPersonal;
    }

    private void validarVigenciaContratoEditado(LocalDate fechaInicio,
                                                 LocalDate fechaFin,
                                                 LocalDate hoy) {
        if (fechaFin != null && fechaFin.isBefore(fechaInicio)) {
            throw new BadRequestException("La fecha de fin no puede ser anterior a la fecha de inicio");
        }
        if (fechaInicio.isAfter(hoy)) {
            throw new BadRequestException("La fecha de inicio debe mantener vigente el contrato actual");
        }
        if (fechaFin != null && fechaFin.isBefore(hoy)) {
            throw new BadRequestException("La fecha de fin debe mantener vigente el contrato actual");
        }
    }

    private void validarVigenciaContratoHistorico(LocalDate fechaInicio,
                                                  LocalDate fechaFin,
                                                  LocalDate hoy) {
        if (fechaFin == null) {
            throw new BadRequestException("Un contrato histórico debe tener fecha de finalización");
        }
        if (fechaFin.isBefore(fechaInicio)) {
            throw new BadRequestException("La fecha de fin no puede ser anterior a la fecha de inicio");
        }
        if (!fechaFin.isBefore(hoy)) {
            throw new BadRequestException("La fecha de fin de un contrato histórico debe ser anterior a la fecha actual");
        }
    }

    private void validarNoHayConflictosDeContrato(Long idEmpleado, LocalDate fechaInicio, LocalDate fechaFin) {
        if (fechaFin == null) {
            boolean hayContratosFuturos = contratoRepository.existenContratosFuturos(idEmpleado, fechaInicio);
            if (hayContratosFuturos) {
                throw new ConflictException(
                        "Existe contrato vigente con fecha posterior a " + fechaInicio +
                        ". Por favor, especifica una fecha de fin para este contrato."
                );
            }
        }
        else {
            boolean haySolapamiento = contratoRepository.existeSolapamientoContratos(
                    idEmpleado, fechaInicio, fechaFin
            );
            if (haySolapamiento) {
                throw new ConflictException(
                        "El rango de fechas [" + fechaInicio + " - " + fechaFin + "] " +
                                "se solapa con un contrato existente."
                );
            }
        }
    }
    private void validarDatosCompletosEmpleado(Empleado e) {
        List<String> faltantes = new ArrayList<>();

        if (e.getNombres() == null || e.getNombres().isBlank()) faltantes.add("nombres");
        if (e.getApellidos() == null || e.getApellidos().isBlank()) faltantes.add("apellidos");
        if (e.getTipoDocumento() == null) faltantes.add("tipoDocumento");
        if (e.getNumeroDocumento() == null || e.getNumeroDocumento().isBlank()) faltantes.add("numeroDocumento");
        if(e.getNacionalidad() == null) faltantes.add("nacionalidad");
        if (e.getFechaNacimiento() == null) faltantes.add("fechaNacimiento");
        if(e.getEstadoCivil() == null) faltantes.add("estadoCivil");
        if(e.getTieneHijos() == null) faltantes.add("tieneHijos");
        if (e.getCelularPersonal() == null || e.getCelularPersonal().isBlank()) faltantes.add("celularPersonal");
        if (e.getCorreoPersonal() == null || e.getCorreoPersonal().isBlank()) faltantes.add("correoPersonal");
        if(e.getDistrito() == null) faltantes.add("distrito");
        if(e.getDireccion() == null || e.getDireccion().isBlank()) faltantes.add("direccion");
        if(e.getBanco() == null) faltantes.add("banco");
        if(e.getCuentaBancaria() == null || e.getCuentaBancaria().isBlank()) faltantes.add("cuentaBancaria");
        if(e.getCuentaInterbancaria() == null || e.getCuentaInterbancaria().isBlank()) faltantes.add("cuentaInterbancaria");

        if (!faltantes.isEmpty()) throw new UnprocessableEntityException("Empleado tiene datos incompletos", e.getId(), faltantes);
    }

    /**
     * Modalidad por dia del mes segun el historial de contratos, agrupada en tramos continuos.
     * Contratos anulados (fechaFin < fechaInicio) se ignoran. Si dos contratos se solapan un dia
     * (dato sucio), gana el de inicio mas reciente; a igualdad, el de id mayor (el ultimo registrado).
     */
    @Override
    @Transactional(readOnly = true)
    public List<ModalidadMesResponse> listarModalidadesMes(List<Long> idEmpleados, YearMonth periodo) {
        if (idEmpleados == null || idEmpleados.isEmpty()) {
            return List.of();
        }
        LocalDate desde = periodo.atDay(1);
        LocalDate hasta = periodo.atEndOfMonth();
        Map<Long, List<Contrato>> porEmpleado = contratoRepository
                .findContratosValidosEnPeriodoByEmpleados(idEmpleados, desde, hasta).stream()
                .collect(java.util.stream.Collectors.groupingBy(c -> c.getEmpleado().getId()));
        Comparator<Contrato> prioridad = Comparator
                .comparing(Contrato::getFechaInicio)
                .thenComparing(Contrato::getId);

        List<ModalidadMesResponse> respuesta = new ArrayList<>();
        for (Long idEmpleado : new java.util.LinkedHashSet<>(idEmpleados)) {
            List<Contrato> contratos = porEmpleado.getOrDefault(idEmpleado, List.of());
            List<ModalidadMesResponse.Tramo> tramos = new ArrayList<>();
            int diasConContrato = 0;
            pe.albrugroup.rrhh_service.entity.enums.Modalidad actual = null;
            LocalDate inicioTramo = null;
            LocalDate finTramo = null;
            for (LocalDate dia = desde; !dia.isAfter(hasta); dia = dia.plusDays(1)) {
                final LocalDate d = dia;
                pe.albrugroup.rrhh_service.entity.enums.Modalidad modalidad = contratos.stream()
                        .filter(c -> c.getModalidad() != null
                                && !c.getFechaInicio().isAfter(d)
                                && (c.getFechaFin() == null || !c.getFechaFin().isBefore(d)))
                        .max(prioridad)
                        .map(Contrato::getModalidad)
                        .orElse(null);
                boolean continua = modalidad != null && modalidad == actual
                        && finTramo != null && finTramo.plusDays(1).equals(d);
                if (!continua && actual != null) {
                    tramos.add(tramo(actual, inicioTramo, finTramo));
                    actual = null;
                }
                if (modalidad == null) {
                    continue;
                }
                diasConContrato++;
                if (actual == null) {
                    actual = modalidad;
                    inicioTramo = d;
                }
                finTramo = d;
            }
            if (actual != null) {
                tramos.add(tramo(actual, inicioTramo, finTramo));
            }
            respuesta.add(new ModalidadMesResponse(idEmpleado, periodo.lengthOfMonth(), diasConContrato, tramos));
        }
        return respuesta;
    }

    private static ModalidadMesResponse.Tramo tramo(pe.albrugroup.rrhh_service.entity.enums.Modalidad modalidad,
                                                    LocalDate desde, LocalDate hasta) {
        int dias = (int) java.time.temporal.ChronoUnit.DAYS.between(desde, hasta) + 1;
        return new ModalidadMesResponse.Tramo(modalidad, desde, hasta, dias);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmpleadoPlanillaResponse> listarEmpleadosPlanilla(YearMonth periodo, Long idEmpresaContratista) {
        List<Contrato> contratos = contratoRepository.findContratosSolapadosConPeriodo(periodo.atDay(1), periodo.atEndOfMonth());
        Set<Long> idsExcluidos = idsEmpleadosExcluidosPlanilla();
        // Cada empleo (empleado) pertenece a una sola empresa: la planilla se calcula por empresa.
        Map<Long, List<Contrato>> porEmpleado = contratos.stream()
                .filter(contrato -> !idsExcluidos.contains(contrato.getEmpleado().getId()))
                .filter(contrato -> idEmpresaContratista == null
                        || idEmpresaContratista.equals(contrato.getEmpleado().getEmpresaContratista().getId()))
                .collect(java.util.stream.Collectors.groupingBy(
                        contrato -> contrato.getEmpleado().getId(),
                        LinkedHashMap::new,
                        java.util.stream.Collectors.toList()
                ));
        return porEmpleado.values().stream()
                .map(grupo -> {
                    Contrato primero = grupo.getFirst();
                    Empleado empleado = primero.getEmpleado();
                    LocalDate primerContrato = contratoRepository.findPrimerInicioContratoByEmpleadoId(empleado.getId()).orElse(primero.getFechaInicio());
                    List<ContratoPlanillaResponse> tramos = grupo.stream()
                            .sorted(Comparator.comparing(Contrato::getFechaInicio))
                            .map(contrato -> new ContratoPlanillaResponse(
                                    contrato.getId(),
                                    contrato.getModalidad() == null ? null : contrato.getModalidad().name(),
                                    contrato.getCategoriaPersonal() == null ? null : contrato.getCategoriaPersonal().name(),
                                    contrato.getSueldoBase(),
                                    contrato.getFechaInicio(),
                                    contrato.getFechaFin()
                            ))
                            .toList();
                    return new EmpleadoPlanillaResponse(
                            empleado.getId(),
                            empleado.getNombres(),
                            empleado.getApellidos(),
                            empleado.getTipoDocumento() == null ? null : empleado.getTipoDocumento().name(),
                            empleado.getNumeroDocumento(),
                            primerContrato,
                            empleado.getEmpresaContratista().getId(),
                            empleado.getEmpresaContratista().getNombre(),
                            tramos
                    );
                })
                .toList();
    }

    private Set<Long> idsEmpleadosExcluidosPlanilla() {
        if (empleadosExcluidosPlanilla == null || empleadosExcluidosPlanilla.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(empleadosExcluidosPlanilla.split(","))
                .map(String::trim)
                .filter(valor -> !valor.isBlank())
                .map(Long::valueOf)
                .collect(java.util.stream.Collectors.toSet());
    }

    @Override
    public void registrarContratos(List<Long> idEmpleados,
                                    List<RegistrarContratoRequest> nuevosContratosVigentes,
                                    String authHeader,
                                    Long responsableId) {
        IntStream.range(0, idEmpleados.size())
                .forEach(i -> registrarContrato(
                        idEmpleados.get(i),
                        nuevosContratosVigentes.get(i),
                        authHeader,
                        responsableId
                ));
    }

    private void registrarUsuarioAuth(Empleado empleado, String authHeader, LocalDate fechaIngresoEmpleado) {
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
                .fechaIngresoEmpleado(fechaIngresoEmpleado)
                .build();

        authServiceClient.upsertUsuario(authHeader, request);
    }

    private LocalDate resolverFechaIngresoEmpleado(Long idEmpleado, LocalDate fechaInicioNuevo) {
        return contratoRepository.findPrimerInicioContratoByEmpleadoId(idEmpleado)
                .map(primerInicio -> primerInicio.isBefore(fechaInicioNuevo) ? primerInicio : fechaInicioNuevo)
                .orElse(fechaInicioNuevo);
    }

    private void confirmarContratacionRecruitment(Empleado empleado,
                                                  RegistrarContratoRequest nuevoContrato,
                                                  String authHeader) {
        if (nuevoContrato.getIdPostulacion() == null) {
            return;
        }

        ConfirmarContratacionRequest request = ConfirmarContratacionRequest.builder()
                .idEmpleadoContratado(empleado.getId())
                .fechaContratacion(nuevoContrato.getFechaInicio())
                .build();

        recruitmentServiceClient.confirmarContratacion(
                authHeader,
                nuevoContrato.getIdPostulacion(),
                request
        );
    }

    private void validarAuthorizationRequerida(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            throw new AuthServiceException(
                    HttpStatus.UNAUTHORIZED,
                    "Falta Authorization para completar la operacion",
                    null
            );
        }
    }

    private void programarSincronizacionExternaPostCommit(Empleado empleado,
                                                          RegistrarContratoRequest nuevoContrato,
                                                          String authHeader,
                                                          LocalDate fechaIngresoEmpleado) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                registrarUsuarioAuth(empleado, authHeader, fechaIngresoEmpleado);
                confirmarContratacionRecruitment(empleado, nuevoContrato, authHeader);
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public EmpleadoBancoResponse obtenerDatosBancarios(Long idEmpleado) {
        Empleado empleado = empleadoRepository.findById(idEmpleado)
                .orElseThrow(() -> new NotFoundException(Empleado.class, idEmpleado));
        return new EmpleadoBancoResponse(
                empleado.getId(),
                empleado.getBanco() == null ? null : empleado.getBanco().name(),
                empleado.getCuentaBancaria(),
                empleado.getCuentaInterbancaria()
        );
    }

}

