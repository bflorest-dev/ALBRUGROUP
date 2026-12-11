package pe.albrugroup.rrhh_service.repository;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import pe.albrugroup.rrhh_service.entity.Empleado;
import pe.albrugroup.rrhh_service.entity.enums.Banco;
import pe.albrugroup.rrhh_service.entity.enums.Distrito;
import pe.albrugroup.rrhh_service.entity.enums.EstadoOperativo;
import pe.albrugroup.rrhh_service.entity.enums.Origen;

import java.util.List;
import java.util.Optional;

@Repository
public interface EmpleadoRepository extends JpaRepository<Empleado, Long> {

    @Query(value = """
            SELECT e FROM Empleado e
            JOIN e.persona p
            WHERE (:estadoOperativo IS NULL OR e.estadoOperativo = :estadoOperativo)
              AND (:distrito IS NULL OR p.distrito = :distrito)
              AND (:banco IS NULL OR e.banco = :banco)
              AND (:idEmpresaContratista IS NULL OR e.empresaContratista.id = :idEmpresaContratista)
              AND (:origen IS NULL OR e.origen = :origen)
              AND (:dni IS NULL OR p.numeroDocumento = :dni)
              AND (:celular IS NULL OR p.celularPersonal = :celular)
              AND (:q IS NULL OR :q = '' OR
                    LOWER(p.nombres) LIKE LOWER(CONCAT('%', :q, '%')) OR
                    LOWER(p.apellidos) LIKE LOWER(CONCAT('%', :q, '%'))
                  )
    """, countQuery = """
            SELECT COUNT(e) FROM Empleado e
            JOIN e.persona p
            WHERE (:estadoOperativo IS NULL OR e.estadoOperativo = :estadoOperativo)
              AND (:distrito IS NULL OR p.distrito = :distrito)
              AND (:banco IS NULL OR e.banco = :banco)
              AND (:idEmpresaContratista IS NULL OR e.empresaContratista.id = :idEmpresaContratista)
              AND (:origen IS NULL OR e.origen = :origen)
              AND (:dni IS NULL OR p.numeroDocumento = :dni)
              AND (:celular IS NULL OR p.celularPersonal = :celular)
              AND (:q IS NULL OR :q = '' OR
                    LOWER(p.nombres) LIKE LOWER(CONCAT('%', :q, '%')) OR
                    LOWER(p.apellidos) LIKE LOWER(CONCAT('%', :q, '%'))
                  )
    """)
    Page<Empleado> getEmpleados(@Param("q") String q, @Param("dni") String dni, @Param("celular") String celular,
                                 @Param("distrito") Distrito distrito, @Param("banco") Banco banco,
                                 @Param("idEmpresaContratista") Long idEmpresaContratista,
                                 @Param("origen") Origen origen,
                                 @Param("estadoOperativo") EstadoOperativo estadoOperativo, Pageable pageable);
    /** Empleos de una persona (uno por empresa contratista). */
    List<Empleado> findByPersonaIdOrderByIdAsc(Long personaId);

    Optional<Empleado> findByPersonaIdAndEmpresaContratistaId(Long personaId, Long empresaContratistaId);

    /** Empleo de una persona (por documento) en una empresa. */
    @Query("SELECT e FROM Empleado e WHERE e.persona.numeroDocumento = :numeroDocumento " +
            "AND e.empresaContratista.id = :idEmpresaContratista")
    Optional<Empleado> findByNumeroDocumentoAndEmpresa(@Param("numeroDocumento") String numeroDocumento,
                                                       @Param("idEmpresaContratista") Long idEmpresaContratista);

    @Query("SELECT e FROM Empleado e JOIN e.persona p WHERE " +
            "LOWER(p.nombres) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(p.apellidos) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(p.numeroDocumento) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(p.celularPersonal) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(p.correoPersonal) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(e.celularCorporativo) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(e.correoCorporativo) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(p.direccion) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(CAST(p.distrito AS string)) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(CAST(e.banco AS string)) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(e.cuentaBancaria) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(e.cuentaInterbancaria) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR " +
            "LOWER(CAST(e.estadoOperativo AS string)) LIKE LOWER(CONCAT('%', :searchTerm, '%'))")
    Page<Empleado> busquedaUniversal(@Param("searchTerm") String searchTerm, Pageable pageable);
    @Query("SELECT e FROM Empleado e WHERE e.estadoOperativo = 'ACTIVO'")
    List<Empleado> findEmpleadosActivos();
    @Query("SELECT e FROM Empleado e JOIN e.persona p WHERE LOWER(p.nombres) LIKE LOWER(CONCAT('%', :termino, '%')) " +
            "OR LOWER(p.apellidos) LIKE LOWER(CONCAT('%', :termino, '%'))")
    List<Empleado> findByNombresOrApellidosContaining(@Param("termino") String termino);

}
