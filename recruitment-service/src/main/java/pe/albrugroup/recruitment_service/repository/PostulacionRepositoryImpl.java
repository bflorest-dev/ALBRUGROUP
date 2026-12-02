package pe.albrugroup.recruitment_service.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.jpa.domain.Specification;
import pe.albrugroup.recruitment_service.entity.GestionReclutamiento;
import pe.albrugroup.recruitment_service.entity.Postulacion;
import pe.albrugroup.recruitment_service.entity.request.PageRequest;

import java.time.LocalDateTime;
import java.util.List;

public class PostulacionRepositoryImpl implements PostulacionRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<Postulacion> findAllForSupervisor(
            Specification<Postulacion> specification,
            PageRequest pageRequest
    ) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        CriteriaQuery<Postulacion> query = builder.createQuery(Postulacion.class);
        Root<Postulacion> root = query.from(Postulacion.class);
        root.fetch("postulante", JoinType.INNER);
        root.fetch("ofertaLaboral", JoinType.LEFT);

        Predicate predicate = specification == null ? null : specification.toPredicate(root, query, builder);
        if (predicate != null) {
            query.where(predicate);
        }

        Subquery<LocalDateTime> ultimaGestion = query.subquery(LocalDateTime.class);
        Root<GestionReclutamiento> gestion = ultimaGestion.from(GestionReclutamiento.class);
        ultimaGestion.select(gestion.get("ultimaGestionAt"));
        ultimaGestion.where(builder.equal(gestion.get("postulacionId"), root.get("id")));

        Expression<Integer> nulosAlFinal = builder.<Integer>selectCase()
                .when(builder.isNull(ultimaGestion), 1)
                .otherwise(0);
        Order ordenGestion = "asc".equalsIgnoreCase(pageRequest.getDirection())
                ? builder.asc(ultimaGestion)
                : builder.desc(ultimaGestion);
        query.orderBy(builder.asc(nulosAlFinal), ordenGestion, builder.desc(root.get("id")));

        int offset = pageRequest.getPageNumber() * pageRequest.getPageSize();
        TypedQuery<Postulacion> typedQuery = entityManager.createQuery(query)
                .setFirstResult(offset)
                .setMaxResults(pageRequest.getPageSize());
        List<Postulacion> content = typedQuery.getResultList();

        CriteriaQuery<Long> countQuery = builder.createQuery(Long.class);
        Root<Postulacion> countRoot = countQuery.from(Postulacion.class);
        Predicate countPredicate = specification == null ? null : specification.toPredicate(countRoot, countQuery, builder);
        countQuery.select(builder.countDistinct(countRoot));
        if (countPredicate != null) {
            countQuery.where(countPredicate);
        }
        long total = entityManager.createQuery(countQuery).getSingleResult();

        return new PageImpl<>(
                content,
                org.springframework.data.domain.PageRequest.of(pageRequest.getPageNumber(), pageRequest.getPageSize()),
                total
        );
    }
}
