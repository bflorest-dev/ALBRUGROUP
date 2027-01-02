package pe.albrugroup.lead_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.entity.CalendarioFacturacionPostventa;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.DatosPreventa;
import pe.albrugroup.lead_service.entity.EncuestaPostventa;
import pe.albrugroup.lead_service.entity.EntregaCredencialPlataforma;
import pe.albrugroup.lead_service.entity.Lead;
import pe.albrugroup.lead_service.entity.LeadEtapaResumen;
import pe.albrugroup.lead_service.entity.LeadAdicional;
import pe.albrugroup.lead_service.entity.PeriodoFacturacionPostventa;
import pe.albrugroup.lead_service.entity.Plataforma;
import pe.albrugroup.lead_service.entity.enums.Accion;
import pe.albrugroup.lead_service.entity.enums.EstadoClientePostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoCredencialPlataforma;
import pe.albrugroup.lead_service.entity.enums.EstadoCredencialesPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoEntregaCredencial;
import pe.albrugroup.lead_service.entity.enums.EstadoPagoPeriodoPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoPlataformaDigitalLead;
import pe.albrugroup.lead_service.entity.enums.EstadoServicioPostventa;
import pe.albrugroup.lead_service.entity.enums.Etapa;
import pe.albrugroup.lead_service.entity.request.PageRequest;
import pe.albrugroup.lead_service.entity.response.LeadPostventaBandejaResponse;
import pe.albrugroup.lead_service.entity.response.LeadPostventaBusquedaResponse;
import pe.albrugroup.lead_service.entity.response.PageResponse;
import pe.albrugroup.lead_service.entity.response.CortePostventaResponse;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.repository.CalendarioFacturacionPostventaRepository;
import pe.albrugroup.lead_service.repository.EncuestaPostventaRepository;
import pe.albrugroup.lead_service.repository.EntregaCredencialPlataformaRepository;
import pe.albrugroup.lead_service.repository.EventoRepository;
import pe.albrugroup.lead_service.repository.LeadRepository;
import pe.albrugroup.lead_service.repository.LeadEtapaResumenRepository;
import pe.albrugroup.lead_service.repository.PeriodoFacturacionPostventaRepository;

import java.time.LocalDate;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PostventaBandejaService {

    private static final Pattern USERMETA_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{1,255}$");

    private final CalendarioFacturacionPostventaRepository calendarioRepository;
    private final EncuestaPostventaRepository encuestaRepository;
    private final EntregaCredencialPlataformaRepository entregaCredencialRepository;
    private final EventoRepository eventoRepository;
    private final LeadEtapaResumenRepository leadEtapaResumenRepository;
    private final LeadRepository leadRepository;
    private final PeriodoFacturacionPostventaRepository periodoRepository;
    private final PaginationService paginationService;
    private final PostventaAsesorProveedorService postventaAsesorProveedorService;
    private final CiclosPostventaService ciclosPostventaService;

    private static final Set<String> BANDEJA_SORT_FIELDS = Set.of(
            "fechaInstalacion", "createdAt", "updatedAt", "mesCorteBase"
    );

    private static final List<Accion> ACCIONES_GESTION_POSTVENTA = List.of(
            Accion.CONTACTO,
            Accion.TIPIFICACION,
            Accion.ASIGNACION
    );

    private static final LocalDate FECHA_MIN = LocalDate.of(1970, 1, 1);
    private static final LocalDate FECHA_MAX = LocalDate.of(2999, 12, 31);

    public List<CortePostventaResponse> listarCortes() {
        ProveedorScopeService.Scope scope = postventaAsesorProveedorService.resolverScopeActual();
        if (scope.vacio()) {
            return List.of();
        }
        return scope.restringido()
                ? calendarioRepository.listarCortesPostventaPorProveedores(
                        Etapa.POSTVENTA, scope.idsParaQuery(), scope.nombresParaQuery())
                : calendarioRepository.listarCortesPostventa(Etapa.POSTVENTA);
    }

    public PageResponse<LeadPostventaBandejaResponse> listarBandeja(
            PageRequest pageRequest,
            LocalDate mesCorteBase,
            Integer numeroCorteBase,
            String buscar,
            List<EstadoClientePostventa> estadoCliente,
            List<EstadoCredencialesPostventa> estadoCredenciales,
            List<EstadoPagoPeriodoPostventa> estadoPago,
            List<EstadoServicioPostventa> estadoServicio,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            Integer ciclo,
            LocalDate fechaGestion,
            boolean agruparPorRecibo
    ) {
        Pageable pageable = conDesempateEstable(
                paginationService.toPageable(normalizarOrden(pageRequest), BANDEJA_SORT_FIELDS));
        ProveedorScopeService.Scope scope = postventaAsesorProveedorService.resolverScopeActual();
        if (scope.vacio()) {
            return PageResponse.from(Page.empty(pageable));
        }

        if (mesCorteBase != null || numeroCorteBase != null) {
            if (mesCorteBase == null || numeroCorteBase == null
                    || mesCorteBase.getDayOfMonth() != 1 || (numeroCorteBase != 1 && numeroCorteBase != 2)) {
                throw new BadRequestException("El corte requiere el primer dia del mes y numero 1 o 2");
            }
            ciclosPostventaService.validarFiltroCorteWin();
        }

        if (ciclo != null) {
            ciclosPostventaService.validarCiclo(ciclo);
            if (mesCorteBase != null || numeroCorteBase != null) {
                throw new BadRequestException("Elige ciclo o corte; no combines ambos filtros");
            }
            // Un ciclo reúne varias cohortes: este orden mantiene los grupos de recibo
            // contiguos en todo el resultado, antes de paginar.
            if (!agruparPorRecibo) {
                pageable = org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                        Sort.by(Sort.Order.desc("fechaInstalacion"), Sort.Order.desc("id")));
            }
        }

        String buscarNorm = normalizarBusqueda(buscar);
        if (agruparPorRecibo) {
            Sort orden = org.springframework.data.jpa.domain.JpaSort.unsafe(Sort.Direction.ASC,
                    CiclosPostventaService.ordenRecibos(OperationalDateTime.resolveDate(fechaGestion)))
                    .and(pageable.getSort());
            pageable = org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), orden);
        }
        // Una búsqueda concreta tiene prioridad sobre el periodo temporal de la bandeja. El
        // backend también protege esta regla para consumidores que llamen al endpoint directamente.
        boolean busquedaActiva = !buscarNorm.isBlank();
        LocalDate desde = busquedaActiva ? FECHA_MIN : (fechaDesde != null ? fechaDesde : FECHA_MIN);
        LocalDate hasta = busquedaActiva ? FECHA_MAX : (fechaHasta != null ? fechaHasta : FECHA_MAX);

        Page<CalendarioFacturacionPostventa> calendarios = listarCalendarios(
                busquedaActiva ? null : mesCorteBase, busquedaActiva ? null : numeroCorteBase,
                buscarNorm, desde, hasta, pageable, scope,
                estadoCliente, estadoCredenciales, estadoPago, estadoServicio,
                busquedaActiva ? null : ciclo
        );

        List<Long> leadIds = calendarios.getContent().stream()
                .map(CalendarioFacturacionPostventa::getLead)
                .map(Lead::getId)
                .toList();

        Map<Long, EncuestaPostventa> ultimasEncuestas = obtenerUltimasEncuestas(leadIds);
        Map<Long, LeadEtapaResumen> asesoresVentas = obtenerAsesoresVentas(leadIds);
        Map<Long, EstadoPlataformaDigitalLead> estadosPlataforma = resolverEstadosPlataforma(leadIds);
        Map<Long, PeriodoFacturacionPostventa> periodosVigentes = obtenerPeriodosVigentes(leadIds);
        Map<Long, UltimaGestion> ultimasGestiones = obtenerUltimasGestiones(leadIds);

        LocalDate referencia = OperationalDateTime.resolveDate(fechaGestion);
        Page<LeadPostventaBandejaResponse> responsePage = calendarios.map(calendario -> {
            LeadPostventaBandejaResponse fila = toResponse(
                calendario,
                ultimasEncuestas.get(calendario.getLead().getId()),
                asesoresVentas.get(calendario.getLead().getId()),
                estadosPlataforma.getOrDefault(calendario.getLead().getId(), EstadoPlataformaDigitalLead.NO_ENTREGADA),
                periodosVigentes.get(calendario.getLead().getId()),
                ultimasGestiones.get(calendario.getLead().getId())
            );
            var ventana = CiclosPostventaService.ventana(calendario, referencia);
            fila.setNumeroReciboGestion(ventana.numeroRecibo());
            fila.setFechaVencimientoGestion(ventana.vencimiento());
            return fila;
        });

        return PageResponse.from(responsePage);
    }

    private static boolean hasElements(List<?> list) {
        return list != null && !list.isEmpty();
    }

    private String normalizarBusqueda(String buscar) {
        if (buscar == null || buscar.isBlank()) return "";
        return buscar.trim();
    }

    public LeadPostventaBusquedaResponse buscarLead(String buscar) {
        BusquedaPostventaFiltro filtro = resolverBusquedaPostventa(buscar);
        if (!filtro.buscando()) {
            return LeadPostventaBusquedaResponse.builder()
                    .existe(false)
                    .mensajeUsuario("Escribe el lead, documento o @usermeta que quieres buscar.")
                    .build();
        }

        List<Lead> encontrados = filtro.buscarPorUsermeta()
                ? leadRepository.buscarPorUsermeta(filtro.valor())
                : leadRepository.buscarPorLeadODocumento(filtro.valor());
        if (encontrados.isEmpty()) {
            return LeadPostventaBusquedaResponse.builder()
                    .existe(false)
                    .mensajeUsuario("No encontramos ese lead, documento o @usermeta en el sistema.")
                    .build();
        }

        List<Lead> visiblesPostventa = encontrados.stream()
                .filter(this::esEtapaOperativaPostventa)
                .filter(postventaAsesorProveedorService::esLeadVisibleParaUsuarioActual)
                .toList();
        if (!visiblesPostventa.isEmpty()) {
            return construirRespuestaBusquedaPostventa(visiblesPostventa);
        }

        Lead leadVisibleFueraPostventa = encontrados.stream()
                .filter(postventaAsesorProveedorService::esLeadVisibleParaUsuarioActual)
                .findFirst()
                .orElse(null);
        if (leadVisibleFueraPostventa != null && !esEtapaOperativaPostventa(leadVisibleFueraPostventa)) {
            return LeadPostventaBusquedaResponse.builder()
                    .existe(true)
                    .etapaActual(leadVisibleFueraPostventa.getEtapa())
                    .mensajeUsuario("El lead existe, pero actualmente esta en etapa " + leadVisibleFueraPostventa.getEtapa() + ".")
                    .build();
        }

        return LeadPostventaBusquedaResponse.builder()
                .existe(false)
                .mensajeUsuario("No encontramos ese lead, documento o @usermeta en tu alcance de Postventa.")
                .build();
    }

    private boolean esEtapaOperativaPostventa(Lead lead) {
        return lead != null && (lead.getEtapa() == Etapa.POSTVENTA || lead.getEtapa() == Etapa.COBRANZA);
    }

    private LeadPostventaBusquedaResponse construirRespuestaBusquedaPostventa(List<Lead> leads) {
        List<CalendarioFacturacionPostventa> calendarios = leads.stream()
                .map(Lead::getId)
                .map(idLead -> calendarioRepository.findWithLeadByLeadId(idLead).orElse(null))
                .filter(java.util.Objects::nonNull)
                .toList();
        if (calendarios.isEmpty()) {
            Lead lead = leads.get(0);
            return LeadPostventaBusquedaResponse.builder()
                    .existe(true)
                    .etapaActual(lead.getEtapa())
                    .mensajeUsuario("El lead esta en " + lead.getEtapa() + ", pero aun no tiene calendario de Postventa.")
                    .build();
        }

        List<Long> leadIds = calendarios.stream()
                .map(CalendarioFacturacionPostventa::getLead)
                .map(Lead::getId)
                .toList();
        Map<Long, EncuestaPostventa> ultimasEncuestas = obtenerUltimasEncuestas(leadIds);
        Map<Long, LeadEtapaResumen> asesoresVentas = obtenerAsesoresVentas(leadIds);
        Map<Long, EstadoPlataformaDigitalLead> estadosPlataforma = resolverEstadosPlataforma(leadIds);
        Map<Long, PeriodoFacturacionPostventa> periodosVigentes = obtenerPeriodosVigentes(leadIds);
        Map<Long, UltimaGestion> ultimasGestiones = obtenerUltimasGestiones(leadIds);
        List<LeadPostventaBandejaResponse> coincidencias = calendarios.stream()
                .map(calendario -> {
                    Long idLead = calendario.getLead().getId();
                    return toResponse(
                            calendario,
                            ultimasEncuestas.get(idLead),
                            asesoresVentas.get(idLead),
                            estadosPlataforma.getOrDefault(idLead, EstadoPlataformaDigitalLead.NO_ENTREGADA),
                            periodosVigentes.get(idLead),
                            ultimasGestiones.get(idLead)
                    );
                })
                .toList();
        Lead leadPrincipal = calendarios.get(0).getLead();
        LeadPostventaBandejaResponse filaPrincipal = coincidencias.get(0);
        return LeadPostventaBusquedaResponse.builder()
                .existe(true)
                .etapaActual(leadPrincipal.getEtapa())
                .soloLectura(leadPrincipal.getEtapa() == Etapa.COBRANZA)
                .lead(coincidencias.size() == 1 ? filaPrincipal : null)
                .coincidencias(coincidencias)
                .mensajeUsuario(coincidencias.size() > 1
                        ? "Encontramos " + coincidencias.size() + " oportunidades en Postventa. Elige cual gestionar."
                        : null)
                .build();
    }

    private BusquedaPostventaFiltro resolverBusquedaPostventa(String buscar) {
        String valor = buscar == null ? null : buscar.trim();
        if (valor == null || valor.isBlank()) {
            return new BusquedaPostventaFiltro(false, false, null);
        }

        boolean buscarPorUsermeta = valor.startsWith("@");
        if (buscarPorUsermeta) {
            String usermeta = valor.replaceAll("\\s+", "").replaceFirst("^@+", "");
            if (usermeta.isBlank()) {
                throw new BadRequestException("El usermeta es obligatorio");
            }
            if (!USERMETA_PATTERN.matcher(usermeta).matches()) {
                throw new BadRequestException("El usermeta solo puede contener letras, numeros, punto, guion o guion bajo");
            }
            return new BusquedaPostventaFiltro(true, true, usermeta);
        }

        String normalizado = valor.replaceAll("\\D+", "");
        if (normalizado.isBlank()) {
            throw new BadRequestException("El lead, documento o usermeta es obligatorio");
        }
        return new BusquedaPostventaFiltro(true, false, normalizado);
    }

    private record BusquedaPostventaFiltro(
            boolean buscando,
            boolean buscarPorUsermeta,
            String valor
    ) {
    }

    private Page<CalendarioFacturacionPostventa> listarCalendarios(
            LocalDate mesCorteBase,
            Integer numeroCorteBase,
            String buscar,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            Pageable pageable,
            ProveedorScopeService.Scope scope,
            List<EstadoClientePostventa> estadoCliente,
            List<EstadoCredencialesPostventa> estadoCredenciales,
            List<EstadoPagoPeriodoPostventa> estadoPago,
            List<EstadoServicioPostventa> estadoServicio,
            Integer ciclo
    ) {
        // Los semaforos se filtran en la query (antes de paginar) para que totalElements y
        // totalPages reflejen todas las coincidencias, no solo las de la pagina actual.
        boolean porCorte = mesCorteBase != null && numeroCorteBase != null;
        boolean filtrarCliente = hasElements(estadoCliente);
        return calendarioRepository.listarBandejaPostventa(
                Etapa.POSTVENTA,
                ciclo != null,
                ciclo == null ? -1 : ciclo,
                porCorte,
                porCorte ? mesCorteBase : FECHA_MIN,
                porCorte ? numeroCorteBase : -1,
                scope.restringido(),
                scope.idsParaQuery(),
                scope.nombresParaQuery(),
                buscar,
                fechaDesde,
                fechaHasta,
                filtrarCliente,
                filtrarCliente ? estadoCliente : List.of(EstadoClientePostventa.ACTIVO),
                filtrarCliente && estadoCliente.contains(EstadoClientePostventa.ACTIVO),
                hasElements(estadoCredenciales),
                nombresFiltro(estadoCredenciales),
                hasElements(estadoPago),
                nombresFiltro(estadoPago),
                hasElements(estadoServicio),
                nombresFiltro(estadoServicio),
                OperationalDateTime.today(),
                pageable
        );
    }

    /**
     * fechaInstalacion (y los otros campos de orden) tienen muchos empates; sin un desempate unico
     * Postgres puede devolver la misma fila en dos paginas y omitir otra.
     */
    private static Pageable conDesempateEstable(Pageable pageable) {
        Sort sort = pageable.getSort();
        if (sort.getOrderFor("id") != null) {
            return pageable;
        }
        Sort.Direction direccion = sort.stream().findFirst().map(Sort.Order::getDirection).orElse(Sort.Direction.DESC);
        return org.springframework.data.domain.PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize(), sort.and(Sort.by(direccion, "id")));
    }

    private static List<String> nombresFiltro(List<? extends Enum<?>> valores) {
        if (!hasElements(valores)) {
            return List.of("__SIN_FILTRO__");
        }
        return valores.stream().map(Enum::name).distinct().toList();
    }

    private PageRequest normalizarOrden(PageRequest request) {
        if (!"createdAt".equals(request.getSortBy())) {
            return request;
        }
        return PageRequest.builder()
                .pageNumber(request.getPageNumber())
                .pageSize(request.getPageSize())
                .sortBy("fechaInstalacion")
                .direction("desc")
                .build();
    }

    private Map<Long, EncuestaPostventa> obtenerUltimasEncuestas(Collection<Long> leadIds) {
        if (leadIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, EncuestaPostventa> porLead = new HashMap<>();
        for (EncuestaPostventa encuesta : encuestaRepository.listarUltimasPorLeadIds(leadIds)) {
            porLead.put(encuesta.getLead().getId(), encuesta);
        }
        return porLead;
    }

    private Map<Long, LeadEtapaResumen> obtenerAsesoresVentas(Collection<Long> leadIds) {
        if (leadIds.isEmpty()) {
            return Map.of();
        }
        return leadEtapaResumenRepository.findByIdLeadInAndEtapa(leadIds, Etapa.PREVENTA).stream()
                .collect(Collectors.toMap(LeadEtapaResumen::getIdLead, resumen -> resumen));
    }

    private Map<Long, EstadoPlataformaDigitalLead> resolverEstadosPlataforma(Collection<Long> leadIds) {
        if (leadIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<EntregaCredencialPlataforma>> entregasPorLead = new HashMap<>();
        for (EntregaCredencialPlataforma entrega : entregaCredencialRepository.listarPorLeadIds(leadIds)) {
            entregasPorLead.computeIfAbsent(entrega.getLead().getId(), ignored -> new java.util.ArrayList<>())
                    .add(entrega);
        }

        Map<Long, EstadoPlataformaDigitalLead> estados = new HashMap<>();
        for (Map.Entry<Long, List<EntregaCredencialPlataforma>> entry : entregasPorLead.entrySet()) {
            EntregaCredencialPlataforma ultima = entry.getValue().stream()
                    .max(Comparator.comparing(
                            EntregaCredencialPlataforma::getCreatedAt,
                            Comparator.nullsLast(Comparator.naturalOrder())
                    ))
                    .orElse(null);
            estados.put(entry.getKey(), resolverEstadoPlataforma(ultima));
        }
        return estados;
    }

    private Map<Long, PeriodoFacturacionPostventa> obtenerPeriodosVigentes(Collection<Long> leadIds) {
        if (leadIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, PeriodoFacturacionPostventa> porLead = new HashMap<>();
        for (PeriodoFacturacionPostventa periodo : periodoRepository.findByLeadIdInOrderByLeadIdAscNumeroPeriodoDesc(leadIds)) {
            porLead.putIfAbsent(periodo.getLead().getId(), periodo);
        }
        return porLead;
    }

    private EstadoPlataformaDigitalLead resolverEstadoPlataforma(EntregaCredencialPlataforma entrega) {
        if (entrega == null) {
            return EstadoPlataformaDigitalLead.NO_ENTREGADA;
        }
        if (entrega.getEstado() == EstadoEntregaCredencial.CANCELADA) {
            return EstadoPlataformaDigitalLead.CANCELADA;
        }
        if (entrega.getEstado() == EstadoEntregaCredencial.REEMPLAZADA) {
            return EstadoPlataformaDigitalLead.REEMPLAZADA;
        }
        if (entrega.getEstado() == EstadoEntregaCredencial.EXPIRADA) {
            return EstadoPlataformaDigitalLead.EXPIRADA;
        }
        if (entrega.getCredencial() != null) {
            EstadoCredencialPlataforma estadoCredencial = entrega.getCredencial().getEstado();
            if (estadoCredencial == EstadoCredencialPlataforma.EXPIRADA) {
                return EstadoPlataformaDigitalLead.EXPIRADA;
            }
            if (estadoCredencial == EstadoCredencialPlataforma.SUSPENDIDA) {
                return EstadoPlataformaDigitalLead.SUSPENDIDA;
            }
        }
        return EstadoPlataformaDigitalLead.ACTIVA;
    }

    private Map<Long, UltimaGestion> obtenerUltimasGestiones(Collection<Long> leadIds) {
        if (leadIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, UltimaGestion> porLead = new HashMap<>();
        for (Object[] row : eventoRepository.listarUltimaGestionPorLeadIdsEtapaYAcciones(
                leadIds,
                Etapa.POSTVENTA,
                ACCIONES_GESTION_POSTVENTA
        )) {
            porLead.put((Long) row[0], new UltimaGestion((String) row[1], (Instant) row[2]));
        }
        return porLead;
    }

    private LeadPostventaBandejaResponse toResponse(
            CalendarioFacturacionPostventa calendario,
            EncuestaPostventa ultimaEncuesta,
            LeadEtapaResumen resumenPreventa,
            EstadoPlataformaDigitalLead estadoPlataforma,
            PeriodoFacturacionPostventa periodoVigente,
            UltimaGestion ultimaGestion
    ) {
        Lead lead = calendario.getLead();
        DatosPreventa datos = lead.getDatosPreventa();
        var ventana = CiclosPostventaService.ventana(calendario, OperationalDateTime.today());
        return LeadPostventaBandejaResponse.builder()
                .idLead(lead.getId())
                .etapa(lead.getEtapa())
                .fechaInstalacion(calendario.getFechaInstalacion())
                .tipoDocumento(datos == null ? null : datos.getTipoDocumento())
                .numeroDocumento(datos == null
                        ? lead.getNumeroDocumentoTitularServicioSnapshot()
                        : datos.getNumeroDocumentoTitularServicio())
                .customerId(lead.getCustomerId())
                .lead(lead.getLead())
                .codigoTipificacionActual(lead.getCodigoTipificacion())
                .codigoSubtipificacionActual(lead.getCodigoSubtipificacion())
                .comentario(lead.getComentario())
                .comentarioPreventa(lead.getComentarioPreventa())
                .comentarioValidaciones(lead.getComentarioValidaciones())
                .comentarioSeguimiento(lead.getComentarioSeguimiento())
                .nombreCliente(datos == null ? null : datos.getNombreTitularServicio())
                .telefonoRegistro(datos == null ? null : datos.getCelularRegistro())
                .nombreAsesorVentas(resumenPreventa == null ? null : resumenPreventa.getNombreAsesorMerito())
                .proveedor(calendario.getProveedorSnapshot())
                .plan(calendario.getPlanSnapshot())
                .montoPlanSnapshot(calendario.getMontoPlanSnapshot())
                .adicionales(resolverAdicionalesLabel(lead))
                .mesCorteBase(calendario.getMesCorteBase())
                .numeroCorteBase(calendario.getNumeroCorteBase())
                .corteCorregido(calendario.getCorteCorregido())
                .fechaCorreccionCorte(calendario.getFechaCorreccionCorte())
                .idPlataformaDigitalOfrecida(obtenerIdPlataformaDigitalOfrecida(lead))
                .plataformaDigitalOfrecida(obtenerNombrePlataformaDigitalOfrecida(lead))
                .estadoCliente(resolverEstadoCliente(lead.getEstadoClientePostventa()))
                .estadoCredenciales(resolverEstadoCredenciales(lead, estadoPlataforma))
                .estadoPago(resolverEstadoPago(periodoVigente))
                .estadoServicio(resolverEstadoServicio(ultimaEncuesta))
                .estadoPlataformaDigital(estadoPlataforma)
                .estadoExpediente(lead.getEstadoExpediente())
                .numeroPeriodoVigente(periodoVigente == null ? null : periodoVigente.getNumeroPeriodo())
                .ciclo(CiclosPostventaService.ciclo(calendario))
                .numeroReciboGestion(ventana.numeroRecibo())
                .fechaVencimientoGestion(ventana.vencimiento())
                .fechaVencimientoEstimado(periodoVigente == null ? null : periodoVigente.getFechaVencimientoEstimado())
                .fechaVencimientoConfirmado(periodoVigente == null ? null : periodoVigente.getFechaVencimientoConfirmado())
                .ultimoGestor(ultimaGestion == null ? null : ultimaGestion.nombreGestor())
                .ultimaGestion(ultimaGestion == null ? null : ultimaGestion.fechaGestion())
                .build();
    }

    private EstadoClientePostventa resolverEstadoCliente(EstadoClientePostventa estadoCliente) {
        return estadoCliente == null ? EstadoClientePostventa.ACTIVO : estadoCliente;
    }

    private EstadoCredencialesPostventa resolverEstadoCredenciales(
            Lead lead,
            EstadoPlataformaDigitalLead estadoPlataforma
    ) {
        if (lead.getPlataformaDigitalOfrecida() == null) {
            return EstadoCredencialesPostventa.NO_REQUIERE;
        }
        if (estadoPlataforma == null || estadoPlataforma == EstadoPlataformaDigitalLead.NO_ENTREGADA) {
            return EstadoCredencialesPostventa.PENDIENTES;
        }
        if (estadoPlataforma == EstadoPlataformaDigitalLead.ACTIVA) {
            return EstadoCredencialesPostventa.ENTREGADAS;
        }
        return EstadoCredencialesPostventa.PENDIENTES;
    }

    private Long obtenerIdPlataformaDigitalOfrecida(Lead lead) {
        Plataforma plataforma = lead.getPlataformaDigitalOfrecida();
        return plataforma == null ? null : plataforma.getId();
    }

    private String obtenerNombrePlataformaDigitalOfrecida(Lead lead) {
        Plataforma plataforma = lead.getPlataformaDigitalOfrecida();
        return plataforma == null ? null : plataforma.getNombre();
    }

    private EstadoPagoPeriodoPostventa resolverEstadoPago(PeriodoFacturacionPostventa periodo) {
        if (periodo == null) {
            return EstadoPagoPeriodoPostventa.POR_EMITIR;
        }
        if (periodo.getEstado() == EstadoPeriodoFacturacionPostventa.CERRADO_PAGO_CLIENTE
                || periodo.getEstado() == EstadoPeriodoFacturacionPostventa.CERRADO_PAGO_EMPRESA) {
            return EstadoPagoPeriodoPostventa.PAGADA;
        }
        if (periodo.getEstado() == EstadoPeriodoFacturacionPostventa.CERRADO_BAJA
                || periodo.getEstado() == EstadoPeriodoFacturacionPostventa.CERRADO_BAJA_ADEUDO) {
            return EstadoPagoPeriodoPostventa.VENCIDA;
        }

        LocalDate hoy = OperationalDateTime.today();
        LocalDate fechaEmision = periodo.getFechaEmisionConfirmada() != null
                ? periodo.getFechaEmisionConfirmada()
                : periodo.getFechaEmisionEstimada();
        LocalDate fechaVencimiento = periodo.getFechaVencimientoConfirmado() != null
                ? periodo.getFechaVencimientoConfirmado()
                : periodo.getFechaVencimientoEstimado();

        if (fechaVencimiento != null && hoy.isAfter(fechaVencimiento)) {
            return EstadoPagoPeriodoPostventa.VENCIDA;
        }
        if (fechaEmision != null && hoy.isBefore(fechaEmision)) {
            return EstadoPagoPeriodoPostventa.POR_EMITIR;
        }
        return EstadoPagoPeriodoPostventa.PENDIENTE_PAGO;
    }

    private EstadoServicioPostventa resolverEstadoServicio(EncuestaPostventa encuesta) {
        if (encuesta == null || encuesta.getCalificacion() == null) {
            return EstadoServicioPostventa.SIN_CALIFICAR;
        }
        if (encuesta.getCalificacion() <= 6) {
            return EstadoServicioPostventa.INSATISFECHO;
        }
        if (encuesta.getCalificacion() <= 8) {
            return EstadoServicioPostventa.SATISFECHO;
        }
        return EstadoServicioPostventa.MUY_SATISFECHO;
    }

    private String resolverAdicionalesLabel(Lead lead) {
        Set<LeadAdicional> adicionales = lead.getAdicionales();
        if (adicionales == null || adicionales.isEmpty()) {
            return null;
        }
        return adicionales.stream()
                .map(la -> la.getAdicional().getNombre())
                .filter(nombre -> nombre != null && !nombre.isBlank())
                .sorted()
                .collect(Collectors.joining(", "));
    }

    private record UltimaGestion(String nombreGestor, Instant fechaGestion) {
    }
}
