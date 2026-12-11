package pe.albrugroup.billing_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.albrugroup.billing_service.entity.PlanillaGeneral;
import pe.albrugroup.billing_service.entity.enums.TipoPlanilla;

import java.util.List;
import java.util.Optional;

public interface PlanillaGeneralRepository extends JpaRepository<PlanillaGeneral, Long> {

    Optional<PlanillaGeneral> findByAnioAndMesAndTipoPlanillaAndIdEmpresaContratista(
            Integer anio, Integer mes, TipoPlanilla tipoPlanilla, Long idEmpresaContratista);

    List<PlanillaGeneral> findByAnioAndMesAndTipoPlanillaOrderByEmpresaContratistaAsc(
            Integer anio, Integer mes, TipoPlanilla tipoPlanilla);

    /** La planilla del periodo en la que esta el empleo (cada empleo esta en la planilla de su empresa). */
    @Query("""
            SELECT DISTINCT g FROM PlanillaGeneral g JOIN g.empleados e
             WHERE g.anio = :anio AND g.mes = :mes AND g.tipoPlanilla = :tipo
               AND e.idEmpleado = :idEmpleado
            """)
    Optional<PlanillaGeneral> findPlanillaDelEmpleado(@Param("anio") Integer anio,
                                                      @Param("mes") Integer mes,
                                                      @Param("tipo") TipoPlanilla tipo,
                                                      @Param("idEmpleado") Long idEmpleado);
}
