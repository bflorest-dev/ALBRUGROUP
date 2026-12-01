package pe.albrugroup.billing_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.albrugroup.billing_service.entity.EmpleadoBono;

import java.util.List;

public interface EmpleadoBonoRepository extends JpaRepository<EmpleadoBono, Long> {

    /** Asignaciones activas de los empleados dados, con el bono cargado para leer su tipo. */
    @Query("select eb from EmpleadoBono eb join fetch eb.bono b "
            + "where eb.activo = true and b.activo = true and eb.idEmpleado in :empleados")
    List<EmpleadoBono> findActivasByEmpleados(@Param("empleados") List<Long> empleados);

    /** Todas las asignaciones (activas e inactivas) de un empleado, con el bono cargado. */
    @Query("select eb from EmpleadoBono eb join fetch eb.bono where eb.idEmpleado = :idEmpleado")
    List<EmpleadoBono> findByIdEmpleadoConBono(@Param("idEmpleado") Long idEmpleado);
}
