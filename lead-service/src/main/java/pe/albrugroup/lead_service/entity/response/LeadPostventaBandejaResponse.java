package pe.albrugroup.lead_service.entity.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import pe.albrugroup.lead_service.entity.enums.EstadoClientePostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoCredencialesPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoExpediente;
import pe.albrugroup.lead_service.entity.enums.EstadoPagoPeriodoPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoPlataformaDigitalLead;
import pe.albrugroup.lead_service.entity.enums.EstadoServicioPostventa;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.enums.TipoDocumento;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeadPostventaBandejaResponse {

    private Long idLead;
    private Etapa etapa;
    private LocalDate fechaInstalacion;
    private TipoDocumento tipoDocumento;
    private String numeroDocumento;
    private String customerId;
    private String lead;
    private String codigoTipificacionActual;
    private String codigoSubtipificacionActual;
    private String comentario;
    private String comentarioPreventa;
    private String comentarioValidaciones;
    private String comentarioSeguimiento;
    private String nombreCliente;
    private String telefonoRegistro;
    private String nombreAsesorVentas;
    private String proveedor;
    private String plan;
    private BigDecimal montoPlanSnapshot;
    private String adicionales;
    private LocalDate mesCorteBase;
    private Integer numeroCorteBase;
    private Boolean corteCorregido;
    private Instant fechaCorreccionCorte;
    private Long idPlataformaDigitalOfrecida;
    private String plataformaDigitalOfrecida;
    private EstadoClientePostventa estadoCliente;
    private EstadoCredencialesPostventa estadoCredenciales;
    private EstadoPagoPeriodoPostventa estadoPago;
    private EstadoServicioPostventa estadoServicio;
    private EstadoPlataformaDigitalLead estadoPlataformaDigital;
    private EstadoExpediente estadoExpediente;
    private Integer numeroPeriodoVigente;
    private Integer ciclo;
    private Integer numeroReciboGestion;
    private LocalDate fechaVencimientoGestion;
    private LocalDate fechaVencimientoEstimado;
    private LocalDate fechaVencimientoConfirmado;
    private String ultimoGestor;
    private Instant ultimaGestion;
}
