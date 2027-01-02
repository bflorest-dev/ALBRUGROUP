package pe.albrugroup.lead_service.service;

import pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.CalendarioFacturacionPostventa;
import pe.albrugroup.lead_service.entity.EncuestaPostventa;
import pe.albrugroup.lead_service.entity.Lead;
import pe.albrugroup.lead_service.entity.PeriodoFacturacionPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoEncuestaPostventa;
import pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa;
import pe.albrugroup.lead_service.entity.enums.PrioridadEncuestaPostventa;
import pe.albrugroup.lead_service.entity.enums.TipoEncuestaPostventa;
import pe.albrugroup.lead_service.repository.CalendarioFacturacionPostventaRepository;
import pe.albrugroup.lead_service.repository.EncuestaPostventaRepository;
import pe.albrugroup.lead_service.repository.PeriodoFacturacionPostventaRepository;
import pe.albrugroup.lead_service.service.facturacion.CalculadoraFacturacionPostventa;
import pe.albrugroup.lead_service.service.facturacion.CalculadoraFacturacionPostventaResolver;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class CalendarioFacturacionPostventaService {

    private final CalendarioFacturacionPostventaRepository calendarioRepository;
    private final PeriodoFacturacionPostventaRepository periodoRepository;
    private final EncuestaPostventaRepository encuestaRepository;
    private final CalculadoraFacturacionPostventaResolver calculadoraResolver;

    @Transactional
    public void inicializarGestionPostventa(Lead lead, LocalDate fechaInstalacion) {
        inicializarGestionPostventa(lead, fechaInstalacion, null);
    }

    /**
     * Variante historica usada por subsanacion. Mantiene las reglas de calculo normales, pero permite
     * fijar el timestamp operativo de los artefactos iniciales sin alterar la fecha real de auditoria.
     */
    @Transactional
    public void inicializarGestionPostventa(Lead lead, LocalDate fechaInstalacion, Instant createdAt) {
        if (calendarioRepository.findByLeadId(lead.getId()).isPresent()) {
            return;
        }

        CalculadoraFacturacionPostventa calculadora = calculadoraResolver.resolver(lead);
        CalendarioFacturacionPostventa calendarioNuevo = calculadora.crearCalendario(lead, fechaInstalacion);
        if (calendarioNuevo.getTipoReglaProveedor() == TipoReglaFacturacion.CLARO) {
            lead.setDiaCorteFacturacion(calendarioNuevo.getDiaCorte());
        }
        calendarioNuevo.setCreatedAt(createdAt);
        CalendarioFacturacionPostventa calendario = calendarioRepository.save(calendarioNuevo);

        PeriodoFacturacionPostventa primerPeriodo = calculadora.crearPeriodo(calendario, 1);
        primerPeriodo.setEstado(EstadoPeriodoFacturacionPostventa.ABIERTO);
        primerPeriodo.setCreatedAt(createdAt);
        periodoRepository.save(primerPeriodo);

        encuestaRepository.save(crearEncuestaInicial(lead, createdAt));
    }

    @Transactional
    public void sincronizarFechaInstalacionExistente(Lead lead, LocalDate fechaInstalacion) {
        calendarioRepository.findByLeadId(lead.getId())
                .ifPresent(calendario -> sincronizarCalendario(calendario, lead, fechaInstalacion));
    }

    private void sincronizarCalendario(
            CalendarioFacturacionPostventa calendario,
            Lead lead,
            LocalDate fechaInstalacion
    ) {
        CalculadoraFacturacionPostventa calculadora = calculadoraResolver.resolver(lead);
        CalendarioFacturacionPostventa recalculado = calculadora.crearCalendario(lead, fechaInstalacion);

        calendario.setFechaInstalacion(recalculado.getFechaInstalacion());
        calendario.setProveedorSnapshot(recalculado.getProveedorSnapshot());
        calendario.setPlanSnapshot(recalculado.getPlanSnapshot());
        calendario.setMesesPermanenciaSnapshot(recalculado.getMesesPermanenciaSnapshot());
        calendario.setMontoPlanSnapshot(recalculado.getMontoPlanSnapshot());
        calendario.setTipoReglaProveedor(recalculado.getTipoReglaProveedor());
        calendario.setDiaCorte(recalculado.getDiaCorte());
        calendario.setDiaEmisionEstimado(recalculado.getDiaEmisionEstimado());
        calendario.setDiaVencimiento(recalculado.getDiaVencimiento());
        calendario.setMesCorteBase(recalculado.getMesCorteBase());
        calendario.setNumeroCorteBase(recalculado.getNumeroCorteBase());
        calendario.setBloqueFacturacion(recalculado.getBloqueFacturacion());
        calendario.setRequiereProrrateoInicial(recalculado.getRequiereProrrateoInicial());
        calendarioRepository.save(calendario);
        if (calendario.getTipoReglaProveedor() == TipoReglaFacturacion.CLARO) {
            lead.setDiaCorteFacturacion(calendario.getDiaCorte());
            for (PeriodoFacturacionPostventa periodo : periodoRepository.findByLeadIdOrderByNumeroPeriodoAsc(lead.getId())) {
                PeriodoFacturacionPostventa estimado = calculadora.crearPeriodo(calendario, periodo.getNumeroPeriodo());
                periodo.setFechaInicioPeriodo(estimado.getFechaInicioPeriodo());
                periodo.setFechaFinPeriodo(estimado.getFechaFinPeriodo());
                periodo.setFechaCorteEstimada(estimado.getFechaCorteEstimada());
                periodo.setFechaEmisionEstimada(estimado.getFechaEmisionEstimada());
                periodo.setFechaVencimientoEstimado(estimado.getFechaVencimientoEstimado());
                // Las excepciones manuales futuras se mantienen; solo Flyway normaliza el histórico.
                periodoRepository.save(periodo);
            }
        }
    }

    private EncuestaPostventa crearEncuestaInicial(Lead lead) {
        return crearEncuestaInicial(lead, null);
    }

    private EncuestaPostventa crearEncuestaInicial(Lead lead, Instant createdAt) {
        LocalDateTime ahora = createdAt == null
                ? LocalDateTime.now(OperationalDateTime.ZONE)
                : LocalDateTime.ofInstant(createdAt, OperationalDateTime.ZONE);
        return EncuestaPostventa.builder()
                .lead(lead)
                .tipoEncuesta(TipoEncuestaPostventa.SATISFACCION_ASESOR)
                .estado(EstadoEncuestaPostventa.PENDIENTE)
                .prioridad(PrioridadEncuestaPostventa.NORMAL)
                .fechaProgramada(ahora)
                .fechaLimite(ahora.plusHours(48))
                .numeroEncuesta(1)
                .createdAt(createdAt)
                .build();
    }
}
