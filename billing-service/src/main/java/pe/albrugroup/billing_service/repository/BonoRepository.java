package pe.albrugroup.billing_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import pe.albrugroup.billing_service.entity.Bono;

import java.util.List;

public interface BonoRepository extends JpaRepository<Bono, Long> {

    /** Catalogo completo con su config cargada de una, para armar la configuracion en memoria. */
    @Query("select distinct b from Bono b left join fetch b.configs")
    List<Bono> findAllConConfig();
}
