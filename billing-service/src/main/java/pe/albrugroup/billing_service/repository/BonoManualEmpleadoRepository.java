package pe.albrugroup.billing_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.albrugroup.billing_service.entity.BonoManualEmpleado;

import java.util.List;

public interface BonoManualEmpleadoRepository extends JpaRepository<BonoManualEmpleado, Long> {

    List<BonoManualEmpleado> findByAnioAndMes(Integer anio, Integer mes);
}
