package pe.albrugroup.schedule_service.usecase;

import pe.albrugroup.schedule_service.entity.request.asistencia.ConsultaCumplimientoRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.ConsultaMonitoreoRequest;
import pe.albrugroup.schedule_service.entity.request.asistencia.MovimientoAsistenciaRequest;
import pe.albrugroup.schedule_service.entity.request.horario.RegistrarAmpliacionRequest;
import pe.albrugroup.schedule_service.entity.response.asistencia.AsistenciaMesResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleEmpleadoResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoDetalleResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.CumplimientoResumenResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.DetalleAsistenciaResponse;
import pe.albrugroup.schedule_service.entity.response.asistencia.EstadoMonitorResponse;
import pe.albrugroup.schedule_service.entity.response.horario.AmpliacionContextoResponse;
import pe.albrugroup.schedule_service.entity.response.horario.AmpliacionHorarioResponse;

import java.time.LocalDate;
import java.util.List;

public interface IAsistencia {
    DetalleAsistenciaResponse registrarIngreso(MovimientoAsistenciaRequest request);
    DetalleAsistenciaResponse registrarSalida(MovimientoAsistenciaRequest request);
    DetalleAsistenciaResponse iniciarAlmuerzo(MovimientoAsistenciaRequest request);
    DetalleAsistenciaResponse finalizarAlmuerzo(MovimientoAsistenciaRequest request);
    DetalleAsistenciaResponse iniciarServicios(MovimientoAsistenciaRequest request);
    DetalleAsistenciaResponse finalizarServicios(MovimientoAsistenciaRequest request);
    AsistenciaMesResponse getAsistenciaMes(Integer anio, Integer mes);
    DetalleAsistenciaResponse getAsistenciaDia(LocalDate fecha);
    CumplimientoResumenResponse getCumplimientoResumen(ConsultaCumplimientoRequest request);
    CumplimientoDetalleResponse getCumplimientoDetalle(ConsultaCumplimientoRequest request);
    /** Detalle de cumplimiento del empleado autenticado (self-scoped): solo mes actual o anterior. */
    CumplimientoDetalleEmpleadoResponse getMiCumplimientoMes(Integer anio, Integer mes);
    List<EstadoMonitorResponse> getEstadosMonitor(ConsultaMonitoreoRequest request);
    List<Long> listarEmpleadosJornadaAbiertaVencida();
    DetalleAsistenciaResponse autoCerrarJornada(Long idEmpleado);
    AmpliacionContextoResponse getContextoAmpliacion(Long idEmpleado, LocalDate fecha);
    AmpliacionHorarioResponse registrarAmpliacion(Long idEmpleado, RegistrarAmpliacionRequest request);
}
