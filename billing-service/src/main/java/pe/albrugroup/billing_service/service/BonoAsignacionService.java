package pe.albrugroup.billing_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.billing_service.entity.Bono;
import pe.albrugroup.billing_service.entity.BonoManualEmpleado;
import pe.albrugroup.billing_service.entity.EmpleadoBono;
import pe.albrugroup.billing_service.entity.enums.TipoBono;
import pe.albrugroup.billing_service.entity.request.AsignarBonosRequest;
import pe.albrugroup.billing_service.entity.request.BonoManualRequest;
import pe.albrugroup.billing_service.entity.response.BonoManualResponse;
import pe.albrugroup.billing_service.entity.response.BonoResponse;
import pe.albrugroup.billing_service.entity.response.EmpleadoBonoResponse;
import pe.albrugroup.billing_service.exception.BillingException;
import pe.albrugroup.billing_service.repository.BonoManualEmpleadoRepository;
import pe.albrugroup.billing_service.repository.BonoRepository;
import pe.albrugroup.billing_service.repository.EmpleadoBonoRepository;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Gestion de la asignacion empleado <-> bono y de los montos manuales (p.ej. LIDERAZGO). Es el soporte
 * del tab de planilla para decidir, persona por persona, que bonos se le calculan. No hay seed
 * automatico: todo empleado arranca sin bonos hasta que se le asignen aqui.
 */
@Service
@RequiredArgsConstructor
public class BonoAsignacionService {

    private final BonoRepository bonoRepository;
    private final EmpleadoBonoRepository empleadoBonoRepository;
    private final BonoManualEmpleadoRepository bonoManualEmpleadoRepository;

    @Transactional(readOnly = true)
    public List<BonoResponse> listarCatalogo() {
        return bonoRepository.findAllByOrderByTipoBonoAsc().stream()
                .map(b -> new BonoResponse(b.getId(), b.getTipoBono(), b.getNombre(), b.isActivo()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EmpleadoBonoResponse> listarAsignaciones(Long idEmpleado) {
        Set<TipoBono> asignados = empleadoBonoRepository.findByIdEmpleadoConBono(idEmpleado).stream()
                .filter(EmpleadoBono::isActivo)
                .map(eb -> eb.getBono().getTipoBono())
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(TipoBono.class)));
        return bonoRepository.findAllByOrderByTipoBonoAsc().stream()
                .filter(Bono::isActivo)
                .map(b -> new EmpleadoBonoResponse(b.getTipoBono(), b.getNombre(), asignados.contains(b.getTipoBono())))
                .toList();
    }

    @Transactional
    public List<EmpleadoBonoResponse> asignar(Long idEmpleado, AsignarBonosRequest request) {
        Set<TipoBono> deseados = request.tipos().isEmpty()
                ? EnumSet.noneOf(TipoBono.class)
                : EnumSet.copyOf(request.tipos());
        Map<TipoBono, EmpleadoBono> existentes = empleadoBonoRepository.findByIdEmpleadoConBono(idEmpleado).stream()
                .collect(Collectors.toMap(eb -> eb.getBono().getTipoBono(), Function.identity(), (a, b) -> a));

        for (TipoBono tipo : deseados) {
            EmpleadoBono existente = existentes.get(tipo);
            if (existente != null) {
                existente.setActivo(true);
            } else {
                Bono bono = bonoRepository.findByTipoBono(tipo)
                        .filter(Bono::isActivo)
                        .orElseThrow(() -> new BillingException(HttpStatus.UNPROCESSABLE_ENTITY, "Bono no disponible: " + tipo));
                empleadoBonoRepository.save(EmpleadoBono.builder()
                        .idEmpleado(idEmpleado)
                        .bono(bono)
                        .activo(true)
                        .build());
            }
        }
        existentes.forEach((tipo, existente) -> {
            if (!deseados.contains(tipo)) {
                existente.setActivo(false);
            }
        });
        return listarAsignaciones(idEmpleado);
    }

    @Transactional
    public BonoManualResponse registrarManual(BonoManualRequest request) {
        BonoManualEmpleado entidad = bonoManualEmpleadoRepository
                .findByIdEmpleadoAndAnioAndMesAndTipoBono(request.idEmpleado(), request.anio(), request.mes(), request.tipoBono())
                .orElseGet(BonoManualEmpleado::new);
        entidad.setIdEmpleado(request.idEmpleado());
        entidad.setAnio(request.anio());
        entidad.setMes(request.mes());
        entidad.setTipoBono(request.tipoBono());
        entidad.setMonto(PlanillaPolicyService.money(request.monto()));
        entidad.setRegistradoPor("SYSTEM");
        BonoManualEmpleado guardado = bonoManualEmpleadoRepository.save(entidad);
        return new BonoManualResponse(
                guardado.getId(),
                guardado.getIdEmpleado(),
                guardado.getAnio(),
                guardado.getMes(),
                guardado.getTipoBono(),
                guardado.getMonto(),
                guardado.getRegistradoPor(),
                guardado.getRegistradoAt()
        );
    }
}
