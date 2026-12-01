package pe.albrugroup.billing_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.albrugroup.billing_service.entity.BonoManualEmpleado;
import pe.albrugroup.billing_service.entity.enums.TipoBono;

import java.util.List;
import java.util.Optional;

public interface BonoManualEmpleadoRepository extends JpaRepository<BonoManualEmpleado, Long> {

    List<BonoManualEmpleado> findByAnioAndMes(Integer anio, Integer mes);

    Optional<BonoManualEmpleado> findByIdEmpleadoAndAnioAndMesAndTipoBono(
            Long idEmpleado, Integer anio, Integer mes, TipoBono tipoBono);
}
