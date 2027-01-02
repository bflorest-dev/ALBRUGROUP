package pe.albrugroup.billing_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.albrugroup.billing_service.entity.LiquidacionHorasEmpleado;

import java.util.List;
import java.util.Optional;

public interface LiquidacionHorasEmpleadoRepository extends JpaRepository<LiquidacionHorasEmpleado, Long> {

    List<LiquidacionHorasEmpleado> findByAnioAndMes(Integer anio, Integer mes);

    /**
     * Eleccion vigente de cada empleado para el periodo (anio*100+mes): la ultima registrada en ese mes o en
     * uno anterior. Asi la eleccion se hereda a los meses siguientes hasta que se cambie.
     */
    @Query("""
            select l from LiquidacionHorasEmpleado l
            where (l.anio * 100 + l.mes) = (
                select max(x.anio * 100 + x.mes) from LiquidacionHorasEmpleado x
                where x.idEmpleado = l.idEmpleado and (x.anio * 100 + x.mes) <= :periodo)
            """)
    List<LiquidacionHorasEmpleado> findVigentes(@Param("periodo") int periodo);

    Optional<LiquidacionHorasEmpleado> findByIdEmpleadoAndAnioAndMes(Long idEmpleado, Integer anio, Integer mes);
}
