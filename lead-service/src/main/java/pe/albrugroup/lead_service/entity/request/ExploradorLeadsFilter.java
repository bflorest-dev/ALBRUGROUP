package pe.albrugroup.lead_service.entity.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import pe.albrugroup.lead_service.entity.enums.CampoTipificacion;
import pe.albrugroup.lead_service.entity.enums.EstadoClientePostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoSeguimiento;
import pe.albrugroup.lead_service.entity.enums.FechaExplorador;
import pe.albrugroup.lead_service.entity.enums.VistaExplorador;

import java.time.LocalDate;
import java.util.List;

/**
 * Filtro del Explorador de Leads. Proveedor y vista son obligatorios; el resto depende de la vista y
 * el servicio rechaza (400) cualquier filtro que no aplique a la vista elegida.
 */
@Getter @Setter
public class ExploradorLeadsFilter {

    @NotNull
    private VistaExplorador vista;

    @NotNull
    private Long idProveedor;

    // ── Periodo (PREVENTA, VENTA, INSTALADAS) ──
    private FechaExplorador fechaTipo;
    private LocalDate desde;
    private LocalDate hasta;

    // ── Gestion (PREVENTA, VENTA) ──
    private List<EstadoSeguimiento> estados;
    /** Solo PREVENTA (default MAYOR). VENTA usa siempre ULTIMA. */
    private CampoTipificacion rangoTipificacion;
    private List<String> codigosTipificacion;
    private List<String> codigosSubtipificacion;

    // ── Corte (POSTVENTA, COBRANZA). Sin cortes y sin sinCorte = todos ──
    @Valid
    private List<CorteRef> cortes;
    private boolean sinCorte;

    // ── Semaforos (POSTVENTA; estadosCliente tambien en INSTALADAS) ──
    private List<EstadoClientePostventa> estadosCliente;
    private List<String> estadosPago;
    private List<String> estadosServicio;
    private List<String> estadosCredenciales;

    /**
     * Restringe el resultado a estos leads (seleccion del usuario para copiar). Se aplica ademas de los
     * demas filtros, asi que un id que ya no cumple el filtro simplemente no vuelve.
     */
    @Size(max = ExploradorLeadsFilter.MAX_IDS)
    private List<Long> ids;

    public static final int MAX_IDS = 1000;

    @Getter @Setter
    public static class CorteRef {
        @NotNull
        private LocalDate mesCorteBase;
        @NotNull
        private Integer numeroCorteBase;
    }
}
