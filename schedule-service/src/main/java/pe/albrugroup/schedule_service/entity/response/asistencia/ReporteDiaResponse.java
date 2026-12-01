package pe.albrugroup.schedule_service.entity.response.asistencia;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Reporte por empleado/dia (admin/RRHH): consolida el desglose por tramo (base + extras/compensables,
 * re-derivado, sin snapshot), las sesiones de sub-estado, los tiempos muertos de presencia y los totales.
 * Reusa la misma proyeccion que el read model de marcacion, para cualquier fecha.
 */
@Getter
@Builder
public class ReporteDiaResponse {

    private Long idEmpleado;
    private LocalDate fecha;
    private Boolean tieneHorario;
    private Boolean jornadaCerrada;
    /** Comentario administrativo vigente para toda la asistencia del dia. */
    private String comentarioMarcacion;
    private Boolean marcacionEditadaAdministrativamente;
    private Long marcacionEditadaPor;
    private Instant marcacionEditadaAt;

    /** Marcaciones reales existentes, con identificadores estables para correccion administrativa. */
    private List<MarcacionEditableResponse> marcaciones;
    private List<TramoDiaResponse> tramos;
    private List<SesionEstadoResponse> sesiones;
    private List<PresenciaGapResponse> tiemposMuertos;
    // Presencia real (conectado) autoritativa: linea de Marcaciones sin reconstruir en el frontend.
    private List<IntervaloPresenciaResponse> presencia;
    // Excesos que pesan en el balance (almuerzo/pausa sobre el tope): linea de Incidencias.
    private List<ExcesoDiaResponse> excesos;

    // Almuerzo PROGRAMADO del dia (para dibujarlo en la linea Programado y comparar contra el real).
    private LocalDateTime inicioAlmuerzoProgramado;
    private LocalDateTime finAlmuerzoProgramado;

    // Almuerzo real del dia.
    private LocalDateTime almuerzoRealInicio;
    private LocalDateTime almuerzoRealFin;
    private Integer minutosAlmuerzoTomados;

    // Totales del dia.
    private Integer minutosObjetivoDia;
    private Integer minutosTrabajados;
    private Integer minutosBalance;
    private Integer minutosExtra;
    private Integer minutosCompensados;
}
