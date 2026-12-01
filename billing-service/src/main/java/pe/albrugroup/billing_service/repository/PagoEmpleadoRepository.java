package pe.albrugroup.billing_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.albrugroup.billing_service.entity.PagoEmpleado;

import java.util.List;
import java.util.Optional;

public interface PagoEmpleadoRepository extends JpaRepository<PagoEmpleado, Long> {

    Optional<PagoEmpleado> findByIdEmpleadoAndAnioAndMes(Long idEmpleado, Integer anio, Integer mes);

    List<PagoEmpleado> findByAnioAndMes(Integer anio, Integer mes);
}
