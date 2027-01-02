package pe.albrugroup.lead_service.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.CalendarioFacturacionPostventa;
import pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion;
import pe.albrugroup.lead_service.entity.response.CiclosPostventaResponse;
import pe.albrugroup.lead_service.entity.response.CiclosPostventaResponse.Ciclo;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.repository.ProveedorRepository;
import pe.albrugroup.lead_service.service.facturacion.MatrizCiclosClaro;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CiclosPostventaService {
    private final ProveedorRepository proveedorRepository;
    private final PostventaAsesorProveedorService scopeService;

    public CiclosPostventaResponse listar(LocalDate fechaGestion) {
        LocalDate referencia = OperationalDateTime.resolveDate(fechaGestion);
        var scope = scopeService.resolverScopeActual();
        if (scope.vacio()) return new CiclosPostventaResponse(referencia, List.of());
        var proveedores = proveedorRepository.listarPorActivo(true).stream()
                .filter(p -> !scope.restringido() || scope.proveedorIds().contains(p.getId()))
                .filter(p -> p.getTipoReglaFacturacion() == TipoReglaFacturacion.CLARO
                        || p.getTipoReglaFacturacion() == TipoReglaFacturacion.WIN)
                .map(p -> {
                    List<Ciclo> ciclos = opciones(p.getTipoReglaFacturacion(), referencia);
                    Integer sugerido = p.getTipoReglaFacturacion() == TipoReglaFacturacion.CLARO
                            ? ciclos.stream().min(Comparator.comparing(Ciclo::proximoVencimiento)
                                .thenComparingInt(Ciclo::ciclo)).orElseThrow().ciclo() : null;
                    return new CiclosPostventaResponse.ProveedorCiclos(p.getId(), p.getNombre(),
                            p.getTipoReglaFacturacion(), sugerido, ciclos);
                }).toList();
        return new CiclosPostventaResponse(referencia, proveedores);
    }

    public void validarCiclo(int ciclo) {
        var proveedores = listar(null).proveedores();
        if (proveedores.size() != 1) {
            throw new BadRequestException("Selecciona un proveedor para filtrar por ciclo");
        }
        if (proveedores.get(0).ciclos().stream().noneMatch(c -> c.ciclo() == ciclo)) {
            throw new BadRequestException("Ciclo no valido para el proveedor activo: " + ciclo);
        }
    }

    public void validarFiltroCorteWin() {
        var proveedores = listar(null).proveedores();
        if (proveedores.size() != 1 || proveedores.get(0).tipoRegla() != TipoReglaFacturacion.WIN) {
            throw new BadRequestException("Los cortes mensuales solo se aplican al proveedor WIN; CLARO se filtra por ciclo");
        }
    }

    public static List<Ciclo> opciones(TipoReglaFacturacion tipo, LocalDate referencia) {
        if (tipo == TipoReglaFacturacion.CLARO) {
            return MatrizCiclosClaro.REGLAS.stream().map(r -> new Ciclo(r.ciclo(), r.diaPago(),
                    r.vencimiento(MatrizCiclosClaro.siguienteMesPago(r, referencia)))).toList();
        }
        if (tipo == TipoReglaFacturacion.WIN) {
            LocalDate fecha = siguientePagoWin(referencia);
            return List.of(new Ciclo(1, 28, fecha), new Ciclo(2, 28, fecha));
        }
        return List.of();
    }

    public static Integer ciclo(CalendarioFacturacionPostventa calendario) {
        if (calendario == null) return null;
        if (calendario.getTipoReglaProveedor() == TipoReglaFacturacion.CLARO) return calendario.getDiaCorte();
        if (calendario.getTipoReglaProveedor() == TipoReglaFacturacion.WIN) return calendario.getNumeroCorteBase();
        return null;
    }

    /** Referencia calendario de gestión; no implica que ese recibo esté emitido o pagado. */
    public static Ventana ventana(CalendarioFacturacionPostventa calendario, LocalDate referencia) {
        if (calendario.getFechaInstalacion() == null) return new Ventana(null, null);
        YearMonth primero;
        YearMonth objetivo;
        LocalDate vencimiento;
        if (calendario.getTipoReglaProveedor() == TipoReglaFacturacion.CLARO) {
            var regla = MatrizCiclosClaro.desdeInstalacion(calendario.getFechaInstalacion());
            primero = MatrizCiclosClaro.primeraEmision(calendario.getFechaInstalacion()).plusMonths(regla.mesesHastaPago());
            objetivo = MatrizCiclosClaro.siguienteMesPago(regla, referencia);
            vencimiento = regla.vencimiento(objetivo);
        } else if (calendario.getTipoReglaProveedor() == TipoReglaFacturacion.WIN
                && calendario.getMesCorteBase() != null && calendario.getNumeroCorteBase() != null) {
            primero = YearMonth.from(calendario.getMesCorteBase()).plusMonths(calendario.getNumeroCorteBase() == 2 ? 1 : 0);
            vencimiento = siguientePagoWin(referencia);
            objetivo = YearMonth.from(vencimiento);
        } else {
            return new Ventana(null, null);
        }
        int numero = Math.toIntExact(ChronoUnit.MONTHS.between(primero, objetivo)) + 1;
        return numero > 0 ? new Ventana(numero, vencimiento) : new Ventana(null, null);
    }

    private static LocalDate siguientePagoWin(LocalDate referencia) {
        LocalDate fecha = YearMonth.from(referencia).atDay(28);
        return fecha.isBefore(referencia) ? fecha.plusMonths(1) : fecha;
    }

    /** Orden global antes de paginar. Solo contiene constantes numéricas derivadas del calendario
     * del servidor; nunca interpola texto o nombres de campo recibidos del cliente. */
    public static String ordenRecibos(LocalDate referencia) {
        StringBuilder claro = new StringBuilder("CASE c.diaCorte ");
        for (var regla : MatrizCiclosClaro.REGLAS) {
            YearMonth mes = MatrizCiclosClaro.siguienteMesPago(regla, referencia);
            claro.append("WHEN ").append(regla.ciclo()).append(" THEN ")
                    .append(mes.getYear() * 12 + mes.getMonthValue()).append(' ');
        }
        claro.append("ELSE NULL END");
        LocalDate win = siguientePagoWin(referencia);
        return "COALESCE(GREATEST(0, CASE "
                + "WHEN c.tipoReglaProveedor = pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion.CLARO "
                + "THEN (" + claro + ") - (YEAR(c.fechaInstalacion)*12 + MONTH(c.fechaInstalacion)) "
                + "- CASE WHEN DAY(c.fechaInstalacion)>=12 THEN 1 ELSE 0 END + 1 "
                + "WHEN c.tipoReglaProveedor = pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion.WIN "
                + "THEN " + (win.getYear() * 12 + win.getMonthValue())
                + " - (YEAR(c.mesCorteBase)*12 + MONTH(c.mesCorteBase)) "
                + "- CASE WHEN c.numeroCorteBase=2 THEN 1 ELSE 0 END + 1 ELSE NULL END),0)";
    }

    public record Ventana(Integer numeroRecibo, LocalDate vencimiento) { }
}
