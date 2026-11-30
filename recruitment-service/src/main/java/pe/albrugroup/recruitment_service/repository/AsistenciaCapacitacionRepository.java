package pe.albrugroup.recruitment_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.albrugroup.recruitment_service.entity.AsistenciaCapacitacion;
import pe.albrugroup.recruitment_service.entity.enums.EstadoAsistenciaCapacitacion;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AsistenciaCapacitacionRepository extends JpaRepository<AsistenciaCapacitacion, Long> {

    List<AsistenciaCapacitacion> findByDetalleGrupoCapacitacionIdOrderByFechaAsc(
            Long idGrupoCapacitacion
    );

    Optional<AsistenciaCapacitacion> findByDetalleIdAndFecha(Long idDetalle, LocalDate fecha);

    List<AsistenciaCapacitacion> findByDetalleIdAndFechaBetween(
            Long idDetalle,
            LocalDate desde,
            LocalDate hasta
    );

    long countByDetalleIdAndEstado(Long idDetalle, EstadoAsistenciaCapacitacion estado);
}
