package pe.albrugroup.billing_service.service.bono;

import org.springframework.stereotype.Service;
import pe.albrugroup.billing_service.entity.Bono;
import pe.albrugroup.billing_service.entity.BonoConfig;
import pe.albrugroup.billing_service.entity.enums.ModalidadTrabajo;
import pe.albrugroup.billing_service.entity.enums.TipoBono;
import pe.albrugroup.billing_service.repository.BonoRepository;
import pe.albrugroup.billing_service.repository.EmpleadoBonoRepository;
import pe.albrugroup.billing_service.service.PlanillaPolicyService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Orquestador de bonos. Carga el catalogo + config + asignaciones una vez por planilla y, por empleado,
 * ejecuta la calculadora de cada bono que tenga asignado (o manual, para LIDERAZGO). No conoce la logica
 * interna de ningun bono: solo despacha a su CalculadoraBono.
 */
@Service
public class BonoCalculoService {

    private final BonoRepository bonoRepository;
    private final EmpleadoBonoRepository empleadoBonoRepository;
    private final Map<TipoBono, CalculadoraBono> calculadoras;

    public BonoCalculoService(
            BonoRepository bonoRepository,
            EmpleadoBonoRepository empleadoBonoRepository,
            List<CalculadoraBono> calculadoras
    ) {
        this.bonoRepository = bonoRepository;
        this.empleadoBonoRepository = empleadoBonoRepository;
        this.calculadoras = calculadoras.stream()
                .collect(Collectors.toMap(CalculadoraBono::tipo, Function.identity()));
    }

    /** Pre-carga catalogo (config por bono/modalidad) y asignaciones activas de los empleados dados. */
    public ContextoCatalogo cargarContexto(List<Long> empleados) {
        Map<TipoBono, Map<ModalidadTrabajo, ConfigBonoValor>> config = new EnumMap<>(TipoBono.class);
        for (Bono bono : bonoRepository.findAllConConfig()) {
            Map<ModalidadTrabajo, ConfigBonoValor> porModalidad = new HashMap<>();
            for (BonoConfig c : bono.getConfigs()) {
                porModalidad.put(c.getModalidad(),
                        new ConfigBonoValor(PlanillaPolicyService.money(c.getMonto()), c.getVentasMinimas()));
            }
            config.put(bono.getTipoBono(), porModalidad);
        }

        Map<Long, Set<TipoBono>> asignados = new HashMap<>();
        if (!empleados.isEmpty()) {
            empleadoBonoRepository.findActivasByEmpleados(empleados).forEach(eb ->
                    asignados.computeIfAbsent(eb.getIdEmpleado(), k -> EnumSet.noneOf(TipoBono.class))
                            .add(eb.getBono().getTipoBono()));
        }
        return new ContextoCatalogo(config, asignados);
    }

    /** Calcula los bonos de un empleado: los asignados con calculadora, mas LIDERAZGO si hay monto manual. */
    public List<BonoCalculado> calcular(ContextoCatalogo catalogo, ContextoBonoEmpleado ctx) {
        Set<TipoBono> tipos = EnumSet.noneOf(TipoBono.class);
        tipos.addAll(catalogo.asignados().getOrDefault(ctx.idEmpleado(), Set.of()));
        if (ctx.montoManualLiderazgo() != null) {
            tipos.add(TipoBono.LIDERAZGO);
        }

        List<BonoCalculado> resultados = new ArrayList<>();
        for (TipoBono tipo : tipos) {
            CalculadoraBono calculadora = calculadoras.get(tipo);
            if (calculadora == null) {
                // Bono sin logica propia en este flujo (p.ej. ADICIONAL, que se maneja aparte). Se omite.
                continue;
            }
            ConfigBonoValor cfg = resolverConfig(catalogo, tipo, ctx.modalidad());
            BigDecimal monto = PlanillaPolicyService.money(calculadora.calcular(ctx, cfg));
            resultados.add(new BonoCalculado(tipo, monto));
        }
        return resultados;
    }

    private ConfigBonoValor resolverConfig(ContextoCatalogo catalogo, TipoBono tipo, ModalidadTrabajo modalidad) {
        Map<ModalidadTrabajo, ConfigBonoValor> porModalidad = catalogo.config().get(tipo);
        if (porModalidad == null) {
            return null;
        }
        ConfigBonoValor especifica = porModalidad.get(modalidad);
        // Fallback al monto unico (config con modalidad null), p.ej. CAPACITACION.
        return especifica != null ? especifica : porModalidad.get(null);
    }

    /** Catalogo + asignaciones precargados para el calculo de una planilla. */
    public record ContextoCatalogo(
            Map<TipoBono, Map<ModalidadTrabajo, ConfigBonoValor>> config,
            Map<Long, Set<TipoBono>> asignados
    ) {
    }
}
