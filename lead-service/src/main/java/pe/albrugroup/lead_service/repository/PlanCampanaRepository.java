package pe.albrugroup.lead_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.albrugroup.lead_service.entity.PlanCampana;

import java.util.List;
import java.util.Optional;

public interface PlanCampanaRepository extends JpaRepository<PlanCampana, Long> {

    @Query("""
            select c from PlanCampana c
            join fetch c.proveedor pr
            where (:idProveedor is null or pr.id = :idProveedor)
              and (:incluirInactivas = true or c.activo = true)
            order by pr.nombre asc, c.nombre asc
            """)
    List<PlanCampana> listar(@Param("idProveedor") Long idProveedor,
                             @Param("incluirInactivas") boolean incluirInactivas);

    Optional<PlanCampana> findByProveedorIdAndNombreIgnoreCase(Long idProveedor, String nombre);

    @Query("select c.id, count(p) from Plan p join p.campana c where p.activo = true group by c.id")
    List<Object[]> contarPlanesActivosPorCampana();
}
