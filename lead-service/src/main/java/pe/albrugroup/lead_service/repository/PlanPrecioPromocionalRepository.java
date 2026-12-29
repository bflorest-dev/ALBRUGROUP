package pe.albrugroup.lead_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.albrugroup.lead_service.entity.PlanPrecioPromocional;

import java.util.Optional;

public interface PlanPrecioPromocionalRepository extends JpaRepository<PlanPrecioPromocional, Long> {

    Optional<PlanPrecioPromocional> findByIdAndPlanIdAndActivoTrue(Long id, Long idPlan);
}
