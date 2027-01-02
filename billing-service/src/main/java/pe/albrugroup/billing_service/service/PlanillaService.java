package pe.albrugroup.billing_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.billing_service.entity.AdelantoSueldo;
import pe.albrugroup.billing_service.entity.BonoAdicionalEmpleado;
import pe.albrugroup.billing_service.entity.BonoEmpleadoPlanilla;
import pe.albrugroup.billing_service.entity.BonoManualEmpleado;
import pe.albrugroup.billing_service.entity.enums.TipoBono;
import pe.albrugroup.billing_service.entity.LiquidacionHorasEmpleado;
import pe.albrugroup.billing_service.entity.enums.BaseHoras;
import pe.albrugroup.billing_service.entity.enums.ModoLiquidacionHoras;
import pe.albrugroup.billing_service.entity.request.LiquidacionHorasRequest;
import pe.albrugroup.billing_service.entity.response.LiquidacionHorasResponse;
import pe.albrugroup.billing_service.repository.LiquidacionHorasEmpleadoRepository;
import pe.albrugroup.billing_service.repository.BonoManualEmpleadoRepository;
import pe.albrugroup.billing_service.service.bono.BonoCalculado;
import pe.albrugroup.billing_service.service.bono.BonoCalculoService;
import pe.albrugroup.billing_service.service.bono.ContextoBonoEmpleado;
import pe.albrugroup.billing_service.entity.DetallePlanilla;
import pe.albrugroup.billing_service.entity.MatrizCalculoPlanilla;
import pe.albrugroup.billing_service.entity.PlanillaEmpleado;
import pe.albrugroup.billing_service.entity.PlanillaGeneral;
import pe.albrugroup.billing_service.entity.TramoPlanillaEmpleado;
import pe.albrugroup.billing_service.entity.enums.Concepto;
import pe.albrugroup.billing_service.entity.enums.Estado;
import pe.albrugroup.billing_service.entity.enums.ModalidadTrabajo;
import pe.albrugroup.billing_service.entity.enums.TipoDocumento;
import pe.albrugroup.billing_service.entity.enums.TipoMovimiento;
import pe.albrugroup.billing_service.entity.enums.TipoPlanilla;
import pe.albrugroup.billing_service.entity.request.AdelantoSueldoRequest;
import pe.albrugroup.billing_service.entity.request.BonoAdicionalRequest;
import pe.albrugroup.billing_service.entity.response.AdelantoSueldoResponse;
import pe.albrugroup.billing_service.entity.response.BonoAdicionalResponse;
import pe.albrugroup.billing_service.entity.response.DetallePlanillaResponse;
import pe.albrugroup.billing_service.entity.response.PlanillaAjustesResponse;
import pe.albrugroup.billing_service.entity.response.PlanillaEmpleadoResponse;
import pe.albrugroup.billing_service.entity.response.PlanillaGeneralResponse;
import pe.albrugroup.billing_service.entity.response.ResumenPagoEmpleadoResponse;
import pe.albrugroup.billing_service.entity.response.TramoPlanillaEmpleadoResponse;
import pe.albrugroup.billing_service.exception.BillingException;
import pe.albrugroup.billing_service.integration.LeadPlanillaClient;
import pe.albrugroup.billing_service.integration.RrhhPlanillaClient;
import pe.albrugroup.billing_service.integration.SchedulePlanillaClient;
import pe.albrugroup.billing_service.repository.AdelantoSueldoRepository;
import pe.albrugroup.billing_service.repository.BonoAdicionalEmpleadoRepository;
import pe.albrugroup.billing_service.repository.PlanillaGeneralRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor
public class PlanillaService {

    private final PlanillaGeneralRepository planillaGeneralRepository;
    private final AdelantoSueldoRepository adelantoSueldoRepository;
    private final BonoAdicionalEmpleadoRepository bonoAdicionalEmpleadoRepository;
    private final RrhhPlanillaClient rrhhClient;
    private final SchedulePlanillaClient scheduleClient;
    private final LeadPlanillaClient leadClient;
    private final PlanillaPolicyService policy;
    private final MatrizPlanillaService matrizPlanillaService;
    private final BonoCalculoService bonoCalculoService;
    private final BonoManualEmpleadoRepository bonoManualEmpleadoRepository;
    private final LiquidacionHorasEmpleadoRepository liquidacionHorasRepository;
    private final Clock clock = Clock.systemUTC();

    @Value("${billing.timezone:America/Lima}")
    private String timezone;

    @Transactional
    public PlanillaGeneralResponse calcular(Integer anio, Integer mes, Long idEmpresaContratista, boolean proyeccion) {
        if (idEmpresaContratista == null) {
            throw new BillingException(HttpStatus.BAD_REQUEST, "Indique la empresa contratista de la planilla");
        }
        YearMonth periodo = proyeccion ? YearMonth.of(anio, mes) : validarPeriodoCerrado(anio, mes);
        MatrizCalculoPlanilla matriz = matrizPlanillaService.obtenerActiva();
        planillaGeneralRepository.findByAnioAndMesAndTipoPlanillaAndIdEmpresaContratista(
                        anio, mes, TipoPlanilla.REGULAR, idEmpresaContratista)
                .ifPresent(planilla -> {
                    if (planilla.getEstado() != Estado.REVISION) {
                        throw new BillingException(HttpStatus.CONFLICT, "La planilla ya fue aprobada o pagada y no puede recalcularse");
                    }
                    planillaGeneralRepository.delete(planilla);
                    planillaGeneralRepository.flush();
                });

        List<RrhhPlanillaClient.EmpleadoPlanillaDto> empleados = Objects.requireNonNullElse(
                rrhhClient.obtenerEmpleadosConContratos(anio, mes, idEmpresaContratista),
                List.of()
        );
        // Defensa: rrhh ya filtra por empresa; un empleo de otra empresa no debe colarse en esta planilla.
        empleados = empleados.stream()
                .filter(empleado -> idEmpresaContratista.equals(empleado.idEmpresaContratista()))
                .toList();
        String nombreEmpresa = empleados.stream()
                .map(RrhhPlanillaClient.EmpleadoPlanillaDto::empresaContratista)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        List<Long> idsEmpleados = empleados.stream().map(RrhhPlanillaClient.EmpleadoPlanillaDto::idEmpleado).toList();
        List<SchedulePlanillaClient.EmpleadoIncidenciasDto> incidenciasRaw = Objects.requireNonNullElse(
                scheduleClient.obtenerIncidencias(anio, mes, idsEmpleados),
                List.<SchedulePlanillaClient.EmpleadoIncidenciasDto>of()
        );
        Map<Long, List<SchedulePlanillaClient.IncidenciaDiaDto>> incidencias = incidenciasRaw.stream()
                .collect(Collectors.toMap(
                        SchedulePlanillaClient.EmpleadoIncidenciasDto::idEmpleado,
                        dto -> Objects.requireNonNullElse(dto.incidencias(), List.of())
                ));
        Map<Long, List<LocalDate>> diasLibresMap = incidenciasRaw.stream()
                .collect(Collectors.toMap(
                        SchedulePlanillaClient.EmpleadoIncidenciasDto::idEmpleado,
                        dto -> Objects.requireNonNullElse(dto.diasLibres(), List.of())
                ));
        Map<Long, Integer> ventas = Objects.requireNonNullElse(
                        leadClient.obtenerVentasValidas(anio, mes),
                        List.<LeadPlanillaClient.VentasValidasDto>of()
                ).stream()
                .collect(Collectors.toMap(LeadPlanillaClient.VentasValidasDto::idEmpleado, LeadPlanillaClient.VentasValidasDto::ventasValidas));
        Map<Long, BigDecimal> adelantos = adelantoSueldoRepository.findByAnioAndMes(anio, mes).stream()
                .collect(Collectors.groupingBy(
                        AdelantoSueldo::getIdEmpleado,
                        Collectors.reducing(BigDecimal.ZERO, AdelantoSueldo::getMonto, BigDecimal::add)
                ));
        Map<Long, BigDecimal> bonosAdicionales = bonoAdicionalEmpleadoRepository.findByAnioAndMes(anio, mes).stream()
                .collect(Collectors.groupingBy(
                        BonoAdicionalEmpleado::getIdEmpleado,
                        Collectors.reducing(BigDecimal.ZERO, BonoAdicionalEmpleado::getMonto, BigDecimal::add)
                ));
        // Montos manuales de bonos no calculables (LIDERAZGO) cargados para el periodo.
        Map<Long, BigDecimal> liderazgoManual = bonoManualEmpleadoRepository.findByAnioAndMes(anio, mes).stream()
                .filter(bono -> bono.getTipoBono() == TipoBono.LIDERAZGO)
                .collect(Collectors.groupingBy(
                        BonoManualEmpleado::getIdEmpleado,
                        Collectors.reducing(BigDecimal.ZERO, BonoManualEmpleado::getMonto, BigDecimal::add)
                ));
        // Rework 70: eleccion de base de horas vigente por empleado (la del mes o la ultima anterior, se hereda);
        // sin ninguna = default de la categoria.
        Map<Long, BaseHoras> basesElegidas = liquidacionHorasRepository.findVigentes(anio * 100 + mes).stream()
                .collect(Collectors.toMap(LiquidacionHorasEmpleado::getIdEmpleado, LiquidacionHorasEmpleado::getBaseHoras, (a, b) -> b));
        // Catalogo de bonos + asignaciones activas, precargado una vez para toda la planilla.
        BonoCalculoService.ContextoCatalogo catalogoBonos = bonoCalculoService.cargarContexto(idsEmpleados);

        PlanillaGeneral planilla = PlanillaGeneral.builder()
                .anio(anio)
                .mes(mes)
                .tipoPlanilla(TipoPlanilla.REGULAR)
                .idEmpresaContratista(idEmpresaContratista)
                .empresaContratista(nombreEmpresa)
                .estado(Estado.REVISION)
                .moneda("PEN")
                .versionCalculo(1)
                .matrizCalculo(matriz)
                .totalGastoPlanilla(PlanillaPolicyService.money(BigDecimal.ZERO))
                .totalDescuentos(PlanillaPolicyService.money(BigDecimal.ZERO))
                .totalBonificaciones(PlanillaPolicyService.money(BigDecimal.ZERO))
                .cantidadEmpleados(0)
                .build();

        List<PlanillaEmpleado> filas = empleados.stream()
                .map(empleado -> calcularEmpleado(
                        planilla,
                        periodo,
                        empleado,
                        incidencias.getOrDefault(empleado.idEmpleado(), List.of()),
                        diasLibresMap.getOrDefault(empleado.idEmpleado(), List.of()),
                        ventas.getOrDefault(empleado.idEmpleado(), 0),
                        adelantos.getOrDefault(empleado.idEmpleado(), BigDecimal.ZERO),
                        bonosAdicionales.getOrDefault(empleado.idEmpleado(), BigDecimal.ZERO),
                        matriz,
                        catalogoBonos,
                        liderazgoManual.get(empleado.idEmpleado()),
                        basesElegidas.get(empleado.idEmpleado())
                ))
                .toList();

        planilla.getEmpleados().addAll(filas);
        recalcularTotales(planilla);
        return toResponse(planillaGeneralRepository.save(planilla));
    }

    @Transactional(readOnly = true)
    public PlanillaGeneralResponse obtener(Integer anio, Integer mes, Long idEmpresaContratista) {
        return planillaGeneralRepository.findByAnioAndMesAndTipoPlanillaAndIdEmpresaContratista(
                        anio, mes, TipoPlanilla.REGULAR, idEmpresaContratista)
                .map(this::toResponse)
                .orElseThrow(() -> new BillingException(HttpStatus.NOT_FOUND, "No existe planilla calculada para el periodo solicitado"));
    }

    /** Las planillas del periodo, una por empresa. */
    @Transactional(readOnly = true)
    public List<PlanillaGeneralResponse> listarPeriodo(Integer anio, Integer mes) {
        return planillaGeneralRepository.findByAnioAndMesAndTipoPlanillaOrderByEmpresaContratistaAsc(
                        anio, mes, TipoPlanilla.REGULAR).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public PlanillaGeneralResponse aprobar(Long id) {
        PlanillaGeneral planilla = planillaGeneralRepository.findById(id)
                .orElseThrow(() -> new BillingException(HttpStatus.NOT_FOUND, "Planilla no encontrada"));
        if (planilla.getEstado() != Estado.REVISION) {
            throw new BillingException(HttpStatus.CONFLICT, "Solo una planilla en revision puede aprobarse");
        }
        recalcularTotales(planilla);
        planilla.setEstado(Estado.APROBADO);
        planilla.setApprovedAt(java.time.Instant.now(clock));
        planilla.setApprovedBy("SYSTEM");
        return toResponse(planilla);
    }

    @Transactional
    public AdelantoSueldoResponse registrarAdelanto(AdelantoSueldoRequest request) {
        validarPlanillaEditableParaAjuste(request.anio(), request.mes(), request.idEmpleado(), "No se puede registrar adelanto en una planilla aprobada o pagada");
        AdelantoSueldo adelanto = AdelantoSueldo.builder()
                .idEmpleado(request.idEmpleado())
                .anio(request.anio())
                .mes(request.mes())
                .monto(PlanillaPolicyService.money(request.monto()))
                .descripcion(request.descripcion())
                .registradoPor("SYSTEM")
                .build();
        return toResponse(adelantoSueldoRepository.save(adelanto));
    }

    @Transactional
    public BonoAdicionalResponse registrarBonoAdicional(BonoAdicionalRequest request) {
        validarPlanillaEditableParaAjuste(request.anio(), request.mes(), request.idEmpleado(), "No se puede registrar bono adicional en una planilla aprobada o pagada");
        BonoAdicionalEmpleado bono = BonoAdicionalEmpleado.builder()
                .idEmpleado(request.idEmpleado())
                .anio(request.anio())
                .mes(request.mes())
                .monto(PlanillaPolicyService.money(request.monto()))
                .comentario(request.comentario())
                .registradoPor("SYSTEM")
                .build();
        return toResponse(bonoAdicionalEmpleadoRepository.save(bono));
    }

    @Transactional(readOnly = true)
    public PlanillaAjustesResponse obtenerAjustes(Long idPlanilla) {
        PlanillaGeneral planilla = planillaGeneralRepository.findById(idPlanilla)
                .orElseThrow(() -> new BillingException(HttpStatus.NOT_FOUND, "Planilla no encontrada"));
        List<Long> idsEmpleados = planilla.getEmpleados().stream().map(PlanillaEmpleado::getIdEmpleado).toList();
        List<AdelantoSueldoResponse> adelantos = adelantoSueldoRepository.findByAnioAndMes(planilla.getAnio(), planilla.getMes()).stream()
                .filter(item -> idsEmpleados.contains(item.getIdEmpleado()))
                .map(this::toResponse)
                .toList();
        List<BonoAdicionalResponse> bonos = bonoAdicionalEmpleadoRepository.findByAnioAndMes(planilla.getAnio(), planilla.getMes()).stream()
                .filter(item -> idsEmpleados.contains(item.getIdEmpleado()))
                .map(this::toResponse)
                .toList();
        List<LiquidacionHorasResponse> liquidaciones = liquidacionHorasRepository.findVigentes(planilla.getAnio() * 100 + planilla.getMes()).stream()
                .filter(item -> idsEmpleados.contains(item.getIdEmpleado()))
                .map(this::toResponse)
                .toList();
        return new PlanillaAjustesResponse(planilla.getId(), planilla.getAnio(), planilla.getMes(), adelantos, bonos, liquidaciones);
    }

    /** Rework 70: elige (upsert) la base de horas del empleado en el mes. Solo en planillas en REVISION. */
    @Transactional
    public LiquidacionHorasResponse elegirBaseHoras(LiquidacionHorasRequest request) {
        validarPlanillaEditableParaAjuste(request.anio(), request.mes(), request.idEmpleado(),
                "No se puede cambiar la liquidacion de horas en una planilla aprobada o pagada");
        LiquidacionHorasEmpleado eleccion = liquidacionHorasRepository
                .findByIdEmpleadoAndAnioAndMes(request.idEmpleado(), request.anio(), request.mes())
                .orElseGet(() -> LiquidacionHorasEmpleado.builder()
                        .idEmpleado(request.idEmpleado())
                        .anio(request.anio())
                        .mes(request.mes())
                        .build());
        eleccion.setBaseHoras(request.baseHoras());
        eleccion.setRegistradoPor("SYSTEM");
        eleccion.setRegistradoAt(java.time.Instant.now(clock));
        return toResponse(liquidacionHorasRepository.save(eleccion));
    }

    private LiquidacionHorasResponse toResponse(LiquidacionHorasEmpleado eleccion) {
        return new LiquidacionHorasResponse(eleccion.getId(), eleccion.getIdEmpleado(), eleccion.getAnio(),
                eleccion.getMes(), eleccion.getBaseHoras(), eleccion.getRegistradoPor(), eleccion.getRegistradoAt());
    }

    @Transactional(readOnly = true)
    public ResumenPagoEmpleadoResponse obtenerResumenPago(Long idPlanilla, Long idEmpleado) {
        PlanillaGeneral planilla = planillaGeneralRepository.findById(idPlanilla)
                .orElseThrow(() -> new BillingException(HttpStatus.NOT_FOUND, "Planilla no encontrada"));
        PlanillaEmpleado fila = planilla.getEmpleados().stream()
                .filter(e -> e.getIdEmpleado().equals(idEmpleado))
                .findFirst()
                .orElseThrow(() -> new BillingException(HttpStatus.NOT_FOUND, "Empleado no encontrado en la planilla"));
        RrhhPlanillaClient.EmpleadoBancoDto banco = rrhhClient.obtenerDatosBancarios(idEmpleado);
        return new ResumenPagoEmpleadoResponse(
                fila.getIdEmpleado(),
                fila.getNombres(),
                fila.getApellidos(),
                fila.getTipoDocumento() == null ? null : fila.getTipoDocumento().name(),
                fila.getNumeroDocumento(),
                fila.getFechaIngreso(),
                fila.getFechaBaja(),
                fila.getSueldoBasico(),
                fila.getSueldoAfecto(),
                fila.getBonoProductividad(),
                fila.getBonoPuntualidad(),
                fila.getBonoCapacitacion(),
                fila.getPagoExtras(),
                fila.getBonoAdicional(),
                fila.getDescuentoTardanzas(),
                fila.getDescuentoFaltas(),
                fila.getAdelantoSueldo(),
                fila.getTotalDescuento(),
                fila.getTotalBonificaciones(),
                fila.getRemuneracionNeta(),
                fila.getTardanzas(),
                fila.getFaltasInjustificadas(),
                fila.getMinutosExtras(),
                banco == null ? null : banco.banco(),
                banco == null ? null : banco.cuentaBancaria(),
                banco == null ? null : banco.cuentaInterbancaria(),
                fila.getMinutosObjetivoMes(),
                fila.getMinutosCumplidosMes(),
                fila.getMinutosCumplidosMarcacional(),
                fila.getMinutosCumplidosOperativo(),
                fila.getMinutosBalanceHoras(),
                fila.getValorHora(),
                fila.getPagoHorasAdicionales(),
                fila.getDescuentoDeficitHoras(),
                fila.getBaseHoras(),
                fila.isBaseHorasManual(),
                planilla.getMatrizCalculo().getModoHorasAdicionales(),
                planilla.getMatrizCalculo().getModoDeficitHoras()
        );
    }

    private PlanillaEmpleado calcularEmpleado(
            PlanillaGeneral planilla,
            YearMonth periodo,
            RrhhPlanillaClient.EmpleadoPlanillaDto empleado,
            List<SchedulePlanillaClient.IncidenciaDiaDto> incidencias,
            List<LocalDate> diasLibres,
            int ventasValidas,
            BigDecimal adelanto,
            BigDecimal bonoAdicional,
            MatrizCalculoPlanilla matriz,
            BonoCalculoService.ContextoCatalogo catalogoBonos,
            BigDecimal liderazgoManual,
            BaseHoras baseElegida
    ) {
        // Rework 70: la base de horas es por empleado (todos sus tramos usan la misma). Sin eleccion
        // guardada, se toma el default de la categoria del contrato mas reciente del mes.
        String categoriaReferencia = empleado.contratos().stream()
                .max(Comparator.comparing(RrhhPlanillaClient.ContratoPlanillaDto::fechaInicio))
                .map(RrhhPlanillaClient.ContratoPlanillaDto::categoriaPersonal)
                .orElse(null);
        BaseHoras baseHoras = baseElegida != null ? baseElegida : BaseHoras.porDefecto(categoriaReferencia);
        List<TramoTemporal> tramos = empleado.contratos().stream()
                .map(contrato -> crearTramoTemporal(periodo, contrato, incidencias, diasLibres, matriz, baseHoras))
                .sorted(Comparator.comparing(TramoTemporal::fechaDesdeTramo))
                .toList();
        if (tramos.isEmpty()) {
            throw new BillingException(HttpStatus.UNPROCESSABLE_ENTITY, "Empleado sin contratos solapados al periodo: " + empleado.idEmpleado());
        }

        TramoTemporal dominante = tramos.stream()
                .max(Comparator.comparing(TramoTemporal::diasValidos).thenComparing(TramoTemporal::fechaHastaTramo))
                .orElseThrow();
        int tardanzas = tramos.stream().mapToInt(TramoTemporal::tardanzas).sum();
        int ingresosTarde = tramos.stream().mapToInt(TramoTemporal::ingresosTarde).sum();
        int faltas = tramos.stream().mapToInt(TramoTemporal::faltas).sum();
        int minutosExtra = tramos.stream().mapToInt(TramoTemporal::minutosExtra).sum();
        int diasValidos = tramos.stream().mapToInt(TramoTemporal::diasValidos).sum();
        int minutosObjetivo = tramos.stream().mapToInt(TramoTemporal::minutosObjetivo).sum();
        int minutosJornada = tramos.stream().mapToInt(TramoTemporal::minutosJornada).sum();
        BigDecimal sueldoAfecto = sum(tramos, TramoTemporal::sueldoAfecto);
        BigDecimal descuentoTardanzas = sum(tramos, TramoTemporal::descuentoTardanzas);
        BigDecimal descuentoFaltas = sum(tramos, TramoTemporal::descuentoFaltas);
        BigDecimal pagoExtras = sum(tramos, TramoTemporal::pagoExtras);
        // Bonos desacoplados: el orquestador ejecuta la calculadora de cada bono asignado (+ liderazgo manual).
        boolean primerContratoEnMes = empleado.primerContratoInicio() != null
                && YearMonth.from(empleado.primerContratoInicio()).equals(periodo);
        ContextoBonoEmpleado ctxBono = new ContextoBonoEmpleado(
                empleado.idEmpleado(), dominante.modalidad(), dominante.categoria(),
                ingresosTarde, tardanzas, minutosJornada, minutosObjetivo, ventasValidas,
                primerContratoEnMes, liderazgoManual);
        List<BonoCalculado> bonosCalculados = bonoCalculoService.calcular(catalogoBonos, ctxBono);
        Map<TipoBono, BigDecimal> bonoMontos = bonosCalculados.stream()
                .collect(Collectors.toMap(BonoCalculado::tipo, BonoCalculado::monto));
        BigDecimal cero = PlanillaPolicyService.money(BigDecimal.ZERO);
        BigDecimal bonoProductividad = bonoMontos.getOrDefault(TipoBono.PRODUCTIVIDAD, cero);
        BigDecimal bonoPuntualidad = bonoMontos.getOrDefault(TipoBono.PUNTUALIDAD, cero);
        BigDecimal bonoCapacitacion = bonoMontos.getOrDefault(TipoBono.CAPACITACION, cero);
        BigDecimal totalBonos = bonosCalculados.stream()
                .map(BonoCalculado::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
        // Rework 70: un unico balance mensual (suma con signo de los tramos) -> o bonificacion o descuento.
        LiquidacionHoras liquidacion = liquidarHoras(tramos, matriz);
        BigDecimal horasAdicionalesNeto = liquidacion.modoAdicional() == ModoLiquidacionHoras.APLICADO
                ? liquidacion.pagoHorasAdicionales() : BigDecimal.ZERO;
        BigDecimal deficitHorasNeto = liquidacion.modoDeficit() == ModoLiquidacionHoras.APLICADO
                ? liquidacion.descuentoDeficitHoras() : BigDecimal.ZERO;
        BigDecimal totalDescuento = PlanillaPolicyService.money(descuentoTardanzas.add(descuentoFaltas).add(adelanto).add(deficitHorasNeto));
        BigDecimal totalBonificaciones = PlanillaPolicyService.money(totalBonos.add(bonoAdicional).add(pagoExtras).add(horasAdicionalesNeto));
        BigDecimal remuneracionNeta = PlanillaPolicyService.money(sueldoAfecto.subtract(totalDescuento).add(totalBonificaciones));

        PlanillaEmpleado fila = PlanillaEmpleado.builder()
                .planillaGeneral(planilla)
                .idEmpleado(empleado.idEmpleado())
                .nombres(valor(empleado.nombres()))
                .apellidos(valor(empleado.apellidos()))
                .tipoDocumento(parseTipoDocumento(empleado.tipoDocumento()))
                .numeroDocumento(valor(empleado.numeroDocumento()))
                .modalidadDominante(dominante.modalidad())
                .multipleTramos(tramos.size() > 1)
                .sueldoBasico(dominante.sueldoBasico())
                .diasMes(periodo.lengthOfMonth())
                .diasHabiles(policy.diasHabiles(periodo))
                .pagoDiaHabil(dominante.pagoDiaHabil())
                .fechaIngreso(tramos.stream().map(TramoTemporal::fechaInicioContrato).min(LocalDate::compareTo).orElse(periodo.atDay(1)))
                .fechaBaja(calcularFechaBaja(tramos, periodo))
                .diasValidos(diasValidos)
                .sueldoAfecto(sueldoAfecto)
                .tardanzas(tardanzas)
                .faltasInjustificadas(faltas)
                .descuentoTardanzas(descuentoTardanzas)
                .descuentoFaltas(descuentoFaltas)
                .adelantoSueldo(PlanillaPolicyService.money(adelanto))
                .totalDescuento(totalDescuento)
                .ventasValidas(ventasValidas)
                .bonoProductividad(bonoProductividad)
                .bonoPuntualidad(bonoPuntualidad)
                .bonoCapacitacion(bonoCapacitacion)
                .bonoAdicional(PlanillaPolicyService.money(bonoAdicional))
                .minutosExtras(minutosExtra)
                .pagoExtras(pagoExtras)
                .totalBonificaciones(totalBonificaciones)
                .remuneracionNeta(remuneracionNeta)
                .baseHoras(baseHoras)
                .baseHorasManual(baseElegida != null)
                .minutosObjetivoMes(tramos.stream().mapToInt(TramoTemporal::minutosObjetivoMes).sum())
                .minutosCumplidosMes(tramos.stream().mapToInt(TramoTemporal::minutosCumplidosMes).sum())
                .minutosCumplidosMarcacional(tramos.stream().mapToInt(TramoTemporal::minutosMarcacional).sum())
                .minutosCumplidosOperativo(tramos.stream().mapToInt(TramoTemporal::minutosOperativo).sum())
                .minutosBalanceHoras(liquidacion.minutosBalance())
                .valorHora(dominante.valorHora())
                .pagoHorasAdicionales(liquidacion.pagoHorasAdicionales())
                .descuentoDeficitHoras(liquidacion.descuentoDeficitHoras())
                .build();

        List<TramoPlanillaEmpleado> tramosPersistidos = tramos.stream()
                .map(tramo -> tramo.toEntity(fila))
                .toList();
        fila.getTramos().addAll(tramosPersistidos);
        fila.getDetalles().add(detalle(fila, null, Concepto.SUELDO_AFECTO, TipoMovimiento.INGRESO, "Sueldo afecto", null, BigDecimal.valueOf(diasValidos), dominante.pagoDiaHabil(), sueldoAfecto, "BILLING"));
        fila.getDetalles().add(detalle(fila, null, Concepto.DESCUENTO_TARDANZAS, TipoMovimiento.DESCUENTO, "Descuento por tardanzas", null, BigDecimal.valueOf(tardanzas), null, descuentoTardanzas, "SCHEDULE"));
        fila.getDetalles().add(detalle(fila, null, Concepto.DESCUENTO_FALTAS, TipoMovimiento.DESCUENTO, "Descuento por faltas", null, BigDecimal.valueOf(faltas), dominante.pagoDiaHabil(), descuentoFaltas, "SCHEDULE"));
        fila.getDetalles().add(detalle(fila, null, Concepto.ADELANTO_SUELDO, TipoMovimiento.DESCUENTO, "Adelantos de sueldo", null, BigDecimal.ONE, null, adelanto, "BILLING"));
        // Bonos calculados: snapshot inmutable por planilla + detalle dinamico (concepto segun el tipo).
        for (BonoCalculado bono : bonosCalculados) {
            fila.getBonos().add(BonoEmpleadoPlanilla.builder()
                    .planillaEmpleado(fila)
                    .tipoBono(bono.tipo())
                    .monto(bono.monto())
                    .calculado(true)
                    .build());
            BonoDetalleMeta meta = metaDetalleBono(bono.tipo());
            BigDecimal cantidad = bono.tipo() == TipoBono.PRODUCTIVIDAD ? BigDecimal.valueOf(ventasValidas) : null;
            fila.getDetalles().add(detalle(fila, null, meta.concepto(), TipoMovimiento.INGRESO, meta.descripcion(), null, cantidad, null, bono.monto(), meta.fuente()));
        }
        fila.getDetalles().add(detalle(fila, null, Concepto.BONO_ADICIONAL, TipoMovimiento.INGRESO, "Bonos adicionales manuales", null, BigDecimal.ONE, null, bonoAdicional, "BILLING"));
        fila.getDetalles().add(detalle(fila, null, Concepto.HORAS_EXTRA, TipoMovimiento.INGRESO, "Pago por horas extra completas", null, BigDecimal.valueOf(Math.floorDiv(minutosExtra, 60)), null, pagoExtras, "SCHEDULE"));
        // Rework 70: lineas propias, solo si el concepto esta encendido y hay monto.
        BigDecimal horasBalance = BigDecimal.valueOf(Math.abs(liquidacion.minutosBalance()))
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        if (liquidacion.pagoHorasAdicionales().signum() > 0) {
            fila.getDetalles().add(detalle(fila, null, Concepto.HORAS_ADICIONALES, TipoMovimiento.INGRESO,
                    descripcionHoras("Horas adicionales del mes", baseHoras, liquidacion.modoAdicional()),
                    null, horasBalance, dominante.valorHora(), liquidacion.pagoHorasAdicionales(), "SCHEDULE"));
        }
        if (liquidacion.descuentoDeficitHoras().signum() > 0) {
            fila.getDetalles().add(detalle(fila, null, Concepto.DESCUENTO_DEFICIT_HORAS, TipoMovimiento.DESCUENTO,
                    descripcionHoras("Deficit de horas del mes", baseHoras, liquidacion.modoDeficit()),
                    null, horasBalance, dominante.valorHora(), liquidacion.descuentoDeficitHoras(), "SCHEDULE"));
        }
        return fila;
    }

    private String descripcionHoras(String titulo, BaseHoras base, ModoLiquidacionHoras modo) {
        String baseTexto = base == BaseHoras.ESTRUCTURAL ? "horas estructurales" : "horas operacionales";
        return titulo + " (" + baseTexto + (modo == ModoLiquidacionHoras.INFORMATIVO ? ", informativo" : "") + ")";
    }

    /**
     * Rework 70. Suma con signo los montos de los tramos (cada uno con su valor hora) y deja UN solo
     * concepto: superavit -> horas adicionales, deficit -> descuento. Un concepto DESACTIVADO da 0.
     */
    private LiquidacionHoras liquidarHoras(List<TramoTemporal> tramos, MatrizCalculoPlanilla matriz) {
        ModoLiquidacionHoras modoAdicional = Objects.requireNonNullElse(matriz.getModoHorasAdicionales(), ModoLiquidacionHoras.DESACTIVADO);
        ModoLiquidacionHoras modoDeficit = Objects.requireNonNullElse(matriz.getModoDeficitHoras(), ModoLiquidacionHoras.DESACTIVADO);
        int minutosBalance = tramos.stream().mapToInt(TramoTemporal::minutosBalance).sum();
        BigDecimal montoConSigno = tramos.stream().map(TramoTemporal::montoBalanceConSigno).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cero = PlanillaPolicyService.money(BigDecimal.ZERO);
        BigDecimal pago = montoConSigno.signum() > 0 && modoAdicional != ModoLiquidacionHoras.DESACTIVADO
                ? PlanillaPolicyService.money(montoConSigno) : cero;
        BigDecimal descuento = montoConSigno.signum() < 0 && modoDeficit != ModoLiquidacionHoras.DESACTIVADO
                ? PlanillaPolicyService.money(montoConSigno.negate()) : cero;
        return new LiquidacionHoras(minutosBalance, pago, descuento, modoAdicional, modoDeficit);
    }

    private record LiquidacionHoras(int minutosBalance, BigDecimal pagoHorasAdicionales, BigDecimal descuentoDeficitHoras,
                                    ModoLiquidacionHoras modoAdicional, ModoLiquidacionHoras modoDeficit) {
    }

    private TramoTemporal crearTramoTemporal(
            YearMonth periodo,
            RrhhPlanillaClient.ContratoPlanillaDto contrato,
            List<SchedulePlanillaClient.IncidenciaDiaDto> incidencias,
            List<LocalDate> diasLibres,
            MatrizCalculoPlanilla matriz,
            BaseHoras baseHoras
    ) {
        LocalDate inicioMes = periodo.atDay(1);
        LocalDate finMes = periodo.atEndOfMonth();
        LocalDate desde = contrato.fechaInicio().isAfter(inicioMes) ? contrato.fechaInicio() : inicioMes;
        LocalDate hasta = contrato.fechaFin() != null && contrato.fechaFin().isBefore(finMes) ? contrato.fechaFin() : finMes;
        ModalidadTrabajo modalidad = parseModalidad(contrato.modalidad());
        int diasHabiles = policy.diasHabiles(periodo);
        BigDecimal pagoDiaHabil = policy.pagoDiaHabil(contrato.sueldoBasico(), diasHabiles);
        // Prorrateo por dias REALES del tramo (incluye descansos/domingos, que son pagados).
        int diasValidos = (int) (hasta.toEpochDay() - desde.toEpochDay()) + 1;
        // Dias no-domingo del tramo: SOLO para el objetivo del bono de puntualidad (no para el sueldo).
        int diasHabilesTramoBono = policy.diasHabilesEntre(desde, hasta);
        List<SchedulePlanillaClient.IncidenciaDiaDto> delTramo = incidencias.stream()
                .filter(incidencia -> !incidencia.fecha().isBefore(desde) && !incidencia.fecha().isAfter(hasta))
                .toList();
        int tardanzas = (int) delTramo.stream().filter(SchedulePlanillaClient.IncidenciaDiaDto::tardanza).count();
        // Ingresos tarde SIN tolerancia: solo alimentan el bono de puntualidad (cualquiera descalifica).
        int ingresosTarde = (int) delTramo.stream().filter(SchedulePlanillaClient.IncidenciaDiaDto::ingresoTarde).count();
        int faltas = (int) delTramo.stream().filter(SchedulePlanillaClient.IncidenciaDiaDto::falta).count();
        // minutosExtra del schedule es tiempo de gestión, no horas extras remuneradas; queda en 0 hasta que se defina el concepto de pago
        int minutosExtra = 0;
        int horasDia = policy.horasDia(matriz, modalidad);
        long diasLibresEnTramo = diasLibres.stream()
                .filter(d -> !d.isBefore(desde) && !d.isAfter(hasta) && d.getDayOfWeek() != java.time.DayOfWeek.SUNDAY)
                .count();
        // Objetivo del bono: usa dias no-domingo (no el prorrateo por dias reales), sin cambios.
        int diasEfectivos = (int) Math.max(diasHabilesTramoBono - diasLibresEnTramo, 0);
        int minutosObjetivo = horasDia * diasEfectivos * 60;
        int minutosJornada = delTramo.stream().mapToInt(i -> nvl(i.minutosJornada())).sum();
        BigDecimal descuentoTardanzas = delTramo.stream()
                .filter(SchedulePlanillaClient.IncidenciaDiaDto::tardanza)
                .map(i -> policy.descuentoTardanza(matriz, nvl(i.minutosTarde())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal descuentoFaltas = PlanillaPolicyService.money(pagoDiaHabil.multiply(BigDecimal.valueOf(faltas)));
        BigDecimal sueldoAfecto = policy.sueldoAfecto(PlanillaPolicyService.money(contrato.sueldoBasico()), diasValidos, diasHabiles);
        BigDecimal pagoExtras = policy.pagoExtras(matriz, pagoDiaHabil, modalidad, minutosExtra);

        // Rework 70: liquidacion de horas del tramo. Objetivo = suma del objetivo diario (como el
        // expediente) SIN los dias que ya se descuentan como falta (no hay doble descuento). Se guarda asi,
        // ya neto de faltas, para que el balance de cualquier base sea cumplidas - objetivo.
        int minutosObjetivoMes = delTramo.stream()
                .filter(i -> !i.falta())
                .mapToInt(i -> nvl(i.minutosObjetivoDia()))
                .sum();
        int minutosMarcacional = delTramo.stream().mapToInt(i -> nvl(i.minutosMarcacionales())).sum();
        int minutosOperativo = delTramo.stream().mapToInt(i -> nvl(i.minutosOperativos())).sum();
        int minutosCumplidosMes = switch (baseHoras) {
            case ESTRUCTURAL -> minutosMarcacional;
            case OPERACIONAL -> minutosOperativo;
            case NINGUNO -> 0;
        };
        int minutosBalance = baseHoras == BaseHoras.NINGUNO
                ? 0
                : minutosCumplidosMes - minutosObjetivoMes;
        // Valor hora = [Valor diario] / horas del dia de la modalidad (mismo redondeo que pagoExtras).
        BigDecimal valorHora = pagoDiaHabil.divide(BigDecimal.valueOf(horasDia), 2, RoundingMode.HALF_UP);
        BigDecimal montoBalanceConSigno = valorHora.multiply(BigDecimal.valueOf(minutosBalance))
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        boolean adicionalEncendido = matriz.getModoHorasAdicionales() != null
                && matriz.getModoHorasAdicionales() != ModoLiquidacionHoras.DESACTIVADO;
        boolean deficitEncendido = matriz.getModoDeficitHoras() != null
                && matriz.getModoDeficitHoras() != ModoLiquidacionHoras.DESACTIVADO;
        BigDecimal pagoHorasAdicionales = PlanillaPolicyService.money(
                montoBalanceConSigno.signum() > 0 && adicionalEncendido ? montoBalanceConSigno : BigDecimal.ZERO);
        BigDecimal descuentoDeficitHoras = PlanillaPolicyService.money(
                montoBalanceConSigno.signum() < 0 && deficitEncendido ? montoBalanceConSigno.negate() : BigDecimal.ZERO);

        return new TramoTemporal(
                contrato.idContrato(),
                contrato.fechaInicio(),
                contrato.fechaFin(),
                desde,
                hasta,
                modalidad,
                contrato.categoriaPersonal(),
                PlanillaPolicyService.money(contrato.sueldoBasico()),
                horasDia,
                diasValidos,
                pagoDiaHabil,
                sueldoAfecto,
                tardanzas,
                ingresosTarde,
                faltas,
                PlanillaPolicyService.money(descuentoTardanzas),
                descuentoFaltas,
                minutosExtra,
                pagoExtras,
                minutosObjetivo,
                minutosJornada,
                minutosObjetivoMes,
                minutosCumplidosMes,
                minutosMarcacional,
                minutosOperativo,
                minutosBalance,
                valorHora,
                montoBalanceConSigno,
                pagoHorasAdicionales,
                descuentoDeficitHoras
        );
    }

    private void recalcularTotales(PlanillaGeneral planilla) {
        planilla.setCantidadEmpleados(planilla.getEmpleados().size());
        planilla.setTotalGastoPlanilla(sum(planilla.getEmpleados(), PlanillaEmpleado::getRemuneracionNeta));
        planilla.setTotalDescuentos(sum(planilla.getEmpleados(), PlanillaEmpleado::getTotalDescuento));
        planilla.setTotalBonificaciones(sum(planilla.getEmpleados(), PlanillaEmpleado::getTotalBonificaciones));
    }

    private YearMonth validarPeriodoCerrado(Integer anio, Integer mes) {
        YearMonth periodo = YearMonth.of(anio, mes);
        YearMonth actual = YearMonth.now(ZoneId.of(timezone));
        if (!periodo.isBefore(actual)) {
            throw new BillingException(HttpStatus.BAD_REQUEST, "Solo se puede calcular un mes ya cerrado");
        }
        return periodo;
    }

    private void validarPlanillaEditableParaAjuste(Integer anio, Integer mes, Long idEmpleado, String mensajeCerrada) {
        PlanillaGeneral planilla = planillaGeneralRepository.findPlanillaDelEmpleado(anio, mes, TipoPlanilla.REGULAR, idEmpleado)
                .orElseThrow(() -> new BillingException(HttpStatus.NOT_FOUND,
                        "Primero calcula la planilla de la empresa del empleado para registrar ajustes"));
        if (planilla.getEstado() != Estado.REVISION) {
            throw new BillingException(HttpStatus.CONFLICT, mensajeCerrada);
        }
    }

    private LocalDate calcularFechaBaja(List<TramoTemporal> tramos, YearMonth periodo) {
        boolean continua = tramos.stream().anyMatch(tramo -> tramo.fechaFinContrato() == null || tramo.fechaFinContrato().isAfter(periodo.atEndOfMonth()));
        if (continua) {
            return null;
        }
        return tramos.stream()
                .map(TramoTemporal::fechaFinContrato)
                .filter(Objects::nonNull)
                .max(LocalDate::compareTo)
                .orElse(null);
    }

    private DetallePlanilla detalle(PlanillaEmpleado fila, TramoPlanillaEmpleado tramo, Concepto concepto, TipoMovimiento tipo, String descripcion, LocalDate fecha, BigDecimal cantidad, BigDecimal tarifa, BigDecimal monto, String fuente) {
        return DetallePlanilla.builder()
                .planillaEmpleado(fila)
                .tramoPlanillaEmpleado(tramo)
                .concepto(concepto)
                .tipoMovimiento(tipo)
                .descripcion(descripcion)
                .fechaReferencia(fecha)
                .cantidad(cantidad)
                .tarifa(tarifa)
                .monto(PlanillaPolicyService.money(monto))
                .fuente(fuente)
                .build();
    }

    private BonoDetalleMeta metaDetalleBono(TipoBono tipo) {
        return switch (tipo) {
            case PUNTUALIDAD -> new BonoDetalleMeta(Concepto.BONO_PUNTUALIDAD, "Bono de puntualidad", "SCHEDULE");
            case MOVILIDAD -> new BonoDetalleMeta(Concepto.BONO_MOVILIDAD, "Bono de movilidad", "SCHEDULE");
            case PRODUCTIVIDAD -> new BonoDetalleMeta(Concepto.BONO_PRODUCTIVIDAD, "Bono de productividad", "LEAD");
            case CAPACITACION -> new BonoDetalleMeta(Concepto.BONO_CAPACITACION, "Bono de capacitacion", "RRHH");
            case LIDERAZGO -> new BonoDetalleMeta(Concepto.BONO_LIDERAZGO, "Bono de liderazgo", "BILLING");
            case ADICIONAL -> new BonoDetalleMeta(Concepto.BONO_ADICIONAL, "Bono adicional", "BILLING");
        };
    }

    private record BonoDetalleMeta(Concepto concepto, String descripcion, String fuente) {
    }

    private PlanillaGeneralResponse toResponse(PlanillaGeneral planilla) {
        return new PlanillaGeneralResponse(
                planilla.getId(),
                planilla.getAnio(),
                planilla.getMes(),
                planilla.getTipoPlanilla(),
                planilla.getIdEmpresaContratista(),
                planilla.getEmpresaContratista(),
                planilla.getEstado(),
                planilla.getMoneda(),
                planilla.getVersionCalculo(),
                planilla.getTotalGastoPlanilla(),
                planilla.getTotalDescuentos(),
                planilla.getTotalBonificaciones(),
                planilla.getCantidadEmpleados(),
                planilla.getApprovedAt(),
                planilla.getApprovedBy(),
                matrizPlanillaService.toResponse(planilla.getMatrizCalculo()),
                planilla.getEmpleados().stream().map(this::toResponse).toList()
        );
    }

    private PlanillaEmpleadoResponse toResponse(PlanillaEmpleado empleado) {
        return new PlanillaEmpleadoResponse(
                empleado.getId(),
                empleado.getIdEmpleado(),
                empleado.getNombres(),
                empleado.getApellidos(),
                empleado.getTipoDocumento(),
                empleado.getNumeroDocumento(),
                empleado.getModalidadDominante(),
                empleado.isMultipleTramos(),
                empleado.getSueldoBasico(),
                empleado.getDiasMes(),
                empleado.getDiasHabiles(),
                empleado.getPagoDiaHabil(),
                empleado.getFechaIngreso(),
                empleado.getFechaBaja(),
                empleado.getDiasValidos(),
                empleado.getSueldoAfecto(),
                empleado.getTardanzas(),
                empleado.getFaltasInjustificadas(),
                empleado.getDescuentoTardanzas(),
                empleado.getDescuentoFaltas(),
                empleado.getAdelantoSueldo(),
                empleado.getTotalDescuento(),
                empleado.getVentasValidas(),
                empleado.getBonoProductividad(),
                empleado.getBonoPuntualidad(),
                empleado.getBonoCapacitacion(),
                empleado.getBonoAdicional(),
                empleado.getMinutosExtras(),
                empleado.getPagoExtras(),
                empleado.getTotalBonificaciones(),
                empleado.getRemuneracionNeta(),
                empleado.getTramos().stream().map(this::toResponse).toList(),
                empleado.getDetalles().stream().map(this::toResponse).toList(),
                empleado.getMinutosObjetivoMes(),
                empleado.getMinutosCumplidosMes(),
                empleado.getMinutosCumplidosMarcacional(),
                empleado.getMinutosCumplidosOperativo(),
                empleado.getMinutosBalanceHoras(),
                empleado.getValorHora(),
                empleado.getPagoHorasAdicionales(),
                empleado.getDescuentoDeficitHoras(),
                empleado.getBaseHoras(),
                empleado.isBaseHorasManual()
        );
    }

    private TramoPlanillaEmpleadoResponse toResponse(TramoPlanillaEmpleado tramo) {
        return new TramoPlanillaEmpleadoResponse(
                tramo.getId(),
                tramo.getIdContrato(),
                tramo.getFechaInicioContrato(),
                tramo.getFechaFinContrato(),
                tramo.getFechaDesdeTramo(),
                tramo.getFechaHastaTramo(),
                tramo.getModalidadTrabajo(),
                tramo.getSueldoBasico(),
                tramo.getHorasDia(),
                tramo.getDiasValidos(),
                tramo.getPagoDiaHabil(),
                tramo.getSueldoAfecto(),
                tramo.getTardanzas(),
                tramo.getFaltasInjustificadas(),
                tramo.getDescuentoTardanzas(),
                tramo.getDescuentoFaltas(),
                tramo.getMinutosExtras(),
                tramo.getPagoExtras(),
                tramo.getMinutosObjetivoMes(),
                tramo.getMinutosCumplidosMes(),
                tramo.getMinutosCumplidosMarcacional(),
                tramo.getMinutosCumplidosOperativo(),
                tramo.getMinutosBalanceHoras(),
                tramo.getValorHora(),
                tramo.getPagoHorasAdicionales(),
                tramo.getDescuentoDeficitHoras()
        );
    }

    private DetallePlanillaResponse toResponse(DetallePlanilla detalle) {
        return new DetallePlanillaResponse(
                detalle.getId(),
                detalle.getTramoPlanillaEmpleado() == null ? null : detalle.getTramoPlanillaEmpleado().getId(),
                detalle.getConcepto(),
                detalle.getTipoMovimiento(),
                detalle.getDescripcion(),
                detalle.getFechaReferencia(),
                detalle.getCantidad(),
                detalle.getTarifa(),
                detalle.getMonto(),
                detalle.getFuente()
        );
    }

    private AdelantoSueldoResponse toResponse(AdelantoSueldo adelanto) {
        return new AdelantoSueldoResponse(
                adelanto.getId(),
                adelanto.getIdEmpleado(),
                adelanto.getAnio(),
                adelanto.getMes(),
                adelanto.getMonto(),
                adelanto.getDescripcion(),
                adelanto.getRegistradoPor(),
                adelanto.getRegistradoAt()
        );
    }

    private BonoAdicionalResponse toResponse(BonoAdicionalEmpleado bono) {
        return new BonoAdicionalResponse(
                bono.getId(),
                bono.getIdEmpleado(),
                bono.getAnio(),
                bono.getMes(),
                bono.getMonto(),
                bono.getComentario(),
                bono.getRegistradoPor(),
                bono.getRegistradoAt()
        );
    }

    private ModalidadTrabajo parseModalidad(String value) {
        return switch (value) {
            case "PART_TIME", "PARTTIME" -> ModalidadTrabajo.PARTTIME;
            case "SEMI_FULL", "SEMIFULLTIME" -> ModalidadTrabajo.SEMIFULLTIME;
            case "FULL_TIME", "FULLTIME" -> ModalidadTrabajo.FULLTIME;
            case "SUPER_FULL", "SUPERFULLTIME" -> ModalidadTrabajo.SUPERFULLTIME;
            default -> throw new BillingException(HttpStatus.UNPROCESSABLE_ENTITY, "Modalidad no soportada para planilla: " + value);
        };
    }

    private TipoDocumento parseTipoDocumento(String value) {
        try {
            return TipoDocumento.valueOf(value);
        } catch (Exception ignored) {
            return TipoDocumento.DNI;
        }
    }

    private int nvl(Integer value) {
        return value == null ? 0 : value;
    }

    private String valor(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private <T> BigDecimal sum(List<T> items, Function<T, BigDecimal> mapper) {
        return PlanillaPolicyService.money(items.stream().map(mapper).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private record TramoTemporal(
            Long idContrato,
            LocalDate fechaInicioContrato,
            LocalDate fechaFinContrato,
            LocalDate fechaDesdeTramo,
            LocalDate fechaHastaTramo,
            ModalidadTrabajo modalidad,
            String categoria,
            BigDecimal sueldoBasico,
            Integer horasDia,
            Integer diasValidos,
            BigDecimal pagoDiaHabil,
            BigDecimal sueldoAfecto,
            Integer tardanzas,
            Integer ingresosTarde,
            Integer faltas,
            BigDecimal descuentoTardanzas,
            BigDecimal descuentoFaltas,
            Integer minutosExtra,
            BigDecimal pagoExtras,
            Integer minutosObjetivo,
            Integer minutosJornada,
            int minutosObjetivoMes,
            int minutosCumplidosMes,
            int minutosMarcacional,
            int minutosOperativo,
            int minutosBalance,
            BigDecimal valorHora,
            BigDecimal montoBalanceConSigno,
            BigDecimal pagoHorasAdicionales,
            BigDecimal descuentoDeficitHoras
    ) {
        TramoPlanillaEmpleado toEntity(PlanillaEmpleado fila) {
            return TramoPlanillaEmpleado.builder()
                    .planillaEmpleado(fila)
                    .idContrato(idContrato)
                    .fechaInicioContrato(fechaInicioContrato)
                    .fechaFinContrato(fechaFinContrato)
                    .fechaDesdeTramo(fechaDesdeTramo)
                    .fechaHastaTramo(fechaHastaTramo)
                    .modalidadTrabajo(modalidad)
                    .sueldoBasico(sueldoBasico)
                    .horasDia(horasDia)
                    .diasValidos(diasValidos)
                    .pagoDiaHabil(pagoDiaHabil)
                    .sueldoAfecto(sueldoAfecto)
                    .tardanzas(tardanzas)
                    .faltasInjustificadas(faltas)
                    .descuentoTardanzas(descuentoTardanzas)
                    .descuentoFaltas(descuentoFaltas)
                    .minutosExtras(minutosExtra)
                    .pagoExtras(pagoExtras)
                    .minutosObjetivoMes(minutosObjetivoMes)
                    .minutosCumplidosMes(minutosCumplidosMes)
                    .minutosCumplidosMarcacional(minutosMarcacional)
                    .minutosCumplidosOperativo(minutosOperativo)
                    .minutosBalanceHoras(minutosBalance)
                    .valorHora(valorHora)
                    .pagoHorasAdicionales(pagoHorasAdicionales)
                    .descuentoDeficitHoras(descuentoDeficitHoras)
                    .build();
        }
    }
}
