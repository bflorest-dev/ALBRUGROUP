package pe.albrugroup.lead_service.service;

import pe.albrugroup.lead_service.service.facturacion.MatrizCiclosClaro;
import pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import pe.albrugroup.lead_service.configuration.CurrentUser;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.*;
import pe.albrugroup.lead_service.entity.enums.Accion;
import pe.albrugroup.lead_service.entity.enums.CampoConfigurable;
import pe.albrugroup.lead_service.entity.enums.CampoTipificacion;
import pe.albrugroup.lead_service.entity.enums.ModoConteo;
import pe.albrugroup.lead_service.entity.enums.OrdenRankingAsesor;
import pe.albrugroup.lead_service.entity.enums.ComportamientoTipificacion;
import pe.albrugroup.lead_service.entity.enums.CampoFechaListadoVenta;
import pe.albrugroup.lead_service.entity.enums.CriterioZona;
import pe.albrugroup.lead_service.entity.enums.EstadoClientePostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoExpediente;
import pe.albrugroup.lead_service.entity.enums.EstadoSeguimiento;
import pe.albrugroup.lead_service.entity.enums.AmbitoProveedor;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.enums.TipoGrupoGtr;
import pe.albrugroup.lead_service.entity.enums.TipoGrupoVenta;
import pe.albrugroup.lead_service.entity.enums.TipoNumeroLlamada;
import pe.albrugroup.lead_service.entity.enums.TipoFechaRelevanteVenta;
import pe.albrugroup.lead_service.entity.enums.Tecnologia;
import pe.albrugroup.lead_service.entity.request.LeadAsignacionMasivaRequest;
import pe.albrugroup.lead_service.entity.request.LeadAperturaVentaRequest;
import pe.albrugroup.lead_service.entity.request.LeadAsignacionRequest;
import pe.albrugroup.lead_service.entity.request.LeadDatosPreventaRequest;
import pe.albrugroup.lead_service.entity.Contacto;
import pe.albrugroup.lead_service.entity.request.LeadDireccionRequest;
import pe.albrugroup.lead_service.entity.request.LeadEquipoAsignacionMasivaRequest;
import pe.albrugroup.lead_service.entity.request.LeadIdentidadCorreccionRequest;
import pe.albrugroup.lead_service.entity.request.LeadIdentidadRequest;
import pe.albrugroup.lead_service.entity.request.LeadIntakeRequest;
import pe.albrugroup.lead_service.entity.request.LeadIntakeRetroactivoRequest;
import pe.albrugroup.lead_service.entity.request.LeadEstadoExpedienteRequest;
import pe.albrugroup.lead_service.entity.request.LeadNumeroParaLlamarRequest;
import pe.albrugroup.lead_service.entity.request.LeadOfertaAdicionalRequest;
import pe.albrugroup.lead_service.entity.request.LeadOfertaComercialRequest;
import pe.albrugroup.lead_service.entity.request.LeadSnapshotsRequest;
import pe.albrugroup.lead_service.entity.request.LeadTipificacionPostventaRequest;
import pe.albrugroup.lead_service.entity.request.LeadTipificacionRequest;
import pe.albrugroup.lead_service.entity.request.PreventaTipificacionV2Request;
import pe.albrugroup.lead_service.entity.request.LeadTipificacionVentaRequest;
import pe.albrugroup.lead_service.entity.request.LeadTomaGestionGtrRequest;
import pe.albrugroup.lead_service.entity.request.PageRequest;
import pe.albrugroup.lead_service.entity.request.RegistrarEventoRequest;
import pe.albrugroup.lead_service.entity.response.AsesorLeadsPendientesResponse;
import pe.albrugroup.lead_service.entity.response.CampoConfigResponse;
import pe.albrugroup.lead_service.entity.response.CatalogoResponse;
import pe.albrugroup.lead_service.entity.response.AsesorSinLeadsResponse;
import pe.albrugroup.lead_service.entity.response.LeadBandejaVentaResponse;
import pe.albrugroup.lead_service.entity.response.LeadAperturaVentaResponse;
import pe.albrugroup.lead_service.entity.response.LeadPendienteResponse;
import pe.albrugroup.lead_service.entity.response.LeadAsignacionMasivaResponse;
import pe.albrugroup.lead_service.entity.response.LeadAsignacionResultadoResponse;
import pe.albrugroup.lead_service.entity.response.LeadEquipoAsignacionMasivaResponse;
import pe.albrugroup.lead_service.entity.response.LeadEquipoAsignacionResultadoResponse;
import pe.albrugroup.lead_service.entity.response.LeadAdicionalDetalleResponse;
import pe.albrugroup.lead_service.entity.response.LeadDetalleResponse;
import pe.albrugroup.lead_service.entity.response.LeadInstalacionCorreccionCandidatoResponse;
import pe.albrugroup.lead_service.entity.response.LeadInstaladoBackofficeResponse;
import pe.albrugroup.lead_service.entity.response.LeadPlanDetalleResponse;
import pe.albrugroup.lead_service.entity.response.LeadPromocionDetalleResponse;
import pe.albrugroup.lead_service.entity.response.CashbackPeriodoResponse;
import pe.albrugroup.lead_service.entity.response.LeadResponse;
import pe.albrugroup.lead_service.entity.response.LeadSupervisorSinEquipoResponse;
import pe.albrugroup.lead_service.entity.response.LeadAsesorVentasResponse;
import pe.albrugroup.lead_service.entity.response.LeadAgendadoGtrResponse;
import pe.albrugroup.lead_service.entity.response.AgendadosGtrResumenResponse;
import pe.albrugroup.lead_service.entity.response.LeadGtrMetricasResponse;
import pe.albrugroup.lead_service.entity.response.LeadGtrMetricasProveedorResponse;
import pe.albrugroup.lead_service.entity.response.LeadGtrAgrupacionItemResponse;
import pe.albrugroup.lead_service.entity.response.LeadGtrAgrupacionesResponse;
import pe.albrugroup.lead_service.entity.response.LeadVentaAgrupacionesResponse;
import pe.albrugroup.lead_service.entity.response.LeadContextoLookupResponse;
import pe.albrugroup.lead_service.entity.response.LeadGtrLookupResponse;
import pe.albrugroup.lead_service.entity.response.LeadGtrResponse;
import pe.albrugroup.lead_service.entity.response.InternetResponse;
import pe.albrugroup.lead_service.entity.response.LeadRealtimeEvent;
import pe.albrugroup.lead_service.entity.response.MisPreventaResponse;
import pe.albrugroup.lead_service.entity.response.MisPreventasCuadranteResponse;
import pe.albrugroup.lead_service.entity.response.MisPreventasResumenResponse;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse;
import pe.albrugroup.lead_service.entity.response.NumeroLlamadaResponse;
import pe.albrugroup.lead_service.entity.response.ContactoClusterResponse;
import pe.albrugroup.lead_service.entity.response.MoverContactoResultado;
import pe.albrugroup.lead_service.entity.response.OportunidadHermanaResponse;
import pe.albrugroup.lead_service.entity.response.PageResponse;
import pe.albrugroup.lead_service.entity.response.PlanAdicionalResponse;
import pe.albrugroup.lead_service.entity.response.PlanPrecioPromocionalResponse;
import pe.albrugroup.lead_service.entity.response.PlanResponse;
import pe.albrugroup.lead_service.entity.response.ProveedorResponse;
import pe.albrugroup.lead_service.entity.response.GtrRankingAsesorResponse;
import pe.albrugroup.lead_service.entity.response.GtrTipificacionCampanaResponse;
import pe.albrugroup.lead_service.entity.response.GtrTipificacionRankingResponse;
import pe.albrugroup.lead_service.entity.response.GtrSubtipificacionRankingResponse;
import pe.albrugroup.lead_service.entity.response.LeadsDiariosMetricasEquipoResponse;
import pe.albrugroup.lead_service.entity.response.EventoResponse;
import pe.albrugroup.lead_service.entity.response.PreventaDetalleResponse;
import pe.albrugroup.lead_service.entity.response.PreventaGestionV2Response;
import pe.albrugroup.lead_service.entity.response.ResumenAsesorResponse;
import pe.albrugroup.lead_service.entity.response.ResumenDiarioResponse;
import pe.albrugroup.lead_service.entity.response.ResumenEstadoLeadDetalleResponse;
import pe.albrugroup.lead_service.entity.response.ResumenIngresosGestionResponse;
import pe.albrugroup.lead_service.entity.response.ResumenPreventaMetricasEquipoResponse;
import pe.albrugroup.lead_service.entity.response.ResumenRankingAsesorDetalleResponse;
import pe.albrugroup.lead_service.entity.response.ResumenRankingResponse;
import pe.albrugroup.lead_service.entity.response.ResumenSubtipCampanaCeldaResponse;
import pe.albrugroup.lead_service.entity.response.TipificacionPorHoraSegmentoResponse;
import pe.albrugroup.lead_service.entity.response.TipificacionesPorHoraResponse;
import pe.albrugroup.lead_service.entity.Tipificacion;
import pe.albrugroup.lead_service.entity.response.SupervisorVentasProveedorResumenResponse;
import pe.albrugroup.lead_service.entity.response.SupervisorVentasResumenResponse;
import pe.albrugroup.lead_service.repository.projection.CampanaTipificacionCantidadProjection;
import pe.albrugroup.lead_service.repository.projection.TipificacionCantidadProjection;
import pe.albrugroup.lead_service.repository.projection.SubtipificacionCantidadProjection;
import pe.albrugroup.lead_service.repository.projection.LeadGtrAgrupacionProjection;
import pe.albrugroup.lead_service.entity.response.TelefonoResponse;
import pe.albrugroup.lead_service.entity.response.TelevisionResponse;
import pe.albrugroup.lead_service.exception.BusinessException;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.exception.ConflictException;
import pe.albrugroup.lead_service.exception.NotFoundException;
import pe.albrugroup.lead_service.exception.UnauthorizedException;
import pe.albrugroup.lead_service.repository.AdicionalRepository;
import pe.albrugroup.lead_service.repository.CampanaRepository;
import pe.albrugroup.lead_service.repository.CalendarioFacturacionPostventaRepository;
import pe.albrugroup.lead_service.repository.ContactoRepository;
import pe.albrugroup.lead_service.repository.EntregaCredencialDispositivoRepository;
import pe.albrugroup.lead_service.repository.EntregaCredencialPlataformaRepository;
import pe.albrugroup.lead_service.repository.EquipoProveedorRepository;
import pe.albrugroup.lead_service.repository.OrigenRepository;
import pe.albrugroup.lead_service.repository.ProveedorRepository;
import pe.albrugroup.lead_service.repository.DistritoRepository;
import pe.albrugroup.lead_service.repository.EncuestaPostventaRepository;
import pe.albrugroup.lead_service.repository.EventoRepository;
import pe.albrugroup.lead_service.repository.FinanzasCampanaQueryRepository;
import pe.albrugroup.lead_service.repository.FreelanceVentaReenvioRepository;
import pe.albrugroup.lead_service.repository.FreelanceVentaOrigenRepository;
import pe.albrugroup.lead_service.repository.LeadEtapaResumenRepository;
import pe.albrugroup.lead_service.repository.LeadMeritoCorreccionRepository;
import pe.albrugroup.lead_service.repository.LeadRepository;
import pe.albrugroup.lead_service.repository.LeadSeguimientoRepository;
import pe.albrugroup.lead_service.repository.PagoPostventaRepository;
import pe.albrugroup.lead_service.repository.PeriodoFacturacionPostventaRepository;
import pe.albrugroup.lead_service.repository.PlanRepository;
import pe.albrugroup.lead_service.repository.PlataformaRepository;
import pe.albrugroup.lead_service.repository.PromocionComercialRepository;
import pe.albrugroup.lead_service.repository.SubtipificacionRepository;
import pe.albrugroup.lead_service.repository.TipoDomicilioRepository;
import pe.albrugroup.lead_service.repository.TipificacionRepository;
import pe.albrugroup.lead_service.repository.ZonaReglaRepository;
import pe.albrugroup.lead_service.service.mapper.LeadMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class LeadService {

    private static final List<Accion> ACCIONES_INGRESO =
            List.of(Accion.REGISTRO, Accion.NUEVA_OPORTUNIDAD);

    private final LeadRepository leadRepository;
    private final LeadSeguimientoRepository leadSeguimientoRepository;
    private final ContactoRepository contactoRepository;
    private final EquipoProveedorRepository equipoProveedorRepository;
    private final EquipoCampanaService equipoCampanaService;
    private final EquipoCampoService equipoCampoService;
    private final CampanaRepository campanaRepository;
    private final EventoRepository eventoRepository;
    private final LeadEtapaResumenRepository leadEtapaResumenRepository;
    private final EventoService eventoService;
    private final CurrentUser currentUser;
    private final PlanRepository planRepository;
    private final PlataformaRepository plataformaRepository;
    private final PagoPostventaRepository pagoPostventaRepository;
    private final EncuestaPostventaRepository encuestaPostventaRepository;
    private final PromocionComercialRepository promocionComercialRepository;
    private final AdicionalRepository adicionalRepository;
    private final TipificacionRepository tipificacionRepository;
    private final SubtipificacionRepository subtipificacionRepository;
    private final TipificacionService tipificacionService;
    private final LeadMapper leadMapper;
    private final DistritoRepository distritoRepository;
    private final ZonaReglaRepository zonaReglaRepository;
    private final PaginationService paginationService;
    private final TransactionTemplate transactionTemplate;
    private final LeadRealtimeNotifier leadRealtimeNotifier;
    private final LeadAsignacionCounterService leadAsignacionCounterService;
    private final LeadEtapaResumenService leadEtapaResumenService;
    private final CalendarioFacturacionPostventaRepository calendarioFacturacionPostventaRepository;
    private final PeriodoFacturacionPostventaRepository periodoFacturacionPostventaRepository;
    private final EntregaCredencialPlataformaRepository entregaCredencialPlataformaRepository;
    private final EntregaCredencialDispositivoRepository entregaCredencialDispositivoRepository;
    private final LeadMeritoCorreccionRepository leadMeritoCorreccionRepository;
    private final CalendarioFacturacionPostventaService calendarioFacturacionPostventaService;
    private final FacturacionPostventaService facturacionPostventaService;
    private final PostventaAsesorProveedorService postventaAsesorProveedorService;
    private final ProveedorScopeService proveedorScopeService;
    private final PlanService planService;
    private final AuthEquipoClient authEquipoClient;
    private final FreelanceVentaOrigenRepository freelanceVentaOrigenRepository;
    private final FreelanceVentaReenvioRepository freelanceVentaReenvioRepository;
    private final ProveedorRepository proveedorRepository;
    private final TipoDomicilioRepository tipoDomicilioRepository;
    private final OrigenRepository origenRepository;
    private final LeadSeguimientoService leadSeguimientoService;
    private final ZonaService zonaService;
    private final jakarta.persistence.EntityManager entityManager;

    // La bandeja de Agendados GTR ya no cuelga de una tipi: el concepto vive en el comportamiento, que
    // cada equipo marca en las subtipis que correspondan (hoy, varias de NO DESEA).
    private static final ComportamientoTipificacion COMPORTAMIENTO_AGENDADO =
            ComportamientoTipificacion.APARECE_EN_AGENDADOS_GTR;
    private static final ComportamientoTipificacion COMPORTAMIENTO_CIERRE_PAGO_POSTVENTA =
            ComportamientoTipificacion.CIERRA_PERIODO_PAGO_CONFIRMADO;
    private static final ComportamientoTipificacion COMPORTAMIENTO_CIERRE_BAJA_POSTVENTA =
            ComportamientoTipificacion.CIERRA_PERIODO_BAJA;
    private static final String TIPIFICACION_PROGRAMADO = "PROGRAMADO";
    private static final String TIPIFICACION_INSTALADO = "INSTALADO";
    private static final String TIPIFICACION_SUBSANABLE = "SUBSANABLE";
    private static final String TIPIFICACION_NO_RECUPERABLE = "NO RECUPERABLE";
    private static final Pattern NUMERO_LLAMADA_PATTERN = Pattern.compile("^9\\d{8}$");
    private static final String SUBTIPIFICACION_PROGRAMACION_CANCELADA = "PROGRAMACION_CANCELADA";
    // "Cerró la preventa hacia venta": las subtipis con este comportamiento (COMPLETA y los PENDIENTE
    // que avanzan por causa del cliente). Reemplaza al viejo par PREVENTA_COMPLETA / VENTA_CERRADA, que
    // era una sola subtipi antes de que la etapa se abriera en matices.
    private static final ComportamientoTipificacion COMPORTAMIENTO_CIERRE_PREVENTA =
            ComportamientoTipificacion.ES_CIERRE_PREVENTA;
    private static final Instant MIS_PREVENTAS_FECHA_HASTA_ABIERTA = Instant.parse("9999-01-01T00:00:00Z");
    // Tope de gestiones que un asesor puede tener "aparcadas" (EN_GESTION) al mismo tiempo. Permite
    // trabajar varios leads en paralelo cuando alguno se retrasa, pero fuerza a cerrar antes de
    // seguir acumulando. Se valida en backend porque el asesor puede abrir varias pestañas que no
    // comparten estado entre sí.
    private static final long MAX_GESTIONES_SIMULTANEAS = 3;
    private static final LocalTime HORA_MINIMA_REGISTRO_RETROACTIVO = LocalTime.of(18, 0);
    private static final LocalTime HORA_MAXIMA_REGISTRO_RETROACTIVO = LocalTime.of(23, 59);
    private static final Pattern PREFIJO_PATTERN = Pattern.compile("^\\+\\d{1,3}$");
    private static final Pattern LEAD_PATTERN = Pattern.compile("^\\d{6,15}$");
    private static final Pattern USERMETA_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{1,255}$");
    private static final List<Accion> ACCIONES_GESTION_LEAD = List.of(Accion.CONTACTO, Accion.TIPIFICACION);
    private static final Set<String> LEAD_GTR_SORT_FIELDS = Set.of(
            "lastEntryAt",
            "createdAt",
            "primeraTipificacion",
            "mayorTipificacion",
            "ultimaTipificacion",
            "totalAsignacionesPreventa",
            "totalAsignacionesHoyPreventa",
            "estado"
    );
    private static final Set<String> LEAD_AGENDADOS_GTR_SORT_FIELDS = Set.of(
            "programado",
            "agendado",
            "tipificacion",
            "estado"
    );
    private static final Set<String> LEAD_ASESOR_SORT_FIELDS = Set.of(
            "lastEntryAt", "createdAt", "lead", "estado"
    );
    private static final Set<String> LEAD_PROGRAMADOS_VENTA_SORT_FIELDS = Set.of(
            "fechaProgramacion", "fechaIngresoEtapa", "fechaUltimaGestion", "estado", "tipificacion"
    );
    private static final Set<String> CAMPO_FECHA_PROGRAMADOS_PERMITIDOS = Set.of(
            "PROGRAMACION", "INGRESO", "ULTIMA_GESTION"
    );
    // Agrupadores categoricos de Programados (las fechas no agrupan; eso lo cubre "Usar fecha de").
    // TIPIFICACION se omite aqui porque en Programados todos los leads comparten tipificacion.
    private static final Set<String> GROUP_BY_PROGRAMADOS_PERMITIDOS = Set.of(
            "ESTADO", "PLAN", "ULTIMO_GESTOR"
    );
    private static final Set<String> LEAD_RECHAZADOS_VENTA_SORT_FIELDS = Set.of(
            "fechaRechazo", "fechaIngresoEtapa", "fechaUltimaGestion", "lastEntryAt", "createdAt", "lead", "estado", "tipificacion"
    );
    private static final Set<String> CAMPO_FECHA_RECHAZADOS_PERMITIDOS = Set.of(
            "RECHAZO", "INGRESO", "ULTIMA_GESTION"
    );
    private static final Set<String> GROUP_BY_RECHAZADOS_PERMITIDOS = Set.of(
            "ESTADO", "PLAN", "TIPIFICACION", "ULTIMO_GESTOR"
    );
    private static final Set<String> LEAD_INSTALADOS_VENTA_SORT_FIELDS = Set.of(
            "fechaInstalacion", "fechaTipificacionInstalado", "createdAt", "lead", "estadoClientePostventa"
    );
    private static final Set<String> CAMPO_FECHA_INSTALADOS_PERMITIDOS = Set.of(
            "INSTALACION", "TIPIFICACION_INSTALADO"
    );
    private static final Set<String> GROUP_BY_INSTALADOS_PERMITIDOS = Set.of(
            "ESTADO", "PLAN", "ULTIMO_GESTOR"
    );
    private static final Set<String> LEAD_PLATAFORMA_VENTA_SORT_FIELDS = Set.of(
            "fechaIngresoEtapa", "fechaUltimaGestion", "estado", "tipificacion"
    );
    private static final Set<String> CAMPO_FECHA_PLATAFORMA_PERMITIDOS = Set.of(
            "INGRESO", "ULTIMA_GESTION"
    );
    private static final Set<String> GROUP_BY_PLATAFORMA_PERMITIDOS = Set.of(
            "ESTADO", "PLAN", "TIPIFICACION", "ULTIMO_GESTOR"
    );
    private static final Set<String> LEAD_BANDEJA_VENTA_NORMALIZADA_SORT_FIELDS = Set.of(
            "fechaIngresoEtapa", "fechaRelevante", "fechaUltimaGestion", "lead", "estado", "tipificacion"
    );
    private static final Set<String> CAMPO_FECHA_BANDEJA_VENTA_NORMALIZADA_PERMITIDOS = Set.of(
            "AUTO", "PROGRAMACION", "RECHAZO", "INSTALACION", "TIPIFICACION", "TIPIFICACION_INSTALADO", "INGRESO", "ULTIMA_GESTION"
    );
    private static final Set<String> GROUP_BY_BANDEJA_VENTA_NORMALIZADA_PERMITIDOS = Set.of(
            "ESTADO", "PLAN", "TIPIFICACION", "SUBTIPIFICACION", "ULTIMO_GESTOR",
            "ASESOR_PREVENTA", "DEPARTAMENTO", "PROVINCIA", "DISTRITO"
    );
    private static final Set<String> LEAD_CORRECCION_INSTALACION_SORT_FIELDS = Set.of(
            "fechaInstalacion", "fechaTipificacionInstalado", "createdAt", "lead", "numeroDocumento"
    );
    // Roles que pueden figurar en el ranking de asesores GTR. Se excluyen backoffice, migración y
    // cualquier otro rol que haya tocado leads de PREVENTA sin ser parte de la operación de ventas/GTR.
    private static final Set<String> ROLES_RANKING_ASESOR_GTR = Set.of(
            "ASESOR_VENTAS", "OJT", "SUPERVISOR_VENTAS", "ASESOR_GTR", "SUPERVISOR_GTR"
    );
    private static final Set<String> ROLES_SIN_COMENTARIO_PREVIO = Set.of("ASESOR_VENTAS", "OJT");

    public PageResponse<LeadGtrResponse> listarBandejaGtr(
            LocalDate fecha,
            String lead,
            TipoGrupoGtr tipoGrupo,
            Long idGrupo,
            EstadoSeguimiento estadoGrupo,
            String codigoTipificacion,
            String codigoSubtipificacion,
            boolean sinValor,
            Long idEquipo,
            PageRequest pageRequest
    ) {
        boolean buscandoPorLead = lead != null && !lead.isBlank();
        String busquedaNormalizada = normalizarBusquedaIdentidad(lead);
        String leadPattern = (buscandoPorLead ? busquedaNormalizada : "") + "%";
        OperationalDateTime.InstantRange rangoDia = buscandoPorLead
                ? new OperationalDateTime.InstantRange(Instant.EPOCH, Instant.ofEpochSecond(253402300799L))
                : OperationalDateTime.dayRange(fecha);
        validarFiltroAgrupacionGtr(tipoGrupo, idGrupo, estadoGrupo, codigoTipificacion, sinValor);

        LeadOrderingRules.validarPageRequest(pageRequest, LEAD_GTR_SORT_FIELDS);
        boolean sortDesc = LeadOrderingRules.isDesc(pageRequest);
        var estadoOrden = LeadOrderingRules.estadoSeguimientoOrden();
        var pageable = org.springframework.data.domain.PageRequest.of(
                pageRequest.getPageNumber(),
                pageRequest.getPageSize()
        );
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        Page<LeadGtrResponse> leads = tipoGrupo == null
                ? leadRepository.listarBandejaGtr(
                        Etapa.PREVENTA,
                        leadPattern,
                        rangoDia.inicio(),
                        rangoDia.fin(),
                        equipos.filtrar(),
                        equipos.ids(),
                        pageRequest.getSortBy(),
                        sortDesc,
                        estadoOrden.nuevo(),
                        estadoOrden.enGestion(),
                        estadoOrden.asignado(),
                        estadoOrden.gestionado(),
                        pageable
                )
                : leadRepository.listarBandejaGtrFiltrada(
                        Etapa.PREVENTA,
                        leadPattern,
                        rangoDia.inicio(),
                        rangoDia.fin(),
                        tipoGrupo == TipoGrupoGtr.ASESOR,
                        tipoGrupo == TipoGrupoGtr.ESTADO,
                        tipoGrupo == TipoGrupoGtr.CAMPANA,
                        tipoGrupo == TipoGrupoGtr.PRIMERA_TIPIFICACION,
                        tipoGrupo == TipoGrupoGtr.ULTIMA_TIPIFICACION,
                        tipoGrupo == TipoGrupoGtr.MAYOR_TIPIFICACION,
                        idGrupo,
                        estadoGrupo,
                        normalizarCodigoAgrupacion(codigoTipificacion),
                        normalizarCodigoAgrupacion(codigoSubtipificacion),
                        sinValor,
                        equipos.filtrar(),
                        equipos.ids(),
                        pageRequest.getSortBy(),
                        sortDesc,
                        estadoOrden.nuevo(),
                        estadoOrden.enGestion(),
                        estadoOrden.asignado(),
                        estadoOrden.gestionado(),
                        pageable
                );
        aplicarTotalesAsignacionPreventa(
                leads.getContent(),
                LeadGtrResponse::getId,
                this::setTotalesAsignacion,
                this::setTotalesAsignacionPreventa,
                this::setTotalesAsignacionHoyPreventa,
                OperationalDateTime.dayRange(fecha)
        );
        if (!buscandoPorLead) {
            aplicarAlertasRegistrosDia(leads.getContent(), rangoDia.inicio(), rangoDia.fin());
        }
        return PageResponse.from(leads);
    }

    public LeadGtrAgrupacionesResponse listarAgrupacionesBandejaGtr(LocalDate fecha, Long idEquipo) {
        OperationalDateTime.InstantRange rangoDia = OperationalDateTime.dayRange(fecha);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        return new LeadGtrAgrupacionesResponse(
                mapearAgrupaciones(
                        leadRepository.agruparBandejaGtrPorAsesor(
                                Etapa.PREVENTA, rangoDia.inicio(), rangoDia.fin(), equipos.filtrar(), equipos.ids()),
                        "Sin asignar"
                ),
                mapearAgrupaciones(
                        leadRepository.agruparBandejaGtrPorCampana(
                                Etapa.PREVENTA, rangoDia.inicio(), rangoDia.fin(), equipos.filtrar(), equipos.ids()),
                        "Sin campaña"
                ),
                // La bandeja GTR ya está acotada al equipo del usuario; no se agrupa por equipo.
                List.of(),
                mapearAgrupacionesPorEtiqueta(
                        leadRepository.agruparBandejaGtrPorEstado(
                                Etapa.PREVENTA, rangoDia.inicio(), rangoDia.fin(), equipos.filtrar(), equipos.ids())
                ),
                mapearAgrupacionesTipificacion(
                        leadRepository.agruparBandejaGtrPorPrimeraTipificacion(
                                Etapa.PREVENTA,
                                rangoDia.inicio(),
                                rangoDia.fin(),
                                equipos.filtrar(),
                                equipos.ids()
                        )
                ),
                mapearAgrupacionesTipificacion(
                        leadRepository.agruparBandejaGtrPorMayorTipificacion(
                                Etapa.PREVENTA,
                                rangoDia.inicio(),
                                rangoDia.fin(),
                                equipos.filtrar(),
                                equipos.ids()
                        )
                ),
                mapearAgrupacionesTipificacion(
                        leadRepository.agruparBandejaGtrPorUltimaTipificacion(
                                Etapa.PREVENTA,
                                rangoDia.inicio(),
                                rangoDia.fin(),
                                equipos.filtrar(),
                                equipos.ids()
                        )
                ),
                List.of(),
                // La bandeja GTR no usa el total de registros del día (es exclusivo de "Leads del día").
                null
        );
    }

    public LeadGtrLookupResponse buscarContextoLeadGtr(String lead) {
        return buscarContextoLeadGtr(lead, null);
    }

    public LeadGtrLookupResponse buscarContextoLeadGtr(String lead, Long idEquipo) {
        String buscar = lead == null ? null : lead.trim();
        if (buscar == null || buscar.isBlank()) {
            throw new BadRequestException("Ingresa un telefono o usermeta para buscar el lead");
        }

        boolean buscarPorUsermeta = esBusquedaUsermeta(buscar);
        String numeroLead = buscarPorUsermeta ? null : normalizarLead(buscar);
        String usermeta = buscarPorUsermeta ? normalizarUsermeta(buscar) : null;
        if (buscarPorUsermeta) {
            validarIdentidadIntake(null, null, usermeta);
        } else if (!LEAD_PATTERN.matcher(numeroLead).matches()) {
            throw new BadRequestException("El lead debe contener solo digitos y tener entre 6 y 15 caracteres");
        }

        Optional<Lead> leadEncontrado;
        if (idEquipo == null) {
            leadEncontrado = buscarContextoLeadGtrSinScope(buscarPorUsermeta, numeroLead, usermeta);
        } else {
            RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
            leadEncontrado = equipos.filtrar()
                    ? buscarContextoLeadGtrEnEquipos(buscarPorUsermeta, numeroLead, usermeta, equipos.ids())
                    : buscarContextoLeadGtrSinScope(buscarPorUsermeta, numeroLead, usermeta);
        }

        return leadEncontrado
                .map(this::mapearContextoLeadGtr)
                .orElseGet(() -> leadGtrLookupNoEncontrado(numeroLead, usermeta));
    }

    private Optional<Lead> buscarContextoLeadGtrSinScope(boolean buscarPorUsermeta, String numeroLead, String usermeta) {
        return buscarPorUsermeta
                ? leadRepository.findFirstByUsermetaIgnoreCaseOrderByLastEntryAtDescIdDesc(usermeta)
                : leadRepository.findFirstByLeadOrderByLastEntryAtDescIdDesc(numeroLead);
    }

    private Optional<Lead> buscarContextoLeadGtrEnEquipos(
            boolean buscarPorUsermeta,
            String numeroLead,
            String usermeta,
            List<Long> equipoIds
    ) {
        return buscarPorUsermeta
                ? leadRepository.findFirstByUsermetaIgnoreCaseAndIdEquipoInOrderByLastEntryAtDescIdDesc(usermeta, equipoIds)
                : leadRepository.findFirstByLeadAndIdEquipoInOrderByLastEntryAtDescIdDesc(numeroLead, equipoIds);
    }

    private LeadGtrLookupResponse leadGtrLookupNoEncontrado(String numeroLead, String usermeta) {
        return new LeadGtrLookupResponse(
                false,
                null,
                null,
                numeroLead,
                usermeta,
                null,
                null,
                false,
                false,
                "No encontramos ese lead en el sistema."
        );
    }

    public LeadContextoLookupResponse buscarContextoLeadVenta(String lead) {
        BusquedaVentaFiltro busqueda = resolverBusquedaVenta(lead);
        if (!busqueda.buscando()) {
            throw new BadRequestException("El lead, documento o usermeta es obligatorio");
        }

        List<Lead> encontrados = busqueda.buscarPorUsermeta()
                ? leadRepository.buscarPorUsermeta(busqueda.valor())
                : leadRepository.buscarPorLeadODocumento(busqueda.valor());

        return encontrados.stream().findFirst()
                .map(this::mapearContextoLeadVenta)
                .orElseGet(() -> new LeadContextoLookupResponse(
                        false,
                        null,
                        null,
                        busqueda.valor(),
                        null,
                        null,
                        false,
                        false,
                        false,
                        null,
                        "No encontramos ese lead en el sistema."
                ));
    }

    /**
     * Lista, agrupados por asesor, los leads que siguen en manos de un asesor (ASIGNADO o
     * EN_GESTION en PREVENTA). El GTR cruza este resultado con la presencia en vivo para
     * detectar a los asesores ausentes que dejaron leads sin atender.
     */
    public List<AsesorLeadsPendientesResponse> listarLeadsPendientesPorAsesor() {
        return listarLeadsPendientesPorAsesor(null);
    }

    public List<AsesorLeadsPendientesResponse> listarLeadsPendientesPorAsesor(Long idEquipo) {
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        List<Lead> leads = leadRepository.listarPendientesGtrPorAsesor(
                Etapa.PREVENTA,
                List.of(EstadoSeguimiento.ASIGNADO, EstadoSeguimiento.EN_GESTION),
                equipos.filtrar(),
                equipos.ids()
        );

        Map<Long, AsesorLeadsPendientesResponse> porAsesor = new LinkedHashMap<>();
        for (Lead lead : leads) {
            AsesorLeadsPendientesResponse grupo = porAsesor.computeIfAbsent(
                    lead.getIdAsesorAsignado(),
                    id -> AsesorLeadsPendientesResponse.builder()
                            .idAsesor(id)
                            .nombreAsesor(lead.getNombreAsesorAsignado())
                            .total(0)
                            .leads(new ArrayList<>())
                            .build()
            );
            grupo.getLeads().add(LeadPendienteResponse.builder()
                    .id(lead.getId())
                    .prefijo(lead.getPrefijo())
                    .lead(lead.getLead())
                    .usermeta(lead.getUsermeta())
                    .estadoSeguimiento(lead.getEstado())
                    .lastEntryAt(lead.getLastEntryAt())
                    .build());
            grupo.setTotal(grupo.getTotal() + 1);
        }

        return new ArrayList<>(porAsesor.values());
    }

    /**
     * Para cada asesor pedido, indica desde cuándo NO tiene leads para gestionar (0 leads
     * ASIGNADO/EN_GESTION en PREVENTA): sinLeadsDesde = createdAt de su último evento de lead.
     * Si actualmente tiene leads pendientes, sinLeadsDesde es null.
     */
    public List<AsesorSinLeadsResponse> listarSinLeadsDesde(List<Long> idsAsesor, Long idEquipo) {
        RankingEquipoScope equipos = resolverEquipoSupervisorSeleccionado(idEquipo);
        if (idsAsesor == null || idsAsesor.isEmpty()) {
            return List.of();
        }

        Set<Long> conLeads = leadRepository.resumirAsignadosActualesPorAsesor(
                        Etapa.PREVENTA,
                        List.of(EstadoSeguimiento.ASIGNADO, EstadoSeguimiento.EN_GESTION),
                        true,
                        idsAsesor,
                        equipos.filtrar(),
                        equipos.ids()
                ).stream()
                .map(row -> row.getIdAsesor())
                .collect(java.util.stream.Collectors.toSet());

        // "Sin leads desde" = cuándo terminó (tipificó) su último lead, no cuándo se lo asignaron.
        Map<Long, Instant> ultimoEvento = eventoRepository
                .ultimoEventoPorActorYAccion(idsAsesor, Accion.TIPIFICACION, idEquipo).stream()
                .filter(row -> row.getIdAsesor() != null && row.getUltimo() != null)
                .collect(java.util.stream.Collectors.toMap(row -> row.getIdAsesor(), row -> row.getUltimo()));

        List<AsesorSinLeadsResponse> resultado = new ArrayList<>();
        for (Long idAsesor : idsAsesor) {
            Instant sinLeadsDesde = conLeads.contains(idAsesor) ? null : ultimoEvento.get(idAsesor);
            resultado.add(AsesorSinLeadsResponse.builder()
                    .idAsesor(idAsesor)
                    .sinLeadsDesde(sinLeadsDesde)
                    .build());
        }
        return resultado;
    }

    public LeadGtrMetricasResponse obtenerMetricasGtr(LocalDate fecha, Long idEquipo) {
        OperationalDateTime.InstantRange rangoDia = OperationalDateTime.dayRange(fecha);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        return calcularMetricasGtr(rangoDia, equipos, null);
    }

    /** Métricas diarias por proveedor para el supervisor, acotadas a sus equipos. */
    public List<LeadGtrMetricasProveedorResponse> obtenerMetricasGtrPorProveedor(LocalDate fecha) {
        OperationalDateTime.InstantRange rangoDia = OperationalDateTime.dayRange(fecha);
        RankingEquipoScope equipos = resolverEquiposRanking(null);

        List<Proveedor> proveedores = equipos.filtrar()
                ? equipoProveedorRepository.findByIdEquipoIn(equipos.ids()).stream()
                        .map(EquipoProveedor::getProveedor)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(
                                Proveedor::getId,
                                proveedor -> proveedor,
                                (primero, ignorado) -> primero,
                                LinkedHashMap::new))
                        .values().stream()
                        .toList()
                : proveedorRepository.listarPorActivo(null);

        return proveedores.stream()
                .filter(proveedor -> proveedor.getId() != null)
                .sorted(Comparator.comparing(Proveedor::getNombre,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(proveedor -> {
                    LeadGtrMetricasResponse metricas = calcularMetricasGtr(rangoDia, equipos, proveedor.getId());
                    return new LeadGtrMetricasProveedorResponse(
                            proveedor.getId(),
                            proveedor.getNombre(),
                            metricas.getNuevos(),
                            metricas.getSinGestionar(),
                            metricas.getGestionados(),
                            metricas.getPreventas(),
                            metricas.getIngresos());
                })
                .toList();
    }

    private LeadGtrMetricasResponse calcularMetricasGtr(
            OperationalDateTime.InstantRange rangoDia,
            RankingEquipoScope equipos,
            Long idProveedor
    ) {
        long nuevos = leadRepository.contarMetricasGtrPorEstado(
                Etapa.PREVENTA,
                EstadoSeguimiento.NUEVO,
                rangoDia.inicio(),
                rangoDia.fin(),
                idProveedor,
                equipos.filtrar(),
                equipos.ids()
        );
        long sinGestionar = leadRepository.contarMetricasGtrPorEstado(
                Etapa.PREVENTA,
                EstadoSeguimiento.ASIGNADO,
                rangoDia.inicio(),
                rangoDia.fin(),
                idProveedor,
                equipos.filtrar(),
                equipos.ids()
        );
        long gestionados = eventoRepository.contarGestionadosGtr(
                Etapa.PREVENTA,
                ACCIONES_GESTION_LEAD,
                COMPORTAMIENTO_CIERRE_PREVENTA,
                rangoDia.inicio(),
                rangoDia.fin(),
                idProveedor,
                equipos.filtrar(),
                equipos.ids()
        );
        long preventas = eventoRepository.contarPreventasGtr(
                Accion.TIPIFICACION,
                COMPORTAMIENTO_CIERRE_PREVENTA,
                rangoDia.inicio(),
                rangoDia.fin(),
                idProveedor,
                equipos.filtrar(),
                equipos.ids()
        );
        long ingresos = eventoRepository.contarIngresosGtr(
                Accion.REGISTRO,
                rangoDia.inicio(),
                rangoDia.fin(),
                idProveedor,
                equipos.filtrar(),
                equipos.ids()
        );

        return new LeadGtrMetricasResponse(nuevos, sinGestionar, gestionados, preventas, ingresos);
    }

    public PageResponse<LeadAgendadoGtrResponse> listarAgendadosGtr(PageRequest pageRequest, Long idEquipo) {
        Page<LeadAgendadoGtrResponse> leads = listarAgendadosGtrOrdenados(pageRequest, idEquipo);
        aplicarTotalesAsignacionPreventa(
                leads.getContent(),
                LeadAgendadoGtrResponse::getId,
                this::setTotalesAsignacion,
                this::setTotalesAsignacionPreventa,
                this::setTotalesAsignacionHoyPreventa,
                OperationalDateTime.dayRange(OperationalDateTime.today())
        );
        return PageResponse.from(leads);
    }

    public AgendadosGtrResumenResponse obtenerResumenAgendadosGtr(Long idEquipo) {
        java.time.LocalDate hoy = OperationalDateTime.today();
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        Map<String, Long> programadosHoyPorHora = new LinkedHashMap<>();
        for (int hora = 0; hora < 24; hora++) {
            programadosHoyPorHora.put(String.format("%02d", hora), 0L);
        }

        // Programados para HOY = citas cuya fecha_programacion cae hoy, sin importar cuando se
        // tipificaron (un agendado de ayer con hora ya pasada quedo programado para hoy). Se agrupa
        // por la hora de la cita para poder avisar cuando hay citas en la hora en curso.
        leadRepository.contarAgendadosGtrHoyPorHora(
                        Etapa.PREVENTA,
                        COMPORTAMIENTO_AGENDADO,
                        Accion.TIPIFICACION,
                        hoy,
                        equipos.filtrar(),
                        equipos.ids())
                .forEach(item -> programadosHoyPorHora.merge(
                        String.format("%02d", item.getHoraProgramada().getHour()),
                        item.getCantidad(),
                        Long::sum));

        long totalActivos = leadRepository.contarAgendadosGtrActivos(
                Etapa.PREVENTA, COMPORTAMIENTO_AGENDADO, Accion.TIPIFICACION, equipos.filtrar(), equipos.ids());
        return new AgendadosGtrResumenResponse(totalActivos, programadosHoyPorHora);
    }

    private Page<LeadAgendadoGtrResponse> listarAgendadosGtrOrdenados(PageRequest pageRequest, Long idEquipo) {
        LeadOrderingRules.validarDirection(pageRequest.getDirection());
        String sortBy = normalizarSortByAgendadosGtr(pageRequest.getSortBy());
        if (!LEAD_AGENDADOS_GTR_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Campo de ordenamiento no permitido: " + pageRequest.getSortBy());
        }
        boolean desc = LeadOrderingRules.isDesc(pageRequest);
        var estadoOrden = LeadOrderingRules.estadoSeguimientoOrden();
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        var pageable = org.springframework.data.domain.PageRequest.of(
                pageRequest.getPageNumber(),
                pageRequest.getPageSize()
        );

        return leadRepository.listarLeadsAgendadosGtrOrdenados(
                Etapa.PREVENTA,
                COMPORTAMIENTO_AGENDADO,
                Accion.TIPIFICACION,
                equipos.filtrar(),
                equipos.ids(),
                sortBy,
                desc,
                estadoOrden.nuevo(),
                estadoOrden.enGestion(),
                estadoOrden.asignado(),
                estadoOrden.gestionado(),
                pageable
        );
    }

    private String normalizarSortByAgendadosGtr(String sortBy) {
        return "createdAt".equals(sortBy) ? "programado" : sortBy;
    }

    public PageResponse<LeadResponse> listarBandejaVenta(
            String lead,
            TipoGrupoVenta tipoGrupo,
            List<String> valoresGrupo,
            boolean sinValor,
            Long idEquipo,
            PageRequest pageRequest
    ) {
        return listarBandejaVenta(lead, tipoGrupo, valoresGrupo, sinValor, idEquipo, null, null, pageRequest);
    }

    public PageResponse<LeadResponse> listarBandejaVenta(
            String lead,
            TipoGrupoVenta tipoGrupo,
            List<String> valoresGrupo,
            boolean sinValor,
            Long idEquipo,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            PageRequest pageRequest
    ) {
        return listarBandejaVenta(
                lead, tipoGrupo, valoresGrupo, sinValor, idEquipo, fechaDesde, fechaHasta, null, null, pageRequest
        );
    }

    public PageResponse<LeadResponse> listarBandejaVenta(
            String lead,
            TipoGrupoVenta tipoGrupo,
            List<String> valoresGrupo,
            boolean sinValor,
            Long idEquipo,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            CampoFechaListadoVenta campoFecha,
            TipoGrupoVenta groupBy,
            PageRequest pageRequest
    ) {
        return listarBandejaVenta(
                lead,
                tipoGrupo,
                valoresGrupo,
                sinValor,
                idEquipo,
                fechaDesde,
                fechaHasta,
                campoFecha,
                groupBy,
                pageRequest,
                ModoListadoVentaPlataforma.OPERATIVO
        );
    }

    PageResponse<LeadResponse> listarBandejaVenta(
            String lead,
            TipoGrupoVenta tipoGrupo,
            List<String> valoresGrupo,
            boolean sinValor,
            Long idEquipo,
            PageRequest pageRequest,
            ModoListadoVentaPlataforma modoListado
    ) {
        return listarBandejaVenta(lead, tipoGrupo, valoresGrupo, sinValor, idEquipo, null, null, null, null, pageRequest, modoListado);
    }

    PageResponse<LeadResponse> listarBandejaVenta(
            String lead,
            TipoGrupoVenta tipoGrupo,
            List<String> valoresGrupo,
            boolean sinValor,
            Long idEquipo,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            CampoFechaListadoVenta campoFecha,
            TipoGrupoVenta groupBy,
            PageRequest pageRequest,
            ModoListadoVentaPlataforma modoListado
    ) {
        CampoFechaListadoVenta campo = campoFecha == null ? CampoFechaListadoVenta.INGRESO : campoFecha;
        if (!CAMPO_FECHA_PLATAFORMA_PERMITIDOS.contains(campo.name())) {
            throw new BadRequestException("Campo de fecha no permitido para plataforma: " + campo);
        }
        String groupByName = groupBy == null ? "SIN_AGRUPAR" : groupBy.name();
        if (!"SIN_AGRUPAR".equals(groupByName) && !GROUP_BY_PLATAFORMA_PERMITIDOS.contains(groupByName)) {
            throw new BadRequestException("Agrupador no permitido para plataforma: " + groupBy);
        }
        // Orden. Los defaults historicos (createdAt/lastEntryAt) se mapean a fecha de ingreso desc.
        String rawSort = pageRequest.getSortBy();
        boolean sortLegacy = "createdAt".equals(rawSort) || "lastEntryAt".equals(rawSort);
        String sortBy = sortLegacy ? "fechaIngresoEtapa" : rawSort;
        LeadOrderingRules.validarDirection(pageRequest.getDirection());
        if (!LEAD_PLATAFORMA_VENTA_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Campo de ordenamiento no permitido: " + rawSort);
        }
        boolean sortDesc = sortLegacy || LeadOrderingRules.isDesc(pageRequest);
        var estadoOrden = LeadOrderingRules.estadoSeguimientoOrden();

        BusquedaVentaFiltro busqueda = resolverBusquedaVenta(lead);
        boolean busquedaExplicita = busqueda.buscando();
        RangoOperativoVenta rango = resolverRangoOperativoVenta(busquedaExplicita, fechaDesde, fechaHasta);
        GrupoVentaFiltro grupo = busquedaExplicita
                ? new GrupoVentaFiltro(false, "", List.of(), false)
                : resolverFiltroGrupoVenta(tipoGrupo, valoresGrupo, sinValor);
        ModoListadoVentaPlataforma modoEfectivo = busquedaExplicita
                ? ModoListadoVentaPlataforma.HISTORICO
                : modoListado;
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        // El orden lo fija la query (groupBy primario + sortBy secundario, ver JPQL). Pageable sin
        // sort para no agregar un ORDER BY extra que descuadre la paginacion entre paginas.
        Page<LeadResponse> leads = leadRepository.listarBandejaVenta(
                Etapa.VENTA,
                busqueda.searchPattern(),
                busqueda.buscarPorUsermeta(),
                campo.name(),
                rango.inicio(),
                rango.finExclusivo(),
                grupo.filtrar(),
                grupo.tipo(),
                grupo.valores(),
                grupo.sinValor(),
                Accion.TIPIFICACION,
                TIPIFICACION_PROGRAMADO,
                Set.of(TIPIFICACION_SUBSANABLE, TIPIFICACION_NO_RECUPERABLE),
                Etapa.PREVENTA,
                modoEfectivo.excluirTipificacionesSeparadas(),
                equipos.filtrar(),
                equipos.ids(),
                groupByName,
                sortBy,
                sortDesc,
                estadoOrden.nuevo(),
                estadoOrden.enGestion(),
                estadoOrden.asignado(),
                estadoOrden.gestionado(),
                org.springframework.data.domain.PageRequest.of(pageRequest.getPageNumber(), pageRequest.getPageSize())
        );
        aplicarTotalesAsignacion(leads.getContent(), LeadResponse::getId, LeadResponse::setTotalAsignaciones);
        return PageResponse.from(leads);
    }

    public PageResponse<LeadBandejaVentaResponse> listarBandejaVentaNormalizada(
            String lead,
            List<String> codigosTipificacion,
            boolean sinTipificacion,
            List<String> codigosSubtipificacion,
            boolean sinSubtipificacion,
            Long idProveedor,
            Long idDepartamento,
            Long idProvincia,
            Long idDistrito,
            String estado,
            String nombrePlan,
            String nombreGestor,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            CampoFechaListadoVenta campoFecha,
            TipoGrupoVenta groupBy,
            PageRequest pageRequest
    ) {
        CampoFechaListadoVenta campo = campoFecha == null ? CampoFechaListadoVenta.INGRESO : campoFecha;
        if (!CAMPO_FECHA_BANDEJA_VENTA_NORMALIZADA_PERMITIDOS.contains(campo.name())) {
            throw new BadRequestException("Campo de fecha no permitido para bandeja normalizada: " + campo);
        }
        String groupByName = groupBy == null ? "SIN_AGRUPAR" : groupBy.name();
        if (!"SIN_AGRUPAR".equals(groupByName) && !GROUP_BY_BANDEJA_VENTA_NORMALIZADA_PERMITIDOS.contains(groupByName)) {
            throw new BadRequestException("Agrupador no permitido para bandeja normalizada: " + groupBy);
        }
        String rawSort = pageRequest.getSortBy();
        String sortBy = "createdAt".equals(rawSort) || "lastEntryAt".equals(rawSort) ? "fechaRelevante" : rawSort;
        LeadOrderingRules.validarDirection(pageRequest.getDirection());
        if (!LEAD_BANDEJA_VENTA_NORMALIZADA_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Campo de ordenamiento no permitido: " + rawSort);
        }
        boolean sortDesc = LeadOrderingRules.isDesc(pageRequest);
        RangoFechas rango = campo == CampoFechaListadoVenta.PROGRAMACION
                ? resolverRangoFuturo(fechaDesde, fechaHasta, 30)
                : resolverRangoUltimosDias(fechaDesde, fechaHasta, 30);
        Instant tsDesde = OperationalDateTime.startOfDay(rango.desde());
        Instant tsHasta = OperationalDateTime.endExclusiveOfDay(rango.hasta());
        ProveedorScopeService.Scope provScope = resolverProveedoresBandeja(idProveedor);
        BusquedaVentaFiltro busqueda = resolverBusquedaVenta(lead);
        EstadoSeguimiento estadoFiltro = estado != null ? EstadoSeguimiento.valueOf(estado) : null;
        var estadoOrden = LeadOrderingRules.estadoSeguimientoOrden();
        List<String> tips = normalizarCodigosBandeja(codigosTipificacion);
        List<String> subtips = normalizarCodigosBandeja(codigosSubtipificacion);
        boolean filtrarTipSub = !tips.isEmpty() || !subtips.isEmpty() || sinTipificacion || sinSubtipificacion;
        List<String> tipsQuery = !tips.isEmpty() ? tips : List.of("__SIN_FILTRO__");
        List<String> subtipsQuery = !subtips.isEmpty() ? subtips : List.of("__SIN_FILTRO__");
        org.springframework.data.domain.PageRequest pageable = org.springframework.data.domain.PageRequest.of(
                pageRequest.getPageNumber(),
                pageRequest.getPageSize()
        );

        Page<LeadBandejaVentaResponse> leads = leadRepository.listarBandejaVentaUnificada(
                Accion.TIPIFICACION,
                Etapa.VENTA,
                Etapa.PREVENTA,
                busqueda.searchPattern(),
                busqueda.buscarPorUsermeta(),
                filtrarTipSub,
                tipsQuery,
                sinTipificacion,
                subtipsQuery,
                sinSubtipificacion,
                campo.name(),
                rango.desde(),
                rango.hasta(),
                tsDesde,
                tsHasta,
                provScope.restringido(),
                provScope.idsParaQuery(),
                idDepartamento != null,
                idDepartamento != null ? idDepartamento : 0L,
                idProvincia != null,
                idProvincia != null ? idProvincia : 0L,
                idDistrito != null,
                idDistrito != null ? idDistrito : 0L,
                estadoFiltro != null,
                estadoFiltro != null ? estadoFiltro : EstadoSeguimiento.NUEVO,
                nombrePlan != null && !nombrePlan.isBlank(),
                nombrePlan != null ? nombrePlan.trim() : "",
                nombreGestor != null && !nombreGestor.isBlank(),
                nombreGestor != null ? nombreGestor.trim() : "",
                groupByName,
                sortBy,
                sortDesc,
                estadoOrden.nuevo(),
                estadoOrden.enGestion(),
                estadoOrden.asignado(),
                estadoOrden.gestionado(),
                pageable
        );
        CampoFechaListadoVenta campoPresentacion = campo == CampoFechaListadoVenta.INGRESO
                ? CampoFechaListadoVenta.AUTO
                : campo;
        Map<Long, Set<ComportamientoTipificacion>> comportamientosPorSubtipificacion =
                resolverComportamientosBandejaVenta(leads.getContent());
        leads.getContent().forEach(row -> {
            Long idSubtipificacionBandeja = resolverIdSubtipificacionBandeja(row);
            normalizarFechaRelevanteBandejaVenta(
                    row,
                    campoPresentacion,
                    idSubtipificacionBandeja == null
                            ? null
                            : comportamientosPorSubtipificacion.get(idSubtipificacionBandeja)
            );
        });
        return PageResponse.from(leads);
    }

    public List<String> listarGestoresDistintosBandejaVenta(Long idProveedor) {
        ProveedorScopeService.Scope provScope = resolverProveedoresBandeja(idProveedor);
        return leadRepository.listarGestoresDistintos(
                Etapa.VENTA,
                provScope.restringido(),
                provScope.idsParaQuery()
        );
    }

    private List<String> normalizarCodigosBandeja(List<String> codigos) {
        if (codigos == null) {
            return List.of();
        }
        return codigos.stream()
                .filter(Objects::nonNull)
                .map(codigo -> codigo.trim().toUpperCase(Locale.ROOT))
                .filter(codigo -> !codigo.isBlank())
                .distinct()
                .toList();
    }

    private List<Etapa> etapasActualesBandejaVenta(List<Etapa> etapasActuales) {
        if (etapasActuales == null || etapasActuales.isEmpty()) {
            return List.of(Etapa.VENTA, Etapa.PREVENTA, Etapa.POSTVENTA, Etapa.COBRANZA);
        }
        return etapasActuales.stream().filter(Objects::nonNull).distinct().toList();
    }

    private Map<Long, Set<ComportamientoTipificacion>> resolverComportamientosBandejaVenta(
            List<LeadBandejaVentaResponse> leads
    ) {
        Set<Long> ids = leads.stream()
                .map(this::resolverIdSubtipificacionBandeja)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        return subtipificacionRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(
                        Subtipificacion::getId,
                        subtipificacion -> subtipificacion.getComportamientos() == null
                                ? Set.of()
                                : new HashSet<>(subtipificacion.getComportamientos())
                ));
    }

    private Long resolverIdSubtipificacionBandeja(LeadBandejaVentaResponse lead) {
        return lead.getIdSubtipificacionBandeja() != null
                ? lead.getIdSubtipificacionBandeja()
                : lead.getIdSubtipificacionActual();
    }

    private void normalizarFechaRelevanteBandejaVenta(
            LeadBandejaVentaResponse lead,
            CampoFechaListadoVenta campo,
            Set<ComportamientoTipificacion> comportamientos
    ) {
        TipoFechaRelevanteVenta tipo = switch (campo) {
            case AUTO -> inferirTipoFechaRelevanteBandejaVenta(lead, comportamientos);
            case PROGRAMACION -> TipoFechaRelevanteVenta.PROGRAMACION;
            case RECHAZO -> TipoFechaRelevanteVenta.RECHAZO;
            case INSTALACION -> TipoFechaRelevanteVenta.INSTALACION;
            case TIPIFICACION, TIPIFICACION_INSTALADO -> TipoFechaRelevanteVenta.TIPIFICACION;
            case INGRESO -> TipoFechaRelevanteVenta.INGRESO;
            case ULTIMA_GESTION -> TipoFechaRelevanteVenta.ULTIMA_GESTION;
        };
        lead.setTipoFechaRelevante(tipo);
        switch (tipo) {
            case PROGRAMACION -> {
                lead.setFechaRelevante(lead.getFechaProgramacion());
                lead.setHoraRelevante(lead.getHoraProgramada());
            }
            case RECHAZO -> lead.setFechaRelevante(lead.getFechaRechazo());
            case INSTALACION -> lead.setFechaRelevante(lead.getFechaInstalacion());
            case REGISTRO_CRM -> lead.setFechaRelevanteAt(lead.getFechaRegistroCrm());
            case GRABACION -> lead.setFechaRelevanteAt(lead.getFechaGrabacion());
            case TIPIFICACION -> lead.setFechaRelevanteAt(lead.getFechaTipificacion());
            case INGRESO -> lead.setFechaRelevanteAt(lead.getFechaIngresoEtapa() == null ? lead.getLastEntryAt() : lead.getFechaIngresoEtapa());
            case ULTIMA_GESTION -> lead.setFechaRelevanteAt(lead.getFechaUltimaGestion());
        }
    }

    private TipoFechaRelevanteVenta inferirTipoFechaRelevanteBandejaVenta(
            LeadBandejaVentaResponse lead,
            Set<ComportamientoTipificacion> comportamientos
    ) {
        Set<ComportamientoTipificacion> efectivos = comportamientos == null ? Set.of() : comportamientos;
        if (efectivos.contains(ComportamientoTipificacion.REGISTRA_CRM)
                && lead.getFechaRegistroCrm() != null) {
            return TipoFechaRelevanteVenta.REGISTRO_CRM;
        }
        if (efectivos.contains(ComportamientoTipificacion.ES_GRABACION)
                && lead.getFechaGrabacion() != null) {
            return TipoFechaRelevanteVenta.GRABACION;
        }
        if (efectivos.contains(ComportamientoTipificacion.REQUIERE_FECHA_PROGRAMACION)
                && lead.getFechaProgramacion() != null) {
            return TipoFechaRelevanteVenta.PROGRAMACION;
        }
        if (efectivos.contains(ComportamientoTipificacion.REQUIERE_FECHA_RECHAZO)
                && lead.getFechaRechazo() != null) {
            return TipoFechaRelevanteVenta.RECHAZO;
        }
        if (efectivos.contains(ComportamientoTipificacion.REQUIERE_FECHA_INSTALACION)
                && lead.getFechaInstalacion() != null) {
            return TipoFechaRelevanteVenta.INSTALACION;
        }
        return TipoFechaRelevanteVenta.TIPIFICACION;
    }

    private RangoOperativoVenta resolverRangoOperativoVenta(
            boolean busquedaExplicita,
            LocalDate fechaDesde,
            LocalDate fechaHasta
    ) {
        if (busquedaExplicita) {
            return new RangoOperativoVenta(Instant.EPOCH, Instant.parse("9999-12-31T00:00:00Z"));
        }
        RangoFechas rango = resolverRangoUltimosDias(fechaDesde, fechaHasta, 30);
        return new RangoOperativoVenta(
                OperationalDateTime.startOfDay(rango.desde()),
                OperationalDateTime.endExclusiveOfDay(rango.hasta())
        );
    }

    private RangoFechas resolverRangoUltimosDias(LocalDate fechaDesde, LocalDate fechaHasta, int dias) {
        LocalDate hasta = fechaHasta == null ? OperationalDateTime.today() : fechaHasta;
        LocalDate desde = fechaDesde == null ? hasta.minusDays(dias) : fechaDesde;
        validarRangoFechas(desde, hasta);
        return new RangoFechas(desde, hasta);
    }

    private RangoFechas resolverRangoFuturo(LocalDate fechaDesde, LocalDate fechaHasta, int dias) {
        LocalDate desde = fechaDesde == null ? OperationalDateTime.today() : fechaDesde;
        LocalDate hasta = fechaHasta == null ? desde.plusDays(dias) : fechaHasta;
        validarRangoFechas(desde, hasta);
        return new RangoFechas(desde, hasta);
    }

    private void validarRangoFechas(LocalDate desde, LocalDate hasta) {
        if (desde.isAfter(hasta)) {
            throw new BadRequestException("La fecha de inicio no puede ser posterior a la fecha final");
        }
    }

    private record RangoFechas(LocalDate desde, LocalDate hasta) {
    }

    private record RangoOperativoVenta(Instant inicio, Instant finExclusivo) {
    }

    public LeadVentaAgrupacionesResponse listarAgrupacionesBandejaVenta(String lead, Long idEquipo) {
        return listarAgrupacionesBandejaVenta(lead, idEquipo, null, null);
    }

    public LeadVentaAgrupacionesResponse listarAgrupacionesBandejaVenta(
            String lead,
            Long idEquipo,
            LocalDate fechaDesde,
            LocalDate fechaHasta
    ) {
        BusquedaVentaFiltro busqueda = resolverBusquedaVenta(lead);
        RangoFechas rango = resolverRangoUltimosDias(fechaDesde, fechaHasta, 30);
        Instant inicioRango = OperationalDateTime.startOfDay(rango.desde());
        Instant finRango = OperationalDateTime.endExclusiveOfDay(rango.hasta());
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        return mapearAgrupacionesVenta(
                busqueda.searchPattern(),
                busqueda.buscarPorUsermeta(),
                inicioRango,
                finRango,
                null,
                equipos,
                ModoListadoVentaPlataforma.OPERATIVO
        );
    }

    public PageResponse<LeadResponse> listarLeadsVentaProgramadosAsignados(PageRequest pageRequest, Long idEquipo) {
        return listarLeadsVentaProgramadosAsignados(pageRequest, idEquipo, null, null);
    }

    public PageResponse<LeadResponse> listarLeadsVentaProgramadosAsignados(
            PageRequest pageRequest,
            Long idEquipo,
            LocalDate fechaDesde,
            LocalDate fechaHasta
    ) {
        return listarLeadsVentaProgramadosAsignados(
                pageRequest, idEquipo, fechaDesde, fechaHasta, CampoFechaListadoVenta.PROGRAMACION
        );
    }

    public PageResponse<LeadResponse> listarLeadsVentaProgramadosAsignados(
            PageRequest pageRequest,
            Long idEquipo,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            CampoFechaListadoVenta campoFecha
    ) {
        return listarLeadsVentaProgramadosAsignados(pageRequest, idEquipo, fechaDesde, fechaHasta, campoFecha, null);
    }

    public PageResponse<LeadResponse> listarLeadsVentaProgramadosAsignados(
            PageRequest pageRequest,
            Long idEquipo,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            CampoFechaListadoVenta campoFecha,
            TipoGrupoVenta groupBy
    ) {
        CampoFechaListadoVenta campo = campoFecha == null ? CampoFechaListadoVenta.PROGRAMACION : campoFecha;
        if (!CAMPO_FECHA_PROGRAMADOS_PERMITIDOS.contains(campo.name())) {
            throw new BadRequestException("Campo de fecha no permitido para programados: " + campo);
        }
        // Agrupador categorico opcional (null = sin agrupar). Fija el orden primario de la query.
        String groupByName = groupBy == null ? "SIN_AGRUPAR" : groupBy.name();
        if (!"SIN_AGRUPAR".equals(groupByName) && !GROUP_BY_PROGRAMADOS_PERMITIDOS.contains(groupByName)) {
            throw new BadRequestException("Agrupador no permitido para programados: " + groupBy);
        }

        // Orden. Los defaults historicos (createdAt/lastEntryAt) se mapean al orden operativo por
        // fecha de programacion ascendente, que es el que la bandeja usaba de forma fija.
        String rawSort = pageRequest.getSortBy();
        boolean sortLegacy = "createdAt".equals(rawSort) || "lastEntryAt".equals(rawSort);
        String sortBy = sortLegacy ? "fechaProgramacion" : rawSort;
        LeadOrderingRules.validarDirection(pageRequest.getDirection());
        if (!LEAD_PROGRAMADOS_VENTA_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Campo de ordenamiento no permitido: " + rawSort);
        }
        boolean sortDesc = !sortLegacy && LeadOrderingRules.isDesc(pageRequest);
        var estadoOrden = LeadOrderingRules.estadoSeguimientoOrden();

        // Rango operativo. PROGRAMACION mira al futuro (agenda proxima); ingreso / ultima gestion
        // miran al pasado. La query filtra por dia operativo (Instant) o por LocalDate segun campo.
        RangoFechas rango = campo == CampoFechaListadoVenta.PROGRAMACION
                ? resolverRangoFuturo(fechaDesde, fechaHasta, 30)
                : resolverRangoUltimosDias(fechaDesde, fechaHasta, 30);
        Instant tsDesde = OperationalDateTime.startOfDay(rango.desde());
        Instant tsHasta = OperationalDateTime.endExclusiveOfDay(rango.hasta());

        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        Page<LeadResponse> leads = leadRepository.listarLeadsProgramadosVentaAsignados(
                Etapa.VENTA,
                TIPIFICACION_PROGRAMADO,
                SUBTIPIFICACION_PROGRAMACION_CANCELADA,
                Accion.TIPIFICACION,
                Etapa.PREVENTA,
                campo.name(),
                rango.desde(),
                rango.hasta(),
                tsDesde,
                tsHasta,
                equipos.filtrar(),
                equipos.ids(),
                groupByName,
                sortBy,
                sortDesc,
                estadoOrden.nuevo(),
                estadoOrden.enGestion(),
                estadoOrden.asignado(),
                estadoOrden.gestionado(),
                org.springframework.data.domain.PageRequest.of(pageRequest.getPageNumber(), pageRequest.getPageSize())
        );
        aplicarTotalesAsignacion(leads.getContent(), LeadResponse::getId, LeadResponse::setTotalAsignaciones);
        return PageResponse.from(leads);
    }

    public PageResponse<LeadResponse> listarLeadsVentaRechazados(
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            PageRequest pageRequest,
            Long idEquipo
    ) {
        return listarLeadsVentaRechazados(fechaDesde, fechaHasta, pageRequest, idEquipo, CampoFechaListadoVenta.RECHAZO, null);
    }

    public PageResponse<LeadResponse> listarLeadsVentaRechazados(
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            PageRequest pageRequest,
            Long idEquipo,
            CampoFechaListadoVenta campoFecha,
            TipoGrupoVenta groupBy
    ) {
        return listarLeadsVentaPorFechaRechazo(
                fechaDesde,
                fechaHasta,
                pageRequest,
                idEquipo,
                Set.of(TIPIFICACION_NO_RECUPERABLE),
                List.of(Etapa.VENTA, Etapa.PREVENTA),
                false,
                campoFecha,
                groupBy
        );
    }

    public PageResponse<LeadResponse> listarLeadsVentaSubsanables(
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            PageRequest pageRequest,
            Long idEquipo
    ) {
        return listarLeadsVentaSubsanables(fechaDesde, fechaHasta, pageRequest, idEquipo, CampoFechaListadoVenta.RECHAZO, null);
    }

    public PageResponse<LeadResponse> listarLeadsVentaSubsanables(
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            PageRequest pageRequest,
            Long idEquipo,
            CampoFechaListadoVenta campoFecha,
            TipoGrupoVenta groupBy
    ) {
        return listarLeadsVentaPorFechaRechazo(
                fechaDesde,
                fechaHasta,
                pageRequest,
                idEquipo,
                Set.of(TIPIFICACION_SUBSANABLE),
                List.of(Etapa.VENTA),
                true,
                campoFecha,
                groupBy
        );
    }

    private PageResponse<LeadResponse> listarLeadsVentaPorFechaRechazo(
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            PageRequest pageRequest,
            Long idEquipo,
            Set<String> tipificaciones,
            List<Etapa> etapasPermitidas,
            boolean exigirTipificacionActual,
            CampoFechaListadoVenta campoFecha,
            TipoGrupoVenta groupBy
    ) {
        LocalDate hasta = fechaHasta == null ? OperationalDateTime.today() : fechaHasta;
        LocalDate desde = fechaDesde == null ? hasta.minusDays(30) : fechaDesde;
        if (desde.isAfter(hasta)) {
            throw new BadRequestException("La fecha de inicio no puede ser posterior a la fecha final");
        }
        Instant tsDesde = OperationalDateTime.startOfDay(desde);
        Instant tsHasta = OperationalDateTime.endExclusiveOfDay(hasta);

        CampoFechaListadoVenta campo = campoFecha == null ? CampoFechaListadoVenta.RECHAZO : campoFecha;
        if (!CAMPO_FECHA_RECHAZADOS_PERMITIDOS.contains(campo.name())) {
            throw new BadRequestException("Campo de fecha no permitido para rechazados/subsanables: " + campo);
        }
        String groupByName = groupBy == null ? "SIN_AGRUPAR" : groupBy.name();
        if (!"SIN_AGRUPAR".equals(groupByName) && !GROUP_BY_RECHAZADOS_PERMITIDOS.contains(groupByName)) {
            throw new BadRequestException("Agrupador no permitido para rechazados/subsanables: " + groupBy);
        }

        String sortBy = "createdAt".equals(pageRequest.getSortBy()) ? "fechaRechazo" : pageRequest.getSortBy();
        boolean sortDesc = "createdAt".equals(pageRequest.getSortBy())
                && "asc".equalsIgnoreCase(pageRequest.getDirection())
                || LeadOrderingRules.isDesc(pageRequest);
        LeadOrderingRules.validarDirection(pageRequest.getDirection());
        if (!LEAD_RECHAZADOS_VENTA_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Campo de ordenamiento no permitido: " + pageRequest.getSortBy());
        }
        var estadoOrden = LeadOrderingRules.estadoSeguimientoOrden();
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        Page<LeadResponse> leads = leadRepository.listarLeadsVentaRechazados(
                Accion.TIPIFICACION,
                Etapa.VENTA,
                Etapa.PREVENTA,
                tipificaciones,
                campo.name(),
                desde,
                hasta,
                tsDesde,
                tsHasta,
                etapasPermitidas,
                exigirTipificacionActual,
                equipos.filtrar(),
                equipos.ids(),
                groupByName,
                sortBy,
                sortDesc,
                estadoOrden.nuevo(),
                estadoOrden.enGestion(),
                estadoOrden.asignado(),
                estadoOrden.gestionado(),
                org.springframework.data.domain.PageRequest.of(pageRequest.getPageNumber(), pageRequest.getPageSize())
        );
        aplicarTotalesAsignacion(leads.getContent(), LeadResponse::getId, LeadResponse::setTotalAsignaciones);
        return PageResponse.from(leads);
    }

    public PageResponse<LeadInstaladoBackofficeResponse> listarLeadsVentaInstalados(
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            PageRequest pageRequest,
            Long idEquipo
    ) {
        return listarLeadsVentaInstalados(fechaDesde, fechaHasta, pageRequest, idEquipo, CampoFechaListadoVenta.INSTALACION, null);
    }

    public PageResponse<LeadInstaladoBackofficeResponse> listarLeadsVentaInstalados(
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            PageRequest pageRequest,
            Long idEquipo,
            CampoFechaListadoVenta campoFecha,
            TipoGrupoVenta groupBy
    ) {
        LocalDate hasta = fechaHasta == null ? OperationalDateTime.today() : fechaHasta;
        LocalDate desde = fechaDesde == null ? hasta.minusDays(30) : fechaDesde;
        if (desde.isAfter(hasta)) {
            throw new BadRequestException("La fecha de inicio no puede ser posterior a la fecha final");
        }
        Instant tsDesde = OperationalDateTime.startOfDay(desde);
        Instant tsHasta = OperationalDateTime.endExclusiveOfDay(hasta);

        CampoFechaListadoVenta campo = campoFecha == null ? CampoFechaListadoVenta.INSTALACION : campoFecha;
        if (!CAMPO_FECHA_INSTALADOS_PERMITIDOS.contains(campo.name())) {
            throw new BadRequestException("Campo de fecha no permitido para instalados: " + campo);
        }
        String groupByName = groupBy == null ? "SIN_AGRUPAR" : groupBy.name();
        if (!"SIN_AGRUPAR".equals(groupByName) && !GROUP_BY_INSTALADOS_PERMITIDOS.contains(groupByName)) {
            throw new BadRequestException("Agrupador no permitido para instalados: " + groupBy);
        }

        String sortBy = "createdAt".equals(pageRequest.getSortBy()) ? "fechaInstalacion" : pageRequest.getSortBy();
        boolean sortDesc = "createdAt".equals(pageRequest.getSortBy())
                && "asc".equalsIgnoreCase(pageRequest.getDirection())
                || LeadOrderingRules.isDesc(pageRequest);
        LeadOrderingRules.validarDirection(pageRequest.getDirection());
        if (!LEAD_INSTALADOS_VENTA_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Campo de ordenamiento no permitido: " + pageRequest.getSortBy());
        }

        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        Page<LeadInstaladoBackofficeResponse> leads = leadRepository.listarLeadsVentaInstalados(
                Accion.TIPIFICACION,
                Etapa.VENTA,
                Etapa.PREVENTA,
                TIPIFICACION_INSTALADO,
                campo.name(),
                desde,
                hasta,
                tsDesde,
                tsHasta,
                List.of(Etapa.POSTVENTA, Etapa.COBRANZA),
                equipos.filtrar(),
                equipos.ids(),
                groupByName,
                sortBy,
                sortDesc,
                org.springframework.data.domain.PageRequest.of(pageRequest.getPageNumber(), pageRequest.getPageSize())
        );
        leads.getContent().forEach(this::normalizarEstadoClienteInstalado);
        return PageResponse.from(leads);
    }

    private void normalizarEstadoClienteInstalado(LeadInstaladoBackofficeResponse lead) {
        if (lead.getEstadoClientePostventa() == null) {
            lead.setEstadoClientePostventa(EstadoClientePostventa.ACTIVO);
        }
    }

    public PageResponse<LeadInstalacionCorreccionCandidatoResponse> listarCorreccionesInstalacionVenta(
            String buscar,
            Long idEquipo,
            PageRequest pageRequest
    ) {
        String sortBy = "createdAt".equals(pageRequest.getSortBy()) ? "fechaTipificacionInstalado" : pageRequest.getSortBy();
        boolean sortDesc = "createdAt".equals(pageRequest.getSortBy())
                && "asc".equalsIgnoreCase(pageRequest.getDirection())
                || LeadOrderingRules.isDesc(pageRequest);
        LeadOrderingRules.validarDirection(pageRequest.getDirection());
        if (!LEAD_CORRECCION_INSTALACION_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Campo de ordenamiento no permitido: " + pageRequest.getSortBy());
        }

        String normalizado = normalizarBusquedaCorreccionInstalacion(buscar);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        Page<LeadInstalacionCorreccionCandidatoResponse> leads = leadRepository.listarCorreccionesInstalacionVenta(
                Accion.TIPIFICACION,
                Etapa.VENTA,
                TIPIFICACION_INSTALADO,
                "CLARO",
                List.of(Etapa.VENTA, Etapa.POSTVENTA),
                equipos.filtrar(),
                equipos.ids(),
                !normalizado.isBlank(),
                "%" + normalizado + "%",
                sortBy,
                sortDesc,
                org.springframework.data.domain.PageRequest.of(pageRequest.getPageNumber(), pageRequest.getPageSize())
        );
        return PageResponse.from(leads);
    }

    private String normalizarBusquedaCorreccionInstalacion(String buscar) {
        String raw = buscar == null ? "" : buscar.trim();
        if (raw.startsWith("@")) {
            return raw.replaceAll("\\s+", "").replaceFirst("^@+", "");
        }
        return raw.replaceAll("\\s+", "");
    }

    public PageResponse<LeadAsesorVentasResponse> listarBandejaAsesorVentas(PageRequest pageRequest) {
        return listarBandejaAsesorVentas(currentUser.empleadoID(), pageRequest);
    }

    public PageResponse<LeadAsesorVentasResponse> listarBandejaAsesorVentas(Long idAsesor, PageRequest pageRequest) {
        Page<Lead> leads = obtenerLeadsPendientesAsesorVentas(idAsesor, pageRequest);
        return mapearBandejaAsesorVentas(leads);
    }

    public List<SupervisorVentasResumenResponse> listarResumenSupervisorVentas(List<Long> idsAsesor, Long idEquipo) {
        LocalDate hoy = OperationalDateTime.today();
        OperationalDateTime.InstantRange rangoHoy = OperationalDateTime.dayRange(hoy);
        OperationalDateTime.InstantRange rangoMes = OperationalDateTime.monthRange(YearMonth.from(hoy));

        List<Long> asesorIds = idsAsesor == null ? List.of() : idsAsesor.stream().distinct().toList();
        boolean filtrarAsesores = !asesorIds.isEmpty();
        RankingEquipoScope equipos = resolverEquipoSupervisorSeleccionado(idEquipo);

        Map<Long, ResumenSupervisorVentasAccumulator> acumulados = new HashMap<>();

        leadRepository.resumirAsignadosActualesPorAsesor(
                        Etapa.PREVENTA,
                        List.of(EstadoSeguimiento.ASIGNADO, EstadoSeguimiento.EN_GESTION),
                        filtrarAsesores,
                        asesorIds,
                        equipos.filtrar(),
                        equipos.ids()
                )
                .forEach(row -> {
                    ResumenSupervisorVentasAccumulator item = obtenerAcumulador(acumulados, row.getIdAsesor(), row.getNombreAsesor());
                    item.asignadosActuales = row.getCantidad();
                });

        eventoRepository.resumirTipificacionesPorAsesor(
                        Accion.TIPIFICACION,
                        rangoHoy.inicio(),
                        rangoHoy.fin(),
                        filtrarAsesores,
                        asesorIds,
                        idEquipo
                )
                .forEach(row -> {
                    ResumenSupervisorVentasAccumulator item = obtenerAcumulador(acumulados, row.getIdAsesor(), row.getNombreAsesor());
                    item.gestionadosHoy = row.getCantidad();
                });

        eventoRepository.resumirPreventasPorAsesor(
                        Accion.TIPIFICACION,
                        COMPORTAMIENTO_CIERRE_PREVENTA,
                        rangoHoy.inicio(),
                        rangoHoy.fin(),
                        filtrarAsesores,
                        asesorIds,
                        idEquipo
                )
                .forEach(row -> {
                    ResumenSupervisorVentasAccumulator item = obtenerAcumulador(acumulados, row.getIdAsesor(), row.getNombreAsesor());
                    item.preventasHoy = row.getCantidad();
                });

        eventoRepository.resumirPreventasMensualesPorProveedor(
                        Accion.TIPIFICACION,
                        COMPORTAMIENTO_CIERRE_PREVENTA,
                        rangoMes.inicio(),
                        rangoMes.fin(),
                        filtrarAsesores,
                        asesorIds,
                        idEquipo
                )
                .forEach(row -> {
                    ResumenSupervisorVentasAccumulator item = obtenerAcumulador(acumulados, row.getIdAsesor(), row.getNombreAsesor());
                    item.preventasMes += row.getCantidad();
                    item.preventasMesPorProveedor.add(new SupervisorVentasProveedorResumenResponse(
                            row.getIdProveedor(),
                            row.getNombreProveedor(),
                            row.getCantidad()
                    ));
                });

        return acumulados.values().stream()
                .sorted(Comparator.comparing(ResumenSupervisorVentasAccumulator::nombreAsesorOrdenable)
                        .thenComparing(ResumenSupervisorVentasAccumulator::idAsesor))
                .map(ResumenSupervisorVentasAccumulator::toResponse)
                .toList();
    }

    public LeadDetalleResponse obtenerDetalleLeadAsignado(Long idLead, Etapa etapa) {
        Long idAsesor = currentUser.empleadoID();
        Lead lead = leadRepository.buscarDetalleAsesor(idLead, idAsesor, etapa)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        if (etapa == Etapa.POSTVENTA) {
            postventaAsesorProveedorService.validarLeadVisibleParaUsuarioActual(lead);
        }

        Instant fechaAsignacion = eventoRepository.findTopByIdLeadAndAccionOrderByCreatedAtDesc(idLead, Accion.ASIGNACION)
                .map(Evento::getCreatedAt)
                .orElse(null);

        return toDetalleResponse(lead, fechaAsignacion, obtenerTotalAsignaciones(lead.getId()));
    }

    public LeadDetalleResponse obtenerDetalleLeadPostventaConsulta(Long idLead) {
        Lead lead = leadRepository.buscarDetalleCompletoPorId(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        if (lead.getEtapa() != Etapa.POSTVENTA && lead.getEtapa() != Etapa.COBRANZA) {
            throw new NotFoundException(Lead.class, idLead);
        }
        postventaAsesorProveedorService.validarLeadVisibleParaUsuarioActual(lead);

        Instant fechaAsignacion = eventoRepository.findTopByIdLeadAndAccionOrderByCreatedAtDesc(idLead, Accion.ASIGNACION)
                .map(Evento::getCreatedAt)
                .orElse(null);

        return toDetalleResponse(lead, fechaAsignacion, obtenerTotalAsignaciones(lead.getId()));
    }

    public LeadDetalleResponse obtenerDetalleLeadVentaConsulta(Long idLead) {
        Lead lead = leadRepository.buscarDetalleCompletoPorId(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        validarLeadVisibleEnScopeActual(lead);

        Instant fechaAsignacion = eventoRepository.findTopByIdLeadAndAccionOrderByCreatedAtDesc(idLead, Accion.ASIGNACION)
                .map(Evento::getCreatedAt)
                .orElse(null);

        return toDetalleResponse(lead, fechaAsignacion, obtenerTotalAsignaciones(lead.getId()));
    }

    private void validarLeadVisibleEnScopeActual(Lead lead) {
        RankingEquipoScope scope = resolverEquiposActuales();
        if (scope.filtrar() && !scope.ids().contains(lead.getIdEquipo())) {
            throw new NotFoundException(Lead.class, lead.getId());
        }
    }

    // El asesor de PREVENTA puede ver el detalle de cualquier lead que tenga asignado, sin importar
    // la etapa: para PREVENTA es su gestión normal; para otra etapa es una atención GTR (solo lectura).
    public LeadDetalleResponse obtenerDetalleLeadAsignado(Long idLead) {
        Long idAsesor = currentUser.empleadoID();
        Lead lead = leadRepository.buscarDetalleAsesorCualquierEtapa(idLead, idAsesor)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));

        Instant fechaAsignacion = eventoRepository.findTopByIdLeadAndAccionOrderByCreatedAtDesc(idLead, Accion.ASIGNACION)
                .map(Evento::getCreatedAt)
                .orElse(null);

        return toDetalleResponse(lead, fechaAsignacion, obtenerTotalAsignaciones(lead.getId()));
    }

    /**
     * Detalle de gestion para SUPERVISOR_GTR. Este flujo no toma el lead ni lo asigna al usuario:
     * solo permite operar una PREVENTA que sigue sin equipo dentro del proveedor activo.
     */
    @Transactional(readOnly = true)
    public LeadDetalleResponse obtenerDetalleGestionSupervisorGtr(Long idLead) {
        Lead lead = obtenerLeadGestionSupervisorGtr(idLead, true);
        Instant fechaAsignacion = eventoRepository.findTopByIdLeadAndAccionOrderByCreatedAtDesc(idLead, Accion.ASIGNACION)
                .map(Evento::getCreatedAt)
                .orElse(null);
        return toDetalleResponse(lead, fechaAsignacion, obtenerTotalAsignaciones(lead.getId()));
    }

    @Transactional
    public void actualizarSnapshotsLeadSupervisorGtr(Long idLead, LeadSnapshotsRequest request) {
        obtenerLeadGestionSupervisorGtr(idLead, false);
        actualizarSnapshotsLead(idLead, request);
    }

    @Transactional
    public void completarIdentidadLeadSupervisorGtr(Long idLead, LeadIdentidadRequest request) {
        obtenerLeadGestionSupervisorGtr(idLead, false);
        completarIdentidadLead(idLead, request);
    }

    @Transactional
    public void actualizarDatosPreventaSupervisorGtr(Long idLead, LeadDatosPreventaRequest request) {
        Lead lead = obtenerLeadGestionSupervisorGtr(idLead, false);
        Lead savedLead = actualizarDatosPreventaInterno(lead, request);
        notificarCambioLead("DATOS_PREVENTA_ACTUALIZADOS", savedLead, null, null);
    }

    @Transactional
    public void actualizarDireccionSupervisorGtr(Long idLead, LeadDireccionRequest request) {
        Lead lead = obtenerLeadGestionSupervisorGtr(idLead, false);
        Lead savedLead = actualizarDireccionInterno(lead, request);
        notificarCambioLead("DIRECCION_ACTUALIZADA", savedLead, null, null);
    }

    @Transactional
    public void actualizarOfertaComercialSupervisorGtr(Long idLead, LeadOfertaComercialRequest request) {
        Lead lead = obtenerLeadGestionSupervisorGtr(idLead, false);
        Lead savedLead = actualizarOfertaComercialInterno(lead, request);
        notificarCambioLead("OFERTA_COMERCIAL_ACTUALIZADA", savedLead, null, null);
    }

    @Transactional(readOnly = true)
    public List<NumeroLlamadaResponse> listarNumerosLlamadaSupervisorGtr(Long idLead) {
        obtenerLeadGestionSupervisorGtr(idLead, false);
        return listarNumerosLlamada(idLead);
    }

    @Transactional
    public void actualizarNumeroParaLlamarSupervisorGtr(Long idLead, LeadNumeroParaLlamarRequest request) {
        obtenerLeadGestionSupervisorGtr(idLead, false);
        actualizarNumeroParaLlamar(idLead, request);
    }

    @Transactional
    public void registrarContactoSupervisorGtr(Long idLead) {
        Lead lead = obtenerLeadGestionSupervisorGtr(idLead, false);
        if (lead.getEstado() != EstadoSeguimiento.NUEVO
                && lead.getEstado() != EstadoSeguimiento.ASIGNADO
                && lead.getEstado() != EstadoSeguimiento.EN_GESTION) {
            throw new BadRequestException("Solo se puede registrar contacto para un lead disponible");
        }
        moverAEnGestionSiAplica(lead);
        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoContacto(savedLead.getId(), idCampana, savedLead.getEtapa());
        notificarCambioLead("CONTACTO", savedLead, null, null);
    }

    // ── Correccion ADMIN ──────────────────────────────────────────────────────
    // Detalle sin scope de equipo/asesor: la tab de correccion es exclusiva del ADMIN y opera sobre
    // cualquier lead en cualquier etapa.
    public LeadDetalleResponse obtenerDetalleParaCorreccion(Long idLead) {
        Lead lead = leadRepository.buscarDetalleCompletoPorId(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        Instant fechaAsignacion = eventoRepository.findTopByIdLeadAndAccionOrderByCreatedAtDesc(idLead, Accion.ASIGNACION)
                .map(Evento::getCreatedAt)
                .orElse(null);
        return toDetalleResponse(lead, fechaAsignacion, obtenerTotalAsignaciones(lead.getId()));
    }

    // Aplica los bloques presentes (datos preventa / direccion / oferta) reutilizando los mappers
    // internos, pero SIN emitir eventos ACTUALIZACION_* ni notificaciones al asesor: la constancia la
    // deja un unico evento CORRECCION que arma CorreccionAdminService. Devuelve el Lead ya guardado.
    @Transactional
    public Lead aplicarCambiosCorreccion(
            Long idLead,
            LeadIdentidadCorreccionRequest identidad,
            LeadDatosPreventaRequest datosPreventa,
            LeadDireccionRequest direccion,
            LeadOfertaComercialRequest ofertaComercial
    ) {
        Lead lead = leadRepository.buscarDetalleCompletoPorId(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        boolean huboCambios = false;
        if (identidad != null) {
            aplicarIdentidadContacto(lead, identidad);
            huboCambios = true;
        }
        if (datosPreventa != null) {
            actualizarDatosPreventaInterno(lead, datosPreventa);
            huboCambios = true;
        }
        if (direccion != null) {
            actualizarDireccionInterno(lead, direccion);
            huboCambios = true;
        }
        if (ofertaComercial != null) {
            actualizarOfertaComercialInterno(lead, ofertaComercial);
            huboCambios = true;
        }
        if (huboCambios) {
            lead.setLastEntryAt(OperationalDateTime.now());
        }
        return leadRepository.save(lead);
    }

    // Corrección de identidad con alcance CONTACTO: corrige teléfono (prefijo+lead) y usermeta en el
    // Contacto y sincroniza a todas las oportunidades hermanas (por el candado 1 contacto = N leads).
    // El teléfono nuevo no puede colisionar con otro contacto (prefijo+lead es único).
    private void aplicarIdentidadContacto(Lead lead, LeadIdentidadCorreccionRequest req) {
        String nuevoPrefijo = leadMapper.trimToNull(req.getPrefijo());
        String nuevoLead = leadMapper.trimToNull(req.getLead());
        String nuevoUsermeta = leadMapper.trimToNull(req.getUsermeta());

        Contacto contacto = lead.getContacto() == null
                ? null
                : contactoRepository.findById(lead.getContacto().getId()).orElse(null);

        // Un lead identificado solo por usermeta es válido. Cuando el formulario no envía
        // teléfono, conserva el teléfono actual del contacto y permite corregir únicamente el
        // usermeta; no debe convertir una corrección parcial en un teléfono vacío.
        if (nuevoPrefijo == null && nuevoLead == null && contacto != null) {
            nuevoPrefijo = leadMapper.trimToNull(contacto.getPrefijo());
            nuevoLead = leadMapper.trimToNull(contacto.getLead());
        }
        if ((nuevoPrefijo == null) != (nuevoLead == null)) {
            throw new BadRequestException("Para corregir el telefono debes enviar prefijo y lead");
        }
        if (nuevoLead == null && nuevoUsermeta == null) {
            throw new BadRequestException("La identidad debe contener un telefono o un usermeta");
        }

        boolean telefonoNuevo = tieneTelefono(nuevoPrefijo, nuevoLead);
        boolean telefonoCambia = telefonoNuevo && (contacto == null
                || !java.util.Objects.equals(contacto.getPrefijo(), nuevoPrefijo)
                || !java.util.Objects.equals(contacto.getLead(), nuevoLead));
        if (telefonoCambia) {
            contactoRepository.findByPrefijoAndLead(nuevoPrefijo, nuevoLead).ifPresent(existente -> {
                if (contacto == null || !existente.getId().equals(contacto.getId())) {
                    String quien = existente.getNombreConocido() == null ? "otro contacto" : existente.getNombreConocido();
                    throw new BadRequestException("Ese telefono ya pertenece a otro contacto (" + quien + ")");
                }
            });
        }

        if (contacto != null) {
            contacto.setPrefijo(nuevoPrefijo);
            contacto.setLead(nuevoLead);
            contacto.setUsermeta(nuevoUsermeta);
            contactoRepository.save(contacto);
            leadRepository.sincronizarIdentidadHermanas(contacto.getId(), lead.getId(), nuevoPrefijo, nuevoLead, nuevoUsermeta);
        }

        // El lead corregido (denormalizado) se persiste con el save(lead) del metodo llamador.
        lead.setPrefijo(nuevoPrefijo);
        lead.setLead(nuevoLead);
        lead.setUsermeta(nuevoUsermeta);
    }

    // Contacto (identidad) + sus oportunidades: alimenta la advertencia multi-lead y las vistas
    // previas de intercambio/reubicación en la Bitácora.
    public ContactoClusterResponse obtenerClusterContacto(Long idLead) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        Contacto contacto = lead.getContacto() == null
                ? null
                : contactoRepository.findById(lead.getContacto().getId()).orElse(null);
        List<OportunidadHermanaResponse> oportunidades = contacto == null
                ? List.of(toHermanaResponse(lead))
                : leadRepository.findByContactoIdOrderByLastEntryAtDescIdDesc(contacto.getId())
                        .stream().map(this::toHermanaResponse).toList();
        return new ContactoClusterResponse(
                contacto == null ? null : contacto.getId(),
                contacto == null ? lead.getPrefijo() : contacto.getPrefijo(),
                contacto == null ? lead.getLead() : contacto.getLead(),
                contacto == null ? lead.getUsermeta() : contacto.getUsermeta(),
                contacto == null ? null : contacto.getNombreConocido(),
                oportunidades
        );
    }

    // (B) Intercambio atómico del teléfono entre dos contactos. Resuelve el caso "A y B tienen el
    // teléfono cruzado" sin el placeholder temporal: la permuta va en un solo statement.
    @Transactional
    public void intercambiarTelefonoContactos(Long idContactoA, Long idContactoB) {
        if (idContactoA == null || idContactoB == null || idContactoA.equals(idContactoB)) {
            throw new BadRequestException("Debes elegir dos contactos distintos");
        }
        Contacto a = contactoRepository.findById(idContactoA)
                .orElseThrow(() -> new NotFoundException(Contacto.class, idContactoA));
        Contacto b = contactoRepository.findById(idContactoB)
                .orElseThrow(() -> new NotFoundException(Contacto.class, idContactoB));
        String aPrefijo = a.getPrefijo();
        String aLead = a.getLead();
        String bPrefijo = b.getPrefijo();
        String bLead = b.getLead();

        // uq_contacto_prefijo_lead es DEFERRABLE INITIALLY DEFERRED (V63): la unicidad se valida al
        // COMMIT, no fila a fila, por lo que dos updates directos dentro de @Transactional bastan.
        contactoRepository.actualizarTelefono(idContactoA, bPrefijo, bLead);
        contactoRepository.actualizarTelefono(idContactoB, aPrefijo, aLead);
        // A queda con el teléfono de B y viceversa; sincronizamos los denormalizados de cada lado.
        leadRepository.sincronizarTelefonoContacto(idContactoA, bPrefijo, bLead);
        leadRepository.sincronizarTelefonoContacto(idContactoB, aPrefijo, aLead);

        emitirCorreccionEnLeadsDeContacto(idContactoA, "Intercambio de telefono entre contactos");
        emitirCorreccionEnLeadsDeContacto(idContactoB, "Intercambio de telefono entre contactos");
    }

    // (C) Reubica un lead hacia otro contacto (repunta id_contacto + resincroniza denormalizados). Si
    // el contacto de origen queda sin leads, se elimina (huérfano). El historial viaja con el lead.
    @Transactional
    public MoverContactoResultado moverLeadAContacto(Long idLead, Long idContactoDestino) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        Contacto destino = contactoRepository.findById(idContactoDestino)
                .orElseThrow(() -> new NotFoundException(Contacto.class, idContactoDestino));
        Long idOrigen = lead.getContacto() == null ? null : lead.getContacto().getId();
        if (idOrigen != null && idOrigen.equals(idContactoDestino)) {
            throw new BadRequestException("El lead ya pertenece a ese contacto");
        }

        lead.setContacto(destino);
        lead.setPrefijo(destino.getPrefijo());
        lead.setLead(destino.getLead());
        lead.setUsermeta(destino.getUsermeta());
        lead.setLastEntryAt(OperationalDateTime.now());
        leadRepository.save(lead);
        emitirCorreccion(idLead, lead.getEtapa(), "Reubicado al contacto " + destino.getLead());

        boolean huerfanoEliminado = false;
        if (idOrigen != null && leadRepository.countByContactoId(idOrigen) == 0) {
            contactoRepository.deleteById(idOrigen);
            huerfanoEliminado = true;
        }
        return new MoverContactoResultado(idLead, idOrigen, idContactoDestino, huerfanoEliminado);
    }

    private void emitirCorreccionEnLeadsDeContacto(Long idContacto, String comentario) {
        for (Lead item : leadRepository.findByContactoIdOrderByLastEntryAtDescIdDesc(idContacto)) {
            emitirCorreccion(item.getId(), item.getEtapa(), comentario);
        }
    }

    // Vacía DatosPreventa + Dirección del lead y sus snapshots denormalizados. Pensado para el
    // caso en que se llenaron datos del expediente incorrecto y se quiere partir de cero.
    @Transactional
    public void limpiarDatosLead(Long idLead) {
        Lead lead = leadRepository.buscarDetalleCompletoPorId(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        lead.setDatosPreventa(null);
        lead.setDireccion(null);
        lead.setNumeroDocumentoTitularServicioSnapshot(null);
        lead.setDireccionSnapshot(null);
        lead.setNumeroParaLlamar(null);
        lead.setLastEntryAt(OperationalDateTime.now());
        leadRepository.save(lead);
        emitirCorreccion(idLead, lead.getEtapa(), "Datos del expediente limpiados por administrador");
    }

    private void emitirCorreccion(Long idLead, Etapa etapa, String comentario) {
        eventoRepository.save(Evento.builder()
                .idLead(idLead)
                .idActor(currentUser.empleadoID())
                .nombreActor(currentUser.nombreCompleto())
                .rolActor(currentUser.rolActivo())
                .accion(Accion.CORRECCION)
                .etapa(etapa)
                .comentario(comentario)
                .build());
    }

    // ── Mis preventas (read-only) ─────────────────────────────────────────────
    // Leads que el asesor autenticado paso a VENTA. Identificados por su evento de cierre
    // (TIPIFICACION / PREVENTA_COMPLETA / VENTA_CERRADA). Solo lectura: sirve de seguimiento.

    public PageResponse<MisPreventaResponse> listarMisPreventas(PageRequest pageRequest, LocalDate fechaDesde, LocalDate fechaHasta) {
        // Cotas concretas (centinelas si no hay filtro): evitamos parametros null en el WHERE, que en
        // Postgres provocan "could not determine data type of parameter" (42P18).
        Instant desde = fechaDesde == null ? Instant.EPOCH : OperationalDateTime.startOfDay(fechaDesde);
        Instant hasta = fechaHasta == null ? MIS_PREVENTAS_FECHA_HASTA_ABIERTA : OperationalDateTime.endExclusiveOfDay(fechaHasta);
        var page = eventoRepository.listarCierresMisPreventas(
                currentUser.empleadoID(),
                Accion.TIPIFICACION,
                Etapa.PREVENTA,
                COMPORTAMIENTO_CIERRE_PREVENTA,
                desde,
                hasta,
                org.springframework.data.domain.PageRequest.of(pageRequest.getPageNumber(), pageRequest.getPageSize())
        );
        return PageResponse.<MisPreventaResponse>builder()
                .page(page.getNumber())
                .size(page.getSize())
                .totalPages(page.getTotalPages())
                .totalElements(page.getTotalElements())
                .content(page.getContent().stream().map(this::toMisPreventaResponse).toList())
                .build();
    }

    public MisPreventasResumenResponse obtenerResumenMisPreventas(LocalDate fechaDesde, LocalDate fechaHasta) {
        Instant desde = fechaDesde == null ? Instant.EPOCH : OperationalDateTime.startOfDay(fechaDesde);
        Instant hasta = fechaHasta == null ? MIS_PREVENTAS_FECHA_HASTA_ABIERTA : OperationalDateTime.endExclusiveOfDay(fechaHasta);
        List<Evento> cierres = eventoRepository.listarCierresMisPreventasResumen(
                currentUser.empleadoID(),
                Accion.TIPIFICACION,
                Etapa.PREVENTA,
                COMPORTAMIENTO_CIERRE_PREVENTA,
                desde,
                hasta
        );

        long instaladas = 0;
        long rechazadas = 0;
        for (Evento cierre : cierres) {
            IntentoVentaResultado resultado = resolverResultadoIntento(cierre);
            if (resultado.etapaDestino() == Etapa.POSTVENTA) {
                instaladas++;
            } else if (resultado.etapaDestino() == Etapa.PREVENTA) {
                rechazadas++;
            }
        }

        return new MisPreventasResumenResponse(cierres.size(), 0L, instaladas, 0L, rechazadas);
    }

    public PageResponse<MisPreventaResponse> listarMisPreventasPorResumenEtapa(
            PageRequest pageRequest,
            LocalDate fechaDesde,
            LocalDate fechaHasta
    ) {
        Instant desde = fechaDesde == null ? Instant.EPOCH : OperationalDateTime.startOfDay(fechaDesde);
        Instant hasta = fechaHasta == null ? MIS_PREVENTAS_FECHA_HASTA_ABIERTA : OperationalDateTime.endExclusiveOfDay(fechaHasta);
        LocalDate desdeDate = fechaDesde == null ? LocalDate.of(1, 1, 1) : fechaDesde;
        LocalDate hastaDate = fechaHasta == null ? LocalDate.of(9999, 1, 1) : fechaHasta.plusDays(1);
        List<MisPreventaResumenEtapaRow> rows = listarMisPreventasPorFechaVista(desde, hasta, desdeDate, hastaDate);
        int pageSize = pageRequest.getPageSize();
        int pageNumber = pageRequest.getPageNumber();
        int totalElements = rows.size();
        int fromIndex = Math.min(pageNumber * pageSize, totalElements);
        int toIndex = Math.min(fromIndex + pageSize, totalElements);
        List<MisPreventaResponse> content = rows.subList(fromIndex, toIndex).stream()
                .map(this::toMisPreventaResumenEtapaResponse)
                .toList();

        return PageResponse.<MisPreventaResponse>builder()
                .page(pageNumber)
                .size(pageSize)
                .totalPages(pageSize == 0 ? 0 : (int) Math.ceil((double) totalElements / pageSize))
                .totalElements(totalElements)
                .content(content)
                .build();
    }

    private List<MisPreventaResumenEtapaRow> listarMisPreventasPorFechaVista(
            Instant desde,
            Instant hasta,
            LocalDate desdeDate,
            LocalDate hastaDate
    ) {
        return leadEtapaResumenRepository.listarMisPreventasPorFechaVista(
                currentUser.empleadoID(),
                Etapa.PREVENTA,
                Etapa.VENTA,
                Etapa.POSTVENTA,
                desde,
                hasta,
                desdeDate,
                hastaDate
        ).stream()
                .map(this::toMisPreventaResumenEtapaRow)
                .sorted(Comparator.comparing(MisPreventaResumenEtapaRow::fechaVista)
                        .thenComparing(row -> row.lead().getId())
                        .reversed())
                .toList();
    }

    // V50: INGRESADO ocupa el orden 4 en la matriz VENTA (igual que DashboardVentaService.ORDEN_INGRESADO)
    private static final int ORDEN_INGRESADO_VENTA = 4;
    private static final Set<String> TIPIFICACIONES_INGRESADO_O_MAS_VENTA =
            Set.of("INGRESADO", "PROGRAMADO", "INSTALADO");
    private static final Set<String> TIPIFICACIONES_VIVAS_GENERAL_VENTA =
            Set.of("INGRESADO", "PROGRAMADO", "SUBSANABLE");

    public MisPreventasResumenResponse obtenerResumenMisPreventasPorResumenEtapa(LocalDate fechaDesde, LocalDate fechaHasta) {
        Instant inicio = fechaDesde == null ? Instant.EPOCH : OperationalDateTime.startOfDay(fechaDesde);
        Instant fin    = fechaHasta == null ? MIS_PREVENTAS_FECHA_HASTA_ABIERTA : OperationalDateTime.endExclusiveOfDay(fechaHasta);
        LocalDate desdeDate   = fechaDesde == null ? LocalDate.of(1, 1, 1)    : fechaDesde;
        LocalDate hastaDateExcl = fechaHasta == null ? LocalDate.of(9999, 1, 1) : fechaHasta.plusDays(1);
        List<Object[]> rows = leadEtapaResumenRepository.resumirMisPreventas(
                currentUser.empleadoID(),
                Etapa.VENTA, Etapa.PREVENTA,
                inicio, fin,
                ORDEN_INGRESADO_VENTA,
                desdeDate, hastaDateExcl);
        Object[] r = rows.isEmpty() ? new Object[5] : rows.get(0);
        return new MisPreventasResumenResponse(
                r[0] == null ? 0L : ((Number) r[0]).longValue(),
                r[1] == null ? 0L : ((Number) r[1]).longValue(),
                r[2] == null ? 0L : ((Number) r[2]).longValue(),
                r[3] == null ? 0L : ((Number) r[3]).longValue(),
                r[4] == null ? 0L : ((Number) r[4]).longValue()
        );
    }

    @Transactional(readOnly = true)
    public MisPreventasCuadranteResponse obtenerCuadranteMisPreventas(LocalDate fechaDesde, LocalDate fechaHasta) {
        LocalDate desdeR = fechaDesde != null ? fechaDesde : OperationalDateTime.currentMonth().atDay(1);
        LocalDate hastaR = fechaHasta != null ? fechaHasta : OperationalDateTime.today();
        Instant inicio = OperationalDateTime.startOfDay(desdeR);
        Instant fin = OperationalDateTime.endExclusiveOfDay(hastaR);
        LocalDate hastaExcl = hastaR.plusDays(1);
        Long idAsesor = currentUser.empleadoID();

        // Q1: DEL MES — cohorte por fechaIngresoEtapa ∈ período, clasificada por última actual
        long preventasCompletas = 0, diaSinIngresar = 0, diaRegistradas = 0;
        long diaProgramadas = 0, diaSubsanables = 0, diaRechazadas = 0, diaInstaladas = 0;
        for (Object[] r : leadEtapaResumenRepository.cuadranteAsesorUniverso(
                idAsesor, Etapa.VENTA, Etapa.PREVENTA, inicio, fin,
                ORDEN_INGRESADO_VENTA, desdeR, hastaExcl)) {
            String ultima = (String) r[0];
            String mayor = (String) r[1];
            long n = ((Number) r[2]).longValue();
            boolean sinIngresar = ultima == null || "SIN INGRESAR".equals(ultima);
            boolean alcanzoRegistrado = mayor != null && TIPIFICACIONES_INGRESADO_O_MAS_VENTA.contains(mayor);
            if (!("NO RECUPERABLE".equals(ultima) && !alcanzoRegistrado)) preventasCompletas += n;
            if (sinIngresar) diaSinIngresar += n;
            else if ("INGRESADO".equals(ultima)) diaRegistradas += n;
            else if ("PROGRAMADO".equals(ultima)) diaProgramadas += n;
            else if ("SUBSANABLE".equals(ultima)) diaSubsanables += n;
            else if ("INSTALADO".equals(ultima)) diaInstaladas += n;
            else if ("NO RECUPERABLE".equals(ultima) && alcanzoRegistrado) diaRechazadas += n;
        }

        // Q8: DEL MES — instaladas en ventana (nació e instaló en el período)
        long instaladasEnVentana = leadEtapaResumenRepository.cuadranteAsesorInstaladasEnVentana(
                idAsesor, Etapa.VENTA, Etapa.PREVENTA, "INSTALADO", inicio, fin, desdeR, hastaExcl);

        // Q7: GENERAL — estados vivos acumulados al cierre del período
        java.util.Map<String, Long> vivos = new LinkedHashMap<>();
        for (Object[] r : leadEtapaResumenRepository.cuadranteAsesorGeneralVivos(
                idAsesor, Etapa.VENTA, Etapa.PREVENTA, TIPIFICACIONES_VIVAS_GENERAL_VENTA, fin)) {
            vivos.merge((String) r[0], ((Number) r[1]).longValue(), Long::sum);
        }

        // Q7b + Q2b + Q3b: GENERAL — sin ingresar, rechazadas, instaladas (todos acumulados o ∈ período)
        long generalSinIngresar = leadEtapaResumenRepository.cuadranteAsesorGeneralSinIngresar(
                idAsesor, Etapa.VENTA, Etapa.PREVENTA, "SIN INGRESAR", fin);
        long generalRechazadas = leadEtapaResumenRepository.cuadranteAsesorGeneralRechazadas(
                idAsesor, Etapa.VENTA, Etapa.PREVENTA, "NO RECUPERABLE",
                TIPIFICACIONES_INGRESADO_O_MAS_VENTA, inicio, fin);
        long generalInstaladas = leadEtapaResumenRepository.cuadranteAsesorInstaladas(
                idAsesor, Etapa.VENTA, Etapa.PREVENTA, "INSTALADO", desdeR, hastaExcl);

        var delMes = new DashboardVentaResponse.EnfoqueDia(
                diaSinIngresar, diaRegistradas, diaProgramadas, diaSubsanables,
                diaRechazadas, diaInstaladas, instaladasEnVentana);
        var general = new DashboardVentaResponse.EnfoqueGeneral(
                generalSinIngresar,
                vivos.getOrDefault("INGRESADO", 0L),
                vivos.getOrDefault("PROGRAMADO", 0L),
                vivos.getOrDefault("SUBSANABLE", 0L),
                generalRechazadas,
                generalInstaladas);
        return new MisPreventasCuadranteResponse(preventasCompletas, delMes, general);
    }

    private MisPreventaResponse toMisPreventaResponse(Object[] row) {
        Evento cierre = (Evento) row[0];
        Lead lead = (Lead) row[1];
        IntentoVentaResultado resultado = resolverResultadoIntento(cierre);
        Etapa etapaActual = resultado.etapaDestino() == null ? Etapa.VENTA : resultado.etapaDestino();
        Evento gestionVenta = resultado.evento() == null ? buscarUltimaGestionVentaIntento(cierre) : resultado.evento();

        return MisPreventaResponse.builder()
                .idEventoCierre(cierre.getId())
                .idLead(lead.getId())
                .prefijo(lead.getPrefijo())
                .lead(lead.getLead())
                .usermeta(lead.getUsermeta())
                .numeroDocumento(numeroDocumentoPreventa(lead))
                .plan(nombrePlanPreventa(lead))
                .internetVelocidad(lead.getPlan() == null || lead.getPlan().getInternet() == null
                        ? null
                        : lead.getPlan().getInternet().getVelocidad())
                .internetUnidad(lead.getPlan() == null || lead.getPlan().getInternet() == null
                        ? null
                        : lead.getPlan().getInternet().getUnidad())
                .velocidadPromocional(lead.getPlan() == null ? null : lead.getPlan().getVelocidadPromocional())
                .mesesPromocionVelocidad(lead.getPlan() == null ? null : lead.getPlan().getMesesPromocionVelocidad())
                .adicionales(adicionalesPreventa(lead))
                .departamento(nombreDepartamentoPreventa(lead))
                .fechaRegistro(cierre.getCreatedAt())
                .etapaActual(etapaActual)
                .estado(estadoMisPreventa(lead, etapaActual, gestionVenta))
                .fechaInstalacionRechazo(resultado.evento() == null ? null : resultado.evento().getCreatedAt())
                .codigoTipificacion(gestionVenta == null ? null : gestionVenta.getTipificacion())
                .codigoSubtipificacion(gestionVenta == null ? null : gestionVenta.getSubtipificacion())
                .build();
    }

    private MisPreventaResumenEtapaRow toMisPreventaResumenEtapaRow(Object[] row) {
        LeadEtapaResumen resumen = (LeadEtapaResumen) row[0];
        Lead lead = (Lead) row[1];
        LocalDate fechaInstalacion = (LocalDate) row[2];
        Instant fechaUltimaGestionVenta = (Instant) row[3];
        Instant fechaVista = resolverFechaVistaMisPreventa(lead, resumen, fechaInstalacion, fechaUltimaGestionVenta);
        return new MisPreventaResumenEtapaRow(resumen, lead, fechaVista, fechaInstalacion, fechaUltimaGestionVenta);
    }

    private MisPreventaResponse toMisPreventaResumenEtapaResponse(MisPreventaResumenEtapaRow row) {
        LeadEtapaResumen resumen = row.resumenPreventa();
        Lead lead = row.lead();
        Instant fechaReferenciaVenta = resumen.getFechaMerito();
        IntentoVentaResultado resultado = fechaReferenciaVenta == null
                ? new IntentoVentaResultado(null, null)
                : resolverResultadoIntentoVentaDesde(lead.getId(), fechaReferenciaVenta);
        Evento gestionVenta = fechaReferenciaVenta == null
                ? null
                : (resultado.evento() == null
                        ? buscarUltimaGestionVentaDesde(lead.getId(), fechaReferenciaVenta)
                        : resultado.evento());

        return MisPreventaResponse.builder()
                .idEventoCierre(null)
                .idLead(lead.getId())
                .prefijo(lead.getPrefijo())
                .lead(lead.getLead())
                .usermeta(lead.getUsermeta())
                .numeroDocumento(numeroDocumentoPreventa(lead))
                .plan(nombrePlanPreventa(lead))
                .internetVelocidad(lead.getPlan() == null || lead.getPlan().getInternet() == null
                        ? null
                        : lead.getPlan().getInternet().getVelocidad())
                .internetUnidad(lead.getPlan() == null || lead.getPlan().getInternet() == null
                        ? null
                        : lead.getPlan().getInternet().getUnidad())
                .velocidadPromocional(lead.getPlan() == null ? null : lead.getPlan().getVelocidadPromocional())
                .mesesPromocionVelocidad(lead.getPlan() == null ? null : lead.getPlan().getMesesPromocionVelocidad())
                .adicionales(adicionalesPreventa(lead))
                .departamento(nombreDepartamentoPreventa(lead))
                .fechaRegistro(row.fechaVista())
                .etapaActual(lead.getEtapa())
                .estado(estadoMisPreventa(lead, lead.getEtapa(), gestionVenta))
                .fechaInstalacionRechazo(row.fechaVista())
                .codigoTipificacion(gestionVenta == null ? null : gestionVenta.getTipificacion())
                .codigoSubtipificacion(gestionVenta == null ? null : gestionVenta.getSubtipificacion())
                .build();
    }

    private Instant resolverFechaVistaMisPreventa(
            Lead lead,
            LeadEtapaResumen resumen,
            LocalDate fechaInstalacion,
            Instant fechaUltimaGestionVenta
    ) {
        if (lead.getEtapa() == Etapa.POSTVENTA && fechaInstalacion != null) {
            return OperationalDateTime.startOfDay(fechaInstalacion);
        }
        if (lead.getEtapa() == Etapa.PREVENTA && resumen.getFechaMerito() == null) {
            return fechaUltimaGestionVenta;
        }
        return resumen.getFechaMerito();
    }

    private String numeroDocumentoPreventa(Lead lead) {
        if (lead.getDatosPreventa() != null && lead.getDatosPreventa().getNumeroDocumentoTitularServicio() != null) {
            return lead.getDatosPreventa().getNumeroDocumentoTitularServicio();
        }
        return lead.getNumeroDocumentoTitularServicioSnapshot();
    }

    private String nombrePlanPreventa(Lead lead) {
        if (lead.getNombrePlanSnapshot() != null && !lead.getNombrePlanSnapshot().isBlank()) {
            return lead.getNombrePlanSnapshot();
        }
        return lead.getPlan() == null ? null : PlanEtiqueta.de(lead.getPlan());
    }

    private List<LeadAdicionalDetalleResponse> adicionalesPreventa(Lead lead) {
        return lead.getAdicionales().stream()
                .map(adicional -> new LeadAdicionalDetalleResponse(
                        adicional.getAdicional() == null ? null : adicional.getAdicional().getId(),
                        adicional.getAdicional() == null ? null : adicional.getAdicional().getNombre(),
                        adicional.getCantidad(),
                        adicional.getPrecioUnitario(),
                        adicional.getSubtotal()
                ))
                .sorted(java.util.Comparator.comparing(
                        LeadAdicionalDetalleResponse::getNombreAdicional,
                        java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
                ))
                .toList();
    }

    private String nombreDepartamentoPreventa(Lead lead) {
        String ubigeo = lead.getDireccion() == null ? null : lead.getDireccion().getUbigeoDomicilio();
        if (ubigeo == null || ubigeo.isBlank()) {
            return null;
        }
        return distritoRepository.findByCodigoConUbicacion(ubigeo)
                .map(Distrito::getDepartamento)
                .map(Departamento::getNombre)
                .orElse(null);
    }

    private IntentoVentaResultado resolverResultadoIntento(Evento cierre) {
        Instant fechaHasta = fechaSiguienteCierre(cierre);
        List<Object[]> resultados = eventoRepository.buscarResultadoIntentoVenta(
                cierre.getIdLead(),
                Accion.TIPIFICACION,
                Etapa.VENTA,
                cierre.getCreatedAt(),
                fechaHasta,
                List.of(Etapa.POSTVENTA, Etapa.PREVENTA),
                org.springframework.data.domain.PageRequest.of(0, 1)
        );
        if (resultados.isEmpty()) {
            return new IntentoVentaResultado(null, null);
        }
        Object[] row = resultados.get(0);
        return new IntentoVentaResultado((Evento) row[0], (Etapa) row[1]);
    }

    private IntentoVentaResultado resolverResultadoIntentoVentaDesde(Long idLead, Instant fechaDesde) {
        List<Object[]> resultados = eventoRepository.buscarResultadoIntentoVenta(
                idLead,
                Accion.TIPIFICACION,
                Etapa.VENTA,
                fechaDesde,
                MIS_PREVENTAS_FECHA_HASTA_ABIERTA,
                List.of(Etapa.POSTVENTA, Etapa.PREVENTA),
                org.springframework.data.domain.PageRequest.of(0, 1)
        );
        if (resultados.isEmpty()) {
            return new IntentoVentaResultado(null, null);
        }
        Object[] row = resultados.get(0);
        return new IntentoVentaResultado((Evento) row[0], (Etapa) row[1]);
    }

    private Evento buscarUltimaGestionVentaIntento(Evento cierre) {
        List<Evento> gestiones = eventoRepository.buscarUltimaGestionVentaIntento(
                cierre.getIdLead(),
                Accion.TIPIFICACION,
                Etapa.VENTA,
                cierre.getCreatedAt(),
                fechaSiguienteCierre(cierre),
                org.springframework.data.domain.PageRequest.of(0, 1)
        );
        return gestiones.isEmpty() ? null : gestiones.get(0);
    }

    private Evento buscarUltimaGestionVentaDesde(Long idLead, Instant fechaDesde) {
        List<Evento> gestiones = eventoRepository.buscarUltimaGestionVentaIntento(
                idLead,
                Accion.TIPIFICACION,
                Etapa.VENTA,
                fechaDesde,
                MIS_PREVENTAS_FECHA_HASTA_ABIERTA,
                org.springframework.data.domain.PageRequest.of(0, 1)
        );
        return gestiones.isEmpty() ? null : gestiones.get(0);
    }

    private Instant fechaSiguienteCierre(Evento cierre) {
        return eventoRepository.buscarFechaSiguienteCierrePreventa(
                cierre.getIdLead(),
                Accion.TIPIFICACION,
                Etapa.PREVENTA,
                COMPORTAMIENTO_CIERRE_PREVENTA,
                cierre.getCreatedAt()
        ).orElse(MIS_PREVENTAS_FECHA_HASTA_ABIERTA);
    }

    private String estadoMisPreventa(Etapa etapaActual, Evento gestionVenta) {
        return estadoMisPreventa(null, etapaActual, gestionVenta);
    }

    private String estadoMisPreventa(Lead lead, Etapa etapaActual, Evento gestionVenta) {
        if (etapaActual == Etapa.PREVENTA) {
            return "RECHAZADA";
        }
        if (etapaActual == Etapa.POSTVENTA) {
            return lead == null || lead.getEstadoClientePostventa() == null
                    ? "ACTIVO"
                    : lead.getEstadoClientePostventa().name();
        }
        if (gestionVenta == null || gestionVenta.getTipificacion() == null || gestionVenta.getTipificacion().isBlank()) {
            return "SIN INGRESAR";
        }
        String codigo = gestionVenta.getTipificacion().trim().toUpperCase();
        if (TIPIFICACION_PROGRAMADO.equals(codigo)) {
            return "PROGRAMADO";
        }
        if ("OBSERVADA".equals(codigo)) {
            return "SUBSANABLE";
        }
        return "INGRESADO";
    }

    public LeadDetalleResponse obtenerDetalleMiPreventa(Long idLead) {
        Long idAsesor = currentUser.empleadoID();
        Lead lead = leadRepository.buscarDetalleCompletoPorId(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        // "Mi preventa": solo la ve el asesor que concreto la etapa PREVENTA (merito del resumen).
        if (!leadEtapaResumenService.esAsesorMeritoEtapa(idLead, Etapa.PREVENTA, idAsesor)) {
            throw new NotFoundException(Lead.class, idLead);
        }

        Instant fechaAsignacion = eventoRepository.findTopByIdLeadAndAccionOrderByCreatedAtDesc(idLead, Accion.ASIGNACION)
                .map(Evento::getCreatedAt)
                .orElse(null);

        return toDetalleResponse(lead, fechaAsignacion, obtenerTotalAsignaciones(lead.getId()));
    }

    @Transactional
    public void actualizarSnapshotsLead(Long idLead, LeadSnapshotsRequest request) {
        Lead lead = leadRepository.findByIdAndEtapa(idLead, Etapa.PREVENTA)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));

        String numeroDocumento = leadMapper.trimToNull(request.getNumeroDocumentoTitularServicio());
        String direccion = leadMapper.trimToNull(request.getDireccion());
        boolean solicitoNumeroDocumento = numeroDocumento != null;
        boolean solicitoDireccion = direccion != null;
        boolean actualizoSnapshot = false;

        if (solicitoNumeroDocumento && lead.getDatosPreventa() == null) {
            lead.setNumeroDocumentoTitularServicioSnapshot(numeroDocumento);
            actualizoSnapshot = true;
        }
        if (solicitoDireccion && lead.getDireccion() == null) {
            lead.setDireccionSnapshot(direccion);
            actualizoSnapshot = true;
        }
        if (!actualizoSnapshot) {
            throw new BadRequestException(
                    "Los snapshots solicitados ya no son editables porque sus entidades ya existen",
                    idLead,
                    Map.of(
                            "datosPreventaCreada", lead.getDatosPreventa() != null,
                            "direccionCreada", lead.getDireccion() != null
                    )
            );
        }

        Lead savedLead = leadRepository.save(lead);
        notificarCambioLead("SNAPSHOTS_ACTUALIZADOS", savedLead, null, null);
    }

    @Transactional
    public void completarIdentidadLead(Long idLead, LeadIdentidadRequest request) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        Contacto contacto = lead.getContacto();
        if (contacto == null || contacto.getId() == null) {
            throw new BadRequestException("El lead no tiene un contacto asociado para completar identidad");
        }

        String prefijo = normalizarPrefijo(request.getPrefijo());
        String numeroLead = normalizarLead(request.getLead());
        String usermeta = normalizarUsermeta(request.getUsermeta());
        validarIdentidadIntake(prefijo, numeroLead, usermeta);
        validarIdentidadParaCompletar(lead, contacto, prefijo, numeroLead, usermeta);

        boolean actualizado = completarIdentidadContacto(contacto, prefijo, numeroLead, usermeta);
        if (!actualizado) {
            throw new BadRequestException("El contacto no tiene datos de identidad pendientes por completar");
        }

        Contacto contactoGuardado = contactoRepository.save(contacto);
        LeadIdentidad identidad = new LeadIdentidad(
                contactoGuardado.getPrefijo(),
                contactoGuardado.getLead(),
                contactoGuardado.getUsermeta(),
                contactoGuardado
        );
        List<Lead> leadsContacto = leadRepository.findByContactoIdOrderByLastEntryAtDescIdDesc(contactoGuardado.getId());
        if (leadsContacto.isEmpty()) {
            leadsContacto = List.of(lead);
        }
        leadsContacto.forEach(item -> sincronizarIdentidadLead(item, identidad));
        List<Lead> guardados = leadRepository.saveAll(leadsContacto);
        guardados.forEach(item -> notificarCambioLead("IDENTIDAD_ACTUALIZADA", item, null, null, item.getEtapa() != Etapa.PREVENTA));
    }

    public List<NumeroLlamadaResponse> listarNumerosLlamada(Long idLead) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        DatosPreventa datosPreventa = lead.getDatosPreventa();
        Map<String, NumeroLlamadaResponse> opciones = new LinkedHashMap<>();

        agregarNumeroLlamada(opciones, TipoNumeroLlamada.NUMERO_PARA_LLAMAR, "Numero para llamar",
                lead.getNumeroParaLlamar(), 1);
        agregarNumeroLlamada(opciones, TipoNumeroLlamada.LEAD, "Numero lead", lead.getLead(), 2);
        agregarNumeroLlamada(opciones, TipoNumeroLlamada.CELULAR_REFERENCIA, "Celular de referencia",
                datosPreventa == null ? null : datosPreventa.getCelularReferencia(), 3);
        agregarNumeroLlamada(opciones, TipoNumeroLlamada.CELULAR_REGISTRO, "Celular de registro",
                datosPreventa == null ? null : datosPreventa.getCelularRegistro(), 4);
        agregarNumeroLlamada(opciones, TipoNumeroLlamada.CELULAR_GRABACION, "Celular de grabación",
                datosPreventa == null ? null : datosPreventa.getCelularGrabacion(), 5);

        return new ArrayList<>(opciones.values());
    }

    @Transactional
    public void actualizarNumeroParaLlamar(Long idLead, LeadNumeroParaLlamarRequest request) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        String numeroParaLlamar = normalizarNumeroParaLlamar(request.getNumeroParaLlamar());
        lead.setNumeroParaLlamar(numeroParaLlamar);
        Lead savedLead = leadRepository.save(lead);
        notificarCambioLead("NUMERO_PARA_LLAMAR_ACTUALIZADO", savedLead, null, null, savedLead.getEtapa() != Etapa.PREVENTA);
    }

    @Transactional
    public void actualizarEstadoExpediente(Long idLead, LeadEstadoExpedienteRequest request) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));

        if (!esProveedorPlanClaro(lead)) {
            throw new BadRequestException("El estado de expediente solo aplica para leads del proveedor CLARO");
        }
        if (lead.getEtapa() != Etapa.POSTVENTA && lead.getEtapa() != Etapa.COBRANZA) {
            throw new BadRequestException("El lead debe estar en etapa POSTVENTA o COBRANZA");
        }
        if (lead.getEstadoExpediente() == EstadoExpediente.AUDIO_CONFORME) {
            throw new BadRequestException("El estado de expediente ya es AUDIO_CONFORME y no puede modificarse");
        }

        lead.setEstadoExpediente(request.getEstadoExpediente());
        Lead savedLead = leadRepository.save(lead);
        notificarCambioLead("ESTADO_EXPEDIENTE_ACTUALIZADO", savedLead, null, null, true);
    }

    @Transactional
    public void eliminarLeadIntegral(Long idLead) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        Etapa etapa = lead.getEtapa();
        Long idAsesorAsignado = lead.getIdAsesorAsignado();
        Long idContacto = lead.getContacto() == null ? null : lead.getContacto().getId();
        boolean eliminarContacto = idContacto != null && leadRepository.countByContactoId(idContacto) == 1;

        List<Long> idsEntregas = entregaCredencialPlataformaRepository.findByLeadIdOrderByCreatedAtDesc(idLead)
                .stream()
                .map(EntregaCredencialPlataforma::getId)
                .toList();
        if (!idsEntregas.isEmpty()) {
            entregaCredencialDispositivoRepository.deleteByEntregaCredencialIdIn(idsEntregas);
        }

        freelanceVentaOrigenRepository.findByIdLead(idLead).ifPresent(origen -> {
            freelanceVentaReenvioRepository.deleteByOrigenIdIn(List.of(origen.getId()));
            freelanceVentaOrigenRepository.delete(origen);
        });

        pagoPostventaRepository.deleteByLeadId(idLead);
        encuestaPostventaRepository.deleteByLeadId(idLead);
        periodoFacturacionPostventaRepository.deleteByLeadId(idLead);
        calendarioFacturacionPostventaRepository.deleteByLeadId(idLead);
        entregaCredencialPlataformaRepository.deleteByLeadId(idLead);
        eventoRepository.deleteByIdLead(idLead);
        leadEtapaResumenRepository.deleteByIdLead(idLead);
        leadMeritoCorreccionRepository.deleteByIdLead(idLead);
        leadSeguimientoRepository.deleteByIdLead(idLead);
        leadRepository.delete(lead);
        leadRepository.flush();

        if (eliminarContacto) {
            contactoRepository.deleteById(idContacto);
        }

        leadRealtimeNotifier.publishAfterCommit(LeadRealtimeEvent.builder()
                .tipo("ELIMINACION")
                .idLead(idLead)
                .etapa(etapa)
                .idAsesorAsignado(idAsesorAsignado)
                .occurredAt(OperationalDateTime.now())
                .build());
    }

    @Transactional
    public void actualizarDatosPreventa(Long idLead, LeadDatosPreventaRequest request) {
        Lead lead = obtenerLeadPreventaDelAsesor(idLead);
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        Lead savedLead = actualizarDatosPreventaInterno(lead, request);
        notificarCambioLead("DATOS_PREVENTA_ACTUALIZADOS", savedLead, null, idAsesorAnterior);
    }

    @Transactional
    public void actualizarDireccion(Long idLead, LeadDireccionRequest request) {
        Lead lead = obtenerLeadPreventaDelAsesor(idLead);
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        Lead savedLead = actualizarDireccionInterno(lead, request);
        notificarCambioLead("DIRECCION_ACTUALIZADA", savedLead, null, idAsesorAnterior);
    }

    @Transactional
    public void actualizarOfertaComercial(Long idLead, LeadOfertaComercialRequest request) {
        Lead lead = obtenerLeadPreventaDelAsesor(idLead);
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        Lead savedLead = actualizarOfertaComercialInterno(lead, request);
        notificarCambioLead("OFERTA_COMERCIAL_ACTUALIZADA", savedLead, null, idAsesorAnterior);
    }

    @Transactional
    public void actualizarDatosPreventaVenta(Long idLead, LeadDatosPreventaRequest request) {
        Lead lead = obtenerLeadAsignadoEnEtapa(idLead, Etapa.VENTA);
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        Lead savedLead = actualizarDatosPreventaInterno(lead, request);
        registrarEventoActualizacion(savedLead, Accion.ACTUALIZACION_DATOS_PREVENTA, null);
        notificarCambioLead("DATOS_PREVENTA_ACTUALIZADOS", savedLead, null, idAsesorAnterior);
    }

    @Transactional
    public void actualizarDireccionVenta(Long idLead, LeadDireccionRequest request) {
        Lead lead = obtenerLeadAsignadoEnEtapa(idLead, Etapa.VENTA);
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        Lead savedLead = actualizarDireccionInterno(lead, request);
        registrarEventoActualizacion(savedLead, Accion.ACTUALIZACION_DIRECCION, null);
        notificarCambioLead("DIRECCION_ACTUALIZADA", savedLead, null, idAsesorAnterior);
    }

    @Transactional
    public void actualizarOfertaComercialVenta(Long idLead, LeadOfertaComercialRequest request) {
        Lead lead = obtenerLeadAsignadoEnEtapa(idLead, Etapa.VENTA);
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        validarOfertaComercialVentaObligatoria(request);
        validarOfertaComercialEditableEnCicloActualVenta(lead);
        Lead savedLead = actualizarOfertaComercialInterno(lead, request);
        Long idPlanOfrecido = savedLead.getPlan() == null ? null : savedLead.getPlan().getId();
        registrarEventoActualizacion(savedLead, Accion.ACTUALIZACION_OFERTA_COMERCIAL, idPlanOfrecido);
        notificarCambioLead("OFERTA_COMERCIAL_ACTUALIZADA", savedLead, null, idAsesorAnterior);
    }

    private Lead actualizarDatosPreventaInterno(Lead lead, LeadDatosPreventaRequest request) {
        DatosPreventa datosPreventa = lead.getDatosPreventa() == null ? new DatosPreventa() : lead.getDatosPreventa();
        leadMapper.updateDatosPreventa(request, datosPreventa);

        lead.setNumeroDocumentoTitularServicioSnapshot(datosPreventa.getNumeroDocumentoTitularServicio());
        lead.setDatosPreventa(datosPreventa);
        if (datosPreventa.getCelularGrabacion() != null) {
            lead.setNumeroParaLlamar(datosPreventa.getCelularGrabacion());
        }
        moverAEnGestionSiAplica(lead);
        return leadRepository.save(lead);
    }

    private Lead actualizarDireccionInterno(Lead lead, LeadDireccionRequest request) {
        Direccion direccion = lead.getDireccion() == null ? new Direccion() : lead.getDireccion();
        leadMapper.updateDireccion(request, direccion);

        if (request.getIdTipoDomicilio() != null) {
            pe.albrugroup.lead_service.entity.TipoDomicilio td = tipoDomicilioRepository.findById(request.getIdTipoDomicilio())
                    .orElseThrow(() -> new NotFoundException(pe.albrugroup.lead_service.entity.TipoDomicilio.class, request.getIdTipoDomicilio()));
            direccion.setTipoDomicilio(td);
        } else {
            direccion.setTipoDomicilio(null);
        }

        aplicarDatosEspecificosProveedor(lead, request.getTecnologia(), request.getEsFullClaro(),
                request.getEsJalaCobertura(), request.getEsZonaPintada());

        lead.setDireccionSnapshot(direccion.getDireccion());
        lead.setDireccion(direccion);
        Proveedor proveedorOperativo = resolverProveedorParaDireccion(lead, request);
        if (proveedorOperativo != null) {
            lead.setZona(zonaService.resolverZonaGeografica(proveedorOperativo, direccion));
        }
        moverAEnGestionSiAplica(lead);
        return leadRepository.save(lead);
    }

    private Proveedor resolverProveedorParaDireccion(Lead lead, LeadDireccionRequest request) {
        Long idProveedor = request.getIdProveedor();
        if (idProveedor == null) {
            return resolverProveedorOperativoVenta(lead);
        }
        if (lead.getIdEquipo() == null) {
            if (proveedorScopeService.ambitoActual() == AmbitoProveedor.PREVENTA) {
                ProveedorScopeService.Scope scope = proveedorScopeService.resolverScope(AmbitoProveedor.PREVENTA);
                if (!scope.restringido() || scope.proveedorIds().contains(idProveedor)) {
                    return proveedorRepository.findByIdAndActivoTrue(idProveedor)
                            .orElseThrow(() -> new NotFoundException(Proveedor.class, idProveedor));
                }
            }
            throw new BadRequestException(
                    "El proveedor seleccionado no pertenece al alcance PREVENTA del usuario",
                    idProveedor,
                    Map.of()
            );
        }
        if (lead.getIdEquipo() == null
                || !equipoProveedorRepository.existsByIdEquipoAndProveedorId(lead.getIdEquipo(), idProveedor)) {
            throw new BadRequestException(
                    "El proveedor seleccionado no pertenece al equipo del lead",
                    idProveedor,
                    lead.getIdEquipo() == null ? Map.of() : Map.of("idEquipo", lead.getIdEquipo())
            );
        }
        return proveedorRepository.findByIdAndActivoTrue(idProveedor)
                .orElseThrow(() -> new NotFoundException(Proveedor.class, idProveedor));
    }

    private Lead actualizarOfertaComercialInterno(Lead lead, LeadOfertaComercialRequest request) {
        Plan plan = request.getIdPlan() == null ? null : obtenerPlanVigente(request.getIdPlan());
        if (plan != null && plan.getProveedor() != null && lead.getIdEquipo() != null
                && !equipoProveedorRepository.existsByIdEquipoAndProveedorId(lead.getIdEquipo(), plan.getProveedor().getId())) {
            throw new BadRequestException(
                    "El proveedor del plan seleccionado no pertenece al equipo del lead",
                    plan.getProveedor().getId(),
                    Map.of("idEquipo", lead.getIdEquipo())
            );
        }
        PromocionComercial promocionInterna = request.getIdPromocionInterna() == null ? null
                : obtenerPromocionInternaActiva(request.getIdPromocionInterna(), plan, lead);

        LeadPlanAsignacion.aplicar(lead, plan, request.getIdPlanPrecioPromocional(), request.getSinPrecioPromocional());
        lead.setNombreProveedorSnapshot(plan == null || plan.getProveedor() == null ? null : plan.getProveedor().getNombre());
        if (plan != null && plan.getProveedor() != null) {
            lead.setProveedor(plan.getProveedor());
            lead.setZona(zonaService.resolverZonaGeografica(plan.getProveedor(), lead.getDireccion()));
        }

        lead.setPromocionInterna(promocionInterna);
        lead.setNombrePromocionInternaSnapshot(promocionInterna == null ? null : promocionInterna.getReglaComercial());

        if (promocionInterna != null) {
            lead.getPromocionesInternas().removeIf(p -> p.getEtapa() == promocionInterna.getEtapa());
            lead.getPromocionesInternas().add(promocionInterna);
        } else {
            Etapa etapaLead = lead.getEtapa();
            if (etapaLead != null) {
                lead.getPromocionesInternas().removeIf(p -> p.getEtapa() == etapaLead);
            }
        }

        normalizarDatosEspecificosProveedor(lead);

        reemplazarAdicionales(lead, request.getAdicionales());
        moverAEnGestionSiAplica(lead);
        return leadRepository.save(lead);
    }

    // Catálogo de tipificaciones que aplica a un lead concreto: el equipo lo resuelve el backend desde
    // el lead (no desde el usuario, que puede estar en varios equipos). En PREVENTA, el proveedor elegido
    // en Oferta Comercial puede estar aun sin guardar, por eso tiene prioridad sobre el plan persistido.
    public CatalogoResponse getCatalogoTipificacionesPorLead(Long idLead, Etapa etapa, Long idProveedorSolicitado) {
        boolean supervisorGtr = currentUser.roles().contains("SUPERVISOR_GTR")
                && currentUser.permisos().contains("READ_LEAD_GESTION_SUPERVISOR_GTR");
        Lead lead = supervisorGtr
                ? obtenerLeadGestionSupervisorGtr(idLead, false)
                : leadRepository.findById(idLead).orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        if (supervisorGtr && etapa != Etapa.PREVENTA) {
            throw new NotFoundException(Lead.class, idLead);
        }
        Long idProveedor = resolverIdProveedorMatriz(lead, etapa, idProveedorSolicitado);
        Long idTipificacionOrigen = resolverIdTipificacionOrigenFlujo(lead.getId(), etapa, idProveedor);
        return tipificacionService.getCatalogoOperativo(etapa, idProveedor, idTipificacionOrigen);
    }

    private Long resolverIdProveedorMatriz(Lead lead, Etapa etapa, Long idProveedorSolicitado) {
        if (etapa == Etapa.PREVENTA && idProveedorSolicitado != null) {
            validarProveedorPerteneceAlEquipo(lead.getIdEquipo(), idProveedorSolicitado);
            return idProveedorSolicitado;
        }
        if (etapa != Etapa.PREVENTA) {
            if (lead.getProveedor() != null) {
                return lead.getProveedor().getId();
            }
            throw new BadRequestException("El lead no tiene proveedor para resolver la matriz de " + etapa);
        }
        if (lead.getProveedorOrigen() != null) {
            return lead.getProveedorOrigen().getId();
        }
        throw new BadRequestException(
                "El lead no tiene proveedor de origen para resolver la matriz de PREVENTA",
                lead.getId(), null);
    }

    private void validarProveedorPerteneceAlEquipo(Long idEquipo, Long idProveedor) {
        if (idEquipo == null && proveedorScopeService.ambitoActual() == AmbitoProveedor.PREVENTA) {
            ProveedorScopeService.Scope scope = proveedorScopeService.resolverScope(AmbitoProveedor.PREVENTA);
            if (!scope.restringido() || scope.proveedorIds().contains(idProveedor)) {
                proveedorRepository.findByIdAndActivoTrue(idProveedor)
                        .orElseThrow(() -> new NotFoundException(Proveedor.class, idProveedor));
                return;
            }
        }
        if (idEquipo == null || !equipoProveedorRepository.existsByIdEquipoAndProveedorId(idEquipo, idProveedor)) {
            throw new BadRequestException(
                    "El proveedor seleccionado no pertenece al equipo del lead",
                    idProveedor,
                    Map.of("idEquipo", idEquipo)
            );
        }
    }

    @Transactional
    public void tipificarLead(Long idLead, LeadTipificacionRequest request) {
        Lead lead = obtenerLeadAsignadoDelAsesor(idLead);
        // Atención GTR: el lead sigue en otra etapa. La tipificación es informativa: se guarda como
        // evento (catálogo PREVENTA del asesor) pero NO cambia etapa/tipificación/datos del lead.
        if (lead.getEtapa() != Etapa.PREVENTA) {
            tipificarLeadOtraEtapaInformativo(lead, request);
            return;
        }
        tipificarLeadPreventaInterno(lead, request);
    }

    @Transactional
    public void tipificarLeadSupervisorGtr(Long idLead, LeadTipificacionRequest request) {
        Lead lead = obtenerLeadGestionSupervisorGtr(idLead, false);
        tipificarLeadPreventaInterno(lead, request);
    }

    private void tipificarLeadPreventaInterno(Lead lead, LeadTipificacionRequest request) {
        Etapa etapaActual = lead.getEtapa();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        String nombreAsesorAnterior = lead.getNombreAsesorAsignado();

        Long idProveedorMatriz = resolverIdProveedorMatriz(lead, etapaActual, request.getIdProveedor());
        Tipificacion tipificacion = tipificacionRepository.findByMatrizEtapaAndMatrizProveedorIdAndCodigoAndSeleccionableManualTrueAndActivoTrue(
                        etapaActual,
                        idProveedorMatriz,
                        request.getCodigoTipificacion().trim()
                )
                .orElseThrow(() -> new NotFoundException(Tipificacion.class, request.getCodigoTipificacion()));
        Long idTipificacionOrigen = resolverIdTipificacionOrigenFlujo(lead.getId(), etapaActual, idProveedorMatriz);
        tipificacionService.validarTipificacionPermitida(etapaActual, idProveedorMatriz, idTipificacionOrigen, tipificacion);
        Subtipificacion subtipificacion = subtipificacionRepository.findByTipificacionIdAndCodigoAndActivoTrue(
                        tipificacion.getId(),
                        request.getCodigoSubtipificacion().trim()
                )
                .orElseThrow(() -> new NotFoundException(Subtipificacion.class, request.getCodigoSubtipificacion()));

        validarHoraProgramada(subtipificacion, request.getHoraProgramada());
        aplicarPlataformaDigitalOfrecidaSiCorresponde(lead, request.getIdPlataformaDigitalOfrecida());
        actualizarComentariosDeTipificacion(lead, etapaActual, lead.getCodigoTipificacion(), request.getComentario());
        Etapa etapaDestino = subtipificacion.getEtapaCambio();
        ResultadoTipificacion resultado = resolverResultadoTipificacion(
                tipificacion,
                subtipificacion,
                etapaDestino == null ? etapaActual : etapaDestino,
                idProveedorMatriz
        );
        boolean transicionaAVenta = etapaActual == Etapa.PREVENTA && etapaDestino == Etapa.VENTA;
        if (transicionaAVenta) {
            validarPreventaCompleta(lead);
        }
        aplicarDatosClarosAlTipificar(lead, request, transicionaAVenta);

        if (etapaDestino != null && etapaDestino != etapaActual) {
            lead.setEtapa(etapaDestino);
            lead.setLastEntryAt(OperationalDateTime.now());
            lead.setEstado(EstadoSeguimiento.NUEVO);
            lead.setIdAsesorAsignado(null);
            lead.setNombreAsesorAsignado(null);
            aplicarResultadoLeadCambioEtapa(lead, resultado);
            if (etapaDestino == Etapa.PREVENTA) {
                freelanceVentaOrigenRepository.findByIdLead(lead.getId()).ifPresent(origen -> {
                    if (authEquipoClient.freelanceActivoEnEquipo(lead.getIdEquipo(), origen.getIdFreelance())) {
                        lead.setIdAsesorAsignado(origen.getIdFreelance());
                        lead.setNombreAsesorAsignado(origen.getNombreFreelance());
                    }
                });
            }
        } else {
            aplicarResultadoLead(lead, resultado);
            lead.setEstado(EstadoSeguimiento.GESTIONADO);
            lead.setIdAsesorAsignado(null);
            lead.setNombreAsesorAsignado(null);
        }

        lead.setEsDerivado(false);

        Lead savedLead = leadRepository.save(lead);
        actualizarResumenEtapaTipificacion(
                savedLead, etapaActual, etapaDestino, tipificacion, subtipificacion, resultado, idAsesorAnterior, nombreAsesorAnterior,
                subtipificacion.getComportamientos());
        leadSeguimientoService.actualizarPorTipificacion(
                savedLead.getId(), etapaActual,
                combinarComportamientos(subtipificacion, resultado.subtipificacion()),
                null, null, null, null);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoTipificacion(
                savedLead.getId(),
                idCampana,
                etapaActual,
                null,
                tipificacion.getCodigo(),
                subtipificacion.getCodigo(),
                resultado.tipificacion().getId(),
                resultado.subtipificacion().getId(),
                resultado.tipificacion().getCodigo(),
                resultado.subtipificacion().getCodigo(),
                request.getComentario(),
                request.getHoraProgramada()
        );
        notificarCambioLead("TIPIFICACION", savedLead, etapaActual, idAsesorAnterior);
    }

    /**
     * Comando V2 para encadenar gestiones del mismo contacto. La oportunidad siguiente solo nace
     * después de que la actual pasó efectivamente a VENTA; cualquier error revierte ambas cosas.
     */
    @Transactional
    public PreventaGestionV2Response tipificarLeadV2(Long idLead, PreventaTipificacionV2Request request) {
        Lead original = obtenerLeadAsignadoDelAsesor(idLead);
        boolean encadenar = Boolean.TRUE.equals(request.getCrearNuevaOportunidad());
        if (!encadenar) {
            tipificarLead(idLead, request);
            return new PreventaGestionV2Response(idLead, null);
        }
        if (original.getEtapa() != Etapa.PREVENTA) {
            throw new ConflictException("Solo una PREVENTA puede encadenar otra oportunidad al cerrarse");
        }

        validarNuevaOportunidadV2(original, true);
        tipificarLead(idLead, request);

        Lead tipificado = leadRepository.buscarPorIdConBloqueo(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        if (tipificado.getEtapa() != Etapa.VENTA) {
            throw new ConflictException("La nueva oportunidad solo se crea cuando la PREVENTA pasa a VENTA");
        }

        Long idNuevaOportunidad = crearOportunidadAdicionalInterna(tipificado);
        return new PreventaGestionV2Response(tipificado.getId(), idNuevaOportunidad);
    }

    /**
     * Comando V2 para una comunicación sobre un lead de otra etapa. Nunca tipifica ni modifica su
     * etapa: crea una PREVENTA vacía y libera la asignación temporal dentro de la misma transacción.
     */
    @Transactional
    public PreventaGestionV2Response crearOportunidadV2(Long idLead) {
        Lead original = obtenerLeadAsignadoDelAsesor(idLead);
        if (original.getEtapa() == Etapa.PREVENTA) {
            throw new ConflictException("Retoma la PREVENTA existente; no se puede crear otra oportunidad del mismo proveedor");
        }

        validarNuevaOportunidadV2(original, false);
        Long idNuevaOportunidad = crearOportunidadAdicionalInterna(original);
        liberarAtencionGtr(original);
        return new PreventaGestionV2Response(null, idNuevaOportunidad);
    }

    /**
     * La exclusividad se evalúa por Contacto + proveedorOrigen, no por el proveedor del plan. Así
     * una PREVENTA de origen A no bloquea una oportunidad independiente de origen B.
     */
    private void validarNuevaOportunidadV2(Lead original, boolean excluirOriginalPreventa) {
        if (original.getContacto() == null) {
            throw new ConflictException("No se puede crear una oportunidad sin un contacto asociado");
        }
        if (original.getProveedorOrigen() == null) {
            throw new ConflictException("No se puede crear una oportunidad sin proveedor de origen");
        }

        boolean existePreventaDelMismoProveedor = leadRepository
                .findByContactoIdForOpportunityV2Lock(original.getContacto().getId())
                .stream()
                .anyMatch(lead -> lead.getEtapa() == Etapa.PREVENTA
                        && lead.getProveedorOrigen() != null
                        && lead.getProveedorOrigen().getId().equals(original.getProveedorOrigen().getId())
                        && (!excluirOriginalPreventa || !lead.getId().equals(original.getId())));
        if (existePreventaDelMismoProveedor) {
            throw new ConflictException("El contacto ya tiene una PREVENTA activa para este proveedor de origen");
        }
    }

    // Tipificación informativa de un lead que sigue gestionándose en otra etapa (atención GTR).
    // Resuelve la tipificación contra el catálogo PREVENTA (el que usa el asesor) y la guarda como
    // evento, SIN mutar etapa/tipificación/datos del lead. Cierra la atención liberando al asesor
    // (idAsesorAsignado = null, estado = GESTIONADO) para que el lead vuelva a estar disponible en
    // su etapa actual y salga de la bandeja del asesor.
    private void tipificarLeadOtraEtapaInformativo(Lead lead, LeadTipificacionRequest request) {
        Etapa etapaLead = lead.getEtapa();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        String nombreAsesorAnterior = lead.getNombreAsesorAsignado();

        Long idProveedorMatriz = resolverIdProveedorMatriz(lead, Etapa.PREVENTA, request.getIdProveedor());
        Tipificacion tipificacion = tipificacionRepository.findByMatrizEtapaAndMatrizProveedorIdAndCodigoAndSeleccionableManualTrueAndActivoTrue(
                        Etapa.PREVENTA,
                        idProveedorMatriz,
                        request.getCodigoTipificacion().trim()
                )
                .orElseThrow(() -> new NotFoundException(Tipificacion.class, request.getCodigoTipificacion()));
        Long idTipificacionOrigen = resolverIdTipificacionOrigenFlujo(lead.getId(), Etapa.PREVENTA, idProveedorMatriz);
        tipificacionService.validarTipificacionPermitida(Etapa.PREVENTA, idProveedorMatriz, idTipificacionOrigen, tipificacion);
        Subtipificacion subtipificacion = subtipificacionRepository.findByTipificacionIdAndCodigoAndActivoTrue(
                        tipificacion.getId(),
                        request.getCodigoSubtipificacion().trim()
                )
                .orElseThrow(() -> new NotFoundException(Subtipificacion.class, request.getCodigoSubtipificacion()));
        validarHoraProgramada(subtipificacion, request.getHoraProgramada());
        ResultadoTipificacion resultado = resolverResultadoTipificacion(
                tipificacion,
                subtipificacion,
                subtipificacion.getEtapaCambio() == null ? Etapa.PREVENTA : subtipificacion.getEtapaCambio(),
                idProveedorMatriz
        );
        actualizarComentariosDeTipificacion(lead, etapaLead, lead.getCodigoTipificacion(), request.getComentario());

        // Liberar la atención sin tocar la gestión del lead en su etapa actual.
        lead.setRequiereAtencionGtr(false);
        lead.setIdAsesorAsignado(null);
        lead.setNombreAsesorAsignado(null);
        lead.setEstado(EstadoSeguimiento.GESTIONADO);

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        // El evento se registra en PREVENTA (el catálogo que usó el asesor), coherente con el resto
        // de tipificaciones de preventa. Es solo un registro informativo: no impacta el lead.
        EventoResponse evento = registrarEventoTipificacion(
                savedLead.getId(),
                idCampana,
                Etapa.PREVENTA,
                null,
                tipificacion.getCodigo(),
                subtipificacion.getCodigo(),
                resultado.tipificacion().getId(),
                resultado.subtipificacion().getId(),
                resultado.tipificacion().getCodigo(),
                resultado.subtipificacion().getCodigo(),
                request.getComentario(),
                request.getHoraProgramada()
        );
        Instant tipificadoAt = evento == null || evento.getCreatedAt() == null
                ? OperationalDateTime.now()
                : evento.getCreatedAt();
        leadEtapaResumenService.registrarTipificacion(
                savedLead.getId(),
                Etapa.PREVENTA,
                tipificacion.getCodigo(),
                subtipificacion.getCodigo(),
                tipificacion.getOrden(),
                idAsesorAnterior,
                nombreAsesorAnterior,
                tipificadoAt
        );
        notificarCambioLead("TIPIFICACION", savedLead, etapaLead, idAsesorAnterior, true);
    }

    private void aplicarPlataformaDigitalOfrecidaSiCorresponde(Lead lead, Long idPlataformaDigitalOfrecida) {
        if (idPlataformaDigitalOfrecida == null) {
            return;
        }
        Plataforma plataforma = plataformaRepository.findById(idPlataformaDigitalOfrecida)
                .orElseThrow(() -> new NotFoundException(Plataforma.class, idPlataformaDigitalOfrecida));
        lead.setPlataformaDigitalOfrecida(plataforma);
    }

    // Libera la atención GTR cuando el asesor abandona el lead sin tipificarlo (por ejemplo,
    // después de crear nuevas oportunidades). El lead vuelve a quedar disponible según su etapa.
    @Transactional
    public void cerrarAtencion(Long idLead) {
        Lead lead = obtenerLeadAsignadoDelAsesor(idLead);
        liberarAtencionGtr(lead);
    }

    private void liberarAtencionGtr(Lead lead) {
        Etapa etapaLead = lead.getEtapa();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        lead.setRequiereAtencionGtr(false);
        lead.setIdAsesorAsignado(null);
        lead.setNombreAsesorAsignado(null);
        lead.setEstado(
                etapaLead == Etapa.PREVENTA && lead.getIdTipificacion() == null
                        ? EstadoSeguimiento.NUEVO
                        : EstadoSeguimiento.GESTIONADO
        );
        lead.setEsDerivado(false);
        Lead savedLead = leadRepository.save(lead);
        notificarCambioLead("ATENCION_CERRADA", savedLead, etapaLead, idAsesorAnterior, true);
    }

    @Transactional
    public void tipificarLeadVenta(Long idLead, LeadTipificacionVentaRequest request) {
        Lead lead = obtenerLeadAsignadoEnEtapa(idLead, Etapa.VENTA);
        Etapa etapaActual = lead.getEtapa();
        String codigoTipificacionPrevio = lead.getCodigoTipificacion();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        String nombreAsesorAnterior = lead.getNombreAsesorAsignado();

        Long idProveedorMatriz = resolverIdProveedorMatriz(lead, etapaActual, null);
        Tipificacion tipificacion = tipificacionRepository.findByMatrizEtapaAndMatrizProveedorIdAndCodigoAndSeleccionableManualTrueAndActivoTrue(
                        etapaActual,
                        idProveedorMatriz,
                        request.getCodigoTipificacion().trim()
                )
                .orElseThrow(() -> new NotFoundException(Tipificacion.class, request.getCodigoTipificacion()));
        Long idTipificacionOrigen = resolverIdTipificacionOrigenFlujo(lead.getId(), etapaActual, idProveedorMatriz);
        tipificacionService.validarTipificacionPermitida(etapaActual, idProveedorMatriz, idTipificacionOrigen, tipificacion);
        Subtipificacion subtipificacion = subtipificacionRepository.findByTipificacionIdAndCodigoAndActivoTrue(
                        tipificacion.getId(),
                        request.getCodigoSubtipificacion().trim()
                )
                .orElseThrow(() -> new NotFoundException(Subtipificacion.class, request.getCodigoSubtipificacion()));

        Etapa etapaDestino = subtipificacion.getEtapaCambio();
        boolean requiereProgramacion = subtipificacion.getComportamientos()
                .contains(ComportamientoTipificacion.REQUIERE_FECHA_PROGRAMACION);
        boolean requiereFechaRechazo = subtipificacion.getComportamientos()
                .contains(ComportamientoTipificacion.REQUIERE_FECHA_RECHAZO);
        validarProgramacionVenta(requiereProgramacion, request.getFechaProgramacion(), request.getHoraProgramada());
        validarFechaRechazoVenta(requiereFechaRechazo, request.getFechaRechazo());
        aplicarSecSotVentaSiCorresponde(lead, tipificacion, subtipificacion, request.getSec(), request.getSot());
        aplicarCustomerIdVentaSiCorresponde(lead, subtipificacion, request.getCustomerId());
        actualizarComentariosDeTipificacion(lead, etapaActual, codigoTipificacionPrevio, request.getComentario());

        // Atribucion de venta (merito de VENTA): el responsable y la fecha se resuelven por
        // comportamientos de la subtipificacion; no por codigos de matriz.

        ResultadoTipificacion resultado = resolverResultadoTipificacion(
                tipificacion,
                subtipificacion,
                etapaDestino == null ? etapaActual : etapaDestino,
                idProveedorMatriz
        );

        if (etapaDestino != null && etapaDestino != etapaActual) {
            aplicarDatosPostventaSiCorresponde(lead, etapaDestino, request.getFechaInstalacion());
            lead.setEtapa(etapaDestino);
            lead.setLastEntryAt(OperationalDateTime.now());
            lead.setEstado(EstadoSeguimiento.NUEVO);
            lead.setIdAsesorAsignado(null);
            lead.setNombreAsesorAsignado(null);
            aplicarResultadoLeadCambioEtapa(lead, resultado);
        } else {
            aplicarResultadoLead(lead, resultado);
            lead.setEstado(EstadoSeguimiento.GESTIONADO);
            lead.setIdAsesorAsignado(null);
            lead.setNombreAsesorAsignado(null);
        }

        lead.setEsDerivado(false);

        Lead savedLead = leadRepository.save(lead);
        if (etapaDestino == Etapa.POSTVENTA) {
            calendarioFacturacionPostventaService.inicializarGestionPostventa(savedLead, request.getFechaInstalacion());
        }
        actualizarResumenEtapaTipificacion(
                savedLead, etapaActual, etapaDestino, tipificacion, subtipificacion, resultado, idAsesorAnterior, nombreAsesorAnterior,
                subtipificacion.getComportamientos());
        leadSeguimientoService.actualizarPorTipificacion(
                savedLead.getId(), etapaActual,
                combinarComportamientos(subtipificacion, resultado.subtipificacion()),
                requiereProgramacion ? request.getFechaProgramacion() : null,
                requiereProgramacion ? request.getHoraProgramada() : null,
                requiereFechaRechazo ? request.getFechaRechazo() : null,
                etapaDestino == Etapa.POSTVENTA ? request.getFechaInstalacion() : null);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        Long idPlanOfrecido = savedLead.getPlan() == null ? null : savedLead.getPlan().getId();
        registrarEventoTipificacion(
                savedLead.getId(),
                idCampana,
                etapaActual,
                idPlanOfrecido,
                tipificacion.getCodigo(),
                subtipificacion.getCodigo(),
                resultado.tipificacion().getId(),
                resultado.subtipificacion().getId(),
                resultado.tipificacion().getCodigo(),
                resultado.subtipificacion().getCodigo(),
                request.getComentario(),
                etapaDestino == Etapa.POSTVENTA ? request.getFechaInstalacion() : null,
                requiereProgramacion ? request.getFechaProgramacion() : null,
                requiereProgramacion ? request.getHoraProgramada() : null,
                requiereFechaRechazo ? request.getFechaRechazo() : null
        );
        notificarCambioLead("TIPIFICACION", savedLead, etapaActual, idAsesorAnterior);
    }

    @Transactional
    public void tipificarLeadPostventa(Long idLead, LeadTipificacionPostventaRequest request) {
        tipificarLeadSeguimientoPostventa(idLead, Etapa.POSTVENTA, request);
    }

    private void tipificarLeadSeguimientoPostventa(Long idLead, Etapa etapa, LeadTipificacionPostventaRequest request) {
        Lead lead = obtenerLeadAsignadoEnEtapa(idLead, etapa);
        Etapa etapaActual = lead.getEtapa();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        String nombreAsesorAnterior = lead.getNombreAsesorAsignado();

        Long idProveedorMatriz = resolverIdProveedorMatriz(lead, etapaActual, null);
        Tipificacion tipificacion = tipificacionRepository.findByMatrizEtapaAndMatrizProveedorIdAndCodigoAndSeleccionableManualTrueAndActivoTrue(
                        etapaActual,
                        idProveedorMatriz,
                        request.getCodigoTipificacion().trim()
                )
                .orElseThrow(() -> new NotFoundException(Tipificacion.class, request.getCodigoTipificacion()));
        Long idTipificacionOrigen = resolverIdTipificacionOrigenFlujo(lead.getId(), etapaActual, idProveedorMatriz);
        tipificacionService.validarTipificacionPermitida(etapaActual, idProveedorMatriz, idTipificacionOrigen, tipificacion);
        Subtipificacion subtipificacion = subtipificacionRepository.findByTipificacionIdAndCodigoAndActivoTrue(
                        tipificacion.getId(),
                        request.getCodigoSubtipificacion().trim()
                )
                .orElseThrow(() -> new NotFoundException(Subtipificacion.class, request.getCodigoSubtipificacion()));

        actualizarComentariosDeTipificacion(lead, etapaActual, lead.getCodigoTipificacion(), request.getComentario());
        Etapa etapaDestino = subtipificacion.getEtapaCambio();
        ResultadoTipificacion resultado = resolverResultadoTipificacion(
                tipificacion,
                subtipificacion,
                etapaDestino == null ? etapaActual : etapaDestino,
                idProveedorMatriz
        );

        if (etapaDestino != null && etapaDestino != etapaActual) {
            lead.setEtapa(etapaDestino);
            lead.setLastEntryAt(OperationalDateTime.now());
            lead.setEstado(EstadoSeguimiento.NUEVO);
            lead.setIdAsesorAsignado(null);
            lead.setNombreAsesorAsignado(null);
            aplicarResultadoLeadCambioEtapa(lead, resultado);
        } else {
            aplicarResultadoLead(lead, resultado);

            if (etapaActual == Etapa.POSTVENTA) {
                // POSTVENTA es un pool compartido: al tipificar, la gestion termina y el lead se
                // libera para que cualquier asesor pueda retomarlo despues (mismo criterio que VENTA).
                lead.setEstado(EstadoSeguimiento.GESTIONADO);
                lead.setIdAsesorAsignado(null);
                lead.setNombreAsesorAsignado(null);
            } else {
                moverAEnGestionSiAplica(lead);
            }
        }

        lead.setEsDerivado(false);

        Lead savedLead = leadRepository.save(lead);
        actualizarResumenEtapaTipificacion(
                savedLead, etapaActual, etapaDestino, tipificacion, subtipificacion, resultado, idAsesorAnterior, nombreAsesorAnterior,
                subtipificacion.getComportamientos());
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        Long idPlanOfrecido = savedLead.getPlan() == null ? null : savedLead.getPlan().getId();
        registrarEventoTipificacion(
                savedLead.getId(),
                idCampana,
                etapaActual,
                idPlanOfrecido,
                tipificacion.getCodigo(),
                subtipificacion.getCodigo(),
                resultado.tipificacion().getId(),
                resultado.subtipificacion().getId(),
                resultado.tipificacion().getCodigo(),
                resultado.subtipificacion().getCodigo(),
                request.getComentario(),
                (java.time.LocalTime) null
        );
        aplicarCierrePeriodoPostventaSiCorresponde(savedLead, etapaActual, tipificacion, subtipificacion);
        notificarCambioLead("TIPIFICACION", savedLead, etapaActual, idAsesorAnterior);
    }

    private void aplicarCierrePeriodoPostventaSiCorresponde(
            Lead lead,
            Etapa etapaActual,
            Tipificacion tipificacion,
            Subtipificacion subtipificacion
    ) {
        if (etapaActual != Etapa.POSTVENTA) {
            return;
        }
        if (disparaCierrePagoPostventa(tipificacion, subtipificacion)) {
            facturacionPostventaService.cerrarPeriodoPagoConfirmadoPorTipificacion(lead.getId());
            return;
        }
        if (disparaCierreBajaPostventa(tipificacion, subtipificacion)) {
            facturacionPostventaService.cerrarPeriodoBajaPorTipificacion(lead.getId());
        }
    }

    private boolean disparaCierrePagoPostventa(Tipificacion tipificacion, Subtipificacion subtipificacion) {
        return tieneComportamiento(subtipificacion, COMPORTAMIENTO_CIERRE_PAGO_POSTVENTA)
                || (codigoEquals(tipificacion.getCodigo(), "COBRANZA")
                && codigoEquals(subtipificacion.getCodigo(), "PAGO_CONFIRMADO"));
    }

    private boolean disparaCierreBajaPostventa(Tipificacion tipificacion, Subtipificacion subtipificacion) {
        return tieneComportamiento(subtipificacion, COMPORTAMIENTO_CIERRE_BAJA_POSTVENTA)
                || (codigoEquals(tipificacion.getCodigo(), "BAJA")
                && codigoEquals(subtipificacion.getCodigo(), "FINALIZADA"));
    }

    /**
     * Persiste el comentario global y, adicionalmente, el ultimo comentario de la fase que se
     * estaba gestionando antes de aplicar la nueva tipificacion. El codigo previo es importante
     * para distinguir una gestion de VALIDACIONES de una de SEGUIMIENTO cuando el comentario
     * mueve el lead hacia PROGRAMADO o INSTALADO.
     */
    private void actualizarComentariosDeTipificacion(
            Lead lead,
            Etapa etapaActual,
            String codigoTipificacionPrevio,
            String comentario
    ) {
        if (comentario == null || comentario.isBlank()) {
            return;
        }

        lead.setComentario(comentario);
        if (etapaActual == Etapa.PREVENTA) {
            lead.setComentarioPreventa(comentario);
            return;
        }
        if (etapaActual != Etapa.VENTA) {
            return;
        }

        if (codigoEquals(codigoTipificacionPrevio, "PROGRAMADO")
                || codigoEquals(codigoTipificacionPrevio, "INSTALADO")) {
            lead.setComentarioSeguimiento(comentario);
        } else {
            lead.setComentarioValidaciones(comentario);
        }
    }

    private boolean tieneComportamiento(
            Subtipificacion subtipificacion,
            ComportamientoTipificacion comportamiento
    ) {
        return subtipificacion.getComportamientos() != null
                && subtipificacion.getComportamientos().contains(comportamiento);
    }

    private Set<ComportamientoTipificacion> combinarComportamientos(
            Subtipificacion origen,
            Subtipificacion resultado
    ) {
        Set<ComportamientoTipificacion> combinados = new HashSet<>();
        if (origen != null && origen.getComportamientos() != null) {
            combinados.addAll(origen.getComportamientos());
        }
        if (resultado != null && resultado.getComportamientos() != null) {
            combinados.addAll(resultado.getComportamientos());
        }
        return combinados;
    }

    private boolean codigoEquals(String actual, String esperado) {
        return normalizarCodigoOperativo(actual).equals(normalizarCodigoOperativo(esperado));
    }

    private String normalizarCodigoOperativo(String codigo) {
        if (codigo == null) {
            return "";
        }
        return codigo.trim()
                .toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
    }

    private void aplicarDatosPostventaSiCorresponde(Lead lead, Etapa etapaDestino, LocalDate fechaInstalacion) {
        if (etapaDestino != Etapa.POSTVENTA) {
            return;
        }
        validarFechaInstalacionVenta(fechaInstalacion);

        Plan plan = lead.getPlan();
        if (plan == null) {
            throw new BadRequestException("Falta seleccionar un plan para pasar a POSTVENTA");
        }
        Proveedor proveedor = plan.getProveedor();
        if (proveedor == null) {
            throw new BadRequestException("El plan no tiene proveedor configurado");
        }

        lead.setDiaCorteFacturacion(resolverDiaCorteFacturacion(proveedor, fechaInstalacion));
        lead.setMesesPermanenciaSnapshot(proveedor.getMesesPermanencia());
        lead.setEstadoClientePostventa(EstadoClientePostventa.ACTIVO);
        if (esProveedorPlanClaro(lead)) {
            lead.setEstadoExpediente(EstadoExpediente.EXPEDIENTE_PENDIENTE);
        }
    }

    /**
     * Dual-write de la metadata por etapa en cada tipificacion: actualiza primera/ultima/mayor rango
     * y el ultimo gestor de la etapa; aplica comportamientos de merito de la etapa; y
     * registra salida/entrada cuando el lead avanza. No toca el estado operativo del Lead.
     */
    private void actualizarResumenEtapaTipificacion(
            Lead lead,
            Etapa etapaActual,
            Etapa etapaDestino,
            Tipificacion tipificacion,
            Subtipificacion subtipificacion,
            ResultadoTipificacion resultado,
            Long idAsesor,
            String nombreAsesor,
            Set<ComportamientoTipificacion> comportamientos
    ) {
        Instant ahora = OperationalDateTime.now();
        boolean cambiaEtapa = etapaDestino != null && etapaDestino != etapaActual;
        ResultadoTipificacion resultadoAplicado = resultado == null
                ? new ResultadoTipificacion(tipificacion, subtipificacion, false)
                : resultado;
        Tipificacion tipificacionResumen = cambiaEtapa ? tipificacion : resultadoAplicado.tipificacion();
        Subtipificacion subtipificacionResumen = cambiaEtapa ? subtipificacion : resultadoAplicado.subtipificacion();
        leadEtapaResumenService.registrarTipificacion(
                lead.getId(), etapaActual, tipificacionResumen.getCodigo(), subtipificacionResumen.getCodigo(),
                tipificacionResumen.getOrden(), idAsesor, nombreAsesor, ahora);
        aplicarComportamientosMerito(lead.getId(), etapaActual, idAsesor, nombreAsesor, ahora, comportamientos);
        if (cambiaEtapa) {
            leadEtapaResumenService.registrarSalidaEtapa(lead.getId(), etapaActual, ahora);
            leadEtapaResumenService.registrarEntradaEtapa(lead.getId(), etapaDestino, ahora);
            if (resultadoAplicado.convertida()) {
                leadEtapaResumenService.registrarTipificacionResultadoEtapa(
                        lead.getId(),
                        etapaDestino,
                        resultadoAplicado.tipificacion().getCodigo(),
                        resultadoAplicado.subtipificacion().getCodigo(),
                        resultadoAplicado.tipificacion().getOrden(),
                        idAsesor,
                        nombreAsesor,
                        ahora);
            }
        }
    }

    private ResultadoTipificacion resolverResultadoTipificacion(
            Tipificacion tipificacion,
            Subtipificacion subtipificacion,
            Etapa etapaResultado,
            Long idProveedor
    ) {
        Tipificacion tipificacionConversion = subtipificacion.getTipificacionConversion();
        Subtipificacion subtipificacionConversion = subtipificacion.getSubtipificacionConversion();
        if (tipificacionConversion == null && subtipificacionConversion == null) {
            return new ResultadoTipificacion(tipificacion, subtipificacion, false);
        }
        if (tipificacionConversion == null || subtipificacionConversion == null) {
            throw new BadRequestException(
                    "La subtipificacion tiene una conversion incompleta",
                    subtipificacion.getId(),
                    null
            );
        }
        validarResultadoTipificacion(tipificacionConversion, subtipificacionConversion, etapaResultado, idProveedor);
        return new ResultadoTipificacion(tipificacionConversion, subtipificacionConversion, true);
    }

    private void validarResultadoTipificacion(
            Tipificacion tipificacion,
            Subtipificacion subtipificacion,
            Etapa etapaResultado,
            Long idProveedor
    ) {
        if (!Boolean.TRUE.equals(tipificacion.getActivo()) || !Boolean.TRUE.equals(subtipificacion.getActivo())) {
            throw new BadRequestException("La conversion apunta a una tipificacion inactiva", tipificacion.getId(), null);
        }
        if (!Objects.equals(subtipificacion.getTipificacion().getId(), tipificacion.getId())) {
            throw new BadRequestException(
                    "La conversion apunta a una subtipificacion que no pertenece a la tipificacion destino",
                    subtipificacion.getId(),
                    tipificacion.getId()
            );
        }
        MatrizTipificacion matriz = tipificacion.getMatriz();
        Long proveedorMatriz = matriz == null || matriz.getProveedor() == null ? null : matriz.getProveedor().getId();
        if (matriz == null || matriz.getEtapa() != etapaResultado || !Objects.equals(proveedorMatriz, idProveedor)) {
            throw new BadRequestException(
                    "La conversion no pertenece a la matriz destino esperada",
                    tipificacion.getId(),
                    Map.of("etapa", etapaResultado, "idProveedor", idProveedor)
            );
        }
    }

    private Long resolverIdTipificacionOrigenFlujo(Long idLead, Etapa etapa, Long idProveedor) {
        return leadEtapaResumenRepository.findByIdLeadAndEtapa(idLead, etapa)
                .map(LeadEtapaResumen::getUltimaCodigoTipificacion)
                .filter(codigo -> codigo != null && !codigo.isBlank())
                .flatMap(codigo -> tipificacionRepository.findByMatrizEtapaAndMatrizProveedorIdAndCodigoAndActivoTrue(
                        etapa,
                        idProveedor,
                        codigo.trim()
                ))
                .map(Tipificacion::getId)
                .orElse(null);
    }

    private void aplicarResultadoLead(Lead lead, ResultadoTipificacion resultado) {
        lead.setIdTipificacion(resultado.tipificacion().getId());
        lead.setCodigoTipificacion(resultado.tipificacion().getCodigo());
        lead.setIdSubtipificacion(resultado.subtipificacion().getId());
        lead.setCodigoSubtipificacion(resultado.subtipificacion().getCodigo());
    }

    private void aplicarResultadoLeadCambioEtapa(Lead lead, ResultadoTipificacion resultado) {
        if (resultado.convertida()) {
            aplicarResultadoLead(lead, resultado);
            return;
        }
        lead.setIdTipificacion(null);
        lead.setCodigoTipificacion(null);
        lead.setIdSubtipificacion(null);
        lead.setCodigoSubtipificacion(null);
    }

    private void aplicarComportamientosMerito(
            Long idLead,
            Etapa etapa,
            Long idAsesor,
            String nombreAsesor,
            Instant at,
            Set<ComportamientoTipificacion> comportamientos
    ) {
        Set<ComportamientoTipificacion> valores = comportamientos == null ? Set.of() : comportamientos;
        // El mérito (asesor/fecha) NUNCA se borra: es permanente. Los comportamientos ANULA_* quedan
        // deliberadamente sin efecto. La validez de una preventa se decide por coherencia de etapa en el
        // read-side (una preventa cuyo lead volvió a PREVENTA no cuenta como completa), no borrando el dato.
        if (valores.contains(ComportamientoTipificacion.ASIGNA_ASESOR_MERITO)) {
            leadEtapaResumenService.asignarAsesorMeritoEnEtapaActual(idLead, etapa, etapa, idAsesor, nombreAsesor, at);
        }
        if (valores.contains(ComportamientoTipificacion.ASIGNA_FECHA_MERITO)) {
            leadEtapaResumenService.asignarFechaMeritoEnEtapaActual(idLead, etapa, etapa, at);
        }
    }

    private void aplicarSecSotVentaSiCorresponde(
            Lead lead, Tipificacion tipificacion, Subtipificacion subtipificacion, String secRequest, String sotRequest) {
        if (!subtipificacion.getComportamientos().contains(ComportamientoTipificacion.REQUIERE_SEC_SOT)
                && !esTipificacionSubidaVenta(tipificacion)) {
            return;
        }
        if (!requiereSecSotVenta(lead)) {
            return;
        }

        boolean reemplazaSecPorCustomerId = subtipificacion.getComportamientos()
                .contains(ComportamientoTipificacion.REQUIERE_CUSTOMER_ID) && esProveedorPlanClaro(lead);
        String sec = normalizarCodigoNumerico(secRequest);
        String sot = normalizarCodigoNumerico(sotRequest);
        if (!reemplazaSecPorCustomerId && sec == null) {
            sec = normalizarCodigoNumerico(lead.getSec());
        }
        if (sot == null) {
            sot = normalizarCodigoNumerico(lead.getSot());
        }
        if (!reemplazaSecPorCustomerId) {
            validarCodigoExacto(sec, 9, "SEC");
        }
        validarCodigoExacto(sot, 8, "SOT");
        if (!reemplazaSecPorCustomerId) {
            lead.setSec(sec);
        }
        lead.setSot(sot);
    }

    private void aplicarCustomerIdVentaSiCorresponde(Lead lead, Subtipificacion subtipificacion, String customerIdRequest) {
        if (!subtipificacion.getComportamientos().contains(ComportamientoTipificacion.REQUIERE_CUSTOMER_ID)
                || !esProveedorPlanClaro(lead)) {
            return;
        }
        String customerId = normalizarCodigoNumerico(customerIdRequest);
        if (customerId == null) {
            customerId = normalizarCodigoNumerico(lead.getCustomerId());
        }
        validarCodigoExacto(customerId, 8, "Customer ID");
        lead.setCustomerId(customerId);
    }

    private boolean esProveedorPlanClaro(Lead lead) {
        Proveedor proveedor = lead.getPlan() == null ? null : lead.getPlan().getProveedor();
        return proveedor != null && normalizarTexto(proveedor.getNombre()).equals("CLARO");
    }

    private boolean esProveedorPlanWin(Lead lead) {
        Proveedor proveedor = lead.getPlan() == null ? null : lead.getPlan().getProveedor();
        return proveedor != null && normalizarTexto(proveedor.getNombre()).equals("WIN");
    }

    private void normalizarDatosEspecificosProveedor(Lead lead) {
        if (esProveedorPlanClaro(lead)) {
            lead.setEsJalaCobertura(false);
            lead.setEsZonaPintada(false);
            return;
        }
        if (esProveedorPlanWin(lead)) {
            lead.setTecnologia(null);
            lead.setEsFullClaro(false);
            return;
        }
        lead.setTecnologia(null);
        lead.setEsFullClaro(false);
        lead.setEsJalaCobertura(false);
        lead.setEsZonaPintada(false);
    }

    private void aplicarDatosEspecificosProveedor(
            Lead lead,
            Tecnologia tecnologia,
            Boolean esFullClaro,
            Boolean esJalaCobertura,
            Boolean esZonaPintada
    ) {
        if (esProveedorPlanClaro(lead)) {
            lead.setTecnologia(tecnologia);
            lead.setEsFullClaro(Boolean.TRUE.equals(esFullClaro));
            lead.setEsJalaCobertura(false);
            lead.setEsZonaPintada(false);
            return;
        }
        if (esProveedorPlanWin(lead)) {
            lead.setTecnologia(null);
            lead.setEsFullClaro(false);
            lead.setEsJalaCobertura(Boolean.TRUE.equals(esJalaCobertura));
            lead.setEsZonaPintada(Boolean.TRUE.equals(esZonaPintada));
            return;
        }
        normalizarDatosEspecificosProveedor(lead);
    }

    private void aplicarDatosClarosAlTipificar(
            Lead lead,
            LeadTipificacionRequest request,
            boolean transicionaAVenta
    ) {
        if (!esProveedorPlanClaro(lead)) {
            normalizarDatosEspecificosProveedor(lead);
            return;
        }
        if (transicionaAVenta && request.getTecnologia() == null) {
            throw new BadRequestException("La tecnologia es obligatoria para cerrar una preventa CLARO");
        }
        lead.setTecnologia(request.getTecnologia());
        lead.setEsFullClaro(Boolean.TRUE.equals(request.getEsFullClaro()));
        lead.setEsJalaCobertura(false);
        lead.setEsZonaPintada(false);
    }

    private boolean esTipificacionSubidaVenta(Tipificacion tipificacion) {
        if (tipificacion == null || tipificacion.getCodigo() == null) {
            return false;
        }
        String codigo = tipificacion.getCodigo().trim().toUpperCase(Locale.ROOT);
        return codigo.equals("SUBIDO") || codigo.equals("INGRESADO");
    }

    private boolean requiereSecSotVenta(Lead lead) {
        Proveedor proveedor = resolverProveedorOperativoVenta(lead);
        return proveedor != null && Boolean.TRUE.equals(proveedor.getRequiereSecSotVenta());
    }

    private Proveedor resolverProveedorOperativoVenta(Lead lead) {
        if (lead.getProveedor() != null) {
            return lead.getProveedor();
        }
        return lead.getProveedorOrigen();
    }

    private String normalizarCodigoNumerico(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizarTexto(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private void validarCodigoExacto(String value, int length, String label) {
        if (value == null || !value.matches("\\d{" + length + "}")) {
            throw new BadRequestException(label + " debe tener " + length + " digitos");
        }
    }

    private Integer resolverDiaCorteFacturacion(Proveedor proveedor, LocalDate fechaInstalacion) {
        if (fechaInstalacion == null) {
            throw new BadRequestException("La fechaInstalacion es obligatoria para pasar a POSTVENTA");
        }
        if (proveedor.getTipoReglaFacturacion() == TipoReglaFacturacion.CLARO) {
            return MatrizCiclosClaro.desdeInstalacion(fechaInstalacion).ciclo();
        }
        List<Integer> cortesOrdenados = proveedor.getCortesFacturacion() == null
                ? List.of()
                : proveedor.getCortesFacturacion().stream()
                        .filter(dia -> dia != null)
                        .sorted()
                        .toList();
        if (cortesOrdenados.isEmpty()) {
            throw new BadRequestException("El proveedor no tiene cortes de facturacion configurados");
        }

        // Regla unica para todos los proveedores: el corte de facturacion es el primer dia de corte
        // configurado que sea >= al dia de instalacion. Si la instalacion cae despues del ultimo corte
        // del mes, se factura en el primer corte del siguiente ciclo (el menor dia configurado).
        int diaInstalacion = fechaInstalacion.getDayOfMonth();
        return cortesOrdenados.stream()
                .filter(corte -> corte >= diaInstalacion)
                .findFirst()
                .orElse(cortesOrdenados.get(0));
    }

    @Transactional
    public void registrarIngresoLead(LeadIntakeRequest request) {
        registrarIngresoLead(request, null, null);
    }

    /** Registra desde la plataforma GTR bajo el equipo operativo seleccionado. */
    @Transactional
    public void registrarIngresoLead(LeadIntakeRequest request, Long idEquipo) {
        registrarIngresoLead(request, null, normalizarIdEquipoContextual(idEquipo));
    }

    @Transactional
    public void registrarIngresoLeadAdmin(Long idEquipo, LeadIntakeRequest request) {
        registrarIngresoLead(request, null, normalizarIdEquipoAdmin(idEquipo));
    }

    @Transactional
    public void registrarIngresoLeadSupervisor(LeadIntakeRequest request) {
        Proveedor proveedorActivo = resolverProveedorSupervisor(request.getIdCampana());
        registrarIngresoLeadSinEquipo(request, null, proveedorActivo);
    }

    @Transactional
    public void registrarIngresoLeadSupervisorRetroactivo(LeadIntakeRetroactivoRequest request) {
        Proveedor proveedorActivo = resolverProveedorSupervisor(request.getIdCampana());
        Instant registroAt = calcularRegistroRetroactivo(
                OperationalDateTime.today(),
                request.getFechaRegistro(),
                request.getHoraRegistro()
        );
        registrarIngresoLeadSinEquipo(request, registroAt, proveedorActivo);
    }

    private Proveedor resolverProveedorSupervisor(Long idCampana) {
        Proveedor proveedorActivo = resolverProveedorActivoPreventa();
        Campana campana = idCampana == null ? null : obtenerCampanaActiva(idCampana);
        if (campana != null && (campana.getProveedor() == null
                || !proveedorActivo.getId().equals(campana.getProveedor().getId()))) {
            throw new BadRequestException("La campaña seleccionada no pertenece al proveedor activo");
        }
        return proveedorActivo;
    }

    @Transactional
    public void asignarEquipoLead(Long idLead, Long idEquipo) {
        validarIdEquipoAsignacion(idEquipo);
        asignarEquipoLeadInterno(idLead, idEquipo);
    }

    public LeadEquipoAsignacionMasivaResponse asignarEquiposLeadsSupervisor(
            LeadEquipoAsignacionMasivaRequest request
    ) {
        List<Long> idsLead = normalizarIdsEquipoAsignacion(request == null ? null : request.getIdsLead());
        Long idEquipo = request == null ? null : request.getIdEquipo();
        validarIdEquipoAsignacion(idEquipo);
        validarEquipoActivo(idEquipo);

        List<LeadEquipoAsignacionResultadoResponse> resultados = new ArrayList<>();
        for (Long idLead : idsLead) {
            try {
                ejecutarAsignacionEquipoIndependiente(idLead, idEquipo);
                resultados.add(LeadEquipoAsignacionResultadoResponse.builder()
                        .idLead(idLead)
                        .asignado(true)
                        .mensaje("Lead asignado correctamente")
                        .build());
            } catch (BusinessException e) {
                resultados.add(crearResultadoEquipoFallido(idLead, e.getMessage()));
            } catch (Exception e) {
                resultados.add(crearResultadoEquipoFallido(idLead, "Ocurrio un error inesperado"));
            }
        }

        int totalAsignados = (int) resultados.stream()
                .filter(LeadEquipoAsignacionResultadoResponse::isAsignado)
                .count();
        return LeadEquipoAsignacionMasivaResponse.builder()
                .totalSolicitados(idsLead.size())
                .totalProcesados(resultados.size())
                .totalAsignados(totalAsignados)
                .totalFallidos(resultados.size() - totalAsignados)
                .resultados(resultados)
                .build();
    }

    private void ejecutarAsignacionEquipoIndependiente(Long idLead, Long idEquipo) {
        TransactionTemplate transaction = new TransactionTemplate(transactionTemplate.getTransactionManager());
        transaction.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
        transaction.executeWithoutResult(status -> asignarEquipoLeadInterno(idLead, idEquipo));
    }

    private void asignarEquipoLeadInterno(Long idLead, Long idEquipo) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        if (lead.getIdEquipo() != null) {
            throw new ConflictException("El lead ya tiene un equipo asignado.");
        }

        if (proveedorScopeService.ambitoActual() == AmbitoProveedor.PREVENTA) {
            Proveedor proveedor = lead.getProveedorOrigen();
            if (proveedor == null && lead.getCampana() != null) {
                proveedor = lead.getCampana().getProveedor();
            }
            if (proveedor == null) {
                proveedor = resolverProveedorActivoPreventa();
                lead.setProveedorOrigen(proveedor);
            }
            ProveedorScopeService.Scope scope = proveedorScopeService.resolverScope(AmbitoProveedor.PREVENTA);
            if (scope.restringido() && !scope.proveedorIds().contains(proveedor.getId())) {
                throw new UnauthorizedException("No tienes acceso al proveedor del lead.");
            }
            if (!equipoProveedorRepository.existsByIdEquipoAndProveedorId(idEquipo, proveedor.getId())) {
                throw new BadRequestException("El equipo seleccionado no trabaja con el proveedor del lead");
            }
        } else if (!currentUser.tieneVisibilidadGlobalEquipos()) {
            List<Long> equipos = currentUser.equipos();
            if (equipos == null || !equipos.contains(idEquipo)) {
                throw new UnauthorizedException("No tienes acceso al equipo seleccionado.");
            }
        }
        lead.setIdEquipo(idEquipo);
        if (lead.getProveedorOrigen() == null) {
            lead.setProveedorOrigen(resolverProveedorOrigen(lead.getCampana(), idEquipo));
        }
        Lead savedLead = leadRepository.save(lead);
        // El equipo y las bandejas GTR consumen el contrato común de asignaciones.
        notificarCambioLead("ASIGNACION", savedLead, null, null);
    }

    private List<Long> normalizarIdsEquipoAsignacion(List<Long> idsLead) {
        if (idsLead == null || idsLead.isEmpty()) {
            throw new BadRequestException("Debe enviar al menos un lead para asignar");
        }
        if (idsLead.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BadRequestException("Cada idLead debe ser un número válido");
        }
        List<Long> ids = idsLead.stream().distinct().toList();
        if (ids.size() != idsLead.size()) {
            throw new BadRequestException("La lista de leads no debe contener duplicados");
        }
        return ids;
    }

    private void validarIdEquipoAsignacion(Long idEquipo) {
        if (idEquipo == null || idEquipo <= 0) {
            throw new BadRequestException("Selecciona un equipo válido");
        }
    }

    private void validarEquipoActivo(Long idEquipo) {
        boolean activo = authEquipoClient.listarEquiposCatalogo().stream()
                .anyMatch(equipo -> idEquipo.equals(equipo.id()) && Boolean.TRUE.equals(equipo.activo()));
        if (!activo) {
            throw new BadRequestException("El equipo seleccionado no está activo o no existe");
        }
    }

    private LeadEquipoAsignacionResultadoResponse crearResultadoEquipoFallido(Long idLead, String mensaje) {
        return LeadEquipoAsignacionResultadoResponse.builder()
                .idLead(idLead)
                .asignado(false)
                .mensaje(mensaje)
                .build();
    }

    public PageResponse<LeadSupervisorSinEquipoResponse> listarLeadsSinEquipo(
            LocalDate fecha, String lead, PageRequest pageRequest
    ) {
        OperationalDateTime.InstantRange rango = OperationalDateTime.dayRange(fecha);
        String pattern = (lead == null || lead.isBlank()) ? "%" : "%" + lead.trim() + "%";

        org.hibernate.Session session = entityManager.unwrap(org.hibernate.Session.class);
        session.disableFilter("equipoFilter");
        try {
            Page<LeadSupervisorSinEquipoResponse> page = leadRepository.listarLeadsSinEquipo(
                    Etapa.PREVENTA,
                    rango.inicio(),
                    rango.fin(),
                    pattern,
                    paginationService.toPageable(pageRequest, Set.of("lastEntryAt"))
            );
            return PageResponse.from(page);
        } finally {
            List<Long> equipos = currentUser.equipos();
            if (!currentUser.tieneVisibilidadGlobalEquipos() && equipos != null && !equipos.isEmpty()) {
                session.enableFilter("equipoFilter").setParameterList("equipos", equipos);
            }
        }
    }

    @Transactional
    public void registrarIngresoLeadRetroactivo(LeadIntakeRetroactivoRequest request) {
        registrarIngresoLeadRetroactivo(request, null);
    }

    /** Registro retroactivo bajo el equipo operativo seleccionado por el GTR. */
    @Transactional
    public void registrarIngresoLeadRetroactivo(LeadIntakeRetroactivoRequest request, Long idEquipo) {
        Instant registroAt = calcularRegistroRetroactivo(
                OperationalDateTime.today(),
                request.getFechaRegistro(),
                request.getHoraRegistro()
        );
        registrarIngresoLead(request, registroAt, normalizarIdEquipoContextual(idEquipo));
    }

    @Transactional
    public void registrarIngresoLeadAdminRetroactivo(Long idEquipo, LeadIntakeRetroactivoRequest request) {
        Instant registroAt = calcularRegistroRetroactivo(
                OperationalDateTime.today(),
                request.getFechaRegistro(),
                request.getHoraRegistro()
        );
        registrarIngresoLead(request, registroAt, normalizarIdEquipoAdmin(idEquipo));
    }

    Instant calcularRegistroRetroactivo(LocalDate fechaActual, LocalTime horaRegistro) {
        return calcularRegistroRetroactivo(
                fechaActual,
                fechaActual.minusDays(1),
                horaRegistro,
                LocalTime.MAX
        );
    }

    Instant calcularRegistroRetroactivo(LocalDate fechaActual, LocalDate fechaRegistro, LocalTime horaRegistro) {
        return calcularRegistroRetroactivo(
                fechaActual,
                fechaRegistro,
                horaRegistro,
                LocalTime.now(OperationalDateTime.ZONE)
        );
    }

    Instant calcularRegistroRetroactivo(
            LocalDate fechaActual,
            LocalDate fechaRegistro,
            LocalTime horaRegistro,
            LocalTime horaActual
    ) {
        LocalDate fechaEfectiva = fechaRegistro == null ? fechaActual.minusDays(1) : fechaRegistro;
        validarFechaRegistroRetroactivo(fechaActual, fechaEfectiva);
        validarHoraRegistroRetroactivo(fechaActual, fechaEfectiva, horaRegistro, horaActual);
        return fechaEfectiva
                .atTime(horaRegistro)
                .atZone(OperationalDateTime.ZONE)
                .toInstant();
    }

    private void validarFechaRegistroRetroactivo(LocalDate fechaActual, LocalDate fechaRegistro) {
        LocalDate ayer = fechaActual.minusDays(1);
        if (fechaRegistro.isBefore(ayer) || fechaRegistro.isAfter(fechaActual)) {
            throw new BadRequestException("La fecha del registro debe ser ayer o hoy");
        }
    }

    private void validarHoraRegistroRetroactivo(
            LocalDate fechaActual,
            LocalDate fechaRegistro,
            LocalTime horaRegistro,
            LocalTime horaActual
    ) {
        if (horaRegistro == null) {
            throw new BadRequestException("La hora del registro es obligatoria");
        }
        if (fechaRegistro.equals(fechaActual)) {
            if (horaRegistro.isAfter(horaActual)) {
                throw new BadRequestException("La hora del registro de hoy no puede estar en el futuro");
            }
            return;
        }
        validarHoraRegistroRetroactivo(horaRegistro);
    }

    private void registrarIngresoLead(LeadIntakeRequest request, Instant registroAt, Long idEquipoContextual) {
        String prefijo = normalizarPrefijo(request.getPrefijo());
        String numeroLead = normalizarLead(request.getLead());
        String usermeta = normalizarUsermeta(request.getUsermeta());
        validarIdentidadIntake(prefijo, numeroLead, usermeta);
        Campana campana = request.getIdCampana() == null ? null : obtenerCampanaActiva(request.getIdCampana());
        Origen origen = resolverOrigenIntake(request.getIdOrigen(), campana != null);
        validarCampanaCompatibleConEquipoContextual(idEquipoContextual, campana);
        Long idEquipoIntake = resolverIdEquipoIntake(campana, idEquipoContextual);
        LeadIdentidad identidad = resolverIdentidadContacto(prefijo, numeroLead, usermeta);

        // El lead PREVENTA del contacto (si existe) tiene prioridad: es el que el GTR gestiona y
        // asigna normalmente. Si no hay ninguno en PREVENTA pero sí uno en otra etapa, lo marcamos
        // para atención GTR (visible en la bandeja diaria solo para asignarlo, sin tocar su gestión).
        Optional<Lead> leadPreventa = leadRepository
                .findFirstByContactoIdAndEtapaOrderByLastEntryAtDescIdDesc(identidad.contacto().getId(), Etapa.PREVENTA);
        if (leadPreventa.isPresent()) {
            registrarIngresoLeadExistente(leadPreventa.get(), identidad, request, origen, campana, registroAt, idEquipoIntake);
            return;
        }
        List<Lead> oportunidadesContacto =
                leadRepository.findByContactoIdOrderByLastEntryAtDescIdDesc(identidad.contacto().getId());
        if (!oportunidadesContacto.isEmpty()) {
            registrarAtencionGtrLeadOtraEtapa(oportunidadesContacto.get(0), identidad, request, origen, campana, registroAt, idEquipoIntake);
            return;
        }
        registrarLeadNuevo(identidad, request, origen, campana, registroAt, idEquipoIntake);
    }

    private void registrarIngresoLeadSinEquipo(
            LeadIntakeRequest request,
            Instant registroAt,
            Proveedor proveedorObjetivo
    ) {
        String prefijo = normalizarPrefijo(request.getPrefijo());
        String numeroLead = normalizarLead(request.getLead());
        String usermeta = normalizarUsermeta(request.getUsermeta());
        validarIdentidadIntake(prefijo, numeroLead, usermeta);
        Campana campana = request.getIdCampana() == null ? null : obtenerCampanaActiva(request.getIdCampana());
        Origen origen = resolverOrigenIntake(request.getIdOrigen(), campana != null);
        LeadIdentidad identidad = resolverIdentidadContacto(prefijo, numeroLead, usermeta);

        // La identidad del contacto puede tener oportunidades para varios proveedores. En este
        // flujo solo se puede reutilizar la PREVENTA del proveedor activo; de lo contrario un
        // registro CLARO, por ejemplo, podría modificar accidentalmente una oportunidad WIN.
        Optional<Lead> leadPreventa = leadRepository
                .findFirstByContactoIdAndProveedorOrigenIdAndEtapaOrderByLastEntryAtDescIdDesc(
                        identidad.contacto().getId(), proveedorObjetivo.getId(), Etapa.PREVENTA);
        if (leadPreventa.isPresent()) {
            registrarIngresoLeadExistenteSinEquipo(leadPreventa.get(), identidad, request, origen, campana, registroAt);
            return;
        }
        List<Lead> oportunidadesContacto =
                leadRepository.findByContactoIdAndProveedorOrigenIdOrderByLastEntryAtDescIdDesc(
                        identidad.contacto().getId(), proveedorObjetivo.getId());
        if (!oportunidadesContacto.isEmpty()) {
            registrarAtencionGtrLeadOtraEtapaSinEquipo(oportunidadesContacto.get(0), identidad, request, origen, campana, registroAt);
            return;
        }
        registrarLeadNuevoSinEquipo(identidad, request, origen, campana, proveedorObjetivo, registroAt);
    }

    Origen resolverOrigen(String codigo) {
        return origenRepository.findByCodigo(codigo)
                .orElseThrow(() -> new BadRequestException("Origen no encontrado: " + codigo));
    }

    Origen resolverOrigen(Long id) {
        return origenRepository.findById(id)
                .filter(Origen::isActivo)
                .orElseThrow(() -> new BadRequestException("Origen no encontrado o inactivo"));
    }

    private Origen resolverOrigenIntake(Long idOrigen, boolean tieneCampana) {
        if (idOrigen == null) {
            throw new BadRequestException("Selecciona un origen para registrar el lead");
        }
        Origen origen = resolverOrigen(idOrigen);
        if (tieneCampana && !origen.isEsCampana()) {
            throw new BadRequestException("Cuando eliges una campaña, el origen debe ser uno asociado a campaña");
        }
        if (!tieneCampana && origen.isEsCampana()) {
            throw new BadRequestException("Cuando no eliges campaña, selecciona un origen sin campaña");
        }
        return origen;
    }

    private void validarHoraRegistroRetroactivo(LocalTime horaRegistro) {
        if (horaRegistro == null
                || horaRegistro.isBefore(HORA_MINIMA_REGISTRO_RETROACTIVO)
                || horaRegistro.isAfter(HORA_MAXIMA_REGISTRO_RETROACTIVO)) {
            throw new BadRequestException("La hora del registro debe estar entre las 18:00 y las 23:59");
        }
    }

    @Transactional
    public Lead registrarIngresoLeadMasivo(
            String prefijo,
            String lead,
            Origen origen,
            String documentoSnapshot,
            String direccionSnapshot,
            Long idCampanaBaseMasivo,
            List<String> advertencias
    ) {
        String prefijoNormalizado = normalizarPrefijo(prefijo);
        String numeroLead = normalizarLead(lead);
        return leadRepository.findFirstByPrefijoAndLeadOrderByLastEntryAtDescIdDesc(prefijoNormalizado, numeroLead)
                .map(existingLead -> registrarIngresoLeadMasivoExistente(
                        existingLead,
                        prefijoNormalizado,
                        numeroLead,
                        origen,
                        documentoSnapshot,
                        direccionSnapshot,
                        idCampanaBaseMasivo,
                        advertencias,
                        false
                ))
                .orElseGet(() -> registrarLeadMasivoNuevo(
                        prefijoNormalizado,
                        numeroLead,
                        origen,
                        documentoSnapshot,
                        direccionSnapshot,
                        idCampanaBaseMasivo,
                        advertencias,
                        false
                ));
    }

    /**
     * Prepara el contexto de una carga ALB. Esta ruta es independiente del intake masivo Excel:
     * el equipo destino es obligatorio y su proveedor se toma del fallback configurado.
     */
    @Transactional
    public AlbIntakeContext prepararCargaAlb(Long idEquipo) {
        Long idEquipoDestino = normalizarIdEquipoContextual(idEquipo);
        if (idEquipoDestino == null) {
            throw new BadRequestException("Selecciona un equipo destino para la carga ALB");
        }
        Proveedor proveedorDestino = resolverProveedorFallbackActivoParaAlb(idEquipoDestino);
        return new AlbIntakeContext(idEquipoDestino, proveedorDestino);
    }

    /**
     * Registra una fila ALB respetando la particion equipo + proveedor de destino.
     * No se usa desde Excel para conservar el comportamiento existente de ese flujo.
     */
    @Transactional
    public AlbIntakeOutcome registrarIngresoLeadAlb(
            AlbIntakeContext contexto,
            String prefijo,
            String lead,
            Origen origen,
            String documentoSnapshot,
            String direccionSnapshot,
            Long idCampanaBaseMasivo,
            List<String> advertencias
    ) {
        if (contexto == null || contexto.idEquipo() == null || contexto.proveedor() == null) {
            throw new BadRequestException("No se pudo resolver el equipo y proveedor destino de la carga ALB");
        }

        String prefijoNormalizado = normalizarPrefijo(prefijo);
        String numeroLead = normalizarLead(lead);
        List<Lead> candidatos = leadRepository.buscarPorIdentidadParaCargaAlb(prefijoNormalizado, numeroLead);
        if (candidatos.stream().anyMatch(item -> item.getProveedorOrigen() == null)) {
            throw new ConflictException(
                    "El lead ya existe, pero no tiene proveedor de origen determinable; no se puede cargar de forma segura");
        }
        Lead leadMismoProveedor = candidatos.stream()
                .filter(item -> item.getProveedorOrigen() != null)
                .filter(item -> Objects.equals(
                        item.getProveedorOrigen().getId(), contexto.proveedor().getId()))
                .findFirst()
                .orElse(null);

        if (leadMismoProveedor != null) {
            boolean cambioEquipo = !Objects.equals(leadMismoProveedor.getIdEquipo(), contexto.idEquipo());
            Lead guardado = registrarIngresoLeadAlbExistente(
                    leadMismoProveedor,
                    prefijoNormalizado,
                    numeroLead,
                    origen,
                    documentoSnapshot,
                    direccionSnapshot,
                    idCampanaBaseMasivo,
                    advertencias,
                    contexto,
                    cambioEquipo
            );
            return new AlbIntakeOutcome(guardado, cambioEquipo ? "REENCOLADO" : "REUTILIZADO");
        }

        Lead guardado = registrarLeadAlbNuevo(
                prefijoNormalizado,
                numeroLead,
                origen,
                documentoSnapshot,
                direccionSnapshot,
                idCampanaBaseMasivo,
                advertencias,
                contexto
        );
        return new AlbIntakeOutcome(
                guardado,
                candidatos.isEmpty() ? "NUEVO" : "NUEVO_POR_PROVEEDOR"
        );
    }

    public record AlbIntakeContext(Long idEquipo, Proveedor proveedor) {
    }

    public record AlbIntakeOutcome(Lead lead, String operacion) {
    }

    @Transactional
    public void asignarLead(Long idLead, LeadAsignacionRequest request) {
        asignarLeadInterno(
                idLead,
                request.getIdAsesorAsignado(),
                request.getNombreAsesorAsignado(),
                Boolean.TRUE.equals(request.getConfirmarReasignacion()),
                Boolean.TRUE.equals(request.getConfirmarGestionPrevia()),
                Boolean.TRUE.equals(request.getEsDerivado()),
                true
        );
    }

    @Transactional
    public void tomarGestionGtr(Long idLead, LeadTomaGestionGtrRequest request) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        validarLeadDentroAlcanceGtr(lead);

        Long idGtr = currentUser.empleadoID();
        String nombreGtr = currentUser.nombreCompleto().trim();
        if (idGtr.equals(lead.getIdAsesorAsignado())) {
            moverAEnGestionSiAplica(lead);
            lead.setLastEntryAt(OperationalDateTime.now());
            Lead savedLead = leadRepository.save(lead);
            notificarCambioLead("GESTION_INICIADA", savedLead, null, idGtr, savedLead.getEtapa() != Etapa.PREVENTA);
            return;
        }

        asignarLeadInterno(
                idLead,
                idGtr,
                nombreGtr,
                Boolean.TRUE.equals(request.getConfirmarReasignacion()),
                Boolean.TRUE.equals(request.getConfirmarGestionPrevia()),
                false,
                true
        );
        Lead savedLead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        moverAEnGestionSiAplica(savedLead);
        savedLead.setLastEntryAt(OperationalDateTime.now());
        savedLead = leadRepository.save(savedLead);
        notificarCambioLead("GESTION_INICIADA", savedLead, null, idGtr, savedLead.getEtapa() != Etapa.PREVENTA);
    }

    private void validarLeadDentroAlcanceGtr(Lead lead) {
        if (currentUser.tieneVisibilidadGlobalEquipos()) {
            return;
        }
        List<Long> equipos = currentUser.equipos();
        if (equipos == null || equipos.isEmpty()
                || lead.getIdEquipo() == null
                || !equipos.contains(lead.getIdEquipo())) {
            throw new NotFoundException(Lead.class, lead.getId());
        }
    }

    @Transactional
    public void iniciarGestionPreventa(Long idLead) {
        // Cualquier etapa asignada al asesor: también inicia la gestión de una atención GTR de un
        // lead en otra etapa (lo deja EN_GESTION para que nadie más lo tome mientras se atiende).
        Lead lead = obtenerLeadAsignadoDelAsesor(idLead);
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        if (lead.getEstado() == EstadoSeguimiento.EN_GESTION) {
            return;
        }
        if (lead.getEstado() != EstadoSeguimiento.ASIGNADO) {
            throw new BadRequestException("Solo se puede gestionar un Lead ASIGNADO");
        }
        // Un lead ASIGNADO -> EN_GESTION cuenta como una nueva gestión aparcada. Retomar un lead que
        // ya está EN_GESTION no pasa por aquí (retorna arriba), así que no consume cupo adicional.
        long gestionesAbiertas = leadRepository.countByIdAsesorAsignadoAndEstadoAndEtapa(
                currentUser.empleadoID(), EstadoSeguimiento.EN_GESTION, Etapa.PREVENTA);
        if (gestionesAbiertas >= MAX_GESTIONES_SIMULTANEAS) {
            throw new BadRequestException(
                    "Ya tienes " + MAX_GESTIONES_SIMULTANEAS
                            + " gestiones abiertas. Retoma y tipifica una antes de abrir otra.");
        }

        lead.setEstado(EstadoSeguimiento.EN_GESTION);
        lead.setLastEntryAt(OperationalDateTime.now());
        Lead savedLead = leadRepository.save(lead);
        notificarCambioLead("GESTION_INICIADA", savedLead, null, idAsesorAnterior);
    }

    @Transactional
    public void tomarLeadDisponible(Long idLead, Etapa etapa) {
        Lead lead = leadRepository.buscarPorIdConBloqueo(idLead)
                .filter(item -> item.getEtapa() == etapa)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        Long idAsesorAnterior = lead.getIdAsesorAsignado();

        validarLeadDisponibleParaToma(lead);

        lead.setIdAsesorAsignado(currentUser.empleadoID());
        lead.setNombreAsesorAsignado(currentUser.nombreCompleto().trim());
        lead.setEstado(EstadoSeguimiento.ASIGNADO);

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoAsignacion(
                savedLead.getId(),
                idCampana,
                savedLead.getEtapa(),
                savedLead.getIdAsesorAsignado(),
                savedLead.getNombreAsesorAsignado()
        );
        leadEtapaResumenService.registrarAsignacion(savedLead.getId(), savedLead.getEtapa(), OperationalDateTime.now());
        notificarCambioLead("ASIGNACION", savedLead, null, idAsesorAnterior);
    }

    @Transactional
    public void tomarLeadVenta(Long idLead, boolean confirmarReasignacion) {
        Lead lead = leadRepository.buscarPorIdConBloqueo(idLead)
                .filter(item -> item.getEtapa() == Etapa.VENTA)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        Long idAsesorActual = currentUser.empleadoID();
        boolean mismoAsesor = idAsesorAnterior != null && idAsesorAnterior.equals(idAsesorActual);

        validarTomaVentaPermitida(lead, confirmarReasignacion);

        lead.setIdAsesorAsignado(idAsesorActual);
        lead.setNombreAsesorAsignado(currentUser.nombreCompleto().trim());
        lead.setEstado(EstadoSeguimiento.EN_GESTION);
        lead.setLastEntryAt(OperationalDateTime.now());

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        if (!mismoAsesor) {
            registrarEventoAsignacion(
                    savedLead.getId(),
                    idCampana,
                    savedLead.getEtapa(),
                    savedLead.getIdAsesorAsignado(),
                    savedLead.getNombreAsesorAsignado()
            );
            leadEtapaResumenService.registrarAsignacion(savedLead.getId(), savedLead.getEtapa(), OperationalDateTime.now());
        }
        notificarCambioLead("ASIGNACION", savedLead, null, idAsesorAnterior);
    }

    @Transactional
    public void liberarAsignacionVenta(Long idLead) {
        Lead lead = leadRepository.buscarPorIdConBloqueo(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        if (lead.getEtapa() != Etapa.VENTA) {
            return;
        }
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        if (idAsesorAnterior == null || !idAsesorAnterior.equals(currentUser.empleadoID())) {
            return;
        }

        lead.setIdAsesorAsignado(null);
        lead.setNombreAsesorAsignado(null);
        lead.setEstado(lead.getCodigoTipificacion() == null ? EstadoSeguimiento.NUEVO : EstadoSeguimiento.GESTIONADO);

        Lead savedLead = leadRepository.save(lead);
        notificarCambioLead("ASIGNACION_LIBERADA", savedLead, null, idAsesorAnterior);
    }

    @Transactional
    public LeadAperturaVentaResponse abrirLeadVenta(Long idLead, LeadAperturaVentaRequest request) {
        Lead lead = leadRepository.buscarPorIdConBloqueo(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        validarLeadVisibleEnScopeActual(lead);

        if (lead.getEtapa() != Etapa.VENTA || (request != null && Boolean.TRUE.equals(request.getModoConsulta()))) {
            return respuestaApertura("CONSULTA", lead);
        }

        validarPermisoAsignacionVenta();
        Long idAsesorActual = currentUser.empleadoID();
        Long idAsesorResponsable = lead.getIdAsesorAsignado();
        boolean yaEsResponsable = idAsesorActual != null && idAsesorActual.equals(idAsesorResponsable);
        boolean confirmarReasignacion = request != null && Boolean.TRUE.equals(request.getConfirmarReasignacion());
        Long idAsesorConfirmado = request == null ? null : request.getIdAsesorConfirmado();

        if (idAsesorResponsable != null && !yaEsResponsable
                && (!confirmarReasignacion || !idAsesorResponsable.equals(idAsesorConfirmado))) {
            throw conflictoAperturaVenta(lead);
        }

        if (!yaEsResponsable) {
            Long idAsesorAnterior = idAsesorResponsable;
            String nombreAsesor = currentUser.nombreCompleto().trim();
            lead.setIdAsesorAsignado(idAsesorActual);
            lead.setNombreAsesorAsignado(nombreAsesor);
            lead.setEstado(EstadoSeguimiento.EN_GESTION);
            lead.setLastEntryAt(OperationalDateTime.now());
            Lead savedLead = leadRepository.save(lead);
            Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
            registrarEventoAsignacion(savedLead.getId(), idCampana, Etapa.VENTA, idAsesorActual, nombreAsesor);
            leadEtapaResumenService.registrarAsignacion(savedLead.getId(), Etapa.VENTA, OperationalDateTime.now());
            notificarCambioLead("ASIGNACION", savedLead, null, idAsesorAnterior);
            lead = savedLead;
        }

        return respuestaApertura("GESTION", lead);
    }

    private void validarPermisoAsignacionVenta() {
        boolean puedeAsignar = SecurityContextHolder.getContext().getAuthentication() != null
                && SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(authority -> "ASSIGN_LEADS".equals(authority.getAuthority()));
        if (!puedeAsignar) {
            throw new AccessDeniedException("No tienes permiso para gestionar leads de VENTA");
        }
    }

    private ConflictException conflictoAperturaVenta(Lead lead) {
        return new ConflictException(
                "Este lead esta siendo gestionado por otro Backoffice",
                lead.getId(),
                detalleConflictoAsignacion(
                        "CONFIRMACION_ASIGNACION_REQUERIDA",
                        lead.getIdAsesorAsignado(),
                        lead.getNombreAsesorAsignado()
                )
        );
    }

    LeadAperturaVentaResponse respuestaApertura(String modo, Lead lead) {
        Instant fechaAsignacion = eventoRepository
                .findTopByIdLeadAndAccionOrderByCreatedAtDesc(lead.getId(), Accion.ASIGNACION)
                .map(Evento::getCreatedAt)
                .orElse(null);
        return new LeadAperturaVentaResponse(
                modo,
                toDetalleResponse(lead, fechaAsignacion, obtenerTotalAsignaciones(lead.getId()))
        );
    }

    // Toma de gestion de POSTVENTA con relevo. A diferencia de tomarLeadDisponible (que solo toma
    // leads nuevos sin tipificacion), aqui el lead ya suele tener historial: cualquier asesor de
    // Postventa puede gestionarlo. Mientras lo gestiona queda asignado a el; si otro lo tiene en
    // gestion, el 409 pide confirmar el relevo. Mismo mecanismo que tomarLeadVenta.
    @Transactional
    public void tomarLeadPostventaGestion(Long idLead, boolean confirmarReasignacion) {
        Lead lead = leadRepository.buscarPorIdConBloqueo(idLead)
                .filter(item -> item.getEtapa() == Etapa.POSTVENTA)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        postventaAsesorProveedorService.validarLeadVisibleParaUsuarioActual(lead);
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        Long idAsesorActual = currentUser.empleadoID();
        boolean mismoAsesor = idAsesorAnterior != null && idAsesorAnterior.equals(idAsesorActual);

        validarTomaPostventaPermitida(lead, confirmarReasignacion);

        lead.setIdAsesorAsignado(idAsesorActual);
        lead.setNombreAsesorAsignado(currentUser.nombreCompleto().trim());
        lead.setEstado(EstadoSeguimiento.EN_GESTION);
        lead.setLastEntryAt(OperationalDateTime.now());

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        if (!mismoAsesor) {
            registrarEventoAsignacion(
                    savedLead.getId(),
                    idCampana,
                    savedLead.getEtapa(),
                    savedLead.getIdAsesorAsignado(),
                    savedLead.getNombreAsesorAsignado()
            );
            leadEtapaResumenService.registrarAsignacion(savedLead.getId(), savedLead.getEtapa(), OperationalDateTime.now());
        }
        notificarCambioLead("ASIGNACION", savedLead, null, idAsesorAnterior);
    }

    private void validarTomaPostventaPermitida(Lead lead, boolean confirmarReasignacion) {
        Long idAsesorActual = lead.getIdAsesorAsignado();
        if (idAsesorActual == null) {
            return;
        }
        if (idAsesorActual.equals(currentUser.empleadoID())) {
            return;
        }
        if (confirmarReasignacion) {
            return;
        }
        throw new ConflictException(
                "Este lead esta siendo gestionado por otro asesor de Postventa",
                lead.getId(),
                detalleConfirmacionAsignacion(
                        "CONFIRMACION_ASIGNACION_REQUERIDA",
                        idAsesorActual,
                        lead.getNombreAsesorAsignado(),
                        true,
                        false,
                        lead.getEstado() == EstadoSeguimiento.EN_GESTION,
                        lead.getId(),
                        currentUser.empleadoID()
                )
        );
    }

    public List<PlanResponse> listarPlanesOfertaVenta(Long idLead) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        if (lead.getEtapa() != Etapa.VENTA) {
            throw new NotFoundException(Lead.class, idLead);
        }
        Proveedor proveedor = resolverProveedorOperativoVenta(lead);
        if (proveedor == null || proveedor.getId() == null) {
            return List.of();
        }
        return planService.listarPlanes(proveedor.getId(), true);
    }

    public LeadAsignacionMasivaResponse asignarLeads(LeadAsignacionMasivaRequest request) {
        List<Long> idsLead = request.getIdsLead().stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();

        if (idsLead.isEmpty()) {
            throw new BadRequestException("Debe enviar al menos un idLead valido");
        }

        validarAsignacionMasivaUnSoloEquipo(idsLead);

        List<LeadAsignacionResultadoResponse> resultados = new ArrayList<>();
        for (Long idLead : idsLead) {
            try {
                ejecutarAsignacionIndependiente(
                        idLead,
                        request.getIdAsesorAsignado(),
                        request.getNombreAsesorAsignado(),
                        Boolean.TRUE.equals(request.getConfirmarReasignacion()),
                        Boolean.TRUE.equals(request.getEsDerivado())
                );
                resultados.add(LeadAsignacionResultadoResponse.builder()
                        .idLead(idLead)
                        .asignado(true)
                        .mensaje("Lead asignado correctamente")
                        .build());
            } catch (BusinessException e) {
                resultados.add(crearResultadoFallido(idLead, e.getMessage()));
            } catch (Exception e) {
                resultados.add(crearResultadoFallido(idLead, "Ocurrio un error inesperado"));
            }
        }

        int totalAsignados = (int) resultados.stream().filter(LeadAsignacionResultadoResponse::isAsignado).count();
        return LeadAsignacionMasivaResponse.builder()
                .totalSolicitados(request.getIdsLead().size())
                .totalProcesados(resultados.size())
                .totalAsignados(totalAsignados)
                .totalFallidos(resultados.size() - totalAsignados)
                .resultados(resultados)
                .build();
    }

    private void validarAsignacionMasivaUnSoloEquipo(List<Long> idsLead) {
        var equipos = leadRepository.findAllById(idsLead).stream()
                .map(Lead::getIdEquipo)
                .collect(Collectors.toSet());
        if (equipos.size() > 1) {
            throw new BadRequestException("Selecciona leads del mismo equipo para asignarlos juntos.");
        }
    }

    private void ejecutarAsignacionIndependiente(
            Long idLead,
            Long idAsesorAsignado,
            String nombreAsesorAsignado,
            boolean confirmarReasignacion,
            boolean esDerivado
    ) {
        TransactionTemplate transaction = new TransactionTemplate(transactionTemplate.getTransactionManager());
        transaction.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
        transaction.executeWithoutResult(
                status -> asignarLeadInterno(idLead, idAsesorAsignado, nombreAsesorAsignado, confirmarReasignacion, false, esDerivado, false)
        );
    }

    private LeadAsignacionResultadoResponse crearResultadoFallido(Long idLead, String mensaje) {
        return LeadAsignacionResultadoResponse.builder()
                .idLead(idLead)
                .asignado(false)
                .mensaje(mensaje)
                .build();
    }

    private void asignarLeadInterno(
            Long idLead,
            Long idAsesorAsignado,
            String nombreAsesorAsignado,
            boolean confirmarReasignacion,
            boolean confirmarGestionPrevia,
            boolean esDerivado,
            boolean permitirConfirmarLeadEnGestion
    ) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        Long idAsesorAnterior = lead.getIdAsesorAsignado();

        validarLeadDentroAlcanceGtr(lead);
        validarAsesorPerteneceEquipoLead(lead, idAsesorAsignado);
        validarAsignacionPermitida(
                lead,
                idAsesorAsignado,
                confirmarReasignacion,
                confirmarGestionPrevia,
                permitirConfirmarLeadEnGestion
        );
        if (esDerivado) {
            validarDerivacionPermitida(lead, idAsesorAsignado);
        }

        lead.setIdAsesorAsignado(idAsesorAsignado);
        lead.setNombreAsesorAsignado(nombreAsesorAsignado.trim());
        lead.setEsDerivado(esDerivado);
        // Una asignacion en PREVENTA inicia una nueva gestion y requiere una nueva tipificacion.
        // En otras etapas (por ejemplo, VENTA atendida por GTR), la asignacion no debe borrar
        // la ultima tipificacion de la etapa real del lead.
        if (lead.getEtapa() == Etapa.PREVENTA) {
            lead.setIdTipificacion(null);
            lead.setCodigoTipificacion(null);
            lead.setIdSubtipificacion(null);
            lead.setCodigoSubtipificacion(null);
        }
        lead.setEstado(EstadoSeguimiento.ASIGNADO);
        lead.setLastEntryAt(OperationalDateTime.now());

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoAsignacion(
                savedLead.getId(),
                idCampana,
                savedLead.getEtapa(),
                savedLead.getIdAsesorAsignado(),
                savedLead.getNombreAsesorAsignado()
        );
        // Metadata por etapa: cuenta la asignación en la etapa actual del lead.
        leadEtapaResumenService.registrarAsignacion(savedLead.getId(), savedLead.getEtapa(), OperationalDateTime.now());
        // Atención GTR: si el lead asignado vive en otra etapa, notificar también a la bandeja del GTR.
        notificarCambioLead("ASIGNACION", savedLead, null, idAsesorAnterior, savedLead.getEtapa() != Etapa.PREVENTA);
    }

    private void validarAsesorPerteneceEquipoLead(Lead lead, Long idAsesorAsignado) {
        if (lead.getIdEquipo() == null) {
            throw new BadRequestException("El Lead no tiene equipo asignado.");
        }
        boolean perteneceAlEquipo = idAsesorAsignado != null && idAsesorAsignado.equals(currentUser.empleadoID())
                ? currentUser.equipos() != null && currentUser.equipos().contains(lead.getIdEquipo())
                : authEquipoClient.asesorPerteneceEquipo(lead.getIdEquipo(), idAsesorAsignado);
        if (!perteneceAlEquipo) {
            throw new BadRequestException("El asesor seleccionado no pertenece al equipo del Lead.");
        }
        if (!authEquipoClient.asesorActivoEnEquipo(lead.getIdEquipo(), idAsesorAsignado)) {
            throw new BadRequestException("El asesor seleccionado esta trabajando en otro equipo.");
        }
    }

    private void validarDerivacionPermitida(Lead lead, Long idAsesorAsignado) {
        if (leadRepository.existsByIdAsesorAsignadoAndEsDerivadoTrueAndIdNot(idAsesorAsignado, lead.getId())) {
            throw new ConflictException(
                    "El asesor ya tiene un lead derivado pendiente de gestion",
                    lead.getId(),
                    detalleConflictoAsignacion("ASESOR_YA_TIENE_LEAD_DERIVADO", idAsesorAsignado, null)
            );
        }
    }

    private void validarAsignacionPermitida(
            Lead lead,
            Long idAsesorAsignado,
            boolean confirmarReasignacion,
            boolean confirmarGestionPrevia,
            boolean permitirConfirmarLeadEnGestion
    ) {
        Long idAsesorActual = lead.getIdAsesorAsignado();
        if (idAsesorActual != null && idAsesorActual.equals(idAsesorAsignado)) {
            throw new ConflictException(
                    "El Lead ya esta asignado a este asesor",
                    lead.getId(),
                    detalleConflictoAsignacion(
                            "LEAD_YA_ASIGNADO_MISMO_ASESOR",
                            idAsesorActual,
                            lead.getNombreAsesorAsignado()
                    )
            );
        }

        boolean leadEnGestion = idAsesorActual != null && lead.getEstado() == EstadoSeguimiento.EN_GESTION;
        if (leadEnGestion && !permitirConfirmarLeadEnGestion) {
            throw new ConflictException(
                    "El Lead ya esta en gestion y no puede reasignarse en asignacion masiva",
                    lead.getId(),
                    detalleConflictoAsignacion("LEAD_EN_GESTION", idAsesorActual, lead.getNombreAsesorAsignado())
            );
        }

        boolean requiereConfirmarReasignacion = idAsesorActual != null && !confirmarReasignacion;
        boolean asesorYaGestiono = asesorGestionoLead(lead.getId(), idAsesorAsignado);
        boolean requiereConfirmarGestionPrevia = asesorYaGestiono && !confirmarGestionPrevia;

        if (requiereConfirmarReasignacion || requiereConfirmarGestionPrevia) {
            String tipo = tipoConfirmacionAsignacion(leadEnGestion, requiereConfirmarReasignacion, requiereConfirmarGestionPrevia);
            throw new ConflictException(
                    mensajeConfirmacionAsignacion(leadEnGestion, requiereConfirmarReasignacion, requiereConfirmarGestionPrevia),
                    lead.getId(),
                    detalleConfirmacionAsignacion(
                            tipo,
                            idAsesorActual,
                            lead.getNombreAsesorAsignado(),
                            requiereConfirmarReasignacion,
                            requiereConfirmarGestionPrevia,
                            leadEnGestion,
                            lead.getId(),
                            idAsesorAsignado
                    )
            );
        }
    }

    private Map<String, Object> detalleConflictoAsignacion(String tipo, Long idAsesor, String nombreAsesor) {
        Map<String, Object> details = new HashMap<>();
        details.put("tipo", tipo);
        details.put("idAsesorActual", idAsesor);
        details.put("nombreAsesorActual", nombreAsesor);
        return details;
    }

    private Map<String, Object> detalleConfirmacionAsignacion(
            String tipo,
            Long idAsesor,
            String nombreAsesor,
            boolean requiereConfirmarReasignacion,
            boolean requiereConfirmarGestionPrevia,
            boolean requiereConfirmarLeadEnGestion,
            Long idLead,
            Long idAsesorAsignado
    ) {
        Map<String, Object> details = detalleConflictoAsignacion(tipo, idAsesor, nombreAsesor);
        details.put("requiereConfirmarReasignacion", requiereConfirmarReasignacion);
        details.put("requiereConfirmarGestionPrevia", requiereConfirmarGestionPrevia);
        details.put("requiereConfirmarLeadEnGestion", requiereConfirmarLeadEnGestion);
        if (requiereConfirmarGestionPrevia && idLead != null && idAsesorAsignado != null) {
            eventoRepository
                    .findTopByIdLeadAndIdActorAndAccionInOrderByCreatedAtDesc(idLead, idAsesorAsignado, ACCIONES_GESTION_LEAD)
                    .map(Evento::getCreatedAt)
                    .ifPresent(ultimaGestionAt -> details.put("ultimaGestionAt", ultimaGestionAt));
        }
        return details;
    }

    private String tipoConfirmacionAsignacion(
            boolean leadEnGestion,
            boolean requiereConfirmarReasignacion,
            boolean requiereConfirmarGestionPrevia
    ) {
        if (requiereConfirmarReasignacion && requiereConfirmarGestionPrevia) {
            return "CONFIRMACION_ASIGNACION_REQUERIDA";
        }
        if (leadEnGestion) {
            return "LEAD_EN_GESTION";
        }
        if (requiereConfirmarGestionPrevia) {
            return "ASESOR_YA_GESTIONO_LEAD";
        }
        return "LEAD_YA_ASIGNADO";
    }

    private String mensajeConfirmacionAsignacion(
            boolean leadEnGestion,
            boolean requiereConfirmarReasignacion,
            boolean requiereConfirmarGestionPrevia
    ) {
        if (leadEnGestion && requiereConfirmarGestionPrevia) {
            return "El Lead esta en gestion y el asesor seleccionado ya lo gestiono anteriormente. Confirma para continuar";
        }
        if (leadEnGestion) {
            return "El Lead esta en gestion. Confirma la reasignacion para continuar";
        }
        if (requiereConfirmarReasignacion && requiereConfirmarGestionPrevia) {
            return "El Lead ya esta asignado y el asesor seleccionado ya lo gestiono anteriormente. Confirma para continuar";
        }
        if (requiereConfirmarGestionPrevia) {
            return "El asesor seleccionado ya gestiono el Lead anteriormente. Confirma para continuar";
        }
        return "El Lead ya esta asignado. Confirma la reasignacion para continuar";
    }

    private boolean asesorGestionoLead(Long idLead, Long idAsesorAsignado) {
        return eventoRepository.existsByIdLeadAndIdActorAndAccionIn(
                idLead,
                idAsesorAsignado,
                ACCIONES_GESTION_LEAD
        );
    }

    private void validarLeadDisponibleParaToma(Lead lead) {
        if (lead.getIdAsesorAsignado() != null || lead.getNombreAsesorAsignado() != null) {
            throw new ConflictException("El Lead ya fue tomado por otro asesor");
        }
        if (lead.getIdTipificacion() != null || lead.getCodigoTipificacion() != null
                || lead.getIdSubtipificacion() != null || lead.getCodigoSubtipificacion() != null) {
            throw new ConflictException("El Lead ya no se encuentra disponible para ser tomado");
        }
    }

    private void validarTomaVentaPermitida(Lead lead, boolean confirmarReasignacion) {
        Long idAsesorActual = lead.getIdAsesorAsignado();
        if (idAsesorActual == null) {
            return;
        }
        if (idAsesorActual.equals(currentUser.empleadoID())) {
            return;
        }
        if (confirmarReasignacion) {
            return;
        }
        throw new ConflictException(
                "Este lead esta siendo gestionado por otro Backoffice",
                lead.getId(),
                detalleConfirmacionAsignacion(
                        "CONFIRMACION_ASIGNACION_REQUERIDA",
                        idAsesorActual,
                        lead.getNombreAsesorAsignado(),
                        true,
                        false,
                        lead.getEstado() == EstadoSeguimiento.EN_GESTION,
                        lead.getId(),
                        currentUser.empleadoID()
                )
        );
    }

    @Transactional
    public void registrarContacto(Long idLead) {
        Lead lead = obtenerLeadPreventaDelAsesor(idLead);
        registrarContactoInterno(lead);
    }

    @Transactional
    public void registrarContactoVenta(Long idLead) {
        Lead lead = obtenerLeadAsignadoEnEtapa(idLead, Etapa.VENTA);
        registrarContactoInterno(lead);
    }

    @Transactional
    public void registrarContactoPostventa(Long idLead) {
        Lead lead = obtenerLeadAsignadoEnEtapa(idLead, Etapa.POSTVENTA);
        registrarContactoInterno(lead);
    }

    @Transactional
    public void asignarPromocionPostventa(Long idLead, Long idPromocion, Etapa etapaPromo) {
        Lead lead = obtenerLeadAsignadoEnEtapa(idLead, Etapa.POSTVENTA);
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        Etapa etapaObjetivo = etapaPromo != null ? etapaPromo : Etapa.POSTVENTA;

        if (idPromocion == null) {
            lead.getPromocionesInternas().removeIf(p -> p.getEtapa() == etapaObjetivo);
        } else {
            PromocionComercial promo = promocionComercialRepository.findByIdAndActivoTrue(idPromocion)
                    .orElseThrow(() -> new NotFoundException(PromocionComercial.class, idPromocion));
            if (promo.getEtapa() != etapaObjetivo) {
                throw new BadRequestException("La promocion seleccionada no es de etapa " + etapaObjetivo);
            }
            if (promo.getProveedor() != null && lead.getProveedor() != null
                    && !promo.getProveedor().getId().equals(lead.getProveedor().getId())) {
                throw new BadRequestException("La promocion no pertenece al proveedor del lead");
            }
            validarPromocionAplicaAZonaLead(promo, lead);
            lead.getPromocionesInternas().removeIf(p -> p.getEtapa() == etapaObjetivo);
            lead.getPromocionesInternas().add(promo);
        }

        moverAEnGestionSiAplica(lead);
        Lead savedLead = leadRepository.save(lead);
        notificarCambioLead("OFERTA_COMERCIAL_ACTUALIZADA", savedLead, null, idAsesorAnterior);
    }

    private void registrarContactoInterno(Lead lead) {
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        validarEstadoParaContacto(lead);
        moverAEnGestionSiAplica(lead);

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoContacto(savedLead.getId(), idCampana, savedLead.getEtapa());
        notificarCambioLead("CONTACTO", savedLead, null, idAsesorAnterior);
    }

    // Resuelve (o crea) el Contacto identidad por prefijo+lead. No se ve afectado por el filtro
    // por equipo (el filtro aplica solo a Lead): el contacto es identidad compartida.
    private Contacto resolverContacto(String prefijo, String numeroLead) {
        return contactoRepository.findByPrefijoAndLead(prefijo, numeroLead)
                .orElseGet(() -> contactoRepository.save(
                        Contacto.builder().prefijo(prefijo).lead(numeroLead).build()));
    }

    private LeadIdentidad resolverIdentidadContacto(String prefijo, String numeroLead, String usermeta) {
        Optional<Contacto> contactoPorTelefono = tieneTelefono(prefijo, numeroLead)
                ? contactoRepository.findByPrefijoAndLead(prefijo, numeroLead)
                : Optional.empty();
        Optional<Contacto> contactoPorUsermeta = usermeta == null
                ? Optional.empty()
                : contactoRepository.findByUsermetaIgnoreCase(usermeta);

        if (contactoPorTelefono.isPresent()
                && contactoPorUsermeta.isPresent()
                && !contactoPorTelefono.get().getId().equals(contactoPorUsermeta.get().getId())) {
            throw new ConflictException("El telefono y el usermeta pertenecen a contactos distintos. Revisa el lead antes de registrarlo.");
        }

        Contacto contacto = contactoPorTelefono
                .or(() -> contactoPorUsermeta)
                .orElseGet(() -> contactoRepository.save(
                        Contacto.builder().prefijo(prefijo).lead(numeroLead).usermeta(usermeta).build()));

        validarCompatibilidadIdentidad(contacto, prefijo, numeroLead, usermeta);
        boolean actualizado = completarIdentidadContacto(contacto, prefijo, numeroLead, usermeta);
        if (actualizado && contacto.getId() != null) {
            contacto = contactoRepository.save(contacto);
        }
        return new LeadIdentidad(contacto.getPrefijo(), contacto.getLead(), contacto.getUsermeta(), contacto);
    }

    private void validarCompatibilidadIdentidad(Contacto contacto, String prefijo, String numeroLead, String usermeta) {
        if (tieneTelefono(prefijo, numeroLead)
                && tieneTelefono(contacto.getPrefijo(), contacto.getLead())
                && (!contacto.getPrefijo().equals(prefijo) || !contacto.getLead().equals(numeroLead))) {
            throw new ConflictException("El contacto ya tiene otro telefono registrado. Revisa el lead antes de registrarlo.");
        }
        if (usermeta != null
                && contacto.getUsermeta() != null
                && !contacto.getUsermeta().equalsIgnoreCase(usermeta)) {
            throw new ConflictException("El contacto ya tiene otro usermeta registrado. Revisa el lead antes de registrarlo.");
        }
    }

    private void validarIdentidadParaCompletar(Lead lead, Contacto contacto, String prefijo, String numeroLead, String usermeta) {
        Optional<Contacto> contactoPorTelefono = tieneTelefono(prefijo, numeroLead)
                ? contactoRepository.findByPrefijoAndLead(prefijo, numeroLead)
                : Optional.empty();
        if (contactoPorTelefono.isPresent() && !contactoPorTelefono.get().getId().equals(contacto.getId())) {
            throw new ConflictException("El telefono pertenece a otro contacto. Revisa el lead antes de completar la identidad.");
        }

        if (tieneTelefono(prefijo, numeroLead)) {
            leadRepository.findByPrefijoAndLead(prefijo, numeroLead)
                    .filter(leadPorTelefono -> !leadPorTelefono.getId().equals(lead.getId()))
                    .filter(leadPorTelefono -> leadPorTelefono.getContacto() == null
                            || leadPorTelefono.getContacto().getId() == null
                            || !leadPorTelefono.getContacto().getId().equals(contacto.getId()))
                    .ifPresent(leadPorTelefono -> {
                        throw new ConflictException("El telefono ya figura en otro lead. Revisa el lead antes de completar la identidad.");
                    });
        }

        Optional<Contacto> contactoPorUsermeta = usermeta == null
                ? Optional.empty()
                : contactoRepository.findByUsermetaIgnoreCase(usermeta);
        if (contactoPorUsermeta.isPresent() && !contactoPorUsermeta.get().getId().equals(contacto.getId())) {
            throw new ConflictException("El usermeta pertenece a otro contacto. Revisa el lead antes de completar la identidad.");
        }

        validarCompatibilidadIdentidad(contacto, prefijo, numeroLead, usermeta);
    }

    private boolean completarIdentidadContacto(Contacto contacto, String prefijo, String numeroLead, String usermeta) {
        boolean actualizado = false;
        if (tieneTelefono(prefijo, numeroLead) && !tieneTelefono(contacto.getPrefijo(), contacto.getLead())) {
            contacto.setPrefijo(prefijo);
            contacto.setLead(numeroLead);
            actualizado = true;
        }
        if (usermeta != null && (contacto.getUsermeta() == null || contacto.getUsermeta().isBlank())) {
            contacto.setUsermeta(usermeta);
            actualizado = true;
        }
        return actualizado;
    }

    private void sincronizarIdentidadLead(Lead lead, LeadIdentidad identidad) {
        lead.setPrefijo(identidad.prefijo());
        lead.setLead(identidad.lead());
        lead.setUsermeta(identidad.usermeta());
        lead.setContacto(identidad.contacto());
        completarNumeroParaLlamarSiFalta(lead);
    }

    private Long normalizarIdEquipoAdmin(Long idEquipo) {
        if (idEquipo == null || idEquipo <= 0) {
            throw new BadRequestException("Selecciona un equipo valido para registrar el lead");
        }
        return idEquipo;
    }

    /** Valida el contexto elegido por un usuario operativo antes de registrar un lead. */
    private Long normalizarIdEquipoContextual(Long idEquipo) {
        if (idEquipo == null) {
            return null;
        }
        if (idEquipo <= 0) {
            throw new BadRequestException("Selecciona un equipo valido para registrar el lead");
        }
        if (!currentUser.tieneVisibilidadGlobalEquipos()) {
            List<Long> equiposUsuario = currentUser.equipos();
            if (equiposUsuario == null || !equiposUsuario.contains(idEquipo)) {
                throw new UnauthorizedException("No tienes acceso al equipo seleccionado.");
            }
        }
        return idEquipo;
    }

    private void validarCampanaCompatibleConEquipoContextual(Long idEquipoContextual, Campana campana) {
        // La validación completa está en resolverIdEquipoIntake: campaña → equipo es exclusiva y
        // el equipo contextual, si existe, debe coincidir exactamente con ella.
        resolverIdEquipoIntake(campana, idEquipoContextual);
    }

    private Long resolverIdEquipoIntake(Campana campana, Long idEquipoContextual) {
        if (campana != null) {
            Long idEquipoCampana = equipoCampanaService.resolverEquipoPorCampana(campana.getId());
            if (idEquipoCampana == null) {
                throw new ConflictException("La campaña seleccionada no está asignada a un equipo operativo.");
            }
            if (idEquipoContextual != null && !idEquipoContextual.equals(idEquipoCampana)) {
                throw new ConflictException("La campaña seleccionada pertenece a otro equipo.");
            }
            if (!currentUser.tieneVisibilidadGlobalEquipos()) {
                List<Long> equiposUsuario = currentUser.equipos();
                if (equiposUsuario == null || !equiposUsuario.contains(idEquipoCampana)) {
                    throw new UnauthorizedException("No tienes acceso al equipo de la campaña seleccionada.");
                }
            }
            return idEquipoCampana;
        }

        if (idEquipoContextual != null) {
            return idEquipoContextual;
        }
        List<Long> equiposUsuario = currentUser.equipos();
        if (!currentUser.tieneVisibilidadGlobalEquipos()
                && equiposUsuario != null
                && equiposUsuario.size() > 1) {
            throw new BadRequestException(
                    "Selecciona una campaña para registrar un lead cuando perteneces a más de un equipo.");
        }
        return derivarIdEquipo(null);
    }

    private void validarEquipoContextualLead(Lead lead, Long idEquipoContextual) {
        if (idEquipoContextual == null || lead == null) {
            return;
        }
        Long idEquipoActual = lead.getIdEquipo();
        if (idEquipoActual != null && !idEquipoActual.equals(idEquipoContextual)) {
            throw new ConflictException("El lead pertenece a otro equipo. Revisa el lead antes de registrarlo.");
        }
    }

    // Deriva el equipo del lead: si el usuario pertenece a un unico equipo, ese; si no, del
    // proveedor de la campana (mapping equipo_proveedor). Puede ser null (contexto sin equipo).
    private Long derivarIdEquipo(Campana campana) {
        List<Long> equipos = currentUser.equipos();
        if (equipos != null && equipos.size() == 1) {
            return equipos.get(0);
        }
        if (campana != null && campana.getProveedor() != null) {
            return equipoProveedorRepository.findFirstByProveedorId(campana.getProveedor().getId())
                    .map(EquipoProveedor::getIdEquipo)
                    .orElse(null);
        }
        return null;
    }

    private void registrarLeadNuevo(
            LeadIdentidad identidad,
            LeadIntakeRequest request,
            Origen origen,
            Campana campana,
            Instant registroAt,
            Long idEquipoContextual
    ) {
        Lead lead = leadMapper.toNuevoLead(
                identidad.prefijo(), identidad.lead(), identidad.usermeta(), origen, campana, OperationalDateTime.now());
        lead.setContacto(identidad.contacto());
        lead.setIdEquipo(resolverIdEquipoIntake(campana, idEquipoContextual));
        lead.setProveedorOrigen(resolverProveedorOrigen(campana, lead.getIdEquipo()));
        completarNumeroParaLlamarSiFalta(lead);

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa(), registroAt);
        // Metadata por etapa: el lead nuevo ENTRA a PREVENTA.
        leadEtapaResumenService.registrarEntradaEtapa(
                savedLead.getId(), savedLead.getEtapa(), registroAt != null ? registroAt : OperationalDateTime.now());
        notificarCambioLead("REGISTRO", savedLead, null, null);
    }

    private Lead registrarLeadMasivoNuevo(
            String prefijo,
            String numeroLead,
            Origen origen,
            String documentoSnapshot,
            String direccionSnapshot,
            Long idCampanaBaseMasivo,
            List<String> advertencias,
            boolean notificarRealtime
    ) {
        Campana campana = obtenerCampanaBaseMasivo(idCampanaBaseMasivo, advertencias);
        Lead lead = leadMapper.toNuevoLead(prefijo, numeroLead, null, origen, campana, OperationalDateTime.now());
        aplicarSnapshotsMasivo(lead, documentoSnapshot, direccionSnapshot, advertencias);
        lead.setContacto(resolverContacto(prefijo, numeroLead));
        lead.setIdEquipo(derivarIdEquipo(campana));
        lead.setProveedorOrigen(resolverProveedorOrigen(campana, lead.getIdEquipo()));
        completarNumeroParaLlamarSiFalta(lead);

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa());
        // Metadata por etapa: el lead nuevo (masivo) ENTRA a PREVENTA.
        leadEtapaResumenService.registrarEntradaEtapa(savedLead.getId(), savedLead.getEtapa(), OperationalDateTime.now());
        if (notificarRealtime) {
            notificarCambioLead("REGISTRO", savedLead, null, null);
        }
        return savedLead;
    }

    private Lead registrarLeadAlbNuevo(
            String prefijo,
            String numeroLead,
            Origen origen,
            String documentoSnapshot,
            String direccionSnapshot,
            Long idCampanaBaseMasivo,
            List<String> advertencias,
            AlbIntakeContext contexto
    ) {
        Campana campana = obtenerCampanaBaseAlb(idCampanaBaseMasivo, contexto, advertencias);
        Lead lead = leadMapper.toNuevoLead(prefijo, numeroLead, null, origen, campana, OperationalDateTime.now());
        aplicarSnapshotsMasivo(lead, documentoSnapshot, direccionSnapshot, advertencias);
        lead.setContacto(resolverContacto(prefijo, numeroLead));
        lead.setIdEquipo(contexto.idEquipo());
        lead.setProveedorOrigen(contexto.proveedor());
        completarNumeroParaLlamarSiFalta(lead);

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa());
        leadEtapaResumenService.registrarEntradaEtapa(savedLead.getId(), savedLead.getEtapa(), OperationalDateTime.now());
        return savedLead;
    }

    private Lead registrarIngresoLeadAlbExistente(
            Lead lead,
            String prefijo,
            String numeroLead,
            Origen origen,
            String documentoSnapshot,
            String direccionSnapshot,
            Long idCampanaBaseMasivo,
            List<String> advertencias,
            AlbIntakeContext contexto,
            boolean cambioEquipo
    ) {
        Campana campana = lead.getCampana();
        if (campana == null) {
            campana = obtenerCampanaBaseAlb(idCampanaBaseMasivo, contexto, advertencias);
        }

        lead.setPrefijo(prefijo);
        lead.setLead(numeroLead);
        completarNumeroParaLlamarSiFalta(lead);
        lead.setCampana(campana);
        lead.setOrigen(origen);
        lead.setLastEntryAt(OperationalDateTime.now());
        aplicarSnapshotsMasivo(lead, documentoSnapshot, direccionSnapshot, advertencias);
        if (lead.getContacto() == null) {
            lead.setContacto(resolverContacto(prefijo, numeroLead));
        }
        lead.setIdEquipo(contexto.idEquipo());
        lead.setProveedorOrigen(contexto.proveedor());

        if (cambioEquipo) {
            reencolarLeadAlb(lead);
        } else if (lead.getEtapa() == Etapa.PREVENTA && !tieneGestionHoy(lead.getId())) {
            lead.setIdAsesorAsignado(null);
            lead.setNombreAsesorAsignado(null);
            lead.setIdTipificacion(null);
            lead.setCodigoTipificacion(null);
            lead.setIdSubtipificacion(null);
            lead.setCodigoSubtipificacion(null);
            lead.setEstado(EstadoSeguimiento.NUEVO);
        }

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa());
        return savedLead;
    }

    private void reencolarLeadAlb(Lead lead) {
        lead.setIdAsesorAsignado(null);
        lead.setNombreAsesorAsignado(null);
        lead.setIdTipificacion(null);
        lead.setCodigoTipificacion(null);
        lead.setIdSubtipificacion(null);
        lead.setCodigoSubtipificacion(null);
        lead.setEsDerivado(false);
        lead.setEstado(EstadoSeguimiento.NUEVO);
    }

    private Campana obtenerCampanaBaseAlb(
            Long idCampanaBaseMasivo,
            AlbIntakeContext contexto,
            List<String> advertencias
    ) {
        Campana campana = obtenerCampanaBaseMasivo(idCampanaBaseMasivo, advertencias);
        if (campana == null) {
            return null;
        }
        if (campana.getProveedor() == null
                || !Objects.equals(campana.getProveedor().getId(), contexto.proveedor().getId())) {
            throw new ConflictException("La campaña base no pertenece al proveedor del equipo destino");
        }
        Long idEquipoCampana = equipoCampanaService.resolverEquipoPorCampana(campana.getId());
        if (idEquipoCampana == null || !Objects.equals(idEquipoCampana, contexto.idEquipo())) {
            throw new ConflictException("La campaña base no pertenece al equipo destino");
        }
        return campana;
    }

    private void registrarIngresoLeadExistente(
            Lead lead,
            LeadIdentidad identidad,
            LeadIntakeRequest request,
            Origen origen,
            Campana campana,
            Instant registroAt,
            Long idEquipoContextual
    ) {
        Etapa etapaAnterior = lead.getEtapa();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        validarEquipoContextualLead(lead, idEquipoContextual);
        sincronizarIdentidadLead(lead, identidad);
        if (campana != null) {
            lead.setCampana(campana);
        }
        lead.setOrigen(origen);
        lead.setLastEntryAt(OperationalDateTime.now());
        if (lead.getIdEquipo() == null) {
            lead.setIdEquipo(resolverIdEquipoIntake(campana, idEquipoContextual));
        }
        if (lead.getProveedorOrigen() == null) {
            lead.setProveedorOrigen(resolverProveedorOrigen(campana, lead.getIdEquipo()));
        }

        // Solo se reinicia a NUEVO si el lead no tuvo gestion hoy. Si ya hubo asignacion, contacto
        // o tipificacion en el dia, el re-registro conserva su estado, tipificacion y asesor.
        if (lead.getEtapa() == Etapa.PREVENTA && !tieneGestionHoy(lead.getId())) {
            lead.setIdAsesorAsignado(null);
            lead.setNombreAsesorAsignado(null);
            lead.setIdTipificacion(null);
            lead.setCodigoTipificacion(null);
            lead.setIdSubtipificacion(null);
            lead.setCodigoSubtipificacion(null);
            lead.setEstado(EstadoSeguimiento.NUEVO);
        }

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa(), registroAt);
        notificarCambioLead("REGISTRO", savedLead, etapaAnterior, idAsesorAnterior);
    }

    // El contacto vuelve a comunicarse y su único lead ya no está en PREVENTA. Lo marcamos para
    // atención GTR: visible en la bandeja diaria solo para asignarlo a un asesor que atienda la
    // comunicación. NO se toca su etapa/estado/tipificación/datos ni su asignación: sigue
    // gestionándose en su etapa actual. Solo se refresca lastEntryAt para que entre en el día.
    private void registrarAtencionGtrLeadOtraEtapa(
            Lead lead,
            LeadIdentidad identidad,
            LeadIntakeRequest request,
            Origen origen,
            Campana campana,
            Instant registroAt,
            Long idEquipoContextual
    ) {
        Etapa etapaAnterior = lead.getEtapa();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        validarEquipoContextualLead(lead, idEquipoContextual);
        sincronizarIdentidadLead(lead, identidad);
        if (lead.getIdEquipo() == null) {
            lead.setIdEquipo(resolverIdEquipoIntake(campana, idEquipoContextual));
        }
        if (lead.getProveedorOrigen() == null) {
            lead.setProveedorOrigen(resolverProveedorOrigen(campana, lead.getIdEquipo()));
        }
        lead.setRequiereAtencionGtr(true);
        lead.setLastEntryAt(OperationalDateTime.now());

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa(), registroAt);
        notificarCambioLead("REGISTRO", savedLead, etapaAnterior, idAsesorAnterior, true);
    }

    private void registrarLeadNuevoSinEquipo(
            LeadIdentidad identidad,
            LeadIntakeRequest request,
            Origen origen,
            Campana campana,
            Proveedor proveedorObjetivo,
            Instant registroAt
    ) {
        Lead lead = leadMapper.toNuevoLead(
                identidad.prefijo(), identidad.lead(), identidad.usermeta(), origen, campana, OperationalDateTime.now());
        lead.setContacto(identidad.contacto());
        lead.setIdEquipo(null);
        lead.setProveedorOrigen(proveedorObjetivo);
        completarNumeroParaLlamarSiFalta(lead);

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa(), registroAt);
        leadEtapaResumenService.registrarEntradaEtapa(
                savedLead.getId(), savedLead.getEtapa(), registroAt != null ? registroAt : OperationalDateTime.now());
        notificarCambioLead("REGISTRO", savedLead, null, null);
    }

    private void registrarIngresoLeadExistenteSinEquipo(
            Lead lead,
            LeadIdentidad identidad,
            LeadIntakeRequest request,
            Origen origen,
            Campana campana,
            Instant registroAt
    ) {
        Etapa etapaAnterior = lead.getEtapa();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        sincronizarIdentidadLead(lead, identidad);
        if (campana != null) {
            lead.setCampana(campana);
        }
        lead.setOrigen(origen);
        lead.setLastEntryAt(OperationalDateTime.now());

        if (lead.getIdEquipo() != null) {
            liberarLeadParaAsignacionSupervisor(lead);
        } else if (lead.getEtapa() == Etapa.PREVENTA && !tieneGestionHoy(lead.getId())) {
            lead.setIdAsesorAsignado(null);
            lead.setNombreAsesorAsignado(null);
            lead.setIdTipificacion(null);
            lead.setCodigoTipificacion(null);
            lead.setIdSubtipificacion(null);
            lead.setCodigoSubtipificacion(null);
            lead.setEstado(EstadoSeguimiento.NUEVO);
        }

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa(), registroAt);
        notificarCambioLead("REGISTRO", savedLead, etapaAnterior, idAsesorAnterior);
    }

    private void liberarLeadParaAsignacionSupervisor(Lead lead) {
        lead.setIdEquipo(null);
        lead.setIdAsesorAsignado(null);
        lead.setNombreAsesorAsignado(null);
        lead.setIdTipificacion(null);
        lead.setCodigoTipificacion(null);
        lead.setIdSubtipificacion(null);
        lead.setCodigoSubtipificacion(null);
        lead.setEstado(EstadoSeguimiento.NUEVO);
        lead.setEsDerivado(false);
        lead.setRequiereAtencionGtr(false);
    }

    private void registrarAtencionGtrLeadOtraEtapaSinEquipo(
            Lead lead,
            LeadIdentidad identidad,
            LeadIntakeRequest request,
            Origen origen,
            Campana campana,
            Instant registroAt
    ) {
        Etapa etapaAnterior = lead.getEtapa();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        sincronizarIdentidadLead(lead, identidad);
        if (lead.getProveedorOrigen() == null) {
            lead.setProveedorOrigen(resolverProveedorOrigen(campana, lead.getIdEquipo()));
        }
        lead.setRequiereAtencionGtr(true);
        lead.setLastEntryAt(OperationalDateTime.now());

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa(), registroAt);
        notificarCambioLead("REGISTRO", savedLead, etapaAnterior, idAsesorAnterior, true);
    }

    private boolean tieneGestionHoy(Long idLead) {
        if (idLead == null) {
            return false;
        }
        OperationalDateTime.InstantRange hoy = OperationalDateTime.dayRange(null);
        return eventoRepository.existsByIdLeadAndAccionInAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                idLead,
                List.of(Accion.ASIGNACION, Accion.CONTACTO, Accion.TIPIFICACION),
                hoy.inicio(),
                hoy.fin());
    }

    private Lead registrarIngresoLeadMasivoExistente(
            Lead lead,
            String prefijo,
            String numeroLead,
            Origen origen,
            String documentoSnapshot,
            String direccionSnapshot,
            Long idCampanaBaseMasivo,
            List<String> advertencias,
            boolean notificarRealtime
    ) {
        Etapa etapaAnterior = lead.getEtapa();
        Long idAsesorAnterior = lead.getIdAsesorAsignado();
        Campana campana = lead.getCampana();
        if (campana == null) {
            campana = obtenerCampanaBaseMasivo(idCampanaBaseMasivo, advertencias);
        }

        lead.setPrefijo(prefijo);
        lead.setLead(numeroLead);
        completarNumeroParaLlamarSiFalta(lead);
        lead.setCampana(campana);
        lead.setOrigen(origen);
        lead.setLastEntryAt(OperationalDateTime.now());
        aplicarSnapshotsMasivo(lead, documentoSnapshot, direccionSnapshot, advertencias);
        if (lead.getContacto() == null) {
            lead.setContacto(resolverContacto(prefijo, numeroLead));
        }
        if (lead.getIdEquipo() == null) {
            lead.setIdEquipo(derivarIdEquipo(campana));
        }
        if (lead.getProveedorOrigen() == null) {
            lead.setProveedorOrigen(resolverProveedorOrigen(campana, lead.getIdEquipo()));
        }

        // Solo se reinicia a NUEVO si el lead no tuvo gestion hoy. Si ya hubo asignacion, contacto
        // o tipificacion en el dia, el re-registro conserva su estado, tipificacion y asesor.
        if (lead.getEtapa() == Etapa.PREVENTA && !tieneGestionHoy(lead.getId())) {
            lead.setIdAsesorAsignado(null);
            lead.setNombreAsesorAsignado(null);
            lead.setIdTipificacion(null);
            lead.setCodigoTipificacion(null);
            lead.setIdSubtipificacion(null);
            lead.setCodigoSubtipificacion(null);
            lead.setEstado(EstadoSeguimiento.NUEVO);
        }

        Lead savedLead = leadRepository.save(lead);
        Long idCampana = savedLead.getCampana() == null ? null : savedLead.getCampana().getId();
        registrarEventoRegistro(savedLead.getId(), idCampana, origen, savedLead.getEtapa());
        if (notificarRealtime) {
            notificarCambioLead("REGISTRO", savedLead, etapaAnterior, idAsesorAnterior);
        }
        return savedLead;
    }

    private Campana obtenerCampanaBaseMasivo(Long idCampanaBaseMasivo, List<String> advertencias) {
        // Campana de respaldo opcional: si no esta configurada (o ya no existe/activa),
        // el lead masivo queda sin campana, en la bandeja del equipo.
        if (idCampanaBaseMasivo == null) {
            return null;
        }
        Campana campana = campanaRepository.findByIdAndActivoTrue(idCampanaBaseMasivo).orElse(null);
        advertencias.add(campana == null
                ? "Campana BASE no disponible; el lead queda sin campana"
                : "Campana BASE aplicada");
        return campana;
    }

    private void aplicarSnapshotsMasivo(
            Lead lead,
            String documentoSnapshot,
            String direccionSnapshot,
            List<String> advertencias
    ) {
        String documento = leadMapper.trimToNull(documentoSnapshot);
        String direccion = leadMapper.trimToNull(direccionSnapshot);

        if (documento != null) {
            if (lead.getDatosPreventa() == null) {
                lead.setNumeroDocumentoTitularServicioSnapshot(documento);
            } else {
                advertencias.add("Documento ignorado porque el Lead ya tiene datos de preventa");
            }
        }
        if (direccion != null) {
            if (lead.getDireccion() == null) {
                lead.setDireccionSnapshot(direccion);
            } else {
                advertencias.add("Direccion ignorada porque el Lead ya tiene direccion");
            }
        }
    }

    private void registrarEventoRegistro(Long idLead, Long idCampana, Origen origen, Etapa etapa) {
        registrarEventoRegistro(idLead, idCampana, origen, etapa, null);
    }

    // origen = el resuelto en ESTE ingreso, no el que ya tenia el lead (plan 63): en la atencion GTR
    // de un lead de otra etapa el lead conserva su origen, pero el ingreso tiene el suyo.
    private void registrarEventoRegistro(
            Long idLead, Long idCampana, Origen origen, Etapa etapa, Instant registroAt) {
        RegistrarEventoRequest request = RegistrarEventoRequest.builder()
                .idLead(idLead)
                .idCampana(idCampana)
                .idOrigen(Objects.requireNonNull(origen, "origen del ingreso").getId())
                .accion(Accion.REGISTRO)
                .etapa(etapa)
                .build();
        if (registroAt == null) {
            eventoService.registrarEvento(request);
            return;
        }
        eventoService.registrarEvento(request, registroAt);
    }

    // Multi-titular: el alta de una oportunidad adicional NO es un registro de lead nuevo.
    // Se emite como NUEVA_OPORTUNIDAD para no inflar los conteos/alertas de REGISTRO.
    private void registrarEventoNuevaOportunidad(Long idLead, Long idCampana, Origen origen, Etapa etapa) {
        eventoService.registrarEvento(
                RegistrarEventoRequest.builder()
                        .idLead(idLead)
                        .idCampana(idCampana)
                        .idOrigen(Objects.requireNonNull(origen, "origen de la oportunidad").getId())
                        .accion(Accion.NUEVA_OPORTUNIDAD)
                        .etapa(etapa)
                        .build()
        );
    }

    private void registrarEventoAsignacion(
            Long idLead,
            Long idCampana,
            Etapa etapa,
            Long idAsesorAsignado,
            String nombreAsesorAsignado
    ) {
        eventoService.registrarEvento(
                RegistrarEventoRequest.builder()
                        .idLead(idLead)
                        .idCampana(idCampana)
                        .accion(Accion.ASIGNACION)
                        .etapa(etapa)
                        .idAsesorAsignado(idAsesorAsignado)
                        .nombreAsesorAsignado(nombreAsesorAsignado)
                        .build()
        );
    }

    private void registrarEventoContacto(Long idLead, Long idCampana, Etapa etapa) {
        eventoService.registrarEvento(
                RegistrarEventoRequest.builder()
                        .idLead(idLead)
                        .idCampana(idCampana)
                        .accion(Accion.CONTACTO)
                        .etapa(etapa)
                        .build()
        );
    }

    private EventoResponse registrarEventoTipificacion(
            Long idLead,
            Long idCampana,
            Etapa etapa,
            Long idPlanOfrecido,
            String tipificacion,
            String subtipificacion,
            Long idTipificacionResultado,
            Long idSubtipificacionResultado,
            String tipificacionResultado,
            String subtipificacionResultado,
            String comentario,
            java.time.LocalTime horaProgramada
    ) {
        // AGENDADO de preventa: el asesor solo elige la hora de la cita. La fecha se deriva y se
        // guarda aqui con la regla de negocio (hora anterior a la hora actual => manana; igual o
        // posterior => hoy), para que la cita quede con fecha-hora completa y ordenable.
        java.time.LocalDate fechaProgramacion = horaProgramada == null
                ? null
                : OperationalDateTime.scheduledDateFromTime(OperationalDateTime.now(), horaProgramada);
        return eventoService.registrarEvento(
                RegistrarEventoRequest.builder()
                        .idLead(idLead)
                        .idCampana(idCampana)
                        .accion(Accion.TIPIFICACION)
                        .etapa(etapa)
                        .idPlanOfrecido(idPlanOfrecido)
                        .tipificacion(tipificacion)
                        .subtipificacion(subtipificacion)
                        .idTipificacionResultado(idTipificacionResultado)
                        .idSubtipificacionResultado(idSubtipificacionResultado)
                        .tipificacionResultado(tipificacionResultado)
                        .subtipificacionResultado(subtipificacionResultado)
                        .comentario(comentario)
                        .fechaProgramacion(fechaProgramacion)
                        .horaProgramada(horaProgramada)
                        .build()
        );
    }

    private void registrarEventoTipificacion(
            Long idLead,
            Long idCampana,
            Etapa etapa,
            Long idPlanOfrecido,
            String tipificacion,
            String subtipificacion,
            Long idTipificacionResultado,
            Long idSubtipificacionResultado,
            String tipificacionResultado,
            String subtipificacionResultado,
            String comentario,
            java.time.LocalDate fechaInstalacion
    ) {
        eventoService.registrarEvento(
                RegistrarEventoRequest.builder()
                        .idLead(idLead)
                        .idCampana(idCampana)
                        .accion(Accion.TIPIFICACION)
                        .etapa(etapa)
                        .idPlanOfrecido(idPlanOfrecido)
                        .tipificacion(tipificacion)
                        .subtipificacion(subtipificacion)
                        .idTipificacionResultado(idTipificacionResultado)
                        .idSubtipificacionResultado(idSubtipificacionResultado)
                        .tipificacionResultado(tipificacionResultado)
                        .subtipificacionResultado(subtipificacionResultado)
                        .comentario(comentario)
                        .fechaInstalacion(fechaInstalacion)
                        .build()
        );
    }

    private void registrarEventoTipificacion(
            Long idLead,
            Long idCampana,
            Etapa etapa,
            Long idPlanOfrecido,
            String tipificacion,
            String subtipificacion,
            Long idTipificacionResultado,
            Long idSubtipificacionResultado,
            String tipificacionResultado,
            String subtipificacionResultado,
            String comentario,
            java.time.LocalDate fechaInstalacion,
            java.time.LocalDate fechaProgramacion,
            java.time.LocalTime horaProgramada,
            java.time.LocalDate fechaRechazo
    ) {
        eventoService.registrarEvento(
                RegistrarEventoRequest.builder()
                        .idLead(idLead)
                        .idCampana(idCampana)
                        .accion(Accion.TIPIFICACION)
                        .etapa(etapa)
                        .idPlanOfrecido(idPlanOfrecido)
                        .tipificacion(tipificacion)
                        .subtipificacion(subtipificacion)
                        .idTipificacionResultado(idTipificacionResultado)
                        .idSubtipificacionResultado(idSubtipificacionResultado)
                        .tipificacionResultado(tipificacionResultado)
                        .subtipificacionResultado(subtipificacionResultado)
                        .comentario(comentario)
                        .fechaInstalacion(fechaInstalacion)
                        .fechaProgramacion(fechaProgramacion)
                        .fechaRechazo(fechaRechazo)
                        .horaProgramada(horaProgramada)
                        .build()
        );
    }

    private void registrarEventoActualizacion(Lead lead, Accion accion, Long idPlanOfrecido) {
        Long idCampana = lead.getCampana() == null ? null : lead.getCampana().getId();
        eventoService.registrarEvento(
                RegistrarEventoRequest.builder()
                        .idLead(lead.getId())
                        .idCampana(idCampana)
                        .accion(accion)
                        .etapa(lead.getEtapa())
                        .idPlanOfrecido(idPlanOfrecido)
                        .build()
        );
    }

    private void validarHoraProgramada(Subtipificacion subtipificacion, java.time.LocalTime horaProgramada) {
        if (subtipificacion.getComportamientos().contains(ComportamientoTipificacion.REQUIERE_HORA_PROGRAMADA)) {
            if (horaProgramada == null) {
                throw new BadRequestException("La horaProgramada es obligatoria para esta tipificacion");
            }
            return;
        }

        if (horaProgramada != null) {
            throw new BadRequestException("La horaProgramada solo se permite para tipificaciones que la requieren");
        }
    }

    private void validarProgramacionVenta(
            boolean requiereProgramacion,
            java.time.LocalDate fechaProgramacion,
            java.time.LocalTime horaProgramada
    ) {
        if (!requiereProgramacion) {
            return;
        }

        if (fechaProgramacion == null) {
            throw new BadRequestException("La fechaProgramacion es obligatoria para la tipificacion PROGRAMADO");
        }

        if (horaProgramada == null) {
            throw new BadRequestException("La horaProgramada es obligatoria para la tipificacion PROGRAMADO");
        }

        // TEMPORAL: regularizacion de leads antiguos. Descomentar al cerrar la regularizacion.
        // validarFechaNoAnteriorAHoy(fechaProgramacion, "La fecha de programacion no puede ser anterior a hoy");
    }

    private void validarFechaRechazoVenta(boolean requiereFechaRechazo, java.time.LocalDate fechaRechazo) {
        if (requiereFechaRechazo && fechaRechazo == null) {
            throw new BadRequestException("La fechaRechazo es obligatoria para esta tipificacion");
        }
        if (!requiereFechaRechazo && fechaRechazo != null) {
            throw new BadRequestException("La fechaRechazo solo se permite para tipificaciones de rechazo");
        }
    }

    private void validarFechaInstalacionVenta(java.time.LocalDate fechaInstalacion) {
        if (fechaInstalacion == null) {
            throw new BadRequestException("La fecha de instalacion es obligatoria para pasar a POSTVENTA");
        }
        if (fechaInstalacion.isAfter(OperationalDateTime.today())) {
            throw new BadRequestException("La fecha de instalacion no puede ser futura");
        }
        // TEMPORAL: regularizacion de leads antiguos. Descomentar al cerrar la regularizacion.
        // validarFechaNoAnteriorAHoy(fechaInstalacion, "La fecha de instalacion no puede ser anterior a hoy");
    }

    private void validarFechaNoAnteriorAHoy(java.time.LocalDate fecha, String mensajeUsuario) {
        if (fecha != null && fecha.isBefore(OperationalDateTime.today())) {
            throw new BadRequestException(mensajeUsuario);
        }
    }

    private Campana obtenerCampanaActiva(Long idCampana) {
        return campanaRepository.findByIdAndActivoTrue(idCampana)
                .orElseThrow(() -> new NotFoundException(Campana.class, idCampana));
    }

    private String normalizarPrefijo(String prefijo) {
        String normalizado = prefijo == null ? null : prefijo.trim();
        return normalizado == null || normalizado.isBlank() ? null : normalizado;
    }

    private String normalizarLead(String lead) {
        String normalizado = lead == null ? null : lead.trim();
        return normalizado == null || normalizado.isBlank() ? null : normalizado;
    }

    private String normalizarNumeroParaLlamar(String numeroParaLlamar) {
        String normalizado = leadMapper.trimToNull(numeroParaLlamar);
        if (normalizado == null || !NUMERO_LLAMADA_PATTERN.matcher(normalizado).matches()) {
            throw new BadRequestException("numeroParaLlamar debe tener 9 digitos y empezar en 9");
        }
        return normalizado;
    }

    private void completarNumeroParaLlamarSiFalta(Lead lead) {
        if (lead.getNumeroParaLlamar() != null && !lead.getNumeroParaLlamar().isBlank()) {
            return;
        }
        String numeroLead = normalizarLead(lead.getLead());
        if (numeroLead != null && NUMERO_LLAMADA_PATTERN.matcher(numeroLead).matches()) {
            lead.setNumeroParaLlamar(numeroLead);
        }
    }

    private void agregarNumeroLlamada(
            Map<String, NumeroLlamadaResponse> opciones,
            TipoNumeroLlamada tipo,
            String label,
            String numero,
            int prioridad
    ) {
        String normalizado = leadMapper.trimToNull(numero);
        if (normalizado == null || !NUMERO_LLAMADA_PATTERN.matcher(normalizado).matches()) {
            return;
        }
        opciones.putIfAbsent(normalizado, NumeroLlamadaResponse.builder()
                .tipo(tipo)
                .label(label)
                .numero(normalizado)
                .prioridad(prioridad)
                .build());
    }

    private String normalizarUsermeta(String usermeta) {
        if (usermeta == null) {
            return null;
        }
        String normalizado = usermeta.trim();
        if (normalizado.startsWith("@")) {
            normalizado = normalizado.substring(1).trim();
        }
        return normalizado.isBlank() ? null : normalizado;
    }

    private void validarIdentidadIntake(String prefijo, String numeroLead, String usermeta) {
        boolean tienePrefijo = prefijo != null;
        boolean tieneLead = numeroLead != null;
        boolean tieneUsermeta = usermeta != null;

        if (!tieneLead && !tieneUsermeta && !tienePrefijo) {
            throw new BadRequestException("Ingresa un telefono o un usermeta para registrar el lead");
        }
        if (tieneLead != tienePrefijo) {
            throw new BadRequestException("Para registrar por telefono debes enviar prefijo y lead");
        }
        if (tienePrefijo && !PREFIJO_PATTERN.matcher(prefijo).matches()) {
            throw new BadRequestException("El prefijo debe tener formato +1, +51 o similar");
        }
        if (tieneLead && !LEAD_PATTERN.matcher(numeroLead).matches()) {
            throw new BadRequestException("El lead debe contener solo digitos y tener entre 6 y 15 caracteres");
        }
        if (tieneUsermeta && !USERMETA_PATTERN.matcher(usermeta).matches()) {
            throw new BadRequestException("El usermeta solo puede contener letras, numeros, punto, guion o guion bajo");
        }
    }

    private boolean tieneTelefono(String prefijo, String numeroLead) {
        return prefijo != null && numeroLead != null;
    }

    private boolean esBusquedaUsermeta(String buscar) {
        String normalizado = buscar == null ? null : buscar.trim();
        if (normalizado == null || normalizado.isBlank()) {
            return false;
        }
        return normalizado.startsWith("@") || !normalizado.matches("^\\d+$");
    }

    private String normalizarBusquedaIdentidad(String buscar) {
        if (buscar == null || buscar.isBlank()) {
            return "";
        }
        if (esBusquedaUsermeta(buscar)) {
            String usermeta = normalizarUsermeta(buscar);
            if (usermeta == null || !USERMETA_PATTERN.matcher(usermeta).matches()) {
                throw new BadRequestException("El usermeta solo puede contener letras, numeros, punto, guion o guion bajo");
            }
            return usermeta;
        }
        return normalizarLead(buscar);
    }

    private BusquedaVentaFiltro resolverBusquedaVenta(String lead) {
        String buscar = lead == null ? null : lead.trim();
        if (buscar == null || buscar.isBlank()) {
            return new BusquedaVentaFiltro(false, false, null, "%");
        }
        boolean buscarPorUsermeta = esBusquedaUsermeta(buscar);
        String valor;
        if (buscarPorUsermeta) {
            valor = normalizarUsermeta(buscar);
            if (valor == null || !USERMETA_PATTERN.matcher(valor).matches()) {
                throw new BadRequestException("El usermeta solo puede contener letras, numeros, punto, guion o guion bajo");
            }
        } else {
            valor = normalizarLead(buscar);
        }
        return new BusquedaVentaFiltro(true, buscarPorUsermeta, valor, valor + "%");
    }

    private void validarFiltroAgrupacionGtr(
            TipoGrupoGtr tipoGrupo,
            Long idGrupo,
            EstadoSeguimiento estadoGrupo,
            String codigoTipificacion,
            boolean sinValor
    ) {
        if (tipoGrupo == null) {
            if (idGrupo != null || estadoGrupo != null || codigoTipificacion != null || sinValor) {
                throw new BadRequestException("Debes indicar el tipo de agrupacion para filtrar la bandeja");
            }
            return;
        }

        if (sinValor) {
            return;
        }

        if ((tipoGrupo == TipoGrupoGtr.ASESOR || tipoGrupo == TipoGrupoGtr.CAMPANA) && idGrupo == null) {
            throw new BadRequestException("Debes indicar el grupo seleccionado");
        }

        if (tipoGrupo == TipoGrupoGtr.ESTADO && estadoGrupo == null) {
            throw new BadRequestException("Debes indicar el estado seleccionado");
        }

        if ((tipoGrupo == TipoGrupoGtr.PRIMERA_TIPIFICACION
                || tipoGrupo == TipoGrupoGtr.MAYOR_TIPIFICACION
                || tipoGrupo == TipoGrupoGtr.ULTIMA_TIPIFICACION)
                && normalizarCodigoAgrupacion(codigoTipificacion) == null) {
            throw new BadRequestException("Debes indicar la tipificacion seleccionada");
        }
    }

    private String normalizarCodigoAgrupacion(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        return codigo.trim();
    }

    private List<LeadGtrAgrupacionItemResponse> mapearAgrupaciones(
            List<LeadGtrAgrupacionProjection> rows,
            String etiquetaSinValor
    ) {
        Map<Long, Long> cantidades = new LinkedHashMap<>();
        Map<Long, String> etiquetas = new LinkedHashMap<>();
        long sinValorCantidad = 0;
        for (LeadGtrAgrupacionProjection row : rows) {
            if (row.getIdGrupo() == null) {
                sinValorCantidad += row.getCantidad();
                continue;
            }
            cantidades.merge(row.getIdGrupo(), row.getCantidad(), Long::sum);
            if (row.getEtiqueta() != null && !row.getEtiqueta().isBlank()) {
                etiquetas.put(row.getIdGrupo(), row.getEtiqueta());
            }
        }

        List<LeadGtrAgrupacionItemResponse> agrupaciones = new ArrayList<>();
        cantidades.forEach((idGrupo, cantidad) -> agrupaciones.add(new LeadGtrAgrupacionItemResponse(
                idGrupo,
                null,
                null,
                etiquetas.getOrDefault(idGrupo, "Sin nombre"),
                cantidad,
                false
        )));
        if (sinValorCantidad > 0) {
            agrupaciones.add(new LeadGtrAgrupacionItemResponse(
                    null,
                    null,
                    null,
                    etiquetaSinValor,
                    sinValorCantidad,
                    true
            ));
        }
        return ordenarAgrupaciones(agrupaciones);
    }

    private List<LeadGtrAgrupacionItemResponse> mapearAgrupacionesPorEtiqueta(
            List<LeadGtrAgrupacionProjection> rows
    ) {
        Map<String, Long> cantidades = new LinkedHashMap<>();
        for (LeadGtrAgrupacionProjection row : rows) {
            String etiqueta = normalizarCodigoAgrupacion(row.getEtiqueta());
            if (etiqueta == null) {
                continue;
            }
            cantidades.merge(etiqueta, row.getCantidad(), Long::sum);
        }

        List<LeadGtrAgrupacionItemResponse> agrupaciones = new ArrayList<>();
        cantidades.forEach((etiqueta, cantidad) -> agrupaciones.add(new LeadGtrAgrupacionItemResponse(
                null,
                null,
                null,
                etiqueta,
                cantidad,
                false
        )));
        return ordenarAgrupaciones(agrupaciones);
    }

    private List<LeadGtrAgrupacionItemResponse> mapearAgrupacionesTipificacion(
            List<LeadGtrAgrupacionProjection> rows
    ) {
        List<LeadGtrAgrupacionItemResponse> agrupaciones = new ArrayList<>();
        long sinTipificar = 0;
        for (LeadGtrAgrupacionProjection row : rows) {
            String tipificacion = normalizarCodigoAgrupacion(row.getCodigoTipificacion());
            String subtipificacion = normalizarCodigoAgrupacion(row.getCodigoSubtipificacion());
            if (tipificacion == null) {
                sinTipificar += row.getCantidad();
                continue;
            }
            agrupaciones.add(new LeadGtrAgrupacionItemResponse(
                    null,
                    tipificacion,
                    subtipificacion,
                    tipificacion + (subtipificacion == null ? "" : " / " + subtipificacion),
                    row.getCantidad(),
                    false
            ));
        }
        if (sinTipificar > 0) {
            agrupaciones.add(new LeadGtrAgrupacionItemResponse(
                    null,
                    null,
                    null,
                    "Sin tipificar",
                    sinTipificar,
                    true
            ));
        }
        return ordenarAgrupaciones(agrupaciones);
    }

    private LeadVentaAgrupacionesResponse mapearAgrupacionesVenta(
            String searchPattern,
            boolean buscarPorUsermeta,
            Instant fechaDesde,
            Instant fechaHasta,
            Long idAsesor,
            RankingEquipoScope equipos,
            ModoListadoVentaPlataforma modoListado
    ) {
        boolean filtrarAsesor = idAsesor != null;
        return new LeadVentaAgrupacionesResponse(
                mapearAgrupacionesVentaValor(
                        leadRepository.agruparVentaPorEstado(
                                Etapa.VENTA, searchPattern, buscarPorUsermeta, fechaDesde, fechaHasta, filtrarAsesor, idAsesor,
                                modoListado.excluirTipificacionesSeparadas(),
                                equipos.filtrar(), equipos.ids()),
                        "Sin estado"
                ),
                mapearAgrupacionesVentaValor(
                        leadRepository.agruparVentaPorProveedor(
                                Etapa.VENTA, searchPattern, buscarPorUsermeta, fechaDesde, fechaHasta, filtrarAsesor, idAsesor,
                                modoListado.excluirTipificacionesSeparadas(),
                                equipos.filtrar(), equipos.ids()),
                        "Sin proveedor"
                ),
                mapearAgrupacionesVentaValor(
                        leadRepository.agruparVentaPorPlan(
                                Etapa.VENTA, searchPattern, buscarPorUsermeta, fechaDesde, fechaHasta, filtrarAsesor, idAsesor,
                                modoListado.excluirTipificacionesSeparadas(),
                                equipos.filtrar(), equipos.ids()),
                        "Sin plan"
                ),
                mapearAgrupacionesVentaValor(
                        leadRepository.agruparVentaPorUltimoGestor(
                                Etapa.VENTA, searchPattern, buscarPorUsermeta, fechaDesde, fechaHasta, filtrarAsesor, idAsesor,
                                modoListado.excluirTipificacionesSeparadas(),
                                equipos.filtrar(), equipos.ids()),
                        "Sin gestor"
                ),
                mapearAgrupacionesVentaTipificacion(
                        leadRepository.agruparVentaPorTipificacion(
                                Etapa.VENTA, searchPattern, buscarPorUsermeta, fechaDesde, fechaHasta, filtrarAsesor, idAsesor,
                                modoListado.excluirTipificacionesSeparadas(),
                                equipos.filtrar(), equipos.ids())
                )
        );
    }

    private List<LeadGtrAgrupacionItemResponse> mapearAgrupacionesVentaValor(
            List<LeadGtrAgrupacionProjection> rows,
            String etiquetaSinValor
    ) {
        List<LeadGtrAgrupacionItemResponse> agrupaciones = new ArrayList<>();
        long sinValorCantidad = 0;
        for (LeadGtrAgrupacionProjection row : rows) {
            String etiqueta = row.getEtiqueta();
            if (etiqueta == null || etiqueta.isBlank()) {
                sinValorCantidad += row.getCantidad();
                continue;
            }
            agrupaciones.add(new LeadGtrAgrupacionItemResponse(
                    null,
                    null,
                    null,
                    etiqueta,
                    row.getCantidad(),
                    false,
                    etiqueta
            ));
        }
        if (sinValorCantidad > 0) {
            agrupaciones.add(new LeadGtrAgrupacionItemResponse(
                    null,
                    null,
                    null,
                    etiquetaSinValor,
                    sinValorCantidad,
                    true,
                    null
            ));
        }
        return ordenarAgrupaciones(agrupaciones);
    }

    private List<LeadGtrAgrupacionItemResponse> mapearAgrupacionesVentaTipificacion(
            List<LeadGtrAgrupacionProjection> rows
    ) {
        List<LeadGtrAgrupacionItemResponse> agrupaciones = new ArrayList<>();
        long sinTipificar = 0;
        for (LeadGtrAgrupacionProjection row : rows) {
            String tipificacion = normalizarCodigoAgrupacion(row.getCodigoTipificacion());
            if (tipificacion == null) {
                sinTipificar += row.getCantidad();
                continue;
            }
            agrupaciones.add(new LeadGtrAgrupacionItemResponse(
                    null,
                    tipificacion,
                    null,
                    tipificacion,
                    row.getCantidad(),
                    false,
                    tipificacion
            ));
        }
        if (sinTipificar > 0) {
            agrupaciones.add(new LeadGtrAgrupacionItemResponse(
                    null,
                    null,
                    null,
                    "Sin tipificar",
                    sinTipificar,
                    true,
                    null
            ));
        }
        return ordenarAgrupaciones(agrupaciones);
    }

    private GrupoVentaFiltro resolverFiltroGrupoVenta(
            TipoGrupoVenta tipoGrupo,
            List<String> valoresGrupo,
            boolean sinValor
    ) {
        List<String> valores = valoresGrupo == null
                ? List.of()
                : valoresGrupo.stream()
                .filter(valor -> valor != null && !valor.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        boolean filtrar = tipoGrupo != null && (sinValor || !valores.isEmpty());
        return new GrupoVentaFiltro(
                filtrar,
                tipoGrupo == null ? "" : tipoGrupo.name(),
                valores.isEmpty() ? List.of("__SIN_VALOR_SELECCIONADO__") : valores,
                sinValor
        );
    }

    private record GrupoVentaFiltro(
            boolean filtrar,
            String tipo,
            List<String> valores,
            boolean sinValor
    ) {}

    private record BusquedaVentaFiltro(
            boolean buscando,
            boolean buscarPorUsermeta,
            String valor,
            String searchPattern
    ) {}

    private record LeadIdentidad(
            String prefijo,
            String lead,
            String usermeta,
            Contacto contacto
    ) {}

    private List<LeadGtrAgrupacionItemResponse> ordenarAgrupaciones(
            List<LeadGtrAgrupacionItemResponse> agrupaciones
    ) {
        return agrupaciones.stream()
                .sorted(Comparator.comparingLong(LeadGtrAgrupacionItemResponse::getCantidad)
                        .reversed()
                        .thenComparing(
                                LeadGtrAgrupacionItemResponse::getEtiqueta,
                                String.CASE_INSENSITIVE_ORDER
                        ))
                .toList();
    }

    private LeadGtrLookupResponse mapearContextoLeadGtr(Lead lead) {
        Etapa etapaActual = lead.getEtapa();
        // El contacto tiene un lead PREVENTA si el resuelto lo es, o existe otra oportunidad PREVENTA.
        boolean tienePreventa = etapaActual == Etapa.PREVENTA
                || (lead.getContacto() != null
                        && leadRepository.findFirstByContactoIdAndEtapaOrderByLastEntryAtDescIdDesc(
                                lead.getContacto().getId(), Etapa.PREVENTA).isPresent());
        // Lead en otra etapa y sin PREVENTA: el GTR puede registrarlo solo para asignar la atención.
        boolean atencionOtraEtapa = !tienePreventa;
        boolean puedeGestionarseEnGtr = tienePreventa || atencionOtraEtapa;

        return new LeadGtrLookupResponse(
                true,
                lead.getId(),
                lead.getPrefijo(),
                lead.getLead(),
                lead.getUsermeta(),
                etapaActual,
                lead.getEstado(),
                puedeGestionarseEnGtr,
                atencionOtraEtapa,
                construirMensajeContextoGtr(etapaActual, tienePreventa)
        );
    }

    private LeadContextoLookupResponse mapearContextoLeadVenta(Lead lead) {
        Etapa etapaActual = lead.getEtapa();
        boolean enVenta = etapaActual == Etapa.VENTA;
        Long idAsesorAsignado = lead.getIdAsesorAsignado();
        boolean disponibleParaTomar = enVenta && idAsesorAsignado == null;
        boolean gestionadoPorMi = enVenta && idAsesorAsignado != null
                && idAsesorAsignado.equals(currentUser.empleadoID());
        boolean gestionadoPorOtroAsesor = enVenta && idAsesorAsignado != null && !gestionadoPorMi;

        return new LeadContextoLookupResponse(
                true,
                lead.getId(),
                lead.getPrefijo(),
                lead.getLead(),
                etapaActual,
                lead.getEstado(),
                enVenta,
                disponibleParaTomar,
                gestionadoPorOtroAsesor,
                lead.getNombreAsesorAsignado(),
                construirMensajeContextoVenta(etapaActual, disponibleParaTomar, gestionadoPorMi, lead.getNombreAsesorAsignado())
        );
    }

    private String construirMensajeContextoVenta(
            Etapa etapaActual,
            boolean disponibleParaTomar,
            boolean gestionadoPorMi,
            String nombreAsesorAsignado
    ) {
        if (etapaActual == Etapa.VENTA) {
            if (disponibleParaTomar) {
                return null;
            }
            if (gestionadoPorMi) {
                return "Ya tienes este lead en tu bandeja de Gestion.";
            }
            String asesor = (nombreAsesorAsignado == null || nombreAsesorAsignado.isBlank())
                    ? "otro asesor"
                    : nombreAsesorAsignado;
            return "Ese lead ya lo esta gestionando " + asesor + ". No esta disponible para tomarlo.";
        }

        if (etapaActual == null) {
            return "No pudimos identificar la etapa de ese lead.";
        }

        return switch (etapaActual) {
            case PREVENTA -> "Ese lead todavia esta en gestion inicial y aun no llega a Venta.";
            case POSTVENTA -> "Ese lead ya avanzo a Postventa.";
            case COBRANZA -> "Ese lead ya esta en Postventa con gestion de pago pendiente.";
            case VENTA -> null;
        };
    }

    private String construirMensajeContextoGtr(Etapa etapaActual, boolean tienePreventa) {
        if (etapaActual == null || etapaActual == Etapa.PREVENTA || tienePreventa) {
            return null;
        }

        // Sin PREVENTA: el lead solo se puede registrar para asignar la atención de la comunicación.
        return switch (etapaActual) {
            case VENTA -> "Este lead está en Validaciones. Al registrarlo podrás asignarlo a un asesor para atender al contacto, sin afectar su gestión en Validaciones.";
            case POSTVENTA -> "Este lead está en Postventa. Al registrarlo podrás asignarlo a un asesor para atender al contacto, sin afectar su gestión en Postventa.";
            case COBRANZA -> "Este lead está en Cobranza. Al registrarlo podrás asignarlo a un asesor para atender al contacto, sin afectar su gestión en Cobranza.";
            case PREVENTA -> null;
        };
    }

    private Map<Long, Instant> obtenerFechasAsignacion(List<Lead> leads) {
        if (leads.isEmpty()) {
            return Map.of();
        }

        List<Long> leadIds = leads.stream().map(Lead::getId).toList();
        Map<Long, Instant> fechas = new HashMap<>();
        for (Object[] row : eventoRepository.listarUltimaFechaPorLeadIdsYAccion(leadIds, Accion.ASIGNACION)) {
            fechas.put((Long) row[0], (Instant) row[1]);
        }
        return fechas;
    }

    private Page<Lead> obtenerLeadsPendientesAsesorVentas(Long idAsesor, PageRequest pageRequest) {
        return leadRepository.listarPendientesAsesorVentas(
                idAsesor,
                Etapa.PREVENTA,
                COMPORTAMIENTO_AGENDADO,
                List.of(EstadoSeguimiento.ASIGNADO, EstadoSeguimiento.EN_GESTION),
                paginationService.toPageable(pageRequest, LEAD_ASESOR_SORT_FIELDS)
        );
    }

    private PageResponse<LeadAsesorVentasResponse> mapearBandejaAsesorVentas(Page<Lead> leads) {
        Map<Long, Instant> fechasAsignacion = obtenerFechasAsignacion(leads.getContent());
        Map<Long, Long> totalesAsignacion = obtenerTotalesAsignacion(leads.getContent(), Lead::getId);
        Map<Long, String> proveedoresEquipo = obtenerProveedoresFallbackPorEquipo(leads.getContent());
        Page<LeadAsesorVentasResponse> responsePage = leads.map(lead -> toAsesorResponse(
                lead,
                fechasAsignacion.get(lead.getId()),
                totalesAsignacion.getOrDefault(lead.getId(), 0L),
                lead.getIdEquipo() == null ? null : proveedoresEquipo.get(lead.getIdEquipo())
        ));
        return PageResponse.from(responsePage);
    }

    // Proveedor fallback de cada equipo presente en la página (un único query, sin N+1). Es el que se
    // muestra como origen cuando el lead no tiene campaña, igual que en la bandeja GTR.
    private Map<Long, String> obtenerProveedoresFallbackPorEquipo(List<Lead> leads) {
        Set<Long> idsEquipo = leads.stream()
                .map(Lead::getIdEquipo)
                .filter(id -> id != null)
                .collect(java.util.stream.Collectors.toSet());
        if (idsEquipo.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> porEquipo = new HashMap<>();
        for (EquipoProveedor ep : equipoProveedorRepository.findByIdEquipoIn(idsEquipo)) {
            if (ep.isFallbackLeadSinCampana() && ep.getProveedor() != null) {
                porEquipo.put(ep.getIdEquipo(), ep.getProveedor().getNombre());
            }
        }
        return porEquipo;
    }

    private LeadAsesorVentasResponse toAsesorResponse(
            Lead lead, Instant fechaAsignacion, long totalAsignaciones, String nombreProveedorEquipo) {
        DatosPreventa datosPreventa = lead.getDatosPreventa();
        Direccion direccion = lead.getDireccion();
        String nombreProveedorCampana = lead.getCampana() == null || lead.getCampana().getProveedor() == null
                ? null : lead.getCampana().getProveedor().getNombre();
        Long idCampana = lead.getCampana() == null ? null : lead.getCampana().getId();
        String nombreCampana = lead.getCampana() == null ? null : lead.getCampana().getNombre();

        // Valor efectivo documento/direccion: si ya existe la entidad de preventa se usa esa; si no,
        // el snapshot que pudo llenar el GTR. Misma resolucion que el detalle, para que coincidan.
        String numeroDocumento = datosPreventa == null
                ? lead.getNumeroDocumentoTitularServicioSnapshot()
                : datosPreventa.getNumeroDocumentoTitularServicio();
        String direccionTexto = direccion == null ? lead.getDireccionSnapshot() : direccion.getDireccion();

        return new LeadAsesorVentasResponse(
                lead.getId(),
                fechaAsignacion,
                lead.getPrefijo(),
                lead.getLead(),
                lead.getUsermeta(),
                idCampana,
                nombreCampana,
                numeroDocumento,
                direccionTexto,
                lead.getEstado(),
                totalAsignaciones,
                lead.getEtapa(),
                lead.getEtapa() != Etapa.PREVENTA,
                nombreProveedorCampana,
                nombreProveedorEquipo,
                lead.isEsDerivado()
        );
    }

    private LeadDetalleResponse toDetalleResponse(Lead lead, Instant fechaAsignacion, long totalAsignaciones) {
        DatosPreventa datosPreventa = lead.getDatosPreventa();
        Direccion direccion = lead.getDireccion();
        List<LeadAdicionalDetalleResponse> adicionales = lead.getAdicionales().stream()
                .map(adicional -> new LeadAdicionalDetalleResponse(
                        adicional.getAdicional() == null ? null : adicional.getAdicional().getId(),
                        adicional.getAdicional() == null ? null : adicional.getAdicional().getNombre(),
                        adicional.getCantidad(),
                        adicional.getPrecioUnitario(),
                        adicional.getSubtotal()
                ))
                .sorted(java.util.Comparator.comparing(
                        LeadAdicionalDetalleResponse::getNombreAdicional,
                        java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
                ))
                .toList();
        LeadPlanDetalleResponse plan = toLeadPlanDetalleResponse(lead.getPlan());
        LeadPromocionDetalleResponse promocionInterna = toLeadPromocionDetalleResponse(lead.getPromocionInterna());
        List<LeadPromocionDetalleResponse> promocionesInternas = lead.getPromocionesInternas().stream()
                .map(this::toLeadPromocionDetalleResponse)
                .sorted(java.util.Comparator.comparing(p -> p.getEtapa() == null ? "" : p.getEtapa().name()))
                .toList();
        LeadEtapaResumen resumenVenta = leadEtapaResumenRepository.findByIdLeadAndEtapa(lead.getId(), Etapa.VENTA).orElse(null);
        LeadEtapaResumen resumenPreventa = leadEtapaResumenRepository.findByIdLeadAndEtapa(lead.getId(), Etapa.PREVENTA).orElse(null);
        LeadSeguimiento seguimiento = leadSeguimientoRepository.findByIdLead(lead.getId()).orElse(null);
        FechaRelevanteVenta fechaRelevante = resolverFechaRelevanteVenta(lead, resumenVenta, seguimiento);
        Proveedor proveedorFallback = lead.getProveedorOrigen();
        List<ProveedorResponse> proveedoresEquipo = listarProveedoresEquipoDetalle(lead.getIdEquipo());
        // Una PREVENTA sin equipo no tiene equipo_proveedor del cual construir opciones. Para el
        // contexto Supervisor el proveedor de origen sigue siendo el único proveedor operativo
        // válido para la oferta y la matriz de tipificación.
        if (proveedoresEquipo.isEmpty() && proveedorFallback != null) {
            proveedoresEquipo = List.of(ProveedorResponse.builder()
                    .id(proveedorFallback.getId())
                    .nombre(proveedorFallback.getNombre())
                    .activo(proveedorFallback.getActivo())
                    .fallbackLeadSinCampana(true)
                    .build());
        }
        Evento ultimaProgramacionVenta = eventoRepository
                .findTopByIdLeadAndAccionAndTipificacionOrderByCreatedAtDesc(lead.getId(), Accion.TIPIFICACION, TIPIFICACION_PROGRAMADO)
                .orElse(null);

        // Resolvemos los nombres de la ubicacion del domicilio desde el codigo de ubigeo con un unico
        // lookup indexado, para que las vistas (incluida la read-only) no tengan que hacer la cascada.
        String departamentoDomicilio = null;
        String provinciaDomicilio = null;
        String distritoDomicilio = null;
        String departamentoNacimiento = null;
        String provinciaNacimiento = null;
        String distritoNacimiento = null;
        String ubigeoDomicilio = direccion == null ? null : direccion.getUbigeoDomicilio();
        if (ubigeoDomicilio != null && !ubigeoDomicilio.isBlank()) {
            var distritoUbicacion = distritoRepository.findByCodigoConUbicacion(ubigeoDomicilio).orElse(null);
            if (distritoUbicacion != null) {
                distritoDomicilio = distritoUbicacion.getNombre();
                provinciaDomicilio = distritoUbicacion.getProvincia() == null ? null : distritoUbicacion.getProvincia().getNombre();
                departamentoDomicilio = distritoUbicacion.getDepartamento() == null ? null : distritoUbicacion.getDepartamento().getNombre();
            }
        }
        String ubigeoNacimiento = datosPreventa == null ? null : datosPreventa.getUbigeoNacimiento();
        if (ubigeoNacimiento != null && !ubigeoNacimiento.isBlank()) {
            var distritoNacimientoUbicacion = distritoRepository.findByCodigoConUbicacion(ubigeoNacimiento).orElse(null);
            if (distritoNacimientoUbicacion != null) {
                distritoNacimiento = distritoNacimientoUbicacion.getNombre();
                provinciaNacimiento = distritoNacimientoUbicacion.getProvincia() == null
                        ? null : distritoNacimientoUbicacion.getProvincia().getNombre();
                departamentoNacimiento = distritoNacimientoUbicacion.getDepartamento() == null
                        ? null : distritoNacimientoUbicacion.getDepartamento().getNombre();
            }
        }

        return new LeadDetalleResponse(
                lead.getId(),
                fechaAsignacion,
                lead.getLastEntryAt(),
                lead.getPrefijo(),
                lead.getLead(),
                lead.getNumeroParaLlamar(),
                lead.getUsermeta(),
                lead.getCampana() == null ? null : lead.getCampana().getNombre(),
                lead.getCampana() == null || lead.getCampana().getProveedor() == null ? null : lead.getCampana().getProveedor().getNombre(),
                lead.getOrigen() == null ? null : lead.getOrigen().getNombre(),
                lead.getEstado(),
                lead.getIdAsesorAsignado(),
                lead.getNombreAsesorAsignado(),
                datosPreventa == null ? null : datosPreventa.getTipoDocumento(),
                datosPreventa == null ? lead.getNumeroDocumentoTitularServicioSnapshot() : datosPreventa.getNumeroDocumentoTitularServicio(),
                datosPreventa == null ? null : datosPreventa.getNombreTitularServicio(),
                datosPreventa == null ? null : datosPreventa.getCelularRegistro(),
                datosPreventa == null ? null : datosPreventa.getCelularReferencia(),
                datosPreventa == null ? null : datosPreventa.getCelularGrabacion(),
                datosPreventa == null ? null : datosPreventa.getCorreo(),
                datosPreventa == null ? null : datosPreventa.getFechaNacimiento(),
                datosPreventa == null ? null : datosPreventa.getParentesco(),
                datosPreventa == null ? null : datosPreventa.getNombreMadre(),
                datosPreventa == null ? null : datosPreventa.getNombrePadre(),
                datosPreventa == null ? null : datosPreventa.getNumeroDocumentoTitularCelularRegistro(),
                datosPreventa == null ? null : datosPreventa.getNombreTitularCelularRegistro(),
                ubigeoNacimiento,
                departamentoNacimiento,
                provinciaNacimiento,
                distritoNacimiento,
                direccion == null ? null : direccion.getUbigeoDomicilio(),
                departamentoDomicilio,
                provinciaDomicilio,
                distritoDomicilio,
                direccion == null || direccion.getTipoDomicilio() == null ? null : direccion.getTipoDomicilio().getId(),
                direccion == null || direccion.getTipoDomicilio() == null ? null : direccion.getTipoDomicilio().getNombre(),
                direccion == null || direccion.getTipoDomicilio() == null ? null : direccion.getTipoDomicilio().isEsVertical(),
                direccion == null ? null : direccion.getTipoVia(),
                direccion == null ? null : direccion.getVia(),
                direccion == null ? lead.getDireccionSnapshot() : direccion.getDireccion(),
                direccion == null ? null : direccion.getReferencia(),
                direccion == null ? null : direccion.getLatitud(),
                direccion == null ? null : direccion.getLongitud(),
                direccion == null ? null : direccion.getTipoUrbanizacion(),
                direccion == null ? null : direccion.getUrbanizacion(),
                direccion == null ? null : direccion.getNumero(),
                direccion == null ? null : direccion.getManzana(),
                direccion == null ? null : direccion.getLote(),
                direccion == null ? null : direccion.getNombreEdificio(),
                direccion == null ? null : direccion.getNombreCondominio(),
                direccion == null ? null : direccion.getPlano(),
                direccion == null ? null : direccion.getPiso(),
                direccion == null ? null : direccion.getInterior(),
                lead.getSec(),
                lead.getSot(),
                lead.getCustomerId(),
                requiereSecSotVenta(lead),
                resumenVenta == null ? null : resumenVenta.getUltimaCodigoTipificacion(),
                resumenVenta == null ? null : resumenVenta.getUltimaCodigoSubtipificacion(),
                resumenPreventa == null ? null : resumenPreventa.getNombreAsesorMerito(),
                resumenVenta == null ? null : resumenVenta.getNombreAsesorMerito(),
                lead.getZona() == null ? null : lead.getZona().getId(),
                lead.getZona() == null ? null : lead.getZona().getNombre(),
                lead.getPlan() == null ? null : lead.getPlan().getId(),
                lead.getNombrePlanSnapshot(),
                lead.getNombreProveedorSnapshot(),
                lead.getPrecioPlanSnapshot(),
                lead.getPromocionInterna() == null ? null : lead.getPromocionInterna().getId(),
                lead.getNombrePromocionInternaSnapshot(),
                lead.getPrecioAdicionalesSnapshot(),
                lead.getPrecioFinal(),
                lead.getDiaCorteFacturacion(),
                lead.getMesesPermanenciaSnapshot(),
                resumenVenta == null ? null : resumenVenta.getFechaIngresoEtapa(),
                ultimaProgramacionVenta == null ? null : ultimaProgramacionVenta.getFechaProgramacion(),
                ultimaProgramacionVenta == null ? null : ultimaProgramacionVenta.getHoraProgramada(),
                fechaRelevante.fecha(),
                fechaRelevante.hora(),
                fechaRelevante.at(),
                fechaRelevante.tipo(),
                plan,
                promocionInterna,
                promocionesInternas,
                adicionales,
                totalAsignaciones,
                lead.getEtapa(),
                lead.getEtapa() != Etapa.PREVENTA,
                resolverConfigCamposCaptura(lead),
                proveedoresEquipo,
                proveedorFallback == null ? null : proveedorFallback.getId(),
                proveedorFallback == null ? null : proveedorFallback.getNombre(),
                ofertaComercialActualizadaEnCicloActualVenta(lead),
                comentarioVisibleParaRol(lead),
                lead.getTecnologia(),
                lead.isEsFullClaro(),
                lead.isEsJalaCobertura(),
                lead.isEsZonaPintada(),
                lead.getEstadoExpediente(),
                comentarioPreventaVisibleParaRol(lead),
                comentarioValidacionesVisibleParaRol(lead),
                comentarioSeguimientoVisibleParaRol(lead),
                lead.getPlanPrecioPromocional() == null ? null : lead.getPlanPrecioPromocional().getId(),
                lead.getPrecioPromocionalSnapshot(),
                lead.getMesesPromocionPrecioSnapshot()
        );
    }

    private String comentarioVisibleParaRol(Lead lead) {
        return puedeVerComentariosPrevios() ? lead.getComentario() : null;
    }

    private String comentarioPreventaVisibleParaRol(Lead lead) {
        return puedeVerComentariosPrevios() ? lead.getComentarioPreventa() : null;
    }

    private String comentarioValidacionesVisibleParaRol(Lead lead) {
        return puedeVerComentariosPrevios() ? lead.getComentarioValidaciones() : null;
    }

    private String comentarioSeguimientoVisibleParaRol(Lead lead) {
        return puedeVerComentariosPrevios() ? lead.getComentarioSeguimiento() : null;
    }

    private boolean puedeVerComentariosPrevios() {
        return !ROLES_SIN_COMENTARIO_PREVIO.contains(currentUser.rolActivo());
    }

    private FechaRelevanteVenta resolverFechaRelevanteVenta(
            Lead lead,
            LeadEtapaResumen resumenVenta,
            LeadSeguimiento seguimiento
    ) {
        if (resumenVenta == null) {
            return FechaRelevanteVenta.vacia();
        }

        Set<ComportamientoTipificacion> comportamientos = resolverComportamientosVenta(lead, resumenVenta);
        if (comportamientos.contains(ComportamientoTipificacion.REGISTRA_CRM)
                && seguimiento != null && seguimiento.getFechaRegistroCrm() != null) {
            return new FechaRelevanteVenta(null, null, seguimiento.getFechaRegistroCrm(), TipoFechaRelevanteVenta.REGISTRO_CRM);
        }
        if (comportamientos.contains(ComportamientoTipificacion.ES_GRABACION)
                && seguimiento != null && seguimiento.getFechaGrabacion() != null) {
            return new FechaRelevanteVenta(null, null, seguimiento.getFechaGrabacion(), TipoFechaRelevanteVenta.GRABACION);
        }
        if (comportamientos.contains(ComportamientoTipificacion.REQUIERE_FECHA_PROGRAMACION)
                && seguimiento != null && seguimiento.getFechaProgramacion() != null) {
            return new FechaRelevanteVenta(
                    seguimiento.getFechaProgramacion().atZone(OperationalDateTime.ZONE).toLocalDate(),
                    seguimiento.getFechaProgramacion().atZone(OperationalDateTime.ZONE).toLocalTime(),
                    null,
                    TipoFechaRelevanteVenta.PROGRAMACION
            );
        }
        if (comportamientos.contains(ComportamientoTipificacion.REQUIERE_FECHA_RECHAZO)
                && seguimiento != null && seguimiento.getFechaRechazo() != null) {
            return new FechaRelevanteVenta(seguimiento.getFechaRechazo(), null, null, TipoFechaRelevanteVenta.RECHAZO);
        }
        if (comportamientos.contains(ComportamientoTipificacion.REQUIERE_FECHA_INSTALACION)
                && seguimiento != null && seguimiento.getFechaInstalacion() != null) {
            return new FechaRelevanteVenta(seguimiento.getFechaInstalacion(), null, null, TipoFechaRelevanteVenta.INSTALACION);
        }
        return new FechaRelevanteVenta(null, null, resumenVenta.getUltimaTipificacionAt(), TipoFechaRelevanteVenta.TIPIFICACION);
    }

    private Set<ComportamientoTipificacion> resolverComportamientosVenta(
            Lead lead,
            LeadEtapaResumen resumenVenta
    ) {
        if (lead.getProveedor() == null || resumenVenta.getUltimaCodigoTipificacion() == null
                || resumenVenta.getUltimaCodigoSubtipificacion() == null) {
            return Set.of();
        }
        return tipificacionRepository.findByMatrizEtapaAndMatrizProveedorIdAndCodigoAndActivoTrue(
                        Etapa.VENTA,
                        lead.getProveedor().getId(),
                        resumenVenta.getUltimaCodigoTipificacion()
                )
                .flatMap(tipificacion -> subtipificacionRepository.findByTipificacionIdAndCodigoAndActivoTrue(
                        tipificacion.getId(),
                        resumenVenta.getUltimaCodigoSubtipificacion()
                ))
                .map(Subtipificacion::getComportamientos)
                .map(comportamientos -> comportamientos == null ? Set.<ComportamientoTipificacion>of() : comportamientos)
                .orElseGet(Set::of);
    }

    private record FechaRelevanteVenta(
            LocalDate fecha,
            LocalTime hora,
            Instant at,
            TipoFechaRelevanteVenta tipo
    ) {
        private static FechaRelevanteVenta vacia() {
            return new FechaRelevanteVenta(null, null, null, null);
        }
    }

    private List<CampoConfigResponse> resolverConfigCamposCaptura(Lead lead) {
        if (lead.getProveedor() != null) {
            return equipoCampoService.resolverConfigPorProveedor(lead.getProveedor().getId());
        }
        if (lead.getProveedorOrigen() != null) {
            return equipoCampoService.resolverConfigPorProveedor(lead.getProveedorOrigen().getId());
        }
        return equipoCampoService.resolverConfig(lead.getIdEquipo());
    }

    private List<ProveedorResponse> listarProveedoresEquipoDetalle(Long idEquipo) {
        if (idEquipo == null) {
            return List.of();
        }
        return equipoProveedorRepository.findByIdEquipo(idEquipo).stream()
                .filter(equipoProveedor -> equipoProveedor.getProveedor() != null)
                .sorted(java.util.Comparator.comparing(
                        equipoProveedor -> equipoProveedor.getProveedor().getNombre(),
                        java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
                ))
                .map(equipoProveedor -> {
                    Proveedor proveedor = equipoProveedor.getProveedor();
                    return ProveedorResponse.builder()
                            .id(proveedor.getId())
                            .nombre(proveedor.getNombre())
                            .cortesFacturacion(proveedor.getCortesFacturacion())
                            .mesesPermanencia(proveedor.getMesesPermanencia())
                            .activo(proveedor.getActivo())
                            .createdAt(proveedor.getCreatedAt())
                            .fallbackLeadSinCampana(equipoProveedor.isFallbackLeadSinCampana())
                            .build();
                })
                .toList();
    }

    // Proveedor fallback de un equipo (null-safe). Origen a mostrar cuando el lead no tiene campaña.
    private String obtenerProveedorFallbackDeEquipo(Long idEquipo) {
        Proveedor proveedor = obtenerProveedorFallbackEntidadDeEquipo(idEquipo);
        return proveedor == null ? null : proveedor.getNombre();
    }

    private Proveedor resolverProveedorOrigen(Campana campana, Long idEquipo) {
        if (campana != null && campana.getProveedor() != null) {
            return campana.getProveedor();
        }
        Proveedor fallback = obtenerProveedorFallbackEntidadDeEquipo(idEquipo);
        if (fallback != null || idEquipo != null) {
            return fallback;
        }
        if (proveedorScopeService.ambitoActual() == AmbitoProveedor.PREVENTA) {
            return resolverProveedorActivoPreventa();
        }
        return null;
    }

    private Proveedor resolverProveedorActivoPreventa() {
        if (proveedorScopeService.ambitoActual() != AmbitoProveedor.PREVENTA) {
            throw new UnauthorizedException("El usuario no tiene un ámbito PREVENTA");
        }
        ProveedorScopeService.Scope scope = proveedorScopeService.resolverScope(AmbitoProveedor.PREVENTA);
        if (scope.proveedorIds().size() != 1) {
            throw new BadRequestException("Selecciona un proveedor activo antes de registrar el lead");
        }
        Long idProveedor = scope.proveedorIds().iterator().next();
        return proveedorRepository.findByIdAndActivoTrue(idProveedor)
                .orElseThrow(() -> new BadRequestException("El proveedor activo no existe o está inactivo"));
    }

    private Proveedor obtenerProveedorFallbackEntidadDeEquipo(Long idEquipo) {
        if (idEquipo == null) {
            return null;
        }
        return equipoProveedorRepository.findByIdEquipoAndFallbackLeadSinCampanaTrue(idEquipo).stream()
                .filter(ep -> ep.getProveedor() != null)
                .map(EquipoProveedor::getProveedor)
                .findFirst()
                .orElse(null);
    }

    private Proveedor resolverProveedorFallbackActivoParaAlb(Long idEquipo) {
        List<EquipoProveedor> fallbacks = equipoProveedorRepository.findByIdEquipo(idEquipo).stream()
                .filter(EquipoProveedor::isFallbackLeadSinCampana)
                .toList();
        if (fallbacks.isEmpty()) {
            throw new BadRequestException(
                    "El equipo seleccionado no tiene un proveedor fallback configurado para la carga ALB");
        }
        if (fallbacks.size() > 1) {
            throw new BadRequestException(
                    "El equipo seleccionado tiene más de un proveedor fallback configurado para la carga ALB");
        }
        EquipoProveedor equipoProveedor = fallbacks.get(0);
        Proveedor proveedor = equipoProveedor.getProveedor();
        if (proveedor == null || proveedor.getId() == null) {
            throw new BadRequestException("El equipo seleccionado no tiene un proveedor destino válido");
        }
        return proveedorRepository.findByIdAndActivoTrue(proveedor.getId())
                .orElseThrow(() -> new BadRequestException(
                        "El proveedor fallback del equipo no existe o está inactivo"));
    }

    private LeadPlanDetalleResponse toLeadPlanDetalleResponse(Plan plan) {
        if (plan == null) {
            return null;
        }

        List<PlanAdicionalResponse> adicionalesIncluidos = plan.getAdicionales().stream()
                .map(adicional -> new PlanAdicionalResponse(
                        adicional.getAdicional() == null ? null : adicional.getAdicional().getId(),
                        adicional.getAdicional() == null ? null : adicional.getAdicional().getNombre(),
                        adicional.getCantidadIncluida(),
                        adicional.getPermiteCompraAdicional(),
                        adicional.getCantidadMaximaAdicional()
                ))
                .sorted(Comparator.comparing(
                        PlanAdicionalResponse::getNombreAdicional,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
                ))
                .toList();

        InternetResponse internet = plan.getInternet() == null ? null : new InternetResponse(
                plan.getInternet().getId(),
                plan.getInternet().getVelocidad(),
                plan.getInternet().getUnidad(),
                plan.getInternet().getTecnologia()
        );
        TelevisionResponse television = plan.getTelevision() == null ? null : new TelevisionResponse(
                plan.getTelevision().getId(),
                plan.getTelevision().getNombre(),
                plan.getTelevision().getCantidadCanales()
        );
        TelefonoResponse telefono = plan.getTelefono() == null ? null : new TelefonoResponse(
                plan.getTelefono().getId(),
                plan.getTelefono().getMinutos(),
                plan.getTelefono().getDescripcion()
        );

        return new LeadPlanDetalleResponse(
                plan.getId(),
                PlanEtiqueta.de(plan),
                plan.getPrecio(),
                plan.getPrecioPromocional(),
                plan.getMesesPromocionPrecio(),
                plan.getVigenciaDesde(),
                plan.getVigenciaHasta(),
                plan.getProveedor() == null ? null : plan.getProveedor().getNombre(),
                internet,
                television,
                telefono,
                plan.getVelocidadPromocional(),
                plan.getMesesPromocionVelocidad(),
                plan.getZona() == null ? null : plan.getZona().getNombre(),
                adicionalesIncluidos,
                plan.getCampana() == null ? null : plan.getCampana().getId(),
                plan.getCampana() == null ? null : plan.getCampana().getNombre(),
                plan.cantidadServicios(),
                plan.preciosPromocionalesActivos().stream()
                        .map(o -> new PlanPrecioPromocionalResponse(o.getId(), o.getPrecio(), o.getMeses()))
                        .toList()
        );
    }

    private LeadPromocionDetalleResponse toLeadPromocionDetalleResponse(PromocionComercial promo) {
        if (promo == null) {
            return null;
        }

        return LeadPromocionDetalleResponse.builder()
                .id(promo.getId())
                .reglaComercial(promo.getReglaComercial())
                .etapa(promo.getEtapa())
                .nombreProveedor(promo.getProveedor() == null ? null : promo.getProveedor().getNombre())
                .nombresZonas(promo.getZonas().stream().map(Zona::getNombre).sorted(String.CASE_INSENSITIVE_ORDER).toList())
                .cashbackPeriodos(promo.getCashbackPeriodos().stream()
                        .map(cp -> CashbackPeriodoResponse.builder()
                                .numeroPeriodo(cp.getNumeroPeriodo())
                                .monto(cp.getMonto())
                                .build())
                        .sorted(java.util.Comparator.comparing(CashbackPeriodoResponse::getNumeroPeriodo))
                        .toList())
                .build();
    }

    private <T> void aplicarTotalesAsignacion(
            List<T> items,
            java.util.function.Function<T, Long> idExtractor,
            java.util.function.ObjLongConsumer<T> totalSetter
    ) {
        Map<Long, Long> totales = obtenerTotalesAsignacion(items, idExtractor);
        for (T item : items) {
            totalSetter.accept(item, totales.getOrDefault(idExtractor.apply(item), 0L));
        }
    }

    private <T> void aplicarTotalesAsignacionPreventa(
            List<T> items,
            java.util.function.Function<T, Long> idExtractor,
            java.util.function.ObjLongConsumer<T> totalSetter,
            java.util.function.ObjLongConsumer<T> totalPreventaSetter,
            java.util.function.ObjLongConsumer<T> totalHoyPreventaSetter,
            OperationalDateTime.InstantRange rangoDia
    ) {
        List<Long> ids = items.stream()
                .map(idExtractor)
                .filter(id -> id != null && id > 0)
                .toList();
        Map<Long, Long> totalesPreventa = leadAsignacionCounterService.contarAsignacionesPreventaPorLeadIds(ids);
        Map<Long, Long> totalesHoyPreventa = leadAsignacionCounterService.contarAsignacionesHoyPreventaPorLeadIds(
                ids,
                rangoDia.inicio(),
                rangoDia.fin()
        );
        for (T item : items) {
            Long id = idExtractor.apply(item);
            long totalPreventa = totalesPreventa.getOrDefault(id, 0L);
            totalSetter.accept(item, totalPreventa);
            totalPreventaSetter.accept(item, totalPreventa);
            totalHoyPreventaSetter.accept(item, totalesHoyPreventa.getOrDefault(id, 0L));
        }
    }

    private <T> Map<Long, Long> obtenerTotalesAsignacion(
            List<T> items,
            java.util.function.Function<T, Long> idExtractor
    ) {
        List<Long> ids = items.stream()
                .map(idExtractor)
                .filter(id -> id != null && id > 0)
                .toList();
        return leadAsignacionCounterService.contarAsignacionesPorLeadIds(ids);
    }

    private long obtenerTotalAsignaciones(Long idLead) {
        return leadAsignacionCounterService.contarAsignacionesPorLeadIds(List.of(idLead))
                .getOrDefault(idLead, 0L);
    }

    private void setTotalesAsignacion(LeadGtrResponse response, long totalAsignaciones) {
        response.setTotalAsignaciones(totalAsignaciones);
    }

    private void setTotalesAsignacion(LeadAgendadoGtrResponse response, long totalAsignaciones) {
        response.setTotalAsignaciones(totalAsignaciones);
    }

    private void setTotalesAsignacionPreventa(LeadGtrResponse response, long totalAsignaciones) {
        response.setTotalAsignacionesPreventa(totalAsignaciones);
    }

    private void setTotalesAsignacionPreventa(LeadAgendadoGtrResponse response, long totalAsignaciones) {
        response.setTotalAsignacionesPreventa(totalAsignaciones);
    }

    private void setTotalesAsignacionHoyPreventa(LeadGtrResponse response, long totalAsignaciones) {
        response.setTotalAsignacionesHoyPreventa(totalAsignaciones);
    }

    private void setTotalesAsignacionHoyPreventa(LeadAgendadoGtrResponse response, long totalAsignaciones) {
        response.setTotalAsignacionesHoyPreventa(totalAsignaciones);
    }

    private void aplicarAlertasRegistrosDia(List<LeadGtrResponse> leads, Instant inicioDia, Instant finDia) {
        List<Long> leadIds = leads.stream()
                .map(LeadGtrResponse::getId)
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        if (leadIds.isEmpty()) {
            return;
        }

        Map<Long, Long> totalRegistrosPorLead = new HashMap<>();
        for (Object[] row : eventoRepository.contarPorLeadIdsYAccionYFechas(
                leadIds,
                Accion.REGISTRO,
                inicioDia,
                finDia
        )) {
            totalRegistrosPorLead.put((Long) row[0], (Long) row[1]);
        }

        List<Long> leadsConMultiplesRegistros = totalRegistrosPorLead.entrySet().stream()
                .filter(entry -> entry.getValue() > 1)
                .map(Map.Entry::getKey)
                .toList();
        if (leadsConMultiplesRegistros.isEmpty()) {
            return;
        }

        Set<Long> leadsConCampanaDuplicada = new HashSet<>();
        for (Object[] row : eventoRepository.listarCampanasDuplicadasPorLeadIdsYAccionYFechas(
                leadsConMultiplesRegistros,
                Accion.REGISTRO,
                inicioDia,
                finDia
        )) {
            leadsConCampanaDuplicada.add((Long) row[0]);
        }

        Set<Long> leadsConMultiplesRegistrosSet = new HashSet<>(leadsConMultiplesRegistros);
        for (LeadGtrResponse lead : leads) {
            boolean multiplesRegistros = leadsConMultiplesRegistrosSet.contains(lead.getId());
            boolean mismaCampana = leadsConCampanaDuplicada.contains(lead.getId());
            lead.setTieneMultiplesRegistrosDia(multiplesRegistros);
            lead.setTieneRegistrosMismaCampanaDia(mismaCampana);
            lead.setTieneAlertaRegistrosDia(multiplesRegistros || mismaCampana);
        }
    }

    // ── Multi-titular: oportunidades en paralelo del mismo contacto (Fase 1.5) ──

    /**
     * Crea una oportunidad hermana para el mismo contacto/equipo: la origina el asesor durante la
     * gestión (la actual debe tener documento del titular). Nace asignada al mismo asesor y en
     * gestión, con datos en blanco (otro titular/documento). Devuelve el id de la nueva.
     */
    @Transactional
    public Long crearOportunidadAdicional(Long idLead) {
        // Cualquier etapa asignada al asesor: también puede crear oportunidades partiendo de un
        // lead que sigue en otra etapa (atención GTR). Sin restricciones de documento/plan/dirección:
        // la responsabilidad de crear una nueva oportunidad es del asesor y se evalúa en su llamada.
        Lead original = obtenerLeadAsignadoDelAsesor(idLead);

        return crearOportunidadAdicionalInterna(original);
    }

    /**
     * Crea una oportunidad desde GTR y libera la atención del lead original en la misma transacción.
     * El flujo del asesor de ventas conserva su comportamiento independiente.
     */
    @Transactional
    public Long crearOportunidadAdicionalGtr(Long idLead) {
        Lead original = obtenerLeadAsignadoDelAsesor(idLead);
        validarLeadDentroAlcanceGtr(original);

        Long idNuevaOportunidad = crearOportunidadAdicionalInterna(original);
        liberarAtencionGtr(original);
        return idNuevaOportunidad;
    }

    private Long crearOportunidadAdicionalInterna(Lead original) {

        Lead nueva = leadMapper.toNuevoLead(
                original.getPrefijo(), original.getLead(), original.getUsermeta(), original.getOrigen(),
                original.getCampana(), OperationalDateTime.now());
        nueva.setContacto(original.getContacto());
        nueva.setIdEquipo(original.getIdEquipo());
        nueva.setProveedorOrigen(original.getProveedorOrigen());
        nueva.setIdAsesorAsignado(currentUser.empleadoID());
        nueva.setNombreAsesorAsignado(currentUser.nombreCompleto().trim());
        nueva.setEstado(EstadoSeguimiento.EN_GESTION);
        completarNumeroParaLlamarSiFalta(nueva);

        Lead saved = leadRepository.save(nueva);
        Long idCampana = saved.getCampana() == null ? null : saved.getCampana().getId();
        registrarEventoNuevaOportunidad(saved.getId(), idCampana, saved.getOrigen(), saved.getEtapa());
        registrarEventoAsignacion(
                saved.getId(),
                idCampana,
                saved.getEtapa(),
                currentUser.empleadoID(),
                currentUser.nombreCompleto().trim()
        );
        leadEtapaResumenService.registrarAsignacion(saved.getId(), saved.getEtapa(), OperationalDateTime.now());
        notificarCambioLead("REGISTRO", saved, null, null);
        return saved.getId();
    }

    /** Lista las oportunidades del contacto (acotadas al equipo) para el selector y la lupa. */
    @Transactional(readOnly = true)
    public List<OportunidadHermanaResponse> listarOportunidadesDelContacto(Long idLead) {
        Lead lead = leadRepository.findById(idLead)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        if (lead.getContacto() == null) {
            return List.of(toHermanaResponse(lead));
        }
        return leadRepository.findByContactoIdOrderByLastEntryAtDescIdDesc(lead.getContacto().getId())
                .stream()
                .map(this::toHermanaResponse)
                .toList();
    }

    /**
     * Descarta (elimina) una oportunidad hermana creada por error: solo si es del asesor, está
     * completamente vacía (sin DatosPreventa/Direccion/Oferta, sin tipificación ni documento) y no
     * es la única del contacto. Si ya tiene datos, debe cerrarse con una tipificación de descarte.
     */
    @Transactional
    public void descartarOportunidad(Long idLead) {
        Lead lead = obtenerLeadPreventaDelAsesor(idLead);
        String docSnapshot = lead.getNumeroDocumentoTitularServicioSnapshot();
        boolean vacia = lead.getDatosPreventa() == null
                && lead.getDireccion() == null
                && lead.getPlan() == null
                && lead.getIdTipificacion() == null
                && (docSnapshot == null || docSnapshot.isBlank());
        if (!vacia) {
            throw new ConflictException(
                    "Solo se puede descartar una oportunidad vacía; si ya tiene datos, tipifícala con un descarte");
        }
        if (lead.getContacto() != null
                && leadRepository.findByContactoIdOrderByLastEntryAtDescIdDesc(lead.getContacto().getId()).size() <= 1) {
            throw new ConflictException("No se puede descartar la única oportunidad del contacto");
        }
        eventoRepository.deleteByIdLead(lead.getId());
        leadRepository.delete(lead);
    }

    private OportunidadHermanaResponse toHermanaResponse(Lead lead) {
        return new OportunidadHermanaResponse(
                lead.getId(),
                lead.getUsermeta(),
                lead.getNumeroDocumentoTitularServicioSnapshot(),
                lead.getEstado(),
                lead.getEtapa(),
                lead.getNombreAsesorAsignado(),
                lead.getNombrePlanSnapshot(),
                lead.getLastEntryAt());
    }

    private Lead obtenerLeadPreventaDelAsesor(Long idLead) {
        return obtenerLeadAsignadoEnEtapa(idLead, Etapa.PREVENTA);
    }

    /**
     * Regla de acceso exclusiva del flujo Supervisor GTR. Se mantiene deliberadamente separada
     * de la validacion por equipo del GTR y de la validacion por asesor: el supervisor trabaja por
     * proveedor y solo sobre la bandeja de leads sin equipo.
     */
    private Lead obtenerLeadGestionSupervisorGtr(Long idLead, boolean detalleCompleto) {
        Lead lead = detalleCompleto
                ? leadRepository.buscarDetalleCompletoPorId(idLead).orElse(null)
                : leadRepository.findById(idLead).orElse(null);
        if (lead == null) {
            throw new NotFoundException(Lead.class, idLead);
        }
        if (lead.getEtapa() != Etapa.PREVENTA) {
            throw new NotFoundException(Lead.class, idLead);
        }
        if (lead.getIdEquipo() != null || lead.getIdAsesorAsignado() != null) {
            throw new ConflictException("El lead ya fue asignado y no puede gestionarse desde la bandeja sin equipo");
        }

        Proveedor proveedorOrigen = lead.getProveedorOrigen();
        if (proveedorOrigen == null || proveedorOrigen.getId() == null) {
            throw new BadRequestException(
                    "El lead no tiene un proveedor de origen determinable para la gestion Supervisor GTR",
                    idLead,
                    null
            );
        }
        ProveedorScopeService.Scope scope = proveedorScopeService.resolverScope(AmbitoProveedor.PREVENTA);
        if (scope.restringido() && !scope.proveedorIds().contains(proveedorOrigen.getId())) {
            throw new NotFoundException(Lead.class, idLead);
        }
        proveedorRepository.findByIdAndActivoTrue(proveedorOrigen.getId())
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        return lead;
    }

    // Lead asignado al asesor actual en cualquier etapa: para crear oportunidades y para la
    // tipificación informativa de un lead que sigue gestionándose en otra etapa.
    private Lead obtenerLeadAsignadoDelAsesor(Long idLead) {
        return leadRepository.findByIdAndIdAsesorAsignado(idLead, currentUser.empleadoID())
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
    }

    private Lead obtenerLeadAsignadoEnEtapa(Long idLead, Etapa etapa) {
        Lead lead = leadRepository.findByIdAndIdAsesorAsignadoAndEtapa(idLead, currentUser.empleadoID(), etapa)
                .orElseThrow(() -> new NotFoundException(Lead.class, idLead));
        if (etapa == Etapa.POSTVENTA) {
            postventaAsesorProveedorService.validarLeadVisibleParaUsuarioActual(lead);
        }
        return lead;
    }

    private void validarOfertaComercialVentaObligatoria(LeadOfertaComercialRequest request) {
        if (request == null || request.getIdPlan() == null || request.getIdPlan() <= 0) {
            throw new BadRequestException("Selecciona un plan antes de guardar la oferta comercial");
        }
    }

    private void validarOfertaComercialEditableEnCicloActualVenta(Lead lead) {
        if (ofertaComercialActualizadaEnCicloActualVenta(lead)) {
            throw new ConflictException("La oferta comercial ya fue actualizada en el ciclo actual de VENTA");
        }
    }

    private boolean ofertaComercialActualizadaEnCicloActualVenta(Lead lead) {
        if (lead.getPlan() == null) {
            return false;
        }
        List<Evento> eventos = eventoRepository.findAllByIdLeadOrderByCreatedAtDesc(lead.getId());
        for (Evento evento : eventos) {
            if (evento.getEtapa() != Etapa.VENTA) {
                break;
            }
            if (evento.getAccion() == Accion.ACTUALIZACION_OFERTA_COMERCIAL) {
                return true;
            }
        }
        return false;
    }

    private void reemplazarAdicionales(Lead lead, List<LeadOfertaAdicionalRequest> adicionalesRequest) {
        lead.getAdicionales().clear();

        BigDecimal totalAdicionales = BigDecimal.ZERO;
        if (adicionalesRequest != null) {
            for (LeadOfertaAdicionalRequest adicionalRequest : adicionalesRequest) {
                Adicional adicional = adicionalRepository.findByIdAndActivoTrue(adicionalRequest.getIdAdicional())
                        .orElseThrow(() -> new NotFoundException(Adicional.class, adicionalRequest.getIdAdicional()));
                BigDecimal precioUnitario = adicional.getPrecioUnitario() == null ? BigDecimal.ZERO : adicional.getPrecioUnitario();
                BigDecimal subtotal = precioUnitario.multiply(BigDecimal.valueOf(adicionalRequest.getCantidad()));

                LeadAdicional leadAdicional = LeadAdicional.builder()
                        .lead(lead)
                        .adicional(adicional)
                        .cantidad(adicionalRequest.getCantidad())
                        .precioUnitario(precioUnitario)
                        .subtotal(subtotal)
                        .build();

                lead.getAdicionales().add(leadAdicional);
                totalAdicionales = totalAdicionales.add(subtotal);
            }
        }

        lead.setPrecioAdicionalesSnapshot(totalAdicionales);
        BigDecimal precioPlan = lead.getPrecioPlanSnapshot() == null ? BigDecimal.ZERO : lead.getPrecioPlanSnapshot();
        lead.setPrecioFinal(precioPlan.add(totalAdicionales));
    }

    private void moverAEnGestionSiAplica(Lead lead) {
        if (lead.getEstado() == EstadoSeguimiento.ASIGNADO) {
            lead.setEstado(EstadoSeguimiento.EN_GESTION);
        }
    }

    private void validarEstadoParaContacto(Lead lead) {
        if (lead.getEstado() != EstadoSeguimiento.ASIGNADO
                && lead.getEstado() != EstadoSeguimiento.EN_GESTION) {
            throw new BadRequestException("Solo se puede registrar contacto para leads ASIGNADO o EN_GESTION");
        }
    }

    private Plan obtenerPlanVigente(Long idPlan) {
        Plan plan = planRepository.findByIdAndActivoTrue(idPlan)
                .orElseThrow(() -> new NotFoundException(Plan.class, idPlan));

        LocalDate fechaActual = OperationalDateTime.today();
        boolean vigente = (plan.getVigenciaDesde() == null || !plan.getVigenciaDesde().isAfter(fechaActual))
                && (plan.getVigenciaHasta() == null || !plan.getVigenciaHasta().isBefore(fechaActual));

        if (!vigente) {
            throw new NotFoundException(Plan.class, idPlan);
        }
        return plan;
    }

    private PromocionComercial obtenerPromocionInternaActiva(Long idPromocion, Plan plan, Lead lead) {
        PromocionComercial promocion = promocionComercialRepository.findByIdAndActivoTrue(idPromocion)
                .orElseThrow(() -> new NotFoundException(PromocionComercial.class, idPromocion));

        if (plan == null) {
            throw new BadRequestException("No se puede seleccionar una promocion interna sin plan");
        }
        if (!promocion.getPlanes().isEmpty() && promocion.getPlanes().stream().noneMatch(item -> item.getId().equals(plan.getId()))) {
            throw new BadRequestException(
                    "La promocion interna no aplica al plan seleccionado",
                    null,
                    Map.of(
                            "idPromocion", idPromocion,
                            "idPlan", plan.getId()
                    )
            );
        }
        if (promocion.getProveedor() != null && (plan.getProveedor() == null
                || !promocion.getProveedor().getId().equals(plan.getProveedor().getId()))) {
            Map<String, Object> details = new HashMap<>();
            details.put("idPromocion", idPromocion);
            details.put("idPlan", plan.getId());
            details.put("idProveedorPlan", plan.getProveedor() == null ? null : plan.getProveedor().getId());
            details.put("idProveedorPromocion", promocion.getProveedor().getId());
            throw new BadRequestException(
                    "La promocion interna no pertenece al proveedor del plan",
                    null,
                    details
            );
        }
        validarPromocionAplicaAZonaLead(promocion, lead);
        return promocion;
    }

    private void validarPromocionAplicaAZonaLead(PromocionComercial promocion, Lead lead) {
        if (promocion.getZonas() == null || promocion.getZonas().isEmpty()) {
            return;
        }
        if (lead.getDireccion() == null || leadMapper.trimToNull(lead.getDireccion().getUbigeoDomicilio()) == null) {
            throw new BadRequestException(
                    "La promocion interna requiere ubigeo de domicilio del lead",
                    null,
                    Map.of("idPromocion", promocion.getId())
            );
        }

        Distrito distrito = distritoRepository.findByCodigo(lead.getDireccion().getUbigeoDomicilio())
                .orElseThrow(() -> new BadRequestException(
                        "El ubigeo de domicilio del lead no existe",
                        null,
                        Map.of("ubigeoDomicilio", lead.getDireccion().getUbigeoDomicilio())
                ));

        boolean aplicaEnAlgunaZona = promocion.getZonas().stream().anyMatch(zona -> {
            List<ZonaRegla> reglas = zonaReglaRepository.findByZonaIdAndZonaActivoTrue(zona.getId());
            boolean tieneInclusiones = reglas.stream().anyMatch(regla -> regla.getCriterio() == CriterioZona.INCLUIR);
            boolean coincideExclusion = reglas.stream()
                    .anyMatch(regla -> regla.getCriterio() == CriterioZona.EXCLUIR && coincideReglaZona(regla, distrito));
            if (coincideExclusion) return false;
            boolean coincideInclusion = reglas.stream()
                    .anyMatch(regla -> regla.getCriterio() == CriterioZona.INCLUIR && coincideReglaZona(regla, distrito));
            return !tieneInclusiones || coincideInclusion;
        });

        if (!aplicaEnAlgunaZona) {
            throw new BadRequestException(
                    "La promocion interna no aplica porque el ubigeo del lead no coincide con ninguna zona de la promocion",
                    null,
                    Map.of("idPromocion", promocion.getId(), "ubigeoDomicilio", distrito.getCodigo())
            );
        }
    }

    private boolean coincideReglaZona(ZonaRegla regla, Distrito distrito) {
        return switch (regla.getNivelGeografico()) {
            case DEPARTAMENTO -> distrito.getDepartamento() != null
                    && regla.getGeoId().equals(distrito.getDepartamento().getId());
            case PROVINCIA -> distrito.getProvincia() != null
                    && regla.getGeoId().equals(distrito.getProvincia().getId());
            case DISTRITO -> regla.getGeoId().equals(distrito.getId());
        };
    }

    /** Reutiliza exactamente las reglas de captura completa en el flujo administrativo historico. */
    public void validarPreventaCompletaParaSubsanacion(Lead lead) {
        validarPreventaCompleta(lead);
    }

    private void validarPreventaCompleta(Lead lead) {
        DatosPreventa datosPreventa = lead.getDatosPreventa();
        Direccion direccion = lead.getDireccion();

        validarTextoObligatorio(lead.getPrefijo(), "Falta numero de lead");
        validarTextoObligatorio(lead.getLead(), "Falta numero de lead");

        if (datosPreventa == null) {
            throw new BadRequestException("Faltan datos de preventa");
        }
        if (direccion == null) {
            throw new BadRequestException("Faltan datos de direccion");
        }
        if (lead.getPlan() == null) {
            throw new BadRequestException("Falta seleccionar un plan");
        }

        if (datosPreventa.getTipoDocumento() == null) {
            throw new BadRequestException("Falta tipoDocumento");
        }
        validarTextoObligatorio(datosPreventa.getNumeroDocumentoTitularServicio(), "Falta numeroDocumentoTitularServicio");
        validarTextoObligatorio(datosPreventa.getNombreTitularServicio(), "Falta nombreTitularServicio");
        validarTextoObligatorio(datosPreventa.getCelularRegistro(), "Falta celularRegistro");
        validarTextoObligatorio(datosPreventa.getCelularGrabacion(), "Falta celularGrabacion");
        validarTextoObligatorio(datosPreventa.getCorreo(), "Falta correo");
        if (datosPreventa.getFechaNacimiento() == null) {
            throw new BadRequestException("Falta fechaNacimiento");
        }
        // Parentesco es informativo: algunos proveedores no lo requieren y el modelo admite null.
        validarCamposConfigurablesObligatorios(lead, datosPreventa, direccion);

        validarTextoObligatorio(direccion.getUbigeoDomicilio(), "Falta ubigeoDomicilio");
        if (direccion.getTipoDomicilio() == null) {
            throw new BadRequestException("Falta idTipoDomicilio");
        }
        // tipoVia y via son opcionales: una direccion puede no tener via (opcion "Sin Via" en la UI).
        validarTextoObligatorio(direccion.getDireccion(), "Falta direccion");
        validarTextoObligatorio(direccion.getReferencia(), "Falta referencia");
    }

    private void validarCamposConfigurablesObligatorios(Lead lead, DatosPreventa datosPreventa, Direccion direccion) {
        for (CampoConfigResponse campo : resolverConfigCamposCaptura(lead)) {
            if (!campo.isVisible() || !campo.isRequerido()) {
                continue;
            }
            CampoConfigurable campoConfigurable = campo.getCampo();
            switch (campoConfigurable) {
                case NOMBRE_MADRE -> validarTextoObligatorio(datosPreventa.getNombreMadre(), "Falta nombreMadre");
                case NOMBRE_PADRE -> validarTextoObligatorio(datosPreventa.getNombrePadre(), "Falta nombrePadre");
                case DOC_TITULAR_CELULAR -> validarTextoObligatorio(
                        datosPreventa.getNumeroDocumentoTitularCelularRegistro(),
                        "Falta numeroDocumentoTitularCelularRegistro");
                case NOMBRE_TITULAR_CELULAR -> validarTextoObligatorio(
                        datosPreventa.getNombreTitularCelularRegistro(),
                        "Falta nombreTitularCelularRegistro");
                case PLANO -> validarTextoObligatorio(direccion.getPlano(), "Falta plano");
            }
        }
    }

    private void validarTextoObligatorio(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(message);
        }
    }

    private void notificarCambioLead(String tipo, Lead lead, Etapa etapaAnterior, Long idAsesorAnterior) {
        notificarCambioLead(tipo, lead, etapaAnterior, idAsesorAnterior, false);
    }

    private void notificarCambioLead(
            String tipo, Lead lead, Etapa etapaAnterior, Long idAsesorAnterior, boolean tambienBandejaGtr) {
        leadRealtimeNotifier.publishAfterCommit(LeadRealtimeEvent.builder()
                .tipo(tipo)
                .idLead(lead.getId())
                .etapa(lead.getEtapa())
                .etapaAnterior(etapaAnterior)
                .estado(lead.getEstado())
                .idAsesorAsignado(lead.getIdAsesorAsignado())
                .idAsesorAnterior(idAsesorAnterior)
                .codigoTipificacion(lead.getCodigoTipificacion())
                .codigoSubtipificacion(lead.getCodigoSubtipificacion())
                .occurredAt(OperationalDateTime.now())
                .tambienBandejaGtr(tambienBandejaGtr)
                .build());
    }

    // ── Ranking GTR ──────────────────────────────────────────────────────────

    public List<GtrRankingAsesorResponse> listarRankingGtr(
            LocalDate desde, LocalDate hasta, boolean soloActivos) {
        return listarRankingGtr(desde, hasta, soloActivos, null,
                ModoConteo.GESTIONADOS, OrdenRankingAsesor.PREVENTAS_PERIODO);
    }

    public List<GtrRankingAsesorResponse> listarRankingGtr(
            LocalDate desde, LocalDate hasta, boolean soloActivos, Long idEquipo,
            ModoConteo modo, OrdenRankingAsesor ordenarPor) {

        LocalDate desdeResuelta = OperationalDateTime.resolveDate(desde);
        LocalDate hastaResuelta = hasta == null ? OperationalDateTime.today() : hasta;
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);

        OperationalDateTime.InstantRange rangoPeriodo = new OperationalDateTime.InstantRange(
                OperationalDateTime.dayRange(desdeResuelta).inicio(),
                OperationalDateTime.dayRange(hastaResuelta).fin()
        );
        OperationalDateTime.InstantRange rangoMes =
                OperationalDateTime.monthRange(YearMonth.from(desdeResuelta));

        boolean ingresados = modo == ModoConteo.INGRESADOS;
        Map<Long, GtrRankingAccumulator> acumulados = new HashMap<>();

        eventoRepository.resumirNuevosGestionadosPorAsesorGtr(
                        Accion.TIPIFICACION, Accion.REGISTRO,
                        rangoPeriodo.inicio(), rangoPeriodo.fin(), soloActivos,
                        equipos.filtrar(), equipos.ids())
                .forEach(row -> {
                    GtrRankingAccumulator item = obtenerAcumuladorGtr(acumulados, row.getIdAsesor(), row.getNombreAsesor());
                    item.nuevosGestionadosPeriodo = row.getCantidad();
                });

        eventoRepository.resumirAsignacionesPorAsesorDestinoGtr(
                        Accion.ASIGNACION, ingresados, Accion.REGISTRO,
                        rangoPeriodo.inicio(), rangoPeriodo.fin(), soloActivos,
                        equipos.filtrar(), equipos.ids())
                .forEach(row -> {
                    GtrRankingAccumulator item = obtenerAcumuladorGtr(acumulados, row.getIdAsesor(), row.getNombreAsesor());
                    item.asignadosPeriodo = row.getCantidad();
                });

        eventoRepository.resumirTipificacionesPorAsesorGtr(
                        Accion.TIPIFICACION, ingresados, Accion.REGISTRO,
                        rangoPeriodo.inicio(), rangoPeriodo.fin(), soloActivos,
                        equipos.filtrar(), equipos.ids())
                .forEach(row -> {
                    GtrRankingAccumulator item = obtenerAcumuladorGtr(acumulados, row.getIdAsesor(), row.getNombreAsesor());
                    item.gestionadosPeriodo = row.getCantidad();
                });

        eventoRepository.resumirNuevasOportunidadesPorAsesorGtr(
                        Accion.NUEVA_OPORTUNIDAD, ingresados, Accion.REGISTRO,
                        rangoPeriodo.inicio(), rangoPeriodo.fin(), soloActivos,
                        equipos.filtrar(), equipos.ids())
                .forEach(row -> {
                    GtrRankingAccumulator item = obtenerAcumuladorGtr(acumulados, row.getIdAsesor(), row.getNombreAsesor());
                    item.nuevasOportunidadesPeriodo = row.getCantidad();
                });

        leadRepository.resumirPreventasPorAsesorLeadGtr(
                        ingresados, ACCIONES_INGRESO,
                        rangoPeriodo.inicio(), rangoPeriodo.fin(), soloActivos,
                        equipos.filtrar(), equipos.ids())
                .forEach(row -> {
                    GtrRankingAccumulator item = obtenerAcumuladorGtr(acumulados, row.getIdAsesor(), null);
                    item.preventasPeriodo = row.getCantidad();
                });

        leadRepository.resumirPreventasMensualesPorProveedorLeadGtr(
                        rangoMes.inicio(), rangoMes.fin(), soloActivos,
                        equipos.filtrar(), equipos.ids())
                .forEach(row -> {
                    GtrRankingAccumulator item = obtenerAcumuladorGtr(acumulados, row.getIdAsesor(), null);
                    item.preventasMes += row.getCantidad();
                    item.preventasMesPorProveedor.add(new SupervisorVentasProveedorResumenResponse(
                            row.getIdProveedor(), row.getNombreProveedor(), row.getCantidad()));
                });

        // Solo asesores de ventas/GTR (excluye backoffice/migración/etc.). Un actor entra al ranking
        // sólo si actuó con un rol válido en el período y scope; así no aparece un backoffice aunque
        // haya recibido asignaciones o tipificado leads de PREVENTA.
        Set<Long> asesoresValidos = new HashSet<>(eventoRepository.idsAsesoresRankingGtr(
                ROLES_RANKING_ASESOR_GTR, rangoPeriodo.inicio(), rangoPeriodo.fin(),
                equipos.filtrar(), equipos.ids()));
        acumulados.keySet().retainAll(asesoresValidos);

        resolverNombresAsesoresFaltantes(acumulados);

        Comparator<GtrRankingAccumulator> comparator = ordenarPor == OrdenRankingAsesor.PREVENTAS_MES
                ? Comparator.comparingLong(GtrRankingAccumulator::preventasMes).reversed()
                : Comparator.comparingLong(GtrRankingAccumulator::preventasPeriodo).reversed();

        return acumulados.values().stream()
                .sorted(comparator.thenComparing(GtrRankingAccumulator::nombreAsesorOrdenable))
                .map(GtrRankingAccumulator::toResponse)
                .toList();
    }

    public List<GtrTipificacionCampanaResponse> listarTipificacionesCampanaGtr(
            LocalDate desde, LocalDate hasta, boolean soloActivos) {
        return listarTipificacionesCampanaGtr(desde, hasta, soloActivos, null);
    }

    public List<GtrTipificacionCampanaResponse> listarTipificacionesCampanaGtr(
            LocalDate desde, LocalDate hasta, boolean soloActivos, Long idEquipo) {

        LocalDate desdeResuelta = OperationalDateTime.resolveDate(desde);
        LocalDate hastaResuelta = hasta == null ? OperationalDateTime.today() : hasta;
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);

        OperationalDateTime.InstantRange rangoPeriodo = new OperationalDateTime.InstantRange(
                OperationalDateTime.dayRange(desdeResuelta).inicio(),
                OperationalDateTime.dayRange(hastaResuelta).fin()
        );

        List<CampanaTipificacionCantidadProjection> rows =
                eventoRepository.resumirTipificacionesPorCampanaGtr(
                        Accion.TIPIFICACION, rangoPeriodo.inicio(), rangoPeriodo.fin(), soloActivos,
                        equipos.filtrar(), equipos.ids());

        Map<Long, Long> totalPorCampana = rows.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        CampanaTipificacionCantidadProjection::getIdCampana,
                        java.util.stream.Collectors.summingLong(CampanaTipificacionCantidadProjection::getCantidad)
                ));

        return rows.stream()
                .map(r -> {
                    long total = totalPorCampana.getOrDefault(r.getIdCampana(), 1L);
                    double pct = total > 0 ? Math.round((r.getCantidad() * 1000.0) / total) / 10.0 : 0.0;
                    return new GtrTipificacionCampanaResponse(
                            r.getIdCampana(), r.getNombreCampana(),
                            r.getTipificacion(), r.getSubtipificacion(),
                            r.getCantidad(), pct);
                })
                .sorted(Comparator.comparing(GtrTipificacionCampanaResponse::getNombreCampana,
                                Comparator.nullsLast(String::compareToIgnoreCase))
                        .thenComparingLong(r -> -r.getCantidad()))
                .toList();
    }

    public List<GtrTipificacionRankingResponse> listarTipificacionesRankingGtr(
            LocalDate desde, LocalDate hasta, boolean soloActivos, Long idEquipo,
            ModoConteo modo, CampoTipificacion campo) {
        OperationalDateTime.InstantRange rango = resolverRangoRanking(desde, hasta);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        boolean ingresados = modo == ModoConteo.INGRESADOS;
        ProveedorScopeService.Scope proveedorScope = proveedorScopePreventa();
        List<TipificacionCantidadProjection> rows = switch (campo) {
            case PRIMERA -> eventoRepository.estadoLeadsPorPrimera(
                    ingresados, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids(),
                    proveedorScope.restringido(), proveedorScope.idsParaQuery());
            case ULTIMA -> eventoRepository.estadoLeadsPorUltima(
                    ingresados, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids(),
                    proveedorScope.restringido(), proveedorScope.idsParaQuery());
            case MAYOR -> eventoRepository.estadoLeadsPorMayor(
                    ingresados, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids(),
                    proveedorScope.restringido(), proveedorScope.idsParaQuery());
        };
        long tipificados = rows.stream().mapToLong(TipificacionCantidadProjection::getCantidad).sum();
        long sinTipificar = 0;
        if (ingresados) {
            long totalLeads = eventoRepository.contarLeadsUnicosRegistrados(
                    ACCIONES_INGRESO, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids());
            sinTipificar = totalLeads - tipificados;
        }
        long total = tipificados + Math.max(sinTipificar, 0);

        List<GtrTipificacionRankingResponse> resultado = new ArrayList<>(rows.stream()
                .map(row -> new GtrTipificacionRankingResponse(
                        row.getTipificacion(),
                        row.getCantidad(),
                        calcularPorcentajeRanking(row.getCantidad(), total)
                ))
                .sorted(Comparator.comparingLong(GtrTipificacionRankingResponse::getCantidad).reversed()
                        .thenComparing(GtrTipificacionRankingResponse::getCodigoTipificacion,
                                Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList());
        if (sinTipificar > 0) {
            resultado.add(new GtrTipificacionRankingResponse(
                    "SIN_TIPIFICAR", sinTipificar, calcularPorcentajeRanking(sinTipificar, total)));
        }
        return resultado;
    }

    public List<GtrSubtipificacionRankingResponse> listarSubtipificacionesRankingGtr(
            String codigoTipificacion,
            LocalDate desde,
            LocalDate hasta,
            boolean soloActivos,
            Long idEquipo,
            ModoConteo modo,
            CampoTipificacion campo
    ) {
        if (codigoTipificacion == null || codigoTipificacion.isBlank()) {
            throw new BadRequestException("Selecciona una tipificación para ver su detalle.");
        }
        OperationalDateTime.InstantRange rango = resolverRangoRanking(desde, hasta);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        // Detalle de subtipificaciones del mismo modo/campo que el diagrama de tipificaciones: leads
        // distintos cuyo campo de tipificacion es la tipi elegida, desglosados por su subtipi del campo.
        boolean ingresados = modo == ModoConteo.INGRESADOS;
        String tipi = codigoTipificacion.trim();
        List<SubtipificacionCantidadProjection> rows = switch (campo) {
            case PRIMERA -> leadRepository.resumirSubtipiRankingGtrPrimera(
                    ingresados, Accion.REGISTRO, tipi, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids());
            case ULTIMA -> leadRepository.resumirSubtipiRankingGtrUltima(
                    ingresados, Accion.REGISTRO, tipi, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids());
            case MAYOR -> leadRepository.resumirSubtipiRankingGtrMayor(
                    ingresados, Accion.REGISTRO, tipi, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids());
        };
        long total = rows.stream().mapToLong(SubtipificacionCantidadProjection::getCantidad).sum();

        return rows.stream()
                .map(row -> new GtrSubtipificacionRankingResponse(
                        "SIN_SUBTIPIFICACION".equals(row.getSubtipificacion())
                                ? "Sin subtipificación"
                                : row.getSubtipificacion(),
                        row.getCantidad(),
                        calcularPorcentajeRanking(row.getCantidad(), total)
                ))
                .sorted(Comparator.comparingLong(GtrSubtipificacionRankingResponse::getCantidad).reversed()
                        .thenComparing(GtrSubtipificacionRankingResponse::getCodigoSubtipificacion,
                                Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    /**
     * RESUMEN DIARIO del DASHBOARD de PREVENTA: las 4 tablas del reporte diario en un solo payload.
     * Reutiliza las métricas ya existentes (leads del día por equipo, ranking de asesores, ranking de
     * tipificaciones) y añade el desglose subtipificación × campaña (tabla 4). Todo acotado al
     * {@code idEquipo} pedido (o al scope del usuario si es null).
     */
    public ResumenDiarioResponse obtenerResumenDiario(
            Long idEquipo, ModoConteo modo, CampoTipificacion campo, LocalDate desde, LocalDate hasta) {

        ResumenIngresosGestionResponse ingresosGestion =
                construirIngresosGestion(idEquipo, campo, desde, hasta);

        ResumenRankingResponse ranking = construirRankingResumen(idEquipo, modo, desde, hasta);

        CampoTipificacion campoEstadoLeads = campoEstadoLeads(campo);
        List<GtrTipificacionRankingResponse> estadoLeads =
                listarTipificacionesRankingGtr(desde, hasta, true, idEquipo, modo, campoEstadoLeads);

        List<ResumenSubtipCampanaCeldaResponse> gestionCampana =
                construirGestionSubtipCampana(idEquipo, modo, campo, desde, hasta);

        return new ResumenDiarioResponse(ingresosGestion, ranking, estadoLeads, gestionCampana);
    }

    /**
     * Desglose por hora de eventos TIPIFICACION de PREVENTA. Cada lead aporta como máximo una fila
     * por hora: la tipificación más reciente de esa hora, con el id del evento como desempate.
     */
    public List<TipificacionesPorHoraResponse> obtenerTipificacionesPorHora(Long idEquipo, LocalDate dia) {
        LocalDate diaResuelto = OperationalDateTime.resolveDate(dia);
        OperationalDateTime.InstantRange rango = OperationalDateTime.dayRange(diaResuelto);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        ProveedorScopeService.Scope proveedorScope = proveedorScopePreventa();

        long incompletas = eventoRepository.contarTipificacionesIncompletasPorHora(
                rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids(),
                proveedorScope.restringido(), proveedorScope.idsParaQuery());
        if (incompletas > 0) {
            throw new BadRequestException(
                    "No se pudo generar el desglose porque existe un registro de tipificación incompleto.");
        }

        Map<Integer, List<TipificacionPorHoraSegmentoResponse>> segmentosPorHora = new LinkedHashMap<>();
        for (Object[] fila : eventoRepository.resumirTipificacionesPorHora(
                rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids(),
                proveedorScope.restringido(), proveedorScope.idsParaQuery())) {
            int hora = ((Number) fila[0]).intValue();
            String codigo = ((String) fila[1]).trim();
            long cantidad = ((Number) fila[2]).longValue();
            segmentosPorHora.computeIfAbsent(hora, ignored -> new ArrayList<>())
                    .add(new TipificacionPorHoraSegmentoResponse(codigo, cantidad, 0));
        }

        return segmentosPorHora.entrySet().stream()
                .map(entrada -> {
                    long total = entrada.getValue().stream()
                            .mapToLong(TipificacionPorHoraSegmentoResponse::cantidad)
                            .sum();
                    List<TipificacionPorHoraSegmentoResponse> segmentos = entrada.getValue().stream()
                            .map(segmento -> new TipificacionPorHoraSegmentoResponse(
                                    segmento.codigoTipificacion(),
                                    segmento.cantidad(),
                                    calcularPorcentajeHora(segmento.cantidad(), total)))
                            .toList();
                    return new TipificacionesPorHoraResponse(entrada.getKey(), total, segmentos);
                })
                .toList();
    }

    private double calcularPorcentajeHora(long cantidad, long total) {
        return total > 0 ? Math.round((cantidad * 10000.0) / total) / 100.0 : 0.0;
    }

    /** Detalle de todas las preventas de la cohorte seleccionada en el resumen diario. */
    public List<PreventaDetalleResponse> obtenerPreventasDetalle(
            Long idEquipo, ModoConteo modo, CampoTipificacion campo, LocalDate desde, LocalDate hasta) {
        return obtenerPreventasDetalle(idEquipo, modo, campo, desde, hasta, false);
    }

    /** Detalle de las preventas de la cohorte que alcanzaron el hito financiero válido. */
    public List<PreventaDetalleResponse> obtenerValidasDetalle(
            Long idEquipo, ModoConteo modo, CampoTipificacion campo, LocalDate desde, LocalDate hasta) {
        return obtenerPreventasDetalle(idEquipo, modo, campo, desde, hasta, true);
    }

    private List<PreventaDetalleResponse> obtenerPreventasDetalle(
            Long idEquipo, ModoConteo modo, CampoTipificacion campo, LocalDate desde, LocalDate hasta,
            boolean soloValidas) {
        OperationalDateTime.InstantRange rango = resolverRangoRanking(desde, hasta);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);

        List<Object[]> filas = modo == ModoConteo.GESTIONADOS
                ? leadEtapaResumenRepository.preventasDetalleGestionadasPorMerito(
                        Etapa.PREVENTA, "PREVENTA", campo.name(), rango.inicio(), rango.fin(),
                        Accion.TIPIFICACION, Etapa.VENTA,
                        FinanzasCampanaQueryRepository.CODIGOS_PREVENTA,
                        soloValidas,
                        equipos.filtrar(), equipos.ids())
                : leadEtapaResumenRepository.preventasDetalleIngresadasPorMerito(
                        ACCIONES_INGRESO, Etapa.PREVENTA, "PREVENTA", campo.name(), rango.inicio(), rango.fin(),
                        Accion.TIPIFICACION, Etapa.VENTA,
                        FinanzasCampanaQueryRepository.CODIGOS_PREVENTA,
                        soloValidas,
                        equipos.filtrar(), equipos.ids());

        // Cada fila representa el evento PREVENTA seleccionado por el campo solicitado.
        // Columnas: [idLead, lead, usermeta, numeroDocumento, nombreCompleto, nombreAsesor,
        // tipificadoAt, nombreCampana, estadoFinanciero].
        Map<Long, PreventaDetalleResponse> porLead = new LinkedHashMap<>();
        for (Object[] fila : filas) {
            Long idLead = (Long) fila[0];
            porLead.putIfAbsent(idLead, new PreventaDetalleResponse(
                    idLead, (String) fila[1], (String) fila[2], (String) fila[3], (String) fila[4],
                    (String) fila[5], (Instant) fila[6], (String) fila[7], (String) fila[8]));
        }
        return porLead.values().stream()
                .sorted(Comparator.comparing(PreventaDetalleResponse::tipificadoAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public List<ResumenRankingAsesorDetalleResponse> obtenerRankingAsesorDetalle(
            Long idEquipo, Long idAsesor, boolean grupoOjt, ModoConteo modo, LocalDate desde, LocalDate hasta) {
        if (!grupoOjt && idAsesor == null) {
            throw new BadRequestException("Selecciona un asesor para ver el detalle del ranking.");
        }
        OperationalDateTime.InstantRange rango = resolverRangoRanking(desde, hasta);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        boolean ingresados = modo == ModoConteo.INGRESADOS;

        Map<Long, ResumenRankingAsesorDetalleResponse> porLead = new LinkedHashMap<>();
        eventoRepository.detalleRankingAsignadosGtr(
                        idAsesor, grupoOjt, Accion.ASIGNACION, Accion.TIPIFICACION, ingresados, Accion.REGISTRO,
                        rango.inicio(), rango.fin(), true, equipos.filtrar(), equipos.ids())
                .forEach(row -> porLead.put(row.idLead(), row));

        leadRepository.detalleRankingPreventasGtr(
                        idAsesor, grupoOjt, ingresados, ACCIONES_INGRESO, Accion.REGISTRO,
                        Accion.ASIGNACION, Accion.TIPIFICACION, rango.inicio(), rango.fin(),
                        true, equipos.filtrar(), equipos.ids())
                .forEach(row -> porLead.merge(row.idLead(), row, this::fusionarDetalleRanking));

        return porLead.values().stream()
                .sorted(Comparator.comparing(ResumenRankingAsesorDetalleResponse::fechaIngresoAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private ResumenRankingAsesorDetalleResponse fusionarDetalleRanking(
            ResumenRankingAsesorDetalleResponse actual,
            ResumenRankingAsesorDetalleResponse entrante) {
        return new ResumenRankingAsesorDetalleResponse(
                actual.idLead(),
                actual.fechaIngresoAt() != null ? actual.fechaIngresoAt() : entrante.fechaIngresoAt(),
                maxInstant(actual.fechaUltimaAsignacionAt(), entrante.fechaUltimaAsignacionAt()),
                actual.lead(),
                actual.usermeta(),
                actual.codigoTipificacionAsesor() != null ? actual.codigoTipificacionAsesor() : entrante.codigoTipificacionAsesor(),
                actual.codigoSubtipificacionAsesor() != null ? actual.codigoSubtipificacionAsesor() : entrante.codigoSubtipificacionAsesor(),
                maxInstant(actual.fechaGestionAsesorAt(), entrante.fechaGestionAsesorAt()),
                actual.asignado() || entrante.asignado(),
                actual.preventa() || entrante.preventa());
    }

    public List<ResumenEstadoLeadDetalleResponse> obtenerEstadoLeadsDetalle(
            Long idEquipo, String codigoTipificacion, ModoConteo modo, CampoTipificacion campo,
            LocalDate desde, LocalDate hasta) {
        String codigo = codigoTipificacion == null ? "" : codigoTipificacion.trim();
        if (codigo.isBlank()) {
            throw new BadRequestException("Selecciona una tipificacion para ver el detalle.");
        }
        CampoTipificacion campoEstadoLeads = campoEstadoLeads(campo);
        OperationalDateTime.InstantRange rango = resolverRangoRanking(desde, hasta);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        boolean ingresados = modo == ModoConteo.INGRESADOS;
        ProveedorScopeService.Scope proveedorScope = proveedorScopePreventa();

        if ("SIN_TIPIFICAR".equalsIgnoreCase(codigo)) {
            if (!ingresados) {
                return List.of();
            }
            List<Object[]> filas = eventoRepository.detalleEstadoLeadsSinTipificar(
                    rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids(),
                    proveedorScope.restringido(), proveedorScope.idsParaQuery());
            return filas.stream()
                    .map(f -> new ResumenEstadoLeadDetalleResponse(
                            ((Number) f[0]).longValue(),
                            (Instant) f[1],
                            (String) f[2], (String) f[3], (String) f[4],
                            null, null, null,
                            (String) f[5], (Instant) f[6]))
                    .sorted(Comparator.comparing(ResumenEstadoLeadDetalleResponse::fechaIngresoAt,
                            Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
        }

        List<Object[]> filas = switch (campoEstadoLeads) {
            case PRIMERA -> eventoRepository.detalleEstadoLeadsPorPrimera(
                    codigo, ingresados, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids(),
                    proveedorScope.restringido(), proveedorScope.idsParaQuery());
            case ULTIMA -> eventoRepository.detalleEstadoLeadsPorUltima(
                    codigo, ingresados, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids(),
                    proveedorScope.restringido(), proveedorScope.idsParaQuery());
            case MAYOR -> eventoRepository.detalleEstadoLeadsPorMayor(
                    codigo, ingresados, rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids(),
                    proveedorScope.restringido(), proveedorScope.idsParaQuery());
        };
        return filas.stream()
                .map(f -> new ResumenEstadoLeadDetalleResponse(
                        ((Number) f[0]).longValue(),
                        (Instant) f[1],
                        (String) f[2], (String) f[3], (String) f[4],
                        (String) f[5],
                        (String) f[6],
                        (Instant) f[7],
                        (String) f[8],
                        (Instant) f[9]))
                .sorted(Comparator.comparing(ResumenEstadoLeadDetalleResponse::fechaIngresoAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private CampoTipificacion campoEstadoLeads(CampoTipificacion campo) {
        return campo;
    }

    private Instant maxInstant(Instant left, Instant right) {
        if (left == null) {
            return right;
        }
        if (right == null) {
            return left;
        }
        return left.isAfter(right) ? left : right;
    }

    /**
     * Tabla 1: cada cohorte conserva su total y desglosa PREVENTA en preventas, completas y válidas.
     * Evento determina qué tipificación/subtipificación ocurrió en el período; Lead.etapa determina
     * si esa preventa ya es válida. Las métricas históricas de leads del día siguen aportando los
     * denominadores de ingresados y gestionados.
     */
    private ResumenIngresosGestionResponse construirIngresosGestion(
            Long idEquipo, CampoTipificacion campo, LocalDate desde, LocalDate hasta) {
        List<LeadsDiariosMetricasEquipoResponse> ingresados =
                eventoService.obtenerMetricasRegistrosDiariosPorEquipo(desde, hasta, campo, ModoConteo.INGRESADOS);
        List<LeadsDiariosMetricasEquipoResponse> gestionados =
                eventoService.obtenerMetricasRegistrosDiariosPorEquipo(desde, hasta, campo, ModoConteo.GESTIONADOS);
        List<ResumenPreventaMetricasEquipoResponse> preventasIngresadas =
                eventoService.obtenerResumenPreventaPorEquipo(desde, hasta, campo, ModoConteo.INGRESADOS);
        List<ResumenPreventaMetricasEquipoResponse> preventasGestionadas =
                eventoService.obtenerResumenPreventaPorEquipo(desde, hasta, campo, ModoConteo.GESTIONADOS);

        long ingresosTotal = 0;
        for (LeadsDiariosMetricasEquipoResponse m : ingresados) {
            if (idEquipo == null || idEquipo.equals(m.idEquipo())) {
                ingresosTotal += m.leadsUnicos();
            }
        }
        long gestionTotal = 0;
        for (LeadsDiariosMetricasEquipoResponse m : gestionados) {
            if (idEquipo == null || idEquipo.equals(m.idEquipo())) {
                gestionTotal += m.gestionados();
            }
        }

        long[] ingresosDesglose = sumarDesglosePreventa(preventasIngresadas, idEquipo);
        long[] gestionDesglose = sumarDesglosePreventa(preventasGestionadas, idEquipo);
        return new ResumenIngresosGestionResponse(
                ingresosTotal,
                ingresosDesglose[0],
                ingresosDesglose[1],
                ingresosDesglose[2],
                gestionTotal,
                gestionDesglose[0],
                gestionDesglose[1],
                gestionDesglose[2]);
    }

    /** Devuelve [preventas, completas, validas] dentro del equipo o scope resuelto. */
    private long[] sumarDesglosePreventa(
            List<ResumenPreventaMetricasEquipoResponse> filas, Long idEquipo) {
        long preventas = 0;
        long completas = 0;
        long validas = 0;
        for (ResumenPreventaMetricasEquipoResponse fila : filas) {
            if (idEquipo == null || idEquipo.equals(fila.idEquipo())) {
                preventas += fila.preventas();
                completas += fila.completas();
                validas += fila.validas();
            }
        }
        return new long[] {preventas, completas, validas};
    }

    /**
     * Tabla 2: ranking acotado por asesor (total de asignaciones + válidas) con los actores OJT
     * colapsados en una sola fila, ya que OJT no es un usuario individual. El resumen no restringe
     * el ranking a asesores con leads actualmente en PREVENTA: el mérito pertenece a la venta válida
     * aunque el asesor ya no conserve una asignación pendiente en esa etapa.
     */
    private ResumenRankingResponse construirRankingResumen(
            Long idEquipo, ModoConteo modo, LocalDate desde, LocalDate hasta) {
        List<GtrRankingAsesorResponse> base = listarRankingGtr(
                desde, hasta, false, idEquipo, modo, OrdenRankingAsesor.PREVENTAS_PERIODO);

        OperationalDateTime.InstantRange rango = resolverRangoRanking(desde, hasta);
        RankingEquipoScope equipos = resolverEquiposRanking(idEquipo);
        Set<Long> ojtIds = new HashSet<>(eventoRepository.idsActoresPorRolGtr(
                "OJT", rango.inicio(), rango.fin(), equipos.filtrar(), equipos.ids()));

        long totalValidas = 0;
        long ojtAsignaciones = 0;
        long ojtPreventas = 0;
        boolean hayOjt = false;
        List<ResumenAsesorResponse> filas = new ArrayList<>();
        for (GtrRankingAsesorResponse r : base) {
            totalValidas += r.getPreventasPeriodo();
            if (r.getIdAsesor() != null && ojtIds.contains(r.getIdAsesor())) {
                hayOjt = true;
                ojtAsignaciones += r.getAsignadosPeriodo();
                ojtPreventas += r.getPreventasPeriodo();
            } else {
                filas.add(new ResumenAsesorResponse(
                        r.getIdAsesor(), r.getNombreAsesor(),
                        r.getAsignadosPeriodo(), r.getPreventasPeriodo()));
            }
        }
        if (hayOjt) {
            filas.add(new ResumenAsesorResponse(null, "OJT", ojtAsignaciones, ojtPreventas));
        }
        filas.sort(Comparator.comparingLong(ResumenAsesorResponse::validas).reversed()
                .thenComparing(Comparator.comparingLong(ResumenAsesorResponse::totalAsignaciones).reversed())
                .thenComparing(a -> a.nombreAsesor() == null ? "" : a.nombreAsesor(),
                        String.CASE_INSENSITIVE_ORDER));
        return new ResumenRankingResponse(totalValidas, filas);
    }

    /**
     * Tabla 4: subtipificación × campaña en PREVENTA (misma semántica de modo/campo que "gestión por
     * campaña", pero a nivel de subtipificación). Devuelve celdas; el frontend pivota, ordena por más
     * usada y deriva %. El orden de la tipificación se resuelve desde el catálogo del equipo.
     */
    private List<ResumenSubtipCampanaCeldaResponse> construirGestionSubtipCampana(
            Long idEquipo, ModoConteo modo, CampoTipificacion campo, LocalDate desde, LocalDate hasta) {
        LocalDate desdeResuelto = OperationalDateTime.resolveDate(desde);
        LocalDate hastaResuelto = OperationalDateTime.resolveDate(hasta);
        if (hastaResuelto.isBefore(desdeResuelto)) {
            throw new BadRequestException("La fecha de inicio no puede ser posterior a la fecha final");
        }
        Instant inicio = OperationalDateTime.startOfDay(desdeResuelto);
        Instant fin = OperationalDateTime.endExclusiveOfDay(hastaResuelto);

        boolean ingresados = modo == ModoConteo.INGRESADOS;
        ProveedorScopeService.Scope proveedorScope = proveedorScopePreventa();
        List<Object[]> filas = switch (campo) {
            case PRIMERA -> eventoRepository.subtipCampanaPorPrimera(
                    ingresados, inicio, fin, proveedorScope.restringido(), proveedorScope.idsParaQuery());
            case ULTIMA -> eventoRepository.subtipCampanaPorUltima(
                    ingresados, inicio, fin, proveedorScope.restringido(), proveedorScope.idsParaQuery());
            case MAYOR -> eventoRepository.subtipCampanaPorMayor(
                    ingresados, inicio, fin, proveedorScope.restringido(), proveedorScope.idsParaQuery());
        };

        Map<String, Integer> ordenPorTipi = ordenTipificacionesPreventa(idEquipo);

        return filas.stream()
                .filter(f -> idEquipo == null || idEquipo.equals(((Number) f[0]).longValue()))
                .map(f -> {
                    String codTipi = (String) f[3];
                    return new ResumenSubtipCampanaCeldaResponse(
                            ((Number) f[0]).longValue(),
                            f[1] == null ? null : ((Number) f[1]).longValue(),
                            (String) f[2],
                            codTipi,
                            codTipi == null ? null : ordenPorTipi.get(codTipi),
                            (String) f[4],
                            ((Number) f[5]).longValue());
                })
                .toList();
    }

    /** Mapa código de tipificación → orden, del catálogo PREVENTA del proveedor fallback del equipo. */
    private Map<String, Integer> ordenTipificacionesPreventa(Long idEquipo) {
        if (idEquipo == null) {
            return Map.of();
        }
        Proveedor proveedor = obtenerProveedorFallbackEntidadDeEquipo(idEquipo);
        if (proveedor == null) {
            return Map.of();
        }
        Map<String, Integer> orden = new HashMap<>();
        for (Tipificacion t : tipificacionRepository.findByMatrizEtapaAndMatrizProveedorIdOrderByOrdenAsc(
                Etapa.PREVENTA, proveedor.getId())) {
            orden.put(t.getCodigo(), t.getOrden());
        }
        return orden;
    }

    private OperationalDateTime.InstantRange resolverRangoRanking(LocalDate desde, LocalDate hasta) {
        LocalDate desdeResuelta = OperationalDateTime.resolveDate(desde);
        LocalDate hastaResuelta = hasta == null ? OperationalDateTime.today() : hasta;
        if (desdeResuelta.isAfter(hastaResuelta)) {
            throw new BadRequestException("La fecha de inicio no puede ser posterior a la fecha final.");
        }
        return new OperationalDateTime.InstantRange(
                OperationalDateTime.dayRange(desdeResuelta).inicio(),
                OperationalDateTime.dayRange(hastaResuelta).fin()
        );
    }

    private RankingEquipoScope resolverEquiposRanking(Long idEquipoSolicitado) {
        // Si el request vino en modo BACKOFFICE, el proveedorFilter del interceptor manda incluso si
        // el usuario dual heredo permisos globales desde POSTVENTA.
        if (esBackofficeAcotadoPorProveedor()) {
            return new RankingEquipoScope(false, List.of(-1L));
        }
        // PREVENTA (SUPERVISOR_GTR): el proveedorOrigenFilter acota las queries de entidades;
        // las queries nativas reciben el mismo scope explícitamente. No se valida acceso por
        // equipo sino que se filtra directamente por el solicitado.
        if (proveedorScopeService.ambitoActual() == AmbitoProveedor.PREVENTA) {
            return idEquipoSolicitado != null
                    ? new RankingEquipoScope(true, List.of(idEquipoSolicitado))
                    : new RankingEquipoScope(false, List.of(-1L));
        }
        if (currentUser.tieneVisibilidadGlobalEquipos()) {
            return idEquipoSolicitado == null
                    ? new RankingEquipoScope(false, List.of(-1L))
                    : new RankingEquipoScope(true, List.of(idEquipoSolicitado));
        }

        List<Long> equiposUsuario = currentUser.equipos();
        if (equiposUsuario == null || equiposUsuario.isEmpty()) {
            return new RankingEquipoScope(true, List.of(-1L));
        }
        if (idEquipoSolicitado != null && !equiposUsuario.contains(idEquipoSolicitado)) {
            throw new UnauthorizedException("No tienes acceso al equipo seleccionado.");
        }
        return idEquipoSolicitado == null
                ? new RankingEquipoScope(true, equiposUsuario)
                : new RankingEquipoScope(true, List.of(idEquipoSolicitado));
    }

    private ProveedorScopeService.Scope proveedorScopePreventa() {
        if (proveedorScopeService.ambitoActual() != AmbitoProveedor.PREVENTA) {
            return ProveedorScopeService.Scope.sinRestriccion();
        }
        return proveedorScopeService.resolverScope(AmbitoProveedor.PREVENTA);
    }

    private RankingEquipoScope resolverEquipoSupervisorSeleccionado(Long idEquipoSolicitado) {
        List<Long> equiposUsuario = currentUser.equipos();
        if (idEquipoSolicitado == null
                || equiposUsuario == null
                || equiposUsuario.isEmpty()
                || !equiposUsuario.contains(idEquipoSolicitado)) {
            throw new UnauthorizedException("No tienes acceso al equipo seleccionado.");
        }
        return new RankingEquipoScope(true, List.of(idEquipoSolicitado));
    }

    private RankingEquipoScope resolverEquiposActuales() {
        // BACKOFFICE acotado por proveedor: el proveedorFilter ya acota; no se filtra por equipo.
        if (esBackofficeAcotadoPorProveedor()) {
            return new RankingEquipoScope(false, List.of(-1L));
        }
        if (currentUser.tieneVisibilidadGlobalEquipos()) {
            return new RankingEquipoScope(false, List.of(-1L));
        }
        List<Long> equiposUsuario = currentUser.equipos();
        if (equiposUsuario == null || equiposUsuario.isEmpty()) {
            return new RankingEquipoScope(true, List.of(-1L));
        }
        return new RankingEquipoScope(true, equiposUsuario);
    }

    // Coincide con EquipoFilterInterceptor: un BACKOFFICE con proveedores asignados queda acotado por el
    // proveedorFilter (Hibernate), por lo que las queries de bandeja NO deben filtrar además por equipo.
    // Con ambito explicito, incluso un scope vacio debe ganar para evitar que permisos globales heredados
    // abran la bandeja.
    private boolean esBackofficeAcotadoPorProveedor() {
        if (proveedorScopeService.ambitoActual() != AmbitoProveedor.BACKOFFICE) {
            return false;
        }
        ProveedorScopeService.Scope scope = proveedorScopeService.resolverScope(AmbitoProveedor.BACKOFFICE);
        return true;
    }

    private ProveedorScopeService.Scope resolverProveedoresBandeja(Long idProveedorSolicitado) {
        ProveedorScopeService.Scope scope = proveedorScopeService.resolverScopeActual();
        if (scope.restringido()) {
            if (idProveedorSolicitado != null && !scope.proveedorIds().contains(idProveedorSolicitado)) {
                throw new UnauthorizedException("No tienes acceso al proveedor seleccionado.");
            }
            return idProveedorSolicitado != null
                    ? new ProveedorScopeService.Scope(true, Set.of(idProveedorSolicitado), Set.of())
                    : scope;
        }
        if (idProveedorSolicitado != null) {
            return new ProveedorScopeService.Scope(true, Set.of(idProveedorSolicitado), Set.of());
        }
        return scope;
    }

    private double calcularPorcentajeRanking(long cantidad, long total) {
        return total > 0 ? Math.round((cantidad * 1000.0) / total) / 10.0 : 0.0;
    }

    private record RankingEquipoScope(boolean filtrar, List<Long> ids) { }

    private GtrRankingAccumulator obtenerAcumuladorGtr(
            Map<Long, GtrRankingAccumulator> acumulados, Long idAsesor, String nombreAsesor) {
        GtrRankingAccumulator item = acumulados.computeIfAbsent(idAsesor, k -> new GtrRankingAccumulator(idAsesor));
        if (item.nombreAsesor == null && nombreAsesor != null && !nombreAsesor.isBlank()) {
            item.nombreAsesor = nombreAsesor;
        }
        return item;
    }

    // Algunos asesores entran al ranking solo por su preventa (id leido del Lead) y aun no tienen
    // nombre desde los conteos de gestion. Se resuelve el nombre denormalizado en una sola consulta.
    private void resolverNombresAsesoresFaltantes(Map<Long, GtrRankingAccumulator> acumulados) {
        List<Long> idsSinNombre = acumulados.values().stream()
                .filter(item -> item.nombreAsesor == null || item.nombreAsesor.isBlank())
                .map(item -> item.idAsesor)
                .filter(id -> id != null)
                .toList();
        if (idsSinNombre.isEmpty()) {
            return;
        }

        for (Object[] fila : eventoRepository.resolverNombresActores(idsSinNombre)) {
            Long idActor = (Long) fila[0];
            String nombre = (String) fila[1];
            GtrRankingAccumulator item = acumulados.get(idActor);
            if (item != null && nombre != null && !nombre.isBlank()) {
                item.nombreAsesor = nombre;
            }
        }
    }

    private static final class GtrRankingAccumulator {
        private final Long idAsesor;
        private String nombreAsesor;
        private long nuevosGestionadosPeriodo;
        private long asignadosPeriodo;
        private long gestionadosPeriodo;
        private long nuevasOportunidadesPeriodo;
        private long preventasPeriodo;
        private long preventasMes;
        private final List<SupervisorVentasProveedorResumenResponse> preventasMesPorProveedor = new ArrayList<>();

        private GtrRankingAccumulator(Long idAsesor) {
            this.idAsesor = idAsesor;
        }

        private long gestionadosPeriodo() { return gestionadosPeriodo; }
        private long preventasPeriodo() { return preventasPeriodo; }
        private long preventasMes() { return preventasMes; }
        private String nombreAsesorOrdenable() { return nombreAsesor == null ? "" : nombreAsesor; }

        private GtrRankingAsesorResponse toResponse() {
            List<SupervisorVentasProveedorResumenResponse> proveedores = preventasMesPorProveedor.stream()
                    .sorted(Comparator.comparing(SupervisorVentasProveedorResumenResponse::getNombreProveedor,
                            Comparator.nullsLast(String::compareToIgnoreCase)))
                    .toList();
            return new GtrRankingAsesorResponse(
                    idAsesor, nombreAsesor,
                    nuevosGestionadosPeriodo, asignadosPeriodo, gestionadosPeriodo,
                    nuevasOportunidadesPeriodo, preventasPeriodo, preventasMes, proveedores);
        }
    }

    private ResumenSupervisorVentasAccumulator obtenerAcumulador(
            Map<Long, ResumenSupervisorVentasAccumulator> acumulados,
            Long idAsesor,
            String nombreAsesor
    ) {
        ResumenSupervisorVentasAccumulator item = acumulados.computeIfAbsent(
                idAsesor,
                key -> new ResumenSupervisorVentasAccumulator(idAsesor)
        );
        if (item.nombreAsesor == null && nombreAsesor != null && !nombreAsesor.isBlank()) {
            item.nombreAsesor = nombreAsesor;
        }
        return item;
    }

    private record MisPreventaResumenEtapaRow(
            LeadEtapaResumen resumenPreventa,
            Lead lead,
            Instant fechaVista,
            LocalDate fechaInstalacion,
            Instant fechaUltimaGestionVenta
    ) { }
    private record IntentoVentaResultado(Evento evento, Etapa etapaDestino) { }
    private record ResultadoTipificacion(Tipificacion tipificacion, Subtipificacion subtipificacion, boolean convertida) { }

    private static final class ResumenSupervisorVentasAccumulator {
        private final Long idAsesor;
        private String nombreAsesor;
        private long asignadosActuales;
        private long gestionadosHoy;
        private long preventasHoy;
        private long preventasMes;
        private final List<SupervisorVentasProveedorResumenResponse> preventasMesPorProveedor = new ArrayList<>();

        private ResumenSupervisorVentasAccumulator(Long idAsesor) {
            this.idAsesor = idAsesor;
        }

        private Long idAsesor() {
            return idAsesor;
        }

        private String nombreAsesorOrdenable() {
            return nombreAsesor == null ? "" : nombreAsesor;
        }

        private SupervisorVentasResumenResponse toResponse() {
            List<SupervisorVentasProveedorResumenResponse> proveedores = preventasMesPorProveedor.stream()
                    .sorted(Comparator.comparing(SupervisorVentasProveedorResumenResponse::getNombreProveedor,
                            Comparator.nullsLast(String::compareToIgnoreCase)))
                    .toList();

            return new SupervisorVentasResumenResponse(
                    idAsesor,
                    nombreAsesor,
                    asignadosActuales,
                    gestionadosHoy,
                    preventasHoy,
                    preventasMes,
                    proveedores
            );
        }
    }
}
