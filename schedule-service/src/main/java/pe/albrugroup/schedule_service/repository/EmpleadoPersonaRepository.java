package pe.albrugroup.schedule_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import pe.albrugroup.schedule_service.entity.EmpleadoPersona;

import java.util.List;

@Repository
public interface EmpleadoPersonaRepository extends JpaRepository<EmpleadoPersona, Long> {

    /** Los OTROS empleos de la misma persona que el empleo indicado. */
    @Query("""
            SELECT otro.idEmpleado
              FROM EmpleadoPersona propio, EmpleadoPersona otro
             WHERE propio.idEmpleado = :idEmpleado
               AND otro.idPersona = propio.idPersona
               AND otro.idEmpleado <> :idEmpleado
            """)
    List<Long> findOtrosEmpleosDeLaPersona(@Param("idEmpleado") Long idEmpleado);
}
