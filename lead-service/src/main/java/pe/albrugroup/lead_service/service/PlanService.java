package pe.albrugroup.lead_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.configuration.CacheNames;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.*;
import pe.albrugroup.lead_service.entity.enums.ComposicionServiciosPlan;
import pe.albrugroup.lead_service.entity.request.AdicionalRequest;
import pe.albrugroup.lead_service.entity.request.PlanAdicionalRequest;
import pe.albrugroup.lead_service.entity.request.PlanPrecioPromocionalRequest;
import pe.albrugroup.lead_service.entity.request.PlanRequest;
import pe.albrugroup.lead_service.entity.request.PlanUpdateRequest;
import pe.albrugroup.lead_service.entity.request.TelevisionRequest;
import pe.albrugroup.lead_service.entity.request.TelefonoRequest;
import pe.albrugroup.lead_service.entity.response.AdicionalResponse;
import pe.albrugroup.lead_service.entity.response.PlanAdicionalResponse;
import pe.albrugroup.lead_service.entity.response.PlanPrecioPromocionalResponse;
import pe.albrugroup.lead_service.entity.response.PlanResponse;
import pe.albrugroup.lead_service.entity.response.ServiciosProveedorResponse;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.exception.ConflictException;
import pe.albrugroup.lead_service.exception.NotFoundException;
import pe.albrugroup.lead_service.repository.*;
import pe.albrugroup.lead_service.service.mapper.PlanMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
@Transactional
@RequiredArgsConstructor
public class PlanService {

    private final PlanMapper mapper;
    private final PlanRepository planRepository;
    private final PlanAdicionalRepository planAdicionalRepository;
    private final AdicionalRepository adicionalRepository;
    private final ProveedorRepository proveedorRepository;
    private final InternetRepository internetRepository;
    private final TelevisionRepository televisionRepository;
    private final TelefonoRepository telefonoRepository;
    private final ZonaRepository zonaRepository;
    private final PlanCampanaService planCampanaService;

    @CacheEvict(value = CacheNames.ADICIONALES, allEntries = true)
    public AdicionalResponse registrarAdicional(AdicionalRequest request) {
        Proveedor proveedor = buscarProveedorActivo(request.getIdProveedor());
        if (adicionalRepository.existsByProveedorIdAndNombreIgnoreCaseAndActivoTrue(
                request.getIdProveedor(),
                request.getNombre()
        )) {
            throw new ConflictException(
                    "Ya existe un adicional activo con ese nombre para el proveedor",
                    null,
                    Map.of("idProveedor", request.getIdProveedor(), "nombre", request.getNombre())
            );
        }

        Adicional adicional = mapper.toEntity(request);
        adicional.setProveedor(proveedor);
        adicional.setActivo(Boolean.TRUE);
        return mapper.toResponse(adicionalRepository.save(adicional));
    }

    @CacheEvict(value = {CacheNames.PLANES, CacheNames.PLANES_OFERTA}, allEntries = true)
    public PlanResponse registrarPlan(PlanRequest request) {
        Proveedor proveedor = buscarProveedorActivo(request.getIdProveedor());
        LocalDate fechaActual = OperationalDateTime.today();

        Plan plan = mapper.toEntity(request);
        plan.setProveedor(proveedor);
        plan.setActivo(Boolean.TRUE);
        plan.setZona(resolverZona(request.getIdZona(), proveedor));
        normalizarVigencias(plan, fechaActual);
        plan.setInternet(resolverInternet(request, proveedor));
        plan.setTelevision(resolverTelevision(request, proveedor));
        plan.setTelefono(resolverTelefono(request, proveedor));
        plan.setCampana(planCampanaService.resolverParaPlan(
                proveedor, request.getIdPlanCampana(), request.getNombreCampanaNueva()));
        sincronizarPreciosPromocionales(plan, opcionesSolicitadas(
                request.getPreciosPromocionales(), request.getPrecioPromocional(), request.getMesesPromocionPrecio()));
        validarPromocionesPlan(plan);
        plan.setNombre(PlanEtiqueta.de(plan));

        Plan planGuardado = planRepository.save(plan);
        Set<PlanAdicional> adicionales = construirPlanAdicionales(
                planGuardado,
                proveedor,
                Objects.requireNonNullElse(request.getAdicionales(), List.of())
        );
        planGuardado.setAdicionales(adicionales);

        return toPlanResponse(planRepository.save(planGuardado));
    }

    @Transactional(readOnly = true)
    @Cacheable(value = CacheNames.SERVICIOS_PROVEEDOR, key = "#idProveedor")
    public ServiciosProveedorResponse listarServicios(Long idProveedor) {
        Proveedor proveedor = buscarProveedorActivo(idProveedor);
        return new ServiciosProveedorResponse(
                proveedor.getId(),
                proveedor.getNombre(),
                internetRepository.findByProveedorIdAndActivoTrueOrderByVelocidadAsc(idProveedor).stream()
                        .map(mapper::toResponse)
                        .toList(),
                televisionRepository.findByProveedorIdAndActivoTrueOrderByCantidadCanalesAsc(idProveedor).stream()
                        .map(mapper::toResponse)
                        .toList(),
                telefonoRepository.findByProveedorIdAndActivoTrueOrderByMinutosAsc(idProveedor).stream()
                        .map(mapper::toResponse)
                        .toList()
        );
    }

    @Transactional(readOnly = true)
    @Cacheable(value = CacheNames.PLANES, key = "(#idProveedor == null ? 'all' : #idProveedor) + ':' + #soloVigentes")
    public List<PlanResponse> listarPlanes(Long idProveedor, boolean soloVigentes) {
        return planRepository.listarActivos(idProveedor, soloVigentes, OperationalDateTime.today()).stream()
                .map(this::toPlanResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    @Cacheable(
            value = CacheNames.PLANES_OFERTA,
            key = "#idProveedor + ':' + #idZona + ':' + #ignorarZona + ':' + #tienePrecioPromocional + ':' + #tieneVelocidadPromocional + ':' + #tienePromocionInterna + ':' + #composicion + ':' + #idPlanCampana + ':' + #soloRegular + ':' + #cantidadServicios"
    )
    public List<PlanResponse> listarPlanesOferta(
            Long idProveedor,
            Long idZona,
            boolean ignorarZona,
            Boolean tienePrecioPromocional,
            Boolean tieneVelocidadPromocional,
            Boolean tienePromocionInterna,
            ComposicionServiciosPlan composicion,
            Long idPlanCampana,
            boolean soloRegular,
            Integer cantidadServicios
    ) {
        buscarProveedorActivo(idProveedor);
        if (!ignorarZona && idZona == null) {
            throw new BadRequestException("idZona es obligatorio cuando no se ignora la zona");
        }
        if (idZona != null) {
            zonaRepository.findById(idZona)
                    .orElseThrow(() -> new NotFoundException(Zona.class, idZona));
        }

        String composicionFiltro = composicion == null ? null : composicion.name();
        return planRepository.buscarParaOferta(
                        idProveedor,
                        idZona,
                        ignorarZona,
                        tienePrecioPromocional,
                        tieneVelocidadPromocional,
                        tienePromocionInterna,
                        composicionFiltro,
                        idPlanCampana,
                        soloRegular,
                        cantidadServicios,
                        OperationalDateTime.today()
                ).stream()
                .map(this::toPlanResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    @Cacheable(value = CacheNames.ADICIONALES, key = "#idProveedor")
    public List<AdicionalResponse> listarAdicionales(Long idProveedor) {
        buscarProveedorActivo(idProveedor);
        return adicionalRepository.findByProveedorIdAndActivoTrueOrderByNombreAsc(idProveedor).stream()
                .map(mapper::toResponse)
                .toList();
    }

    @CacheEvict(value = {CacheNames.PLANES, CacheNames.PLANES_OFERTA}, allEntries = true)
    public PlanResponse actualizarPlan(Long idPlan, PlanUpdateRequest request) {
        Plan plan = planRepository.findById(idPlan)
                .orElseThrow(() -> new NotFoundException(Plan.class, idPlan));
        Proveedor proveedor = plan.getProveedor();

        mapper.updatePlan(request, plan);
        plan.setInternet(resolverInternet(request, proveedor));
        plan.setTelevision(resolverTelevision(request, proveedor, plan.getTelevision()));
        plan.setTelefono(resolverTelefono(request, proveedor));
        plan.setZona(resolverZona(request.getIdZona(), proveedor));
        plan.setCampana(planCampanaService.resolverParaPlan(
                proveedor, request.getIdPlanCampana(), request.getNombreCampanaNueva()));
        sincronizarPreciosPromocionales(plan, opcionesSolicitadas(
                request.getPreciosPromocionales(), request.getPrecioPromocional(), request.getMesesPromocionPrecio()));
        validarPromocionesPlan(plan);
        plan.setNombre(PlanEtiqueta.de(plan));
        normalizarVigencias(plan, OperationalDateTime.today());
        Set<PlanAdicional> adicionales = construirPlanAdicionales(
                plan,
                proveedor,
                Objects.requireNonNullElse(request.getAdicionales(), List.of())
        );
        plan.getAdicionales().clear();
        plan.getAdicionales().addAll(adicionales);
        return toPlanResponse(planRepository.save(plan));
    }

    @CacheEvict(value = {CacheNames.PLANES, CacheNames.PLANES_OFERTA}, allEntries = true)
    public PlanResponse desactivarPlan(Long idPlan) {
        Plan plan = planRepository.findById(idPlan)
                .orElseThrow(() -> new NotFoundException(Plan.class, idPlan));

        plan.setActivo(Boolean.FALSE);
        return toPlanResponse(planRepository.save(plan));
    }

    private Proveedor buscarProveedorActivo(Long idProveedor) {
        return proveedorRepository.findByIdAndActivoTrue(idProveedor)
                .orElseThrow(() -> new NotFoundException(Proveedor.class, idProveedor));
    }

    private void normalizarVigencias(Plan plan, LocalDate fechaActual) {
        if (plan.getVigenciaDesde() == null) {
            plan.setVigenciaDesde(fechaActual);
        }
        if (plan.getVigenciaHasta() != null && plan.getVigenciaHasta().isBefore(plan.getVigenciaDesde())) {
            throw new BadRequestException(
                    "La vigenciaHasta no puede ser menor que la vigenciaDesde",
                    null,
                    Map.of(
                            "vigenciaDesde", plan.getVigenciaDesde(),
                            "vigenciaHasta", plan.getVigenciaHasta()
                    )
            );
        }
    }

    private Zona resolverZona(Long idZona, Proveedor proveedor) {
        if (idZona == null) {
            return null;
        }
        Zona zona = zonaRepository.findById(idZona)
                .orElseThrow(() -> new NotFoundException(Zona.class, idZona));
        if (!zona.getProveedor().getId().equals(proveedor.getId())) {
            throw new BadRequestException(
                    "La zona no pertenece al proveedor del plan",
                    null,
                    Map.of(
                            "idZona", idZona,
                            "idProveedorPlan", proveedor.getId(),
                            "idProveedorZona", zona.getProveedor().getId()
                    )
            );
        }
        return zona;
    }

    private void validarPromocionesPlan(Plan plan) {
        for (PlanPrecioPromocional opcion : plan.preciosPromocionalesActivos()) {
            validarPromocionPrecio(plan.getPrecio(), opcion.getPrecio(), opcion.getMeses());
        }
        Integer velocidadBase = plan.getInternet() == null ? null : plan.getInternet().getVelocidad();
        validarPromocionVelocidad(velocidadBase, plan.getVelocidadPromocional(), plan.getMesesPromocionVelocidad());
    }

    private void validarPromocionPrecio(BigDecimal precio, BigDecimal precioPromocional, Integer mesesPromocionPrecio) {
        if (precioPromocional == null && mesesPromocionPrecio == null) {
            return;
        }
        if (precioPromocional == null || mesesPromocionPrecio == null) {
            throw new BadRequestException(
                    "La promocion de precio requiere precioPromocional y mesesPromocionPrecio",
                    null,
                    Map.of(
                            "precioPromocional", precioPromocional,
                            "mesesPromocionPrecio", mesesPromocionPrecio
                    )
            );
        }
        if (precioPromocional.compareTo(precio) >= 0) {
            throw new BadRequestException(
                    "El precioPromocional debe ser menor al precio regular",
                    null,
                    Map.of(
                            "precio", precio,
                            "precioPromocional", precioPromocional
                    )
            );
        }
    }

    private void validarPromocionVelocidad(Integer velocidadBase, Integer velocidadPromocional, Integer mesesPromocionVelocidad) {
        if (velocidadPromocional == null && mesesPromocionVelocidad == null) {
            return;
        }
        if (velocidadBase == null) {
            throw new BadRequestException(
                    "La promocion de velocidad requiere que el plan tenga internet",
                    null,
                    null
            );
        }
        if (velocidadPromocional == null || mesesPromocionVelocidad == null) {
            throw new BadRequestException(
                    "La promocion de velocidad requiere velocidadPromocional y mesesPromocionVelocidad",
                    null,
                    Map.of(
                            "velocidadPromocional", velocidadPromocional,
                            "mesesPromocionVelocidad", mesesPromocionVelocidad
                    )
            );
        }
        if (velocidadPromocional <= velocidadBase) {
            throw new BadRequestException(
                    "La velocidadPromocional debe ser mayor a la velocidad regular",
                    null,
                    Map.of(
                            "velocidad", velocidadBase,
                            "velocidadPromocional", velocidadPromocional
                    )
            );
        }
    }

    private Internet resolverInternet(PlanRequest request, Proveedor proveedor) {
        if (request.getInternet() == null) {
            return null;
        }

        return internetRepository.findByProveedorIdAndVelocidadAndUnidadAndTecnologiaAndActivoTrue(
                        proveedor.getId(),
                        request.getInternet().getVelocidad(),
                        request.getInternet().getUnidad(),
                        request.getInternet().getTecnologia()
                )
                .orElseGet(() -> {
                    Internet internet = mapper.toEntity(request.getInternet());
                    internet.setProveedor(proveedor);
                    internet.setActivo(Boolean.TRUE);
                    return internetRepository.save(internet);
                });
    }

    private Internet resolverInternet(PlanUpdateRequest request, Proveedor proveedor) {
        if (request.getInternet() == null) {
            return null;
        }

        return internetRepository.findByProveedorIdAndVelocidadAndUnidadAndTecnologiaAndActivoTrue(
                        proveedor.getId(),
                        request.getInternet().getVelocidad(),
                        request.getInternet().getUnidad(),
                        request.getInternet().getTecnologia()
                )
                .orElseGet(() -> {
                    Internet internet = mapper.toEntity(request.getInternet());
                    internet.setProveedor(proveedor);
                    internet.setActivo(Boolean.TRUE);
                    return internetRepository.save(internet);
                });
    }

    private Television resolverTelevision(PlanRequest request, Proveedor proveedor) {
        if (request.getTelevision() == null) {
            return null;
        }

        return televisionRepository.findByProveedorIdAndNombreIgnoreCaseAndCantidadCanalesAndActivoTrue(
                        proveedor.getId(),
                        request.getTelevision().getNombre(),
                        request.getTelevision().getCantidadCanales()
                )
                .orElseGet(() -> {
                    Television television = mapper.toEntity(request.getTelevision());
                    television.setProveedor(proveedor);
                    television.setActivo(Boolean.TRUE);
                    return televisionRepository.save(television);
                });
    }

    private Television resolverTelevision(PlanUpdateRequest request, Proveedor proveedor, Television televisionActual) {
        TelevisionRequest televisionRequest = request.getTelevision();
        if (televisionRequest == null) {
            return null;
        }

        if (televisionActual != null
                && televisionActual.getCantidadCanales() != null
                && Objects.equals(televisionActual.getCantidadCanales(), televisionRequest.getCantidadCanales())
                && televisionActual.getNombre() != null
                && televisionActual.getNombre().equalsIgnoreCase(televisionRequest.getNombre())) {
            televisionActual.setNombre(televisionRequest.getNombre());
            return televisionRepository.save(televisionActual);
        }

        return televisionRepository.findByProveedorIdAndNombreIgnoreCaseAndCantidadCanalesAndActivoTrue(
                        proveedor.getId(),
                        televisionRequest.getNombre(),
                        televisionRequest.getCantidadCanales()
                )
                .orElseGet(() -> {
                    Television television = mapper.toEntity(televisionRequest);
                    television.setProveedor(proveedor);
                    television.setActivo(Boolean.TRUE);
                    return televisionRepository.save(television);
                });
    }

    private Telefono resolverTelefono(PlanRequest request, Proveedor proveedor) {
        TelefonoRequest telefonoRequest = request.getTelefono();
        if (telefonoRequest == null) {
            return null;
        }

        return telefonoRepository.findByProveedorIdAndMinutosAndDescripcionIgnoreCaseAndActivoTrue(
                        proveedor.getId(),
                        telefonoRequest.getMinutos(),
                        telefonoRequest.getDescripcion()
                )
                .orElseGet(() -> {
                    Telefono telefono = mapper.toEntity(telefonoRequest);
                    telefono.setProveedor(proveedor);
                    telefono.setActivo(Boolean.TRUE);
                    return telefonoRepository.save(telefono);
                });
    }

    private Telefono resolverTelefono(PlanUpdateRequest request, Proveedor proveedor) {
        TelefonoRequest telefonoRequest = request.getTelefono();
        if (telefonoRequest == null) {
            return null;
        }

        return telefonoRepository.findByProveedorIdAndMinutosAndDescripcionIgnoreCaseAndActivoTrue(
                        proveedor.getId(),
                        telefonoRequest.getMinutos(),
                        telefonoRequest.getDescripcion()
                )
                .orElseGet(() -> {
                    Telefono telefono = mapper.toEntity(telefonoRequest);
                    telefono.setProveedor(proveedor);
                    telefono.setActivo(Boolean.TRUE);
                    return telefonoRepository.save(telefono);
                });
    }

    private Set<PlanAdicional> construirPlanAdicionales(
            Plan plan,
            Proveedor proveedor,
            List<PlanAdicionalRequest> adicionalesRequest
    ) {
        if (adicionalesRequest.isEmpty()) {
            return new HashSet<>();
        }

        Set<Long> ids = new HashSet<>();
        Set<PlanAdicional> adicionales = new HashSet<>();
        for (PlanAdicionalRequest adicionalRequest : adicionalesRequest) {
            if (!ids.add(adicionalRequest.getIdAdicional())) {
                throw new ConflictException(
                        "No se puede repetir el mismo adicional dentro del plan",
                        null,
                        Map.of("idAdicional", adicionalRequest.getIdAdicional())
                );
            }

            Adicional adicional = adicionalRepository.findByIdAndActivoTrue(adicionalRequest.getIdAdicional())
                    .orElseThrow(() -> new NotFoundException(Adicional.class, adicionalRequest.getIdAdicional()));

            if (!adicional.getProveedor().getId().equals(proveedor.getId())) {
                throw new BadRequestException(
                        "El adicional no pertenece al proveedor del plan",
                        null,
                        Map.of(
                                "idAdicional", adicionalRequest.getIdAdicional(),
                                "idProveedorPlan", proveedor.getId(),
                                "idProveedorAdicional", adicional.getProveedor().getId()
                        )
                );
            }

            PlanAdicional planAdicional = PlanAdicional.builder()
                    .plan(plan)
                    .adicional(adicional)
                    .cantidadIncluida(adicionalRequest.getCantidadIncluida())
                    .permiteCompraAdicional(adicionalRequest.getPermiteCompraAdicional())
                    .cantidadMaximaAdicional(adicionalRequest.getCantidadMaximaAdicional())
                    .activo(Boolean.TRUE)
                    .build();
            adicionales.add(planAdicional);
        }

        planAdicionalRepository.saveAll(adicionales);
        return adicionales;
    }

    /**
     * Opciones pedidas por el cliente. Si no manda la lista (frontend anterior), se toma el par
     * precioPromocional/mesesPromocionPrecio como única opción.
     */
    private List<PlanPrecioPromocionalRequest> opcionesSolicitadas(
            List<PlanPrecioPromocionalRequest> opciones,
            BigDecimal precioPromocional,
            Integer mesesPromocionPrecio
    ) {
        if (opciones != null) {
            return opciones;
        }
        if (precioPromocional == null && mesesPromocionPrecio == null) {
            return List.of();
        }
        if (precioPromocional == null || mesesPromocionPrecio == null) {
            throw new BadRequestException(
                    "La promocion de precio requiere precioPromocional y mesesPromocionPrecio",
                    null,
                    Map.of()
            );
        }
        return List.of(new PlanPrecioPromocionalRequest(null, precioPromocional, mesesPromocionPrecio));
    }

    /**
     * Deja activas exactamente las opciones pedidas. Las que salen se desactivan (no se borran:
     * los leads las referencian). Una opción existente con valores cambiados se reemplaza por una nueva,
     * para que la FK del lead siga apuntando a lo que realmente se vendió.
     */
    private void sincronizarPreciosPromocionales(Plan plan, List<PlanPrecioPromocionalRequest> solicitadas) {
        List<PlanPrecioPromocional> activas = new ArrayList<>(plan.preciosPromocionalesActivos());
        Set<String> vistas = new HashSet<>();
        List<PlanPrecioPromocional> resultado = new ArrayList<>();

        for (PlanPrecioPromocionalRequest pedida : solicitadas) {
            BigDecimal precio = pedida.getPrecio().setScale(2, java.math.RoundingMode.HALF_UP);
            String clave = precio.toPlainString() + "|" + pedida.getMeses();
            if (!vistas.add(clave)) {
                throw new ConflictException(
                        "No se puede repetir la misma opcion de precio promocional en el plan",
                        null,
                        Map.of("precio", precio, "meses", pedida.getMeses())
                );
            }
            PlanPrecioPromocional existente = activas.stream()
                    .filter(o -> o.getPrecio().compareTo(precio) == 0 && o.getMeses().equals(pedida.getMeses()))
                    .findFirst()
                    .orElse(null);
            if (existente == null) {
                existente = PlanPrecioPromocional.builder()
                        .plan(plan)
                        .precio(precio)
                        .meses(pedida.getMeses())
                        .activo(Boolean.TRUE)
                        .build();
                plan.getPreciosPromocionales().add(existente);
            } else {
                activas.remove(existente);
            }
            existente.setOrden(resultado.size());
            resultado.add(existente);
        }
        activas.forEach(o -> o.setActivo(Boolean.FALSE));

        // Espejo de compatibilidad (columnas viejas) con la primera opción. Se elimina en la Fase 5 del rework 69.
        PlanPrecioPromocional primera = resultado.isEmpty() ? null : resultado.get(0);
        plan.setPrecioPromocional(primera == null ? null : primera.getPrecio());
        plan.setMesesPromocionPrecio(primera == null ? null : primera.getMeses());
    }

    private PlanResponse toPlanResponse(Plan plan) {
        var internet = plan.getInternet();
        var television = plan.getTelevision();
        var telefono = plan.getTelefono();
        List<PlanPrecioPromocionalResponse> opciones = plan.preciosPromocionalesActivos().stream()
                .map(o -> new PlanPrecioPromocionalResponse(o.getId(), o.getPrecio(), o.getMeses()))
                .toList();
        PlanPrecioPromocionalResponse primera = opciones.isEmpty() ? null : opciones.get(0);
        return PlanResponse.builder()
                .id(plan.getId())
                .nombre(PlanEtiqueta.de(plan))
                .idPlanCampana(plan.getCampana() == null ? null : plan.getCampana().getId())
                .nombreCampana(plan.getCampana() == null ? null : plan.getCampana().getNombre())
                .cantidadServicios(plan.cantidadServicios())
                .precio(plan.getPrecio())
                .preciosPromocionales(opciones)
                .precioPromocional(primera == null ? null : primera.getPrecio())
                .mesesPromocionPrecio(primera == null ? null : primera.getMeses())
                .vigenciaDesde(plan.getVigenciaDesde())
                .vigenciaHasta(plan.getVigenciaHasta())
                .idProveedor(plan.getProveedor().getId())
                .nombreProveedor(plan.getProveedor().getNombre())
                .internetVelocidad(internet == null ? null : internet.getVelocidad())
                .internetUnidad(internet == null ? null : internet.getUnidad())
                .internetTecnologia(internet == null ? null : internet.getTecnologia())
                .velocidadPromocional(plan.getVelocidadPromocional())
                .mesesPromocionVelocidad(plan.getMesesPromocionVelocidad())
                .televisionNombre(television == null ? null : television.getNombre())
                .televisionCanales(television == null ? null : television.getCantidadCanales())
                .telefonoMinutos(telefono == null ? null : telefono.getMinutos())
                .telefonoDescripcion(telefono == null ? null : telefono.getDescripcion())
                .idZona(plan.getZona() == null ? null : plan.getZona().getId())
                .nombreZona(plan.getZona() == null ? null : plan.getZona().getNombre())
                .adicionales(plan.getAdicionales().stream()
                        .map(mapper::toResponse)
                        .sorted(Comparator.comparing(PlanAdicionalResponse::getNombreAdicional, String.CASE_INSENSITIVE_ORDER))
                        .toList())
                .activo(plan.getActivo())
                .build();
    }
}
