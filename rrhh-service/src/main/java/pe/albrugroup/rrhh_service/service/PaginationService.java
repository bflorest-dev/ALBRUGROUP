package pe.albrugroup.rrhh_service.service;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import pe.albrugroup.rrhh_service.entity.request.PageRequest;
import pe.albrugroup.rrhh_service.exception.BadRequestException;

import java.util.Map;
import java.util.Set;

@Service
public class PaginationService {

    public Pageable toPageable(PageRequest request, Set<String> allowedSortFields) {
        return toPageable(request, allowedSortFields, Map.of());
    }

    /**
     * Igual que {@link #toPageable(PageRequest, Set)}, pero traduce el campo de orden publico
     * a la ruta real de la entidad (ej. "nombres" -> "persona.nombres").
     */
    public Pageable toPageable(PageRequest request, Set<String> allowedSortFields, Map<String, String> sortAliases) {
        validateDirection(request.getDirection());
        validateSortBy(request.getSortBy(), allowedSortFields);

        Sort.Direction direction = Sort.Direction.fromString(request.getDirection());
        String sortProperty = sortAliases.getOrDefault(request.getSortBy(), request.getSortBy());
        return org.springframework.data.domain.PageRequest.of(
                request.getPageNumber(),
                request.getPageSize(),
                Sort.by(direction, sortProperty)
        );
    }

    private void validateDirection(String direction) {
        if (!direction.equalsIgnoreCase("asc") && !direction.equalsIgnoreCase("desc")) {
            throw new BadRequestException("direction debe ser asc o desc");
        }
    }

    private void validateSortBy(String sortBy, Set<String> allowedSortFields) {
        if (!allowedSortFields.contains(sortBy)) {
            throw new BadRequestException("Campo de ordenamiento no permitido: " + sortBy);
        }
    }
}
