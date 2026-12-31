package pe.albrugroup.schedule_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.albrugroup.schedule_service.entity.Asistencia;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AsistenciaRepository extends JpaRepository<Asistencia, Long> {

    @Query("select distinct a.idEmpleado from Asistencia a where a.fecha between :desde and :hasta")
    List<Long> findIdEmpleadosConAsistenciaEntre(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);
    Optional<Asistencia> findByIdEmpleadoAndFecha(Long idEmpleado, LocalDate fecha);
    List<Asistencia> findByIdEmpleadoAndFechaBetweenOrderByFechaAsc(Long idEmpleado, LocalDate desde, LocalDate hasta);
    List<Asistencia> findByIdEmpleadoInAndFechaBetweenOrderByIdEmpleadoAscFechaAsc(List<Long> empleadoIds, LocalDate desde, LocalDate hasta);
    List<Asistencia> findByIdEmpleadoInAndFecha(List<Long> empleadoIds, LocalDate fecha);
    List<Asistencia> findByFechaAndFechaHoraIngresoIsNotNullAndFechaHoraSalidaIsNull(LocalDate fecha);

    boolean existsByIdHorarioAndFechaHoraIngresoIsNotNull(Long idHorario);

    boolean existsByIdHorario(Long idHorario);

    /** ¿El empleado tiene una entrada real registrada en {@code fecha}? */
    boolean existsByIdEmpleadoAndFechaAndFechaHoraIngresoIsNotNull(Long idEmpleado, LocalDate fecha);

    /** ¿El empleado tiene asistencia en {@code fecha} o posteriores? Guard de cambio de horario. */
    boolean existsByIdEmpleadoAndFechaGreaterThanEqual(Long idEmpleado, LocalDate fecha);
}
