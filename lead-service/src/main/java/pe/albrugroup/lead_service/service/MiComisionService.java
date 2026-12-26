package pe.albrugroup.lead_service.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.configuration.CurrentUser;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.request.PageRequest;
import pe.albrugroup.lead_service.entity.response.ComisionVentaResponse.ComisionVentaAsesorResponse;
import pe.albrugroup.lead_service.entity.response.ComisionVentaResponse.ComisionVentaCorteResponse;
import pe.albrugroup.lead_service.entity.response.ComisionVentaResponse;
import pe.albrugroup.lead_service.entity.response.DashboardVentaResponse.ProveedorRef;
import pe.albrugroup.lead_service.entity.response.LeadPreventaInstalacionAsesorResponse;
import pe.albrugroup.lead_service.entity.response.LeadPreventaInstalacionReporteResponse;
import pe.albrugroup.lead_service.entity.response.MiComisionMensualResponse;
import pe.albrugroup.lead_service.entity.response.MiComisionSemanalResponse;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.exception.ForbiddenException;
import pe.albrugroup.lead_service.service.ComisionIntegracionClient.ModalidadMes;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.FaltasTardanzas;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.ResultadoMensual;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.ResultadoSemanal;
import pe.albrugroup.lead_service.service.comision.ComisionCalculadora.TierEfectivo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * "Mi comision" del asesor autenticado: Comision Mensual y Comision Semanal con el MISMO calculo que los tabs
 * de admin (ver {@link ComisionCalculadora}), filtrado al empleado del token. Nunca recibe un idAsesor.
 */
@Service
@RequiredArgsConstructor
public class MiComisionService {

    private static final Locale ES = Locale.forLanguageTag("es");
    private static final List<String> PROVEEDORES_MENSUAL = List.of("WIN", "CLARO");

    private final CurrentUser currentUser;
    private final ComisionVentaService comisionVentaService;
    private final LeadPreventaInstalacionService preventaInstalacionService;
    private final ProveedorAsesorResolver proveedorAsesorResolver;
    private final ComisionIntegracionClient integracion;
    private final EntityManager entityManager;

    // ── Mensual ──

    @Transactional(readOnly = true)
    public MiComisionMensualResponse mensual(LocalDate mesComisionParam) {
        Long idAsesor = empleadoAutenticado();
        YearMonth actual = OperationalDateTime.currentMonth();
        YearMonth mesComision = mesComisionParam == null ? actual : YearMonth.from(mesComisionParam);
        if (mesComision.isAfter(actual)) {
            throw new BadRequestException("No puedes consultar la comision de un mes futuro");
        }
        String proveedorAsesor = normalizar(proveedorAsesorResolver.resolver().nombre());
        LocalDate hoy = OperationalDateTime.today();

        // Mismo origen que el admin: ventas por corte de cada proveedor, sin fecha limite de morosidad.
        Map<String, ComisionVentaResponse> porProveedor = new HashMap<>();
        for (String prov : PROVEEDORES_MENSUAL) {
            porProveedor.put(prov, comisionVentaService.calcularVentasPorCorte(mesComision.atDay(1), prov, null));
        }

        Map<YearMonth, ModalidadMes> modalidades = new HashMap<>();
        Map<YearMonth, FaltasTardanzas> asistencias = new HashMap<>();
        List<MiComisionMensualResponse.Corte> cortes = new ArrayList<>();
        for (String prov : PROVEEDORES_MENSUAL) {
            for (ComisionVentaCorteResponse corte : porProveedor.get(prov).cortes()) {
                ComisionVentaAsesorResponse fila = corte.asesores().stream()
                        .filter(a -> idAsesor.equals(a.idAsesor()))
                        .findFirst()
                        .orElse(null);
                // El proveedor del asesor se muestra siempre (aunque tenga 0 ventas, para ver su cuota);
                // el otro solo si tiene ventas en ese corte (cambio de equipo), igual que el admin.
                if (fila == null && !prov.equals(proveedorAsesor)) continue;

                YearMonth mesAsistencia = YearMonth.of(corte.anioAsistencia(), corte.mesAsistencia());
                ModalidadMes modMes = modalidades.computeIfAbsent(mesAsistencia,
                        m -> integracion.modalidadMes(idAsesor, m));
                FaltasTardanzas asistencia = asistencias.computeIfAbsent(mesAsistencia,
                        m -> ComisionCalculadora.resumirFaltasTardanzas(
                                integracion.cumplimiento(idAsesor, m.atDay(1), m.atEndOfMonth()), hoy));
                cortes.add(armarCorte(corte, prov, fila, modMes, asistencia));
            }
        }

        // Bajas: sin contrato el dia 1 del mes siguiente al de comision = no comisiona ese mes (regla del admin).
        YearMonth siguiente = mesComision.plusMonths(1);
        ModalidadMes modSiguiente = integracion.modalidadMes(idAsesor, siguiente);
        boolean excluido = ComisionCalculadora.excluidoPorBajaMensual(modSiguiente, siguiente);
        LocalDate fechaBaja = null;
        if (excluido) {
            List<ModalidadMes> fuentes = new ArrayList<>(modalidades.values());
            fuentes.add(integracion.modalidadMes(idAsesor, mesComision));
            fechaBaja = ComisionCalculadora.ultimoDiaConContrato(fuentes);
        }

        double bruta = excluido ? 0 : cortes.stream().mapToDouble(MiComisionMensualResponse.Corte::comisionBruta).sum();
        double neta = excluido ? 0 : cortes.stream().mapToDouble(MiComisionMensualResponse.Corte::comisionFinal).sum();
        return new MiComisionMensualResponse(
                mesComision.atDay(1),
                capitalizar(mesComision.getMonth().getDisplayName(TextStyle.FULL, ES)) + " " + mesComision.getYear(),
                !mesComision.isBefore(actual),
                excluido,
                fechaBaja,
                ComisionCalculadora.redondear2(bruta),
                ComisionCalculadora.redondear2(neta),
                cortes);
    }

    private MiComisionMensualResponse.Corte armarCorte(ComisionVentaCorteResponse corte, String proveedor,
                                                      ComisionVentaAsesorResponse fila, ModalidadMes modMes,
                                                      FaltasTardanzas asistencia) {
        int totales = fila == null ? 0 : fila.ventasTotales();
        int validas = fila == null ? 0 : ComisionCalculadora.ventasValidasMensual(proveedor, fila.ventasLima(), fila.ventasCorte());
        ResultadoMensual r = ComisionCalculadora.calcularMensual(totales, validas, modMes, asistencia);

        TierEfectivo siguiente = r.tiers().stream()
                .filter(t -> totales < t.desde())
                .findFirst()
                .orElse(null);
        Integer paraSiguiente = siguiente == null ? null : (int) Math.ceil(siguiente.desde() - totales);
        int paraCuota = ComisionCalculadora.ventasParaCuota(r.cuota(), r.cumpleCuota(), totales);

        return new MiComisionMensualResponse.Corte(
                corte.mesCorteBase(),
                corte.numeroCorteBase(),
                corte.etiqueta(),
                proveedor,
                "WIN".equals(proveedor) ? "Solo ventas de Lima" : "Ventas de todas las zonas",
                corte.anioAsistencia(),
                corte.mesAsistencia(),
                totales,
                validas,
                r.modalidad(),
                tramosContrato(modMes),
                modMes == null ? 0 : modMes.diasMes(),
                modMes == null ? 0 : modMes.diasConContrato(),
                r.prorrateado(),
                r.cuota(),
                r.cumpleCuota(),
                paraCuota,
                r.factor(),
                r.tiers().stream().map(t -> new MiComisionMensualResponse.Tramo(t.desde(), t.factor())).toList(),
                siguiente == null ? null : new MiComisionMensualResponse.Tramo(siguiente.desde(), siguiente.factor()),
                paraSiguiente,
                ComisionCalculadora.redondear2(r.comisionBruta()),
                r.faltas(),
                r.pctDsctoFaltas(),
                r.minutosTardanza(),
                r.pctDsctoTardanzas(),
                ComisionCalculadora.redondear2(r.montoDescuento()),
                ComisionCalculadora.redondear2(r.comisionFinal()));
    }

    // ── Semanal ──

    @Transactional(readOnly = true)
    public MiComisionSemanalResponse semanal(LocalDate fecha) {
        Long idAsesor = empleadoAutenticado();
        ProveedorRef proveedor = proveedorAsesorResolver.resolver();
        DayOfWeek inicioRegla = switch (normalizar(proveedor.nombre())) {
            case "WIN" -> DayOfWeek.SATURDAY;
            case "CLARO" -> DayOfWeek.FRIDAY;
            default -> throw new ForbiddenException(
                    "Tu proveedor (" + proveedor.nombre() + ") no tiene Comision Semanal");
        };
        LocalDate hoy = OperationalDateTime.today();
        LocalDate referencia = fecha == null ? hoy : fecha;
        LocalDate inicio = referencia.minusDays((referencia.getDayOfWeek().getValue() - inicioRegla.getValue() + 7) % 7);
        if (inicio.isAfter(hoy)) {
            throw new BadRequestException("No puedes consultar una semana futura");
        }
        LocalDate fin = inicio.plusDays(ComisionCalculadora.DIAS_SEMANA - 1);

        desactivarFiltrosEquipo();
        LeadPreventaInstalacionReporteResponse reporte = preventaInstalacionService.listar(
                inicio, fin, inicio, fin, proveedor.id(), idAsesor,
                null, false, null, null,
                PageRequest.builder().pageNumber(0).pageSize(100).sortBy("fechaPreventa").direction("desc").build());
        LeadPreventaInstalacionAsesorResponse fila = reporte.getPorAsesor().stream()
                .filter(a -> idAsesor.equals(a.getIdAsesor()))
                .findFirst()
                .orElse(null);
        int ventas = fila == null ? 0 : (int) fila.getCumplenMismaSemana();

        // Modalidad por dia de la semana y del dia siguiente al cierre (para detectar bajas).
        LocalDate diaSiguiente = fin.plusDays(1);
        Set<YearMonth> meses = new LinkedHashSet<>(List.of(
                YearMonth.from(inicio), YearMonth.from(fin), YearMonth.from(diaSiguiente)));
        Map<YearMonth, ModalidadMes> modalidades = new HashMap<>();
        for (YearMonth m : meses) modalidades.put(m, integracion.modalidadMes(idAsesor, m));
        Map<LocalDate, String> modalidadPorDia = ComisionCalculadora.modalidadPorDia(modalidades, inicio, diaSiguiente);
        boolean excluido = ComisionCalculadora.excluidoPorBajaSemanal(modalidadPorDia, fin);
        LocalDate fechaBaja = excluido ? ComisionCalculadora.fechaBajaSemanal(modalidadPorDia) : null;

        ResultadoSemanal r = ComisionCalculadora.calcularSemanal(ventas, inicio, fin, modalidadPorDia);
        int paraCuota = ComisionCalculadora.ventasParaCuota(r.cuota(), r.cumpleCuota(), ventas);
        List<MiComisionSemanalResponse.Lead> leads = reporte.getDetalle().getContent().stream()
                .map(l -> new MiComisionSemanalResponse.Lead(l.getIdLead(), l.getNombreCliente(),
                        l.getFechaPreventa(), l.getFechaInstalacion(), l.getEstadoCumplimientoSemana()))
                .toList();

        return new MiComisionSemanalResponse(
                proveedor,
                inicio,
                fin,
                !hoy.isAfter(fin),
                excluido,
                fechaBaja,
                ventas,
                fila == null ? 0 : (int) fila.getPendientesInstalacion(),
                fila == null ? 0 : (int) fila.getNoCumplenMismaSemana(),
                fila == null ? 0 : (int) fila.getTotalPreventas(),
                r.tramos().stream()
                        .map(t -> new MiComisionMensualResponse.TramoContrato(t.modalidad(), t.desde(), t.hasta(), t.dias()))
                        .toList(),
                r.diasConContrato(),
                r.prorrateado(),
                r.cuota(),
                r.cumpleCuota(),
                paraCuota,
                ComisionCalculadora.PAGO_POR_VENTA_SEMANAL,
                excluido ? 0 : r.pago(),
                leads);
    }

    // ── Helpers ──

    private Long empleadoAutenticado() {
        Long id = currentUser.empleadoID();
        if (id == null) {
            throw new ForbiddenException("No se pudo identificar al empleado de la sesion");
        }
        return id;
    }

    private static List<MiComisionMensualResponse.TramoContrato> tramosContrato(ModalidadMes modMes) {
        if (modMes == null || modMes.tramos() == null) return List.of();
        return modMes.tramos().stream()
                .map(t -> new MiComisionMensualResponse.TramoContrato(t.modalidad(), t.desde(), t.hasta(), t.dias()))
                .toList();
    }

    /** Las consultas se acotan por idAsesor del token: los filtros de equipo/proveedor de sesion no aplican. */
    private void desactivarFiltrosEquipo() {
        Session session = entityManager.unwrap(Session.class);
        for (String filtro : List.of("equipoFilter", "proveedorFilter", "proveedorOrigenFilter")) {
            if (session.getEnabledFilter(filtro) != null) {
                session.disableFilter(filtro);
            }
        }
    }

    private static String normalizar(String nombre) {
        return nombre == null ? "" : nombre.trim().toUpperCase(ES);
    }

    private static String capitalizar(String texto) {
        if (texto == null || texto.isEmpty()) return texto;
        return Character.toUpperCase(texto.charAt(0)) + texto.substring(1);
    }
}
