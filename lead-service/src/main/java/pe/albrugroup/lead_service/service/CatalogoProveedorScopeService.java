package pe.albrugroup.lead_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.configuration.CurrentUser;
import pe.albrugroup.lead_service.entity.Plan;
import pe.albrugroup.lead_service.entity.PromocionComercial;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.exception.ForbiddenException;
import pe.albrugroup.lead_service.exception.NotFoundException;
import pe.albrugroup.lead_service.repository.PlanRepository;
import pe.albrugroup.lead_service.repository.PromocionComercialRepository;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Acota el mantenimiento de catálogo (planes, promociones y sus lecturas auxiliares) a los
 * proveedores del equipo del usuario (equipo -> equipo_proveedor).
 *
 * - Visibilidad global (VER_TODOS_LOS_EQUIPOS: ADMIN/COMMUNITY) → sin restricción.
 * - Escritura: cualquier otro usuario con permiso de escritura queda acotado a sus proveedores
 *   (hoy solo SUPERVISOR_VENTAS); sin equipo/proveedores → no puede gestionar nada (fail-closed).
 * - Lectura: solo se acota a SUPERVISOR_VENTAS, para no alterar a asesores/backoffice que ya
 *   consumen estos listados con su propio scope.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogoProveedorScopeService {

    private static final String SUPERVISOR_VENTAS = "SUPERVISOR_VENTAS";

    private final CurrentUser currentUser;
    private final EquipoProveedorService equipoProveedorService;
    private final PlanRepository planRepository;
    private final PromocionComercialRepository promocionRepository;

    /** Proveedores gestionables (escritura); {@code null} = sin restricción. */
    public Set<Long> proveedoresGestionables() {
        return equipoProveedorService.proveedorIdsVisibles();
    }

    /** Proveedores visibles para lectura de mantenimiento; {@code null} = sin restricción. */
    public Set<Long> proveedoresLectura() {
        if (currentUser.tieneVisibilidadGlobalEquipos() || !currentUser.roles().contains(SUPERVISOR_VENTAS)) {
            return null;
        }
        return equipoProveedorService.proveedorIdsVisibles();
    }

    public <T> List<T> filtrarLectura(List<T> items, Function<T, Long> idProveedor) {
        Set<Long> visibles = proveedoresLectura();
        if (visibles == null) {
            return items;
        }
        return items.stream()
                .filter(item -> {
                    Long id = idProveedor.apply(item);
                    return id != null && visibles.contains(id);
                })
                .toList();
    }

    public void validarLectura(Long idProveedor) {
        Set<Long> visibles = proveedoresLectura();
        if (visibles != null && (idProveedor == null || !visibles.contains(idProveedor))) {
            throw new ForbiddenException("No tienes acceso al proveedor seleccionado", idProveedor);
        }
    }

    /** Valida que el usuario pueda crear/editar catálogo del proveedor indicado. */
    public void validarGestion(Long idProveedor) {
        Set<Long> gestionables = proveedoresGestionables();
        if (gestionables == null) {
            return;
        }
        if (idProveedor == null) {
            throw new BadRequestException("Debes indicar el proveedor");
        }
        if (!gestionables.contains(idProveedor)) {
            throw new ForbiddenException("No puedes gestionar el catálogo de este proveedor", idProveedor);
        }
    }

    public void validarGestionPlan(Long idPlan) {
        if (proveedoresGestionables() == null) {
            return;
        }
        Plan plan = planRepository.findById(idPlan)
                .orElseThrow(() -> new NotFoundException(Plan.class, idPlan));
        validarGestion(plan.getProveedor() == null ? null : plan.getProveedor().getId());
    }

    public void validarGestionPromocion(Long idPromocion) {
        if (proveedoresGestionables() == null) {
            return;
        }
        PromocionComercial promocion = promocionRepository.findById(idPromocion)
                .orElseThrow(() -> new NotFoundException(PromocionComercial.class, idPromocion));
        validarGestion(promocion.getProveedor() == null ? null : promocion.getProveedor().getId());
    }
}
