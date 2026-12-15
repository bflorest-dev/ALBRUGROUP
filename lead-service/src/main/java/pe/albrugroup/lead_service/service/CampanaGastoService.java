package pe.albrugroup.lead_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.Campana;
import pe.albrugroup.lead_service.entity.GastoCampana;
import pe.albrugroup.lead_service.entity.request.ActualizarGastoCampanaRequest;
import pe.albrugroup.lead_service.entity.request.CampanaGastoRequest;
import pe.albrugroup.lead_service.entity.response.CampanaGastoCampanaResumenResponse;
import pe.albrugroup.lead_service.entity.response.CampanaGastoRegistroEstadoResponse;
import pe.albrugroup.lead_service.entity.response.CampanaGastoRegistroResponse;
import pe.albrugroup.lead_service.entity.response.CampanaGastoResponse;
import pe.albrugroup.lead_service.entity.response.CampanaGastoResumenDiarioResponse;
import pe.albrugroup.lead_service.entity.response.CampanaGastoResumenMensualResponse;
import pe.albrugroup.lead_service.entity.response.CampanaGastoResumenPeriodoResponse;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.exception.NotFoundException;
import pe.albrugroup.lead_service.repository.CampanaRepository;
import pe.albrugroup.lead_service.repository.FinanzasCampanaQueryRepository;
import pe.albrugroup.lead_service.repository.FinanzasCampanaQueryRepository.ClicCampana;
import pe.albrugroup.lead_service.repository.FinanzasCampanaQueryRepository.ConversionAtribuida;
import pe.albrugroup.lead_service.repository.GastoCampanaRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Gasto de campaña y embudo de Finanzas.
 *
 * <p>De {@code gasto_campana} se leen solo los datos que se reportan a mano: costo, leads de Meta y
 * {@code reportedAt}. Clics, preventas y ventas se calculan EN VIVO con {@link FinanzasCampanaQueryRepository}
 * (plan reworks/63): una preventa que ocurre días después del clic aparece sin recargar el gasto.</p>
 *
 * <p>Ventanas: un registro intradía cuenta de 00:00 a su {@code reportedAt} (comparable con lo que Meta
 * informó en ese momento). Los cierres diarios de un periodo y todos los resúmenes cuentan el día completo,
 * para que la suma de los días cuadre con el total. Las campañas con clics pero sin gasto cargado aparecen
 * con costo 0.</p>
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CampanaGastoService {

    private final GastoCampanaRepository registroRepository;
    private final CampanaRepository campanaRepository;
    private final FinanzasCampanaQueryRepository finanzasRepository;

    @Transactional
    public CampanaGastoResponse registrarGasto(Long idCampana, CampanaGastoRequest request) {
        Campana campana = obtenerCampanaActivaParaRegistro(idCampana);
        validarReportedAt(campana, request.getReportedAt());
        validarOrdenYLeads(idCampana, request.getReportedAt(), request.getLeadsReportados());

        GastoCampana registro = GastoCampana.builder()
                .campana(campana)
                .leadsReportados(request.getLeadsReportados())
                .costoTotal(request.getCostoTotal())
                .reportedAt(request.getReportedAt())
                .build();
        GastoCampana guardado = registroRepository.saveAndFlush(registro);
        return toRegistroResponse(guardado, metricasIntradia(guardado));
    }

    @Transactional
    public CampanaGastoResponse actualizarGasto(
            Long idCampana,
            Long idGasto,
            ActualizarGastoCampanaRequest request
    ) {
        Campana campana = obtenerCampanaActivaParaRegistro(idCampana);
        GastoCampana registro = registroRepository.findByIdAndCampanaId(idGasto, idCampana)
                .orElseThrow(() -> new NotFoundException(GastoCampana.class, idGasto));
        GastoCampana ultimo = ultimoRegistroDelDia(idCampana, registro.getReportedAt().toLocalDate());
        if (!Objects.equals(ultimo.getId(), registro.getId())) {
            throw new BadRequestException("Solo se puede editar el ultimo gasto del dia.");
        }

        registro.setCampana(campana);
        registro.setLeadsReportados(request.getLeadsReportados());
        registro.setCostoTotal(request.getCostoTotal());
        validarLeadsContraRegistroAnterior(idCampana, registro);
        GastoCampana guardado = registroRepository.saveAndFlush(registro);
        return toRegistroResponse(guardado, metricasIntradia(guardado));
    }

    public CampanaGastoRegistroEstadoResponse obtenerEstadoRegistro(Long idCampana, LocalDate fecha) {
        Campana campana = obtenerCampanaActiva(idCampana);
        LocalDate fechaTrabajo = resolverFecha(fecha);
        RangoFechas rango = rangoDia(fechaTrabajo);
        GastoCampana ultimo = registroRepository
                .findTopByCampanaIdAndReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtDescIdDesc(
                        idCampana, rango.inicio(), rango.fin())
                .orElse(null);
        LocalDate fechaMinima = campana.getCreatedAt() == null
                ? null
                : OperationalDateTime.toOperationalDate(campana.getCreatedAt());
        return CampanaGastoRegistroEstadoResponse.builder()
                .esPrimerRegistroDelDia(ultimo == null)
                .fechaMinima(fechaMinima)
                .fechaMaxima(OperationalDateTime.today())
                .ultimoReportedAt(ultimo == null ? null : ultimo.getReportedAt())
                .build();
    }

    public List<CampanaGastoResponse> listarRegistrosDia(Long idCampana, LocalDate fecha) {
        obtenerCampanaActiva(idCampana);
        RangoFechas rango = rangoDia(resolverFecha(fecha));
        List<GastoCampana> registros = registroRepository
                .findByCampanaIdAndReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtAscIdAsc(
                        idCampana, rango.inicio(), rango.fin());
        if (registros.isEmpty()) {
            return List.of();
        }
        Embudo embudo = cargarEmbudo(rango, null, idCampana);
        return registros.stream()
                .map(registro -> toRegistroResponse(registro, embudo.hastaReporte(registro)))
                .toList();
    }

    public List<CampanaGastoResponse> listarCierresDiariosPeriodo(
            Long idCampana, LocalDate fechaDesde, LocalDate fechaHasta) {
        obtenerCampanaActiva(idCampana);
        validarPeriodo(fechaDesde, fechaHasta);
        if (fechaDesde.equals(fechaHasta)) {
            return listarRegistrosDia(idCampana, fechaDesde);
        }
        RangoFechas rango = rangoPeriodo(fechaDesde, fechaHasta);
        Map<LocalDate, GastoCampana> cierres = ultimosPorDia(registroRepository
                .findByCampanaIdAndReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtAscIdAsc(
                        idCampana, rango.inicio(), rango.fin()));
        if (cierres.isEmpty()) {
            return List.of();
        }
        Embudo embudo = cargarEmbudo(rango, null, idCampana);
        // Cierre = dia completo, para que la suma de los cierres cuadre con el resumen del periodo.
        return cierres.entrySet().stream()
                .map(cierre -> toRegistroResponse(cierre.getValue(),
                        embudo.de(idCampana, rangoDia(cierre.getKey()))))
                .toList();
    }

    public CampanaGastoResumenDiarioResponse obtenerResumenDiarioCampana(Long idCampana, LocalDate fecha) {
        Campana campana = obtenerCampanaActiva(idCampana);
        LocalDate fechaTrabajo = resolverFecha(fecha);
        RangoFechas rango = rangoDia(fechaTrabajo);
        List<GastoCampana> registros = registroRepository
                .findByCampanaIdAndReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtAscIdAsc(
                        idCampana, rango.inicio(), rango.fin());
        Metricas metricas = cargarEmbudo(rango, null, idCampana).de(idCampana);
        return resumenDiario(campana, fechaTrabajo, resumenPeriodoCampana(campana, registros, metricas));
    }

    public CampanaGastoResumenDiarioResponse obtenerResumenDiarioGlobal(LocalDate fecha) {
        return obtenerResumenDiarioGlobal(fecha, null);
    }

    public CampanaGastoResumenDiarioResponse obtenerResumenDiarioGlobal(LocalDate fecha, Long idProveedor) {
        LocalDate fechaTrabajo = resolverFecha(fecha);
        Globales globales = resumenesGlobales(rangoDia(fechaTrabajo), idProveedor);
        List<CampanaGastoCampanaResumenResponse> campanas = globales.campanas();
        return CampanaGastoResumenDiarioResponse.builder()
                .fecha(fechaTrabajo)
                .leadsReportados(totalLeads(campanas))
                .leadsReales(totalLeadsReales(campanas))
                .leadsUnicos(globales.leadsUnicos())
                .cantidadPreventas(totalPreventas(campanas))
                .cantidadVentas(totalVentas(campanas))
                .costoTotal(totalCosto(campanas))
                .ultimoReportedAt(ultimoReportedAt(campanas))
                .campanas(campanas)
                .build();
    }

    public CampanaGastoResumenMensualResponse obtenerResumenMensualCampana(Long idCampana, Integer anio, Integer mes) {
        Campana campana = obtenerCampanaActiva(idCampana);
        YearMonth periodo = resolverPeriodo(anio, mes);
        RangoFechas rango = rangoMes(periodo);
        List<GastoCampana> registros = registroRepository
                .findByCampanaIdAndReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtAscIdAsc(
                        idCampana, rango.inicio(), rango.fin());
        CampanaGastoCampanaResumenResponse resumen = resumenPeriodoCampana(
                campana, registros, cargarEmbudo(rango, null, idCampana).de(idCampana));
        return CampanaGastoResumenMensualResponse.builder()
                .idCampana(campana.getId()).nombreCampana(campana.getNombre())
                .anio(periodo.getYear()).mes(periodo.getMonthValue())
                .leadsReportados(resumen.getLeadsReportados()).leadsReales(resumen.getLeadsReales()).leadsUnicos(resumen.getLeadsUnicos())
                .cantidadPreventas(resumen.getCantidadPreventas()).cantidadVentas(resumen.getCantidadVentas())
                .costoTotal(resumen.getCostoTotal()).ultimoReportedAt(resumen.getUltimoReportedAt())
                .build();
    }

    public CampanaGastoResumenMensualResponse obtenerResumenMensualGlobal(Integer anio, Integer mes) {
        return obtenerResumenMensualGlobal(anio, mes, null);
    }

    public CampanaGastoResumenMensualResponse obtenerResumenMensualGlobal(Integer anio, Integer mes, Long idProveedor) {
        return obtenerResumenMensualGlobal(anio, mes, idProveedor, false);
    }

    /**
     * {@code incluirCashback}: el cashback es dato del dashboard financiero (READ_DASHBOARD_FINANCIERO); los
     * demás roles con READ_CAMPANA reciben {@code cashbackPreventa} y {@code gastoTotal} en null.
     */
    public CampanaGastoResumenMensualResponse obtenerResumenMensualGlobal(
            Integer anio, Integer mes, Long idProveedor, boolean incluirCashback) {
        YearMonth periodo = resolverPeriodo(anio, mes);
        Globales globales = resumenesGlobales(rangoMes(periodo), idProveedor);
        List<CampanaGastoCampanaResumenResponse> campanas = globales.campanas();
        BigDecimal gastoCampanas = totalCosto(campanas);
        BigDecimal cashback = incluirCashback ? cashbackPreventa(periodo.atDay(1), periodo.atEndOfMonth(), idProveedor) : null;
        return CampanaGastoResumenMensualResponse.builder()
                .anio(periodo.getYear()).mes(periodo.getMonthValue())
                .leadsReportados(totalLeads(campanas)).leadsReales(totalLeadsReales(campanas)).leadsUnicos(globales.leadsUnicos())
                .cantidadPreventas(totalPreventas(campanas)).cantidadVentas(totalVentas(campanas))
                .costoTotal(gastoCampanas).cashbackPreventa(cashback).gastoTotal(cashback == null ? null : gastoCampanas.add(cashback))
                .ultimoReportedAt(ultimoReportedAt(campanas))
                .campanas(campanas).build();
    }

    public CampanaGastoResumenPeriodoResponse obtenerResumenPeriodoGlobal(
            LocalDate fechaDesde, LocalDate fechaHasta, Long idProveedor) {
        return obtenerResumenPeriodoGlobal(fechaDesde, fechaHasta, idProveedor, false);
    }

    /** Ver {@link #obtenerResumenMensualGlobal(Integer, Integer, Long, boolean)} sobre {@code incluirCashback}. */
    public CampanaGastoResumenPeriodoResponse obtenerResumenPeriodoGlobal(
            LocalDate fechaDesde, LocalDate fechaHasta, Long idProveedor, boolean incluirCashback) {
        validarPeriodo(fechaDesde, fechaHasta);
        Globales globales = resumenesGlobales(rangoPeriodo(fechaDesde, fechaHasta), idProveedor);
        List<CampanaGastoCampanaResumenResponse> campanas = globales.campanas();
        BigDecimal gastoCampanas = totalCosto(campanas);
        BigDecimal cashback = incluirCashback ? cashbackPreventa(fechaDesde, fechaHasta, idProveedor) : null;
        return CampanaGastoResumenPeriodoResponse.builder()
                .fechaDesde(fechaDesde).fechaHasta(fechaHasta)
                .leadsReportados(totalLeads(campanas)).leadsReales(totalLeadsReales(campanas)).leadsUnicos(globales.leadsUnicos())
                .cantidadPreventas(totalPreventas(campanas)).cantidadVentas(totalVentas(campanas))
                .costoTotal(gastoCampanas).cashbackPreventa(cashback).gastoTotal(cashback == null ? null : gastoCampanas.add(cashback))
                .ultimoReportedAt(ultimoReportedAt(campanas))
                .campanas(campanas).build();
    }

    /**
     * Registros de gasto tal como se cargaron (drawer "Ver gastos"), más recientes primero. Marca el último de
     * cada campaña y día, que es el cierre que usa Finanzas: sirve para detectar días cerrados temprano.
     */
    public List<CampanaGastoRegistroResponse> listarRegistrosPeriodo(
            LocalDate fechaDesde, LocalDate fechaHasta, Long idProveedor) {
        validarPeriodo(fechaDesde, fechaHasta);
        List<GastoCampana> registros = registrosPorPeriodo(rangoPeriodo(fechaDesde, fechaHasta), idProveedor);
        Set<Long> cierres = registrosPorCampana(registros).values().stream()
                .flatMap(porCampana -> ultimosPorDia(porCampana).values().stream())
                .map(GastoCampana::getId)
                .collect(Collectors.toSet());
        return registros.stream()
                .sorted(Comparator.comparing(GastoCampana::getReportedAt).thenComparing(GastoCampana::getId).reversed())
                .map(registro -> CampanaGastoRegistroResponse.builder()
                        .id(registro.getId())
                        .idCampana(registro.getCampana().getId())
                        .nombreCampana(registro.getCampana().getNombre())
                        .reportedAt(registro.getReportedAt())
                        .leadsReportados(registro.getLeadsReportados())
                        .costoTotal(registro.getCostoTotal())
                        .cierreDelDia(cierres.contains(registro.getId()))
                        .build())
                .toList();
    }

    private void validarReportedAt(Campana campana, LocalDateTime reportedAt) {
        LocalDateTime ahora = LocalDateTime.now(OperationalDateTime.ZONE);
        if (reportedAt.isAfter(ahora)) {
            throw new BadRequestException("reportedAt no puede estar en el futuro.");
        }
        if (campana.getCreatedAt() != null
                && reportedAt.toLocalDate().isBefore(OperationalDateTime.toOperationalDate(campana.getCreatedAt()))) {
            throw new BadRequestException("reportedAt no puede ser anterior a la fecha de creacion de la campana.");
        }
    }

    private void validarOrdenYLeads(Long idCampana, LocalDateTime reportedAt, Integer leads) {
        ultimoRegistroDelDiaOptional(idCampana, reportedAt.toLocalDate()).ifPresent(ultimo -> {
            if (!reportedAt.isAfter(ultimo.getReportedAt())) {
                throw new BadRequestException("reportedAt debe ser posterior al ultimo registro del dia.");
            }
            if (leads < ultimo.getLeadsReportados()) {
                throw new BadRequestException("leadsReportados no puede ser menor al ultimo registro del dia.");
            }
        });
    }

    private void validarLeadsContraRegistroAnterior(Long idCampana, GastoCampana registro) {
        List<GastoCampana> registros = registroRepository
                .findByCampanaIdAndReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtAscIdAsc(
                        idCampana, rangoDia(registro.getReportedAt().toLocalDate()).inicio(),
                        rangoDia(registro.getReportedAt().toLocalDate()).fin());
        registros.stream()
                .filter(item -> !Objects.equals(item.getId(), registro.getId()))
                .filter(item -> item.getReportedAt().isBefore(registro.getReportedAt()))
                .max(Comparator.comparing(GastoCampana::getReportedAt).thenComparing(GastoCampana::getId))
                .ifPresent(anterior -> {
                    if (registro.getLeadsReportados() < anterior.getLeadsReportados()) {
                        throw new BadRequestException("leadsReportados no puede ser menor al registro anterior del dia.");
                    }
                });
    }

    private java.util.Optional<GastoCampana> ultimoRegistroDelDiaOptional(Long idCampana, LocalDate fecha) {
        RangoFechas rango = rangoDia(fecha);
        return registroRepository
                .findTopByCampanaIdAndReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtDescIdDesc(
                        idCampana, rango.inicio(), rango.fin());
    }

    private GastoCampana ultimoRegistroDelDia(Long idCampana, LocalDate fecha) {
        return ultimoRegistroDelDiaOptional(idCampana, fecha)
                .orElseThrow(() -> new BadRequestException("No existe un ultimo registro para ese dia."));
    }

    private List<GastoCampana> registrosPorPeriodo(RangoFechas rango, Long idProveedor) {
        if (idProveedor == null) {
            return registroRepository.findByReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtAscIdAsc(
                    rango.inicio(), rango.fin());
        }
        return registroRepository.findByCampanaProveedorIdAndReportedAtGreaterThanEqualAndReportedAtLessThanOrderByReportedAtAscIdAsc(
                idProveedor, rango.inicio(), rango.fin());
    }

    private Campana obtenerCampanaActiva(Long idCampana) {
        return campanaRepository.findByIdAndActivoTrue(idCampana)
                .orElseThrow(() -> new NotFoundException(Campana.class, idCampana));
    }

    private Campana obtenerCampanaActivaParaRegistro(Long idCampana) {
        return campanaRepository.findActiveByIdForUpdate(idCampana)
                .orElseThrow(() -> new NotFoundException(Campana.class, idCampana));
    }

    private CampanaGastoResponse toRegistroResponse(GastoCampana registro, Metricas metricas) {
        Campana campana = registro.getCampana();
        return CampanaGastoResponse.builder()
                .id(registro.getId()).idCampana(campana == null ? null : campana.getId())
                .nombreCampana(campana == null ? null : campana.getNombre())
                .leadsReportados(registro.getLeadsReportados()).leadsReales(metricas.clics()).leadsUnicos(metricas.leadsUnicos())
                .cantidadPreventas(metricas.preventas()).cantidadVentas(metricas.ventas())
                .costoTotal(registro.getCostoTotal()).reportedAt(registro.getReportedAt())
                .createdAt(registro.getCreatedAt()).updatedAt(registro.getUpdatedAt()).build();
    }

    /**
     * Costo y leads Meta = suma de los cierres diarios (ultimo registro de cada dia) de {@code gasto_campana};
     * clics, preventas y ventas = embudo en vivo. Sin registros de gasto: costo 0 (D9).
     */
    private CampanaGastoCampanaResumenResponse resumenPeriodoCampana(
            Campana campana, List<GastoCampana> registros, Metricas metricas) {
        List<GastoCampana> cierres = ultimosPorDia(registros).values().stream().toList();
        return CampanaGastoCampanaResumenResponse.builder()
                .idCampana(campana.getId()).nombreCampana(campana.getNombre())
                .leadsReportados(suma(cierres, GastoCampana::getLeadsReportados))
                .leadsReales(metricas.clics())
                .leadsUnicos(metricas.leadsUnicos())
                .cantidadPreventas(metricas.preventas())
                .cantidadVentas(metricas.ventas())
                .costoTotal(cierres.stream().map(GastoCampana::getCostoTotal).filter(Objects::nonNull)
                        .reduce(BigDecimal.ZERO, BigDecimal::add))
                .ultimoReportedAt(cierres.stream().map(GastoCampana::getReportedAt).filter(Objects::nonNull)
                        .max(Comparator.naturalOrder()).orElse(null)).build();
    }

    /** Campañas del resumen global y leads únicos del total (no es suma: un lead puede estar en varias). */
    private record Globales(List<CampanaGastoCampanaResumenResponse> campanas, int leadsUnicos) {
    }

    /** Una fila por campaña con gasto o con clics/conversiones en el rango (D9: sin gasto → costo 0). */
    private Globales resumenesGlobales(RangoFechas rango, Long idProveedor) {
        Map<Long, List<GastoCampana>> porCampana = registrosPorCampana(registrosPorPeriodo(rango, idProveedor));
        Embudo embudo = cargarEmbudo(rango, idProveedor, null);
        List<CampanaGastoCampanaResumenResponse> result = new ArrayList<>();
        porCampana.forEach((idCampana, registros) -> result.add(
                resumenPeriodoCampana(registros.get(0).getCampana(), registros, embudo.de(idCampana))));
        List<Long> sinGasto = embudo.campanas().stream().filter(id -> !porCampana.containsKey(id)).toList();
        if (!sinGasto.isEmpty()) {
            campanaRepository.findAllById(sinGasto).stream()
                    .sorted(Comparator.comparing(Campana::getNombre,
                            Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                    .forEach(campana -> result.add(
                            resumenPeriodoCampana(campana, List.of(), embudo.de(campana.getId()))));
        }
        return new Globales(result, embudo.leadsUnicos());
    }

    private Map<Long, List<GastoCampana>> registrosPorCampana(List<GastoCampana> registros) {
        Map<Long, List<GastoCampana>> result = new LinkedHashMap<>();
        registros.forEach(registro -> result.computeIfAbsent(registro.getCampana().getId(), ignored -> new ArrayList<>()).add(registro));
        return result;
    }

    private Map<LocalDate, GastoCampana> ultimosPorDia(List<GastoCampana> registros) {
        Map<LocalDate, GastoCampana> result = new LinkedHashMap<>();
        registros.forEach(registro -> result.put(registro.getReportedAt().toLocalDate(), registro));
        return result;
    }

    private CampanaGastoResumenDiarioResponse resumenDiario(
            Campana campana, LocalDate fecha, CampanaGastoCampanaResumenResponse resumen) {
        return CampanaGastoResumenDiarioResponse.builder()
                .idCampana(campana.getId()).nombreCampana(campana.getNombre()).fecha(fecha)
                .leadsReportados(resumen.getLeadsReportados()).leadsReales(resumen.getLeadsReales()).leadsUnicos(resumen.getLeadsUnicos())
                .cantidadPreventas(resumen.getCantidadPreventas()).cantidadVentas(resumen.getCantidadVentas())
                .costoTotal(resumen.getCostoTotal()).ultimoReportedAt(resumen.getUltimoReportedAt()).build();
    }

    private Integer suma(List<GastoCampana> registros, java.util.function.Function<GastoCampana, Integer> getter) {
        return registros.stream().map(getter).filter(Objects::nonNull).reduce(0, Integer::sum);
    }

    private Integer totalLeads(List<CampanaGastoCampanaResumenResponse> campanas) {
        return campanas.stream().map(CampanaGastoCampanaResumenResponse::getLeadsReportados).filter(Objects::nonNull).reduce(0, Integer::sum);
    }

    private Integer totalLeadsReales(List<CampanaGastoCampanaResumenResponse> campanas) {
        return campanas.stream().map(CampanaGastoCampanaResumenResponse::getLeadsReales).filter(Objects::nonNull).reduce(0, Integer::sum);
    }

    private Integer totalPreventas(List<CampanaGastoCampanaResumenResponse> campanas) {
        return campanas.stream().map(CampanaGastoCampanaResumenResponse::getCantidadPreventas).filter(Objects::nonNull).reduce(0, Integer::sum);
    }

    private Integer totalVentas(List<CampanaGastoCampanaResumenResponse> campanas) {
        return campanas.stream().map(CampanaGastoCampanaResumenResponse::getCantidadVentas).filter(Objects::nonNull).reduce(0, Integer::sum);
    }

    private BigDecimal totalCosto(List<CampanaGastoCampanaResumenResponse> campanas) {
        return campanas.stream().map(CampanaGastoCampanaResumenResponse::getCostoTotal).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private LocalDateTime ultimoReportedAt(List<CampanaGastoCampanaResumenResponse> campanas) {
        return campanas.stream().map(CampanaGastoCampanaResumenResponse::getUltimoReportedAt).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
    }

    private void validarPeriodo(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || desde.isAfter(hasta)) {
            throw new BadRequestException("La fecha Desde no puede ser posterior a la fecha Hasta.");
        }
    }

    private LocalDate resolverFecha(LocalDate fecha) {
        return OperationalDateTime.resolveDate(fecha);
    }

    private YearMonth resolverPeriodo(Integer anio, Integer mes) {
        if (anio == null && mes == null) return OperationalDateTime.currentMonth();
        if (anio == null || mes == null) throw new BadRequestException("anio y mes deben enviarse juntos");
        if (mes < 1 || mes > 12) throw new BadRequestException("mes debe estar entre 1 y 12");
        return YearMonth.of(anio, mes);
    }

    /** Cashback de preventa en vivo (fecha de instalación), con los mismos filtros de rango y proveedor. */
    private BigDecimal cashbackPreventa(LocalDate desde, LocalDate hasta, Long idProveedor) {
        BigDecimal monto = finanzasRepository.cashbackPreventa(desde, hasta, idProveedor);
        return monto == null ? BigDecimal.ZERO : monto;
    }

    private RangoFechas rangoDia(LocalDate fecha) {
        return rangoPeriodo(fecha, fecha);
    }

    private RangoFechas rangoMes(YearMonth periodo) {
        return new RangoFechas(periodo.atDay(1).atStartOfDay(), periodo.plusMonths(1).atDay(1).atStartOfDay(),
                periodo.atDay(1).atStartOfDay(OperationalDateTime.ZONE).toInstant(),
                periodo.plusMonths(1).atDay(1).atStartOfDay(OperationalDateTime.ZONE).toInstant());
    }

    private RangoFechas rangoPeriodo(LocalDate desde, LocalDate hasta) {
        return new RangoFechas(desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(),
                OperationalDateTime.startOfDay(desde), OperationalDateTime.endExclusiveOfDay(hasta));
    }

    private record RangoFechas(LocalDateTime inicio, LocalDateTime fin, Instant inicioInstant, Instant finInstant) {
    }

    // ── Embudo en vivo (plan 63) ──

    private Embudo cargarEmbudo(RangoFechas rango, Long idProveedor, Long idCampana) {
        return new Embudo(
                finanzasRepository.listarClics(rango.inicioInstant(), rango.finInstant(), idProveedor, idCampana),
                finanzasRepository.listarConversionesAtribuidas(
                        rango.inicioInstant(), rango.finInstant(), idProveedor, idCampana));
    }

    /** Registro intradia recien guardado: clics y conversiones de 00:00 a su reportedAt. */
    private Metricas metricasIntradia(GastoCampana registro) {
        Long idCampana = registro.getCampana().getId();
        return cargarEmbudo(rangoDia(registro.getReportedAt().toLocalDate()), null, idCampana)
                .hastaReporte(registro);
    }

    record Metricas(int clics, int leadsUnicos, int preventas, int ventas) {
    }

    /** Clics y conversiones atribuidas ya cargados; se suman en memoria para cualquier ventana. */
    private record Embudo(List<ClicCampana> clics, List<ConversionAtribuida> conversiones) {

        Metricas de(Long idCampana) {
            return sumar(idCampana, at -> true);
        }

        Metricas de(Long idCampana, RangoFechas rango) {
            return sumar(idCampana, at -> !at.isBefore(rango.inicioInstant()) && at.isBefore(rango.finInstant()));
        }

        /** Desde el inicio del dia del registro hasta su reportedAt (inclusive). */
        Metricas hastaReporte(GastoCampana registro) {
            Instant desde = OperationalDateTime.startOfDay(registro.getReportedAt().toLocalDate());
            Instant hasta = registro.getReportedAt().atZone(OperationalDateTime.ZONE).toInstant();
            return sumar(registro.getCampana().getId(), at -> !at.isBefore(desde) && !at.isAfter(hasta));
        }

        /** Leads distintos entre todos los clics cargados (un lead con clics en dos campañas cuenta una vez). */
        int leadsUnicos() {
            return (int) clics.stream().map(ClicCampana::idLead).distinct().count();
        }

        Set<Long> campanas() {
            return Stream.concat(clics.stream().map(ClicCampana::idCampana),
                            conversiones.stream().map(ConversionAtribuida::idCampana))
                    .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
        }

        private Metricas sumar(Long idCampana, Predicate<Instant> enVentana) {
            List<ClicCampana> clicsCampana = clics.stream()
                    .filter(c -> c.idCampana().equals(idCampana) && enVentana.test(c.clicAt())).toList();
            int leadsUnicos = (int) clicsCampana.stream().map(ClicCampana::idLead).distinct().count();
            List<ConversionAtribuida> convertidas = conversiones.stream()
                    .filter(c -> c.idCampana().equals(idCampana) && enVentana.test(c.clicAt())).toList();
            int ventas = (int) convertidas.stream().filter(ConversionAtribuida::venta).count();
            return new Metricas(clicsCampana.size(), leadsUnicos, convertidas.size(), ventas);
        }
    }
}
