package pe.albrugroup.lead_service.entity.request;

import lombok.Builder;
import lombok.Getter;
import pe.albrugroup.lead_service.entity.enums.Accion;
import pe.albrugroup.lead_service.entity.enums.Etapa;

import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Builder
public class RegistrarEventoRequest {

    private Long idLead;
    private Long idCampana;
    private Long idOrigen;
    private Accion accion;
    private Etapa etapa;
    private Long idAsesorAsignado;
    private String nombreAsesorAsignado;
    private Long idPlanOfrecido;
    /** Si no llega, se toma la opción de precio promocional vigente del lead cuando su plan es idPlanOfrecido. */
    private Long idPlanPrecioPromocionalOfrecido;
    private Long idTipificacionResultado;
    private Long idSubtipificacionResultado;
    private String tipificacion;
    private String subtipificacion;
    private String tipificacionResultado;
    private String subtipificacionResultado;
    private LocalDate fechaInstalacion;
    private LocalDate fechaProgramacion;
    private LocalDate fechaRechazo;
    private String comentario;
    private LocalTime horaProgramada;
}
