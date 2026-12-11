package pe.albrugroup.rrhh_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import pe.albrugroup.rrhh_service.entity.Persona;

import java.util.Optional;

@Repository
public interface PersonaRepository extends JpaRepository<Persona, Long> {

    Optional<Persona> findByNumeroDocumento(String numeroDocumento);
    boolean existsByCelularPersonalAndIdNot(String celularPersonal, Long id);
    boolean existsByCorreoPersonalIgnoreCaseAndIdNot(String correoPersonal, Long id);
    boolean existsByCelularPersonal(String celularPersonal);
    boolean existsByCorreoPersonalIgnoreCase(String correoPersonal);
}
