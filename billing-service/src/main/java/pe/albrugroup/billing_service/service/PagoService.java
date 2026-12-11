package pe.albrugroup.billing_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.billing_service.entity.PagoEmpleado;
import pe.albrugroup.billing_service.entity.PlanillaEmpleado;
import pe.albrugroup.billing_service.entity.PlanillaGeneral;
import pe.albrugroup.billing_service.entity.enums.Estado;
import pe.albrugroup.billing_service.entity.enums.TipoPlanilla;
import pe.albrugroup.billing_service.entity.request.PagoRequest;
import pe.albrugroup.billing_service.entity.response.PagoResponse;
import pe.albrugroup.billing_service.exception.BillingException;
import pe.albrugroup.billing_service.repository.PagoEmpleadoRepository;
import pe.albrugroup.billing_service.repository.PlanillaGeneralRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Registro de pagos reales por empleado. Permite llevar la cuenta de a quien se le fue pagando (uno por
 * uno) y el monto efectivamente pagado (que puede diferir del calculado). Cuando todos los empleados del
 * periodo quedan pagados, la planilla pasa a PAGADO; al revertir un pago, vuelve a su estado previo.
 */
@Service
@RequiredArgsConstructor
public class PagoService {

    private final PagoEmpleadoRepository pagoRepository;
    private final PlanillaGeneralRepository planillaGeneralRepository;
    private final Clock clock = Clock.systemUTC();

    @Transactional
    public PagoResponse registrarPago(PagoRequest request) {
        PlanillaGeneral planilla = obtenerPlanilla(request.anio(), request.mes(), request.idEmpleado());
        PlanillaEmpleado empleado = planilla.getEmpleados().stream()
                .filter(e -> e.getIdEmpleado().equals(request.idEmpleado()))
                .findFirst()
                .orElseThrow(() -> new BillingException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "El empleado no esta en la planilla calculada del periodo"));

        var montoCalculado = PlanillaPolicyService.money(empleado.getRemuneracionNeta());
        var montoReal = request.montoReal() != null
                ? PlanillaPolicyService.money(request.montoReal())
                : montoCalculado;

        PagoEmpleado pago = pagoRepository
                .findByIdEmpleadoAndAnioAndMes(request.idEmpleado(), request.anio(), request.mes())
                .orElseGet(PagoEmpleado::new);
        pago.setIdEmpleado(request.idEmpleado());
        pago.setAnio(request.anio());
        pago.setMes(request.mes());
        pago.setMontoCalculado(montoCalculado);
        pago.setMontoReal(montoReal);
        pago.setComentario(request.comentario());
        pago.setFechaPago(Instant.now(clock));
        pago.setRegistradoPor("SYSTEM");
        PagoEmpleado guardado = pagoRepository.save(pago);

        recalcularEstadoPlanilla(planilla);
        return toResponse(guardado);
    }

    @Transactional
    public void anularPago(Long idEmpleado, Integer anio, Integer mes) {
        pagoRepository.findByIdEmpleadoAndAnioAndMes(idEmpleado, anio, mes)
                .ifPresent(pagoRepository::delete);
        planillaGeneralRepository.findPlanillaDelEmpleado(anio, mes, TipoPlanilla.REGULAR, idEmpleado)
                .ifPresent(this::recalcularEstadoPlanilla);
    }

    @Transactional(readOnly = true)
    public List<PagoResponse> listarPagos(Integer anio, Integer mes) {
        return pagoRepository.findByAnioAndMes(anio, mes).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Pone la planilla en PAGADO cuando todos sus empleados tienen pago registrado; si ya no es asi
     * (p.ej. se anulo un pago), la reabre a su estado previo (APROBADO si fue aprobada, si no REVISION).
     */
    private void recalcularEstadoPlanilla(PlanillaGeneral planilla) {
        Set<Long> idsPlanilla = planilla.getEmpleados().stream()
                .map(PlanillaEmpleado::getIdEmpleado)
                .collect(Collectors.toSet());
        if (idsPlanilla.isEmpty()) {
            return;
        }
        long pagados = pagoRepository.findByAnioAndMes(planilla.getAnio(), planilla.getMes()).stream()
                .map(PagoEmpleado::getIdEmpleado)
                .filter(idsPlanilla::contains)
                .distinct()
                .count();
        boolean todosPagados = pagados >= idsPlanilla.size();
        if (todosPagados) {
            planilla.setEstado(Estado.PAGADO);
        } else if (planilla.getEstado() == Estado.PAGADO) {
            planilla.setEstado(planilla.getApprovedAt() != null ? Estado.APROBADO : Estado.REVISION);
        }
    }

    private PlanillaGeneral obtenerPlanilla(Integer anio, Integer mes, Long idEmpleado) {
        return planillaGeneralRepository.findPlanillaDelEmpleado(anio, mes, TipoPlanilla.REGULAR, idEmpleado)
                .orElseThrow(() -> new BillingException(HttpStatus.NOT_FOUND,
                        "El empleado no esta en ninguna planilla calculada del periodo (calcula la planilla de su empresa)"));
    }

    private PagoResponse toResponse(PagoEmpleado pago) {
        return new PagoResponse(
                pago.getIdEmpleado(),
                pago.getAnio(),
                pago.getMes(),
                pago.getMontoCalculado(),
                pago.getMontoReal(),
                pago.getComentario(),
                pago.getFechaPago(),
                pago.getRegistradoPor()
        );
    }
}
