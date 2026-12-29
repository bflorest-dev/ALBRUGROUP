package pe.albrugroup.lead_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.configuration.CacheNames;
import pe.albrugroup.lead_service.entity.PlanCampana;
import pe.albrugroup.lead_service.entity.Proveedor;
import pe.albrugroup.lead_service.entity.request.PlanCampanaRequest;
import pe.albrugroup.lead_service.entity.response.PlanCampanaResponse;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.exception.ConflictException;
import pe.albrugroup.lead_service.exception.NotFoundException;
import pe.albrugroup.lead_service.repository.PlanCampanaRepository;
import pe.albrugroup.lead_service.repository.PlanRepository;
import pe.albrugroup.lead_service.repository.ProveedorRepository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Campañas de plan por proveedor. "Regular" no se registra: es un plan sin campaña. */
@Service
@Transactional
@RequiredArgsConstructor
public class PlanCampanaService {

    private final PlanCampanaRepository repository;
    private final PlanRepository planRepository;
    private final ProveedorRepository proveedorRepository;

    @Transactional(readOnly = true)
    public List<PlanCampanaResponse> listar(Long idProveedor, boolean incluirInactivas) {
        Map<Long, Long> conteo = new HashMap<>();
        for (Object[] fila : repository.contarPlanesActivosPorCampana()) {
            conteo.put((Long) fila[0], (Long) fila[1]);
        }
        return repository.listar(idProveedor, incluirInactivas).stream()
                .map(c -> toResponse(c, conteo.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @CacheEvict(value = {CacheNames.PLANES, CacheNames.PLANES_OFERTA}, allEntries = true)
    public PlanCampanaResponse crear(PlanCampanaRequest request) {
        Proveedor proveedor = proveedorRepository.findByIdAndActivoTrue(request.getIdProveedor())
                .orElseThrow(() -> new NotFoundException(Proveedor.class, request.getIdProveedor()));
        String nombre = nombreValido(request.getNombre());
        validarNoDuplicada(proveedor.getId(), nombre, null);
        PlanCampana campana = repository.save(PlanCampana.builder()
                .proveedor(proveedor)
                .nombre(nombre)
                .activo(request.getActivo() == null ? Boolean.TRUE : request.getActivo())
                .build());
        return toResponse(campana, 0L);
    }

    @CacheEvict(value = {CacheNames.PLANES, CacheNames.PLANES_OFERTA}, allEntries = true)
    public PlanCampanaResponse actualizar(Long id, PlanCampanaRequest request) {
        PlanCampana campana = buscar(id);
        if (!campana.getProveedor().getId().equals(request.getIdProveedor())) {
            throw new BadRequestException("Una campaña no puede cambiar de proveedor", null,
                    Map.of("idPlanCampana", id, "idProveedor", campana.getProveedor().getId()));
        }
        String nombre = nombreValido(request.getNombre());
        validarNoDuplicada(campana.getProveedor().getId(), nombre, id);
        campana.setNombre(nombre);
        // plan.nombre guarda la etiqueta calculada ("<CAMPAÑA> · N PLAY"): se reescribe al renombrar.
        planRepository.findByCampanaId(id).forEach(plan -> plan.setNombre(PlanEtiqueta.de(plan)));
        if (request.getActivo() != null) {
            campana.setActivo(request.getActivo());
        }
        long planes = listar(campana.getProveedor().getId(), true).stream()
                .filter(c -> c.getId().equals(id)).mapToLong(PlanCampanaResponse::getPlanesActivos).sum();
        return toResponse(repository.save(campana), planes);
    }

    @Transactional(readOnly = true)
    public Long idProveedorDe(Long idPlanCampana) {
        return buscar(idPlanCampana).getProveedor().getId();
    }

    /**
     * Campaña que se asigna a un plan al crearlo/editarlo: una nueva por nombre (o la existente con ese
     * nombre), una existente por id, o null (Regular).
     */
    public PlanCampana resolverParaPlan(Proveedor proveedor, Long idPlanCampana, String nombreCampanaNueva) {
        String nombreNuevo = PlanEtiqueta.normalizarCampana(nombreCampanaNueva);
        if (nombreNuevo != null) {
            if (PlanEtiqueta.REGULAR.equalsIgnoreCase(nombreNuevo)) {
                return null;
            }
            PlanCampana campana = repository.findByProveedorIdAndNombreIgnoreCase(proveedor.getId(), nombreNuevo)
                    .orElseGet(() -> repository.save(PlanCampana.builder()
                            .proveedor(proveedor)
                            .nombre(nombreNuevo)
                            .activo(Boolean.TRUE)
                            .build()));
            campana.setActivo(Boolean.TRUE);
            return campana;
        }
        if (idPlanCampana == null) {
            return null;
        }
        PlanCampana campana = buscar(idPlanCampana);
        if (!campana.getProveedor().getId().equals(proveedor.getId())) {
            throw new BadRequestException("La campaña no pertenece al proveedor del plan", null,
                    Map.of("idPlanCampana", idPlanCampana,
                            "idProveedorPlan", proveedor.getId(),
                            "idProveedorCampana", campana.getProveedor().getId()));
        }
        if (!Boolean.TRUE.equals(campana.getActivo())) {
            throw new BadRequestException("La campaña está inactiva", null, Map.of("idPlanCampana", idPlanCampana));
        }
        return campana;
    }

    private PlanCampana buscar(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException(PlanCampana.class, id));
    }

    private String nombreValido(String nombre) {
        String normalizado = PlanEtiqueta.normalizarCampana(nombre);
        if (normalizado == null) {
            throw new BadRequestException("El nombre de la campaña es obligatorio", null, Map.of());
        }
        if (PlanEtiqueta.REGULAR.equalsIgnoreCase(normalizado)) {
            throw new BadRequestException(
                    "\"Regular\" no se registra: es un plan sin campaña", null, Map.of());
        }
        return normalizado;
    }

    private void validarNoDuplicada(Long idProveedor, String nombre, Long idActual) {
        repository.findByProveedorIdAndNombreIgnoreCase(idProveedor, nombre)
                .filter(c -> !c.getId().equals(idActual))
                .ifPresent(c -> {
                    throw new ConflictException("Ya existe una campaña con ese nombre para el proveedor", null,
                            Map.of("idProveedor", idProveedor, "nombre", nombre, "idPlanCampana", c.getId()));
                });
    }

    private PlanCampanaResponse toResponse(PlanCampana c, long planesActivos) {
        return PlanCampanaResponse.builder()
                .id(c.getId())
                .idProveedor(c.getProveedor().getId())
                .nombreProveedor(c.getProveedor().getNombre())
                .nombre(c.getNombre())
                .activo(c.getActivo())
                .planesActivos(planesActivos)
                .build();
    }
}
