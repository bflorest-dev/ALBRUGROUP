package pe.albrugroup.billing_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.albrugroup.billing_service.entity.LiquidacionHorasEmpleado;

import java.util.List;
import java.util.Optional;

public interface LiquidacionHorasEmpleadoRepository extends JpaRepository<LiquidacionHorasEmpleado, Long> {

    List<LiquidacionHorasEmpleado> findByAnioAndMes(Integer anio, Integer mes);

    Optional<LiquidacionHorasEmpleado> findByIdEmpleadoAndAnioAndMes(Long idEmpleado, Integer anio, Integer mes);
}
