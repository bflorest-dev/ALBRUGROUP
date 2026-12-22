package pe.albrugroup.rrhh_service.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import pe.albrugroup.rrhh_service.entity.Contrato;
import pe.albrugroup.rrhh_service.entity.enums.CategoriaPersonal;
import pe.albrugroup.rrhh_service.entity.enums.EstadoOperativo;
import pe.albrugroup.rrhh_service.entity.enums.PuestoTrabajo;
import pe.albrugroup.rrhh_service.repository.projection.EmpleadoRolProjection;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface ContratoRepository extends JpaRepository<Contrato, Long> {

    Page<Contrato> findByEmpleadoId(Long empleadoId, Pageable pageable);

    boolean existsByEmpleadoId(Long empleadoId);

    @Query("""
            SELECT c
            FROM Contrato c
            JOIN FETCH c.empleado e
            JOIN FETCH e.persona
            LEFT JOIN FETCH e.empresaContratista
            WHERE c.fechaInicio <= :hasta
              AND (c.fechaFin IS NULL OR c.fechaFin >= :desde)
            ORDER BY e.id ASC, c.fechaInicio ASC
            """)
    List<Contrato> findContratosSolapadosConPeriodo(@Param("desde") LocalDate desde,
                                                    @Param("hasta") LocalDate hasta);

    @Query("""
            SELECT c
            FROM Contrato c
            WHERE c.empleado.id IN :empleadoIds
              AND c.fechaInicio <= :hasta
              AND (c.fechaFin IS NULL OR c.fechaFin >= :desde)
              AND (c.fechaFin IS NULL OR c.fechaFin >= c.fechaInicio)
            """)
    List<Contrato> findContratosValidosEnPeriodoByEmpleados(@Param("empleadoIds") List<Long> empleadoIds,
                                                            @Param("desde") LocalDate desde,
                                                            @Param("hasta") LocalDate hasta);

    @Query("SELECT MIN(c.fechaInicio) FROM Contrato c WHERE c.empleado.id = :empleadoId")
    Optional<LocalDate> findPrimerInicioContratoByEmpleadoId(@Param("empleadoId") Long empleadoId);

    @Query("SELECT c FROM Contrato c WHERE c.empleado.id = :empleadoId AND c.fechaInicio <= :fechaActual " +
            "AND (c.fechaFin IS NULL OR c.fechaFin >= :fechaActual)")
    Optional<Contrato> findContratoVigenteByEmpleadoId(@Param("empleadoId") Long empleadoId,
                                                       @Param("fechaActual") LocalDate fechaActual);
    @Query("SELECT c FROM Contrato c WHERE c.id = :contratoId AND c.fechaInicio <= :fechaActual " +
            "AND (c.fechaFin IS NULL OR c.fechaFin >= :fechaActual)")
    Optional<Contrato> findContratoVigenteById(@Param("contratoId") Long contratoId,
                                               @Param("fechaActual") LocalDate fechaActual);

    @Query("SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END " +
            "FROM Contrato c WHERE c.empleado.id = :empleadoId " +
            "AND c.fechaInicio > :fechaInicio")
    boolean existenContratosFuturos(@Param("empleadoId") Long empleadoId,
                                    @Param("fechaInicio") LocalDate fechaInicio);
    @Query("SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END " +
            "FROM Contrato c WHERE c.empleado.id = :empleadoId " +
            "AND ((c.fechaInicio BETWEEN :inicio AND :fin) " +
            "OR (c.fechaFin BETWEEN :inicio AND :fin) " +
            "OR (c.fechaInicio <= :inicio AND (c.fechaFin >= :fin OR c.fechaFin IS NULL)))")
    boolean existeSolapamientoContratos(@Param("empleadoId") Long empleadoId,
                                        @Param("inicio") LocalDate inicio,
                                        @Param("fin") LocalDate fin);

    @Query("""
            SELECT c
            FROM Contrato c
            WHERE c.empleado.id = :empleadoId
              AND c.id <> :contratoId
              AND c.fechaInicio <= :hasta
              AND (c.fechaFin IS NULL OR c.fechaFin >= :desde)
            ORDER BY c.fechaInicio DESC
            """)
    List<Contrato> findContratosSolapadosExceptoId(@Param("empleadoId") Long empleadoId,
                                                   @Param("contratoId") Long contratoId,
                                                   @Param("desde") LocalDate desde,
                                                   @Param("hasta") LocalDate hasta);

    @Query("""
            SELECT c
            FROM Contrato c
            WHERE c.empleado.id = :empleadoId
              AND c.id <> :contratoId
              AND (c.fechaFin IS NULL OR c.fechaFin >= :desde)
            ORDER BY c.fechaInicio DESC
            """)
    List<Contrato> findContratosSolapadosExceptoIdSinFechaFin(@Param("empleadoId") Long empleadoId,
                                                              @Param("contratoId") Long contratoId,
                                                              @Param("desde") LocalDate desde);

    @Query("""
            SELECT
                e.id AS idEmpleado,
                p.nombres AS nombres,
                p.apellidos AS apellidos,
                p.numeroDocumento AS numeroDocumento,
                p.celularPersonal AS celularPersonal,
                p.correoPersonal AS correoPersonal,
                c.categoriaPersonal AS categoriaPersonal,
                c.puestoTrabajo AS puestoTrabajo,
                e.estadoOperativo AS estadoOperativo,
                ec.nombre AS empresaContratista,
                ec.id AS idEmpresaContratista
            FROM Contrato c
            JOIN c.empleado e
            JOIN e.persona p
            LEFT JOIN e.empresaContratista ec
            WHERE e.estadoOperativo = :estadoOperativo
              AND c.fechaInicio <= :fechaActual
              AND (c.fechaFin IS NULL OR c.fechaFin >= :fechaActual)
              AND c.puestoTrabajo IN :puestosTrabajo
            ORDER BY p.nombres ASC, p.apellidos ASC
            """)
    List<EmpleadoRolProjection> findEmpleadosActivosByPuestosTrabajo(@Param("estadoOperativo") EstadoOperativo estadoOperativo,
                                                                     @Param("fechaActual") LocalDate fechaActual,
                                                                     @Param("puestosTrabajo") List<PuestoTrabajo> puestosTrabajo);

    @Query("""
            SELECT
                e.id AS idEmpleado,
                p.nombres AS nombres,
                p.apellidos AS apellidos,
                p.numeroDocumento AS numeroDocumento,
                p.celularPersonal AS celularPersonal,
                p.correoPersonal AS correoPersonal,
                c.categoriaPersonal AS categoriaPersonal,
                c.puestoTrabajo AS puestoTrabajo,
                e.estadoOperativo AS estadoOperativo,
                ec.nombre AS empresaContratista,
                ec.id AS idEmpresaContratista
            FROM Contrato c
            JOIN c.empleado e
            JOIN e.persona p
            LEFT JOIN e.empresaContratista ec
            WHERE e.estadoOperativo = :estadoOperativo
              AND c.fechaInicio <= :fechaActual
              AND (c.fechaFin IS NULL OR c.fechaFin >= :fechaActual)
              AND c.categoriaPersonal IN :categoriasPersonal
            ORDER BY p.nombres ASC, p.apellidos ASC
            """)
    List<EmpleadoRolProjection> findEmpleadosActivosByCategoriasPersonal(
            @Param("estadoOperativo") EstadoOperativo estadoOperativo,
            @Param("fechaActual") LocalDate fechaActual,
            @Param("categoriasPersonal") List<CategoriaPersonal> categoriasPersonal);

    @Query("""
            SELECT
                e.id AS idEmpleado,
                p.nombres AS nombres,
                p.apellidos AS apellidos,
                p.numeroDocumento AS numeroDocumento,
                p.celularPersonal AS celularPersonal,
                p.correoPersonal AS correoPersonal,
                c.categoriaPersonal AS categoriaPersonal,
                c.puestoTrabajo AS puestoTrabajo,
                e.estadoOperativo AS estadoOperativo,
                ec.nombre AS empresaContratista,
                ec.id AS idEmpresaContratista
            FROM Contrato c
            JOIN c.empleado e
            JOIN e.persona p
            LEFT JOIN e.empresaContratista ec
            WHERE e.estadoOperativo = :estadoOperativo
              AND c.fechaInicio <= :fechaActual
              AND (c.fechaFin IS NULL OR c.fechaFin >= :fechaActual)
            ORDER BY p.nombres ASC, p.apellidos ASC
            """)
    List<EmpleadoRolProjection> findEmpleadosActivos(@Param("estadoOperativo") EstadoOperativo estadoOperativo,
                                                     @Param("fechaActual") LocalDate fechaActual);

    @Query("""
            SELECT
                e.id AS idEmpleado,
                p.nombres AS nombres,
                p.apellidos AS apellidos,
                p.numeroDocumento AS numeroDocumento,
                p.celularPersonal AS celularPersonal,
                p.correoPersonal AS correoPersonal,
                c.categoriaPersonal AS categoriaPersonal,
                c.puestoTrabajo AS puestoTrabajo,
                e.estadoOperativo AS estadoOperativo,
                ec.nombre AS empresaContratista,
                ec.id AS idEmpresaContratista
            FROM Contrato c
            JOIN c.empleado e
            JOIN e.persona p
            LEFT JOIN e.empresaContratista ec
            WHERE e.estadoOperativo = :estadoOperativo
              AND c.fechaInicio <= :fechaActual
              AND (c.fechaFin IS NULL OR c.fechaFin >= :fechaActual)
              AND e.id IN :empleadoIds
            ORDER BY p.nombres ASC, p.apellidos ASC
            """)
    List<EmpleadoRolProjection> findEmpleadosActivosByIds(@Param("estadoOperativo") EstadoOperativo estadoOperativo,
                                                          @Param("fechaActual") LocalDate fechaActual,
                                                          @Param("empleadoIds") List<Long> empleadoIds);

    @Query("""
            SELECT DISTINCT
                e.id AS idEmpleado,
                p.nombres AS nombres,
                p.apellidos AS apellidos,
                p.numeroDocumento AS numeroDocumento,
                p.celularPersonal AS celularPersonal,
                p.correoPersonal AS correoPersonal,
                c.categoriaPersonal AS categoriaPersonal,
                c.puestoTrabajo AS puestoTrabajo,
                e.estadoOperativo AS estadoOperativo,
                ec.nombre AS empresaContratista,
                ec.id AS idEmpresaContratista
            FROM Contrato c
            JOIN c.empleado e
            JOIN e.persona p
            LEFT JOIN e.empresaContratista ec
            WHERE c.fechaInicio <= :hasta
              AND (c.fechaFin IS NULL OR c.fechaFin >= :desde)
            ORDER BY p.nombres ASC, p.apellidos ASC
            """)
    List<EmpleadoRolProjection> findEmpleadosConContratoEnRango(@Param("desde") LocalDate desde,
                                                                 @Param("hasta") LocalDate hasta);

    @Query("""
            SELECT DISTINCT
                e.id AS idEmpleado,
                p.nombres AS nombres,
                p.apellidos AS apellidos,
                p.numeroDocumento AS numeroDocumento,
                p.celularPersonal AS celularPersonal,
                p.correoPersonal AS correoPersonal,
                c.categoriaPersonal AS categoriaPersonal,
                c.puestoTrabajo AS puestoTrabajo,
                e.estadoOperativo AS estadoOperativo,
                ec.nombre AS empresaContratista,
                ec.id AS idEmpresaContratista
            FROM Contrato c
            JOIN c.empleado e
            JOIN e.persona p
            LEFT JOIN e.empresaContratista ec
            WHERE c.fechaInicio <= :hasta
              AND (c.fechaFin IS NULL OR c.fechaFin >= :desde)
              AND c.puestoTrabajo IN :puestosTrabajo
            ORDER BY p.nombres ASC, p.apellidos ASC
            """)
    List<EmpleadoRolProjection> findEmpleadosConContratoEnRangoByPuestosTrabajo(
            @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta,
            @Param("puestosTrabajo") List<PuestoTrabajo> puestosTrabajo);

    @Query("""
            SELECT DISTINCT
                e.id AS idEmpleado,
                p.nombres AS nombres,
                p.apellidos AS apellidos,
                p.numeroDocumento AS numeroDocumento,
                p.celularPersonal AS celularPersonal,
                p.correoPersonal AS correoPersonal,
                c.categoriaPersonal AS categoriaPersonal,
                c.puestoTrabajo AS puestoTrabajo,
                e.estadoOperativo AS estadoOperativo,
                ec.nombre AS empresaContratista,
                ec.id AS idEmpresaContratista
            FROM Contrato c
            JOIN c.empleado e
            JOIN e.persona p
            LEFT JOIN e.empresaContratista ec
            WHERE c.fechaInicio <= :hasta
              AND (c.fechaFin IS NULL OR c.fechaFin >= :desde)
              AND c.categoriaPersonal IN :categoriasPersonal
            ORDER BY p.nombres ASC, p.apellidos ASC
            """)
    List<EmpleadoRolProjection> findEmpleadosConContratoEnRangoByCategoriasPersonal(
            @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta,
            @Param("categoriasPersonal") List<CategoriaPersonal> categoriasPersonal);

    @Query("""
            SELECT DISTINCT
                e.id AS idEmpleado,
                p.nombres AS nombres,
                p.apellidos AS apellidos,
                p.numeroDocumento AS numeroDocumento,
                p.celularPersonal AS celularPersonal,
                p.correoPersonal AS correoPersonal,
                c.categoriaPersonal AS categoriaPersonal,
                c.puestoTrabajo AS puestoTrabajo,
                e.estadoOperativo AS estadoOperativo,
                ec.nombre AS empresaContratista,
                ec.id AS idEmpresaContratista
            FROM Contrato c
            JOIN c.empleado e
            JOIN e.persona p
            LEFT JOIN e.empresaContratista ec
            WHERE c.fechaInicio <= :hasta
              AND (c.fechaFin IS NULL OR c.fechaFin >= :desde)
              AND e.id IN :empleadoIds
            ORDER BY p.nombres ASC, p.apellidos ASC
            """)
    List<EmpleadoRolProjection> findEmpleadosConContratoEnRangoByIds(@Param("desde") LocalDate desde,
                                                                      @Param("hasta") LocalDate hasta,
                                                                      @Param("empleadoIds") List<Long> empleadoIds);
}
