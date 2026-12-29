package pe.albrugroup.lead_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import pe.albrugroup.lead_service.entity.enums.ComposicionServiciosPlan;
import pe.albrugroup.lead_service.entity.response.CampanaResponse;
import pe.albrugroup.lead_service.entity.response.PlanResponse;
import pe.albrugroup.lead_service.entity.enums.AmbitoProveedor;
import pe.albrugroup.lead_service.exception.ForbiddenException;
import pe.albrugroup.lead_service.entity.response.ProveedorResponse;

import java.util.List;
import java.util.Set;

/**
 * Aplica el filtro por equipo a los catálogos (campañas/proveedores) reutilizando los listados
 * cacheados (que se devuelven completos) y filtrándolos en memoria por los proveedores visibles
 * del usuario. Mantiene la cache intacta (clave por `activo`) sin multiplicarla por equipo.
 * Visibilidad global (ADMIN/COMMUNITY) → sin filtro (proveedorIdsVisibles == null).
 */
@Service
@RequiredArgsConstructor
public class CatalogoEquipoService {

    private final CampanaService campanaService;
    private final ProveedorService proveedorService;
    private final PlanService planService;
    private final EquipoProveedorService equipoProveedorService;
    private final EquipoCampanaService equipoCampanaService;
    private final ProveedorScopeService proveedorScopeService;

    public List<CampanaResponse> listarCampanasVisibles(Boolean activo, Long idEquipo) {
        return listarCampanasVisibles(activo, idEquipo, null);
    }

    public List<CampanaResponse> listarCampanasVisibles(Boolean activo, Long idEquipo, Long idProveedor) {
        if (idProveedor != null) {
            validarProveedorVisible(idProveedor);
            return campanaService.listarCampanasPorProveedor(idProveedor, activo);
        }
        List<CampanaResponse> todas = campanaService.listarCampanas(activo);
        Set<Long> campanasVisibles = equipoCampanaService.campanaIdsVisibles(idEquipo);
        if (campanasVisibles == null) {
            return todas;
        }
        return todas.stream()
                .filter(c -> c.getId() != null && campanasVisibles.contains(c.getId()))
                .toList();
    }

    private void validarProveedorVisible(Long idProveedor) {
        AmbitoProveedor ambito = proveedorScopeService.ambitoActual();
        if (ambito == null || proveedorScopeService.esAdministrador()) {
            return;
        }
        ProveedorScopeService.Scope scope = proveedorScopeService.resolverScope(ambito);
        if (!scope.proveedorIds().contains(idProveedor)) {
            throw new ForbiddenException("No tienes acceso al proveedor seleccionado");
        }
      }

    public List<ProveedorResponse> listarProveedoresVisibles(Boolean activo) {
        List<ProveedorResponse> todos = proveedorService.listarProveedores(activo);
        Set<Long> visibles = equipoProveedorService.proveedorIdsVisibles();
        if (visibles == null) {
            return todos;
        }
        return todos.stream()
                .filter(p -> visibles.contains(p.getId()))
                .toList();
    }

    public List<PlanResponse> listarPlanesVisibles(Long idProveedor, boolean soloVigentes) {
        Set<Long> visibles = equipoProveedorService.proveedorIdsVisibles();
        if (idProveedor != null) {
            // Proveedor específico: si no es visible para el equipo, no se devuelven planes.
            if (visibles != null && !visibles.contains(idProveedor)) {
                return List.of();
            }
            return planService.listarPlanes(idProveedor, soloVigentes);
        }
        // "Todos los planes": filtra a los proveedores del equipo (global = sin filtro).
        List<PlanResponse> todos = planService.listarPlanes(null, soloVigentes);
        if (visibles == null) {
            return todos;
        }
        return todos.stream()
                .filter(p -> p.getIdProveedor() != null && visibles.contains(p.getIdProveedor()))
                .toList();
    }

    public List<PlanResponse> listarPlanesOfertaVisibles(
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
        Set<Long> visibles = equipoProveedorService.proveedorIdsVisibles();
        if (visibles != null && !visibles.contains(idProveedor)) {
            return List.of();
        }
        return planService.listarPlanesOferta(
                idProveedor,
                idZona,
                ignorarZona,
                tienePrecioPromocional,
                tieneVelocidadPromocional,
                tienePromocionInterna,
                composicion,
                idPlanCampana,
                soloRegular,
                cantidadServicios
        );
    }
}
