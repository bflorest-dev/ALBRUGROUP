package pe.albrugroup.recruitment_service.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import pe.albrugroup.recruitment_service.entity.Postulacion;
import pe.albrugroup.recruitment_service.entity.request.PageRequest;

public interface PostulacionRepositoryCustom {

    Page<Postulacion> findAllForSupervisor(Specification<Postulacion> specification, PageRequest pageRequest);
}
