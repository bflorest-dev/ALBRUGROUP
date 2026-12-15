package pe.albrugroup.lead_service.service;

import pe.albrugroup.lead_service.repository.PostventaSemaforoJpql;
import org.springframework.data.domain.Sort;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.enums.CampoTipificacion;
import pe.albrugroup.lead_service.entity.enums.ColumnaExplorador;
import pe.albrugroup.lead_service.entity.enums.ColumnaExplorador.Fuente;
import pe.albrugroup.lead_service.entity.enums.FechaExplorador;
import pe.albrugroup.lead_service.entity.enums.VistaExplorador;
import pe.albrugroup.lead_service.entity.request.ExploradorLeadsFilter;

import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Arma el JPQL del Explorador de Leads a partir de un filtro ya validado por
 * {@link ExploradorLeadsService}. Todo valor del usuario va como parametro; lo unico que se concatena
 * son expresiones del catalogo {@link ColumnaExplorador} / {@link FechaExplorador} (whitelist) y la
 * fecha de hoy formateada por el servidor.
 */
class ExploradorLeadsQueryBuilder {

    private static final Map<Fuente, String> JOINS = new EnumMap<>(Fuente.class);

    static {
        JOINS.put(Fuente.CONTACTO, " LEFT JOIN l.contacto c");
        JOINS.put(Fuente.DATOS_PREVENTA, " LEFT JOIN l.datosPreventa dp");
        JOINS.put(Fuente.DIRECCION, " LEFT JOIN l.direccion dir");
        JOINS.put(Fuente.UBICACION, " LEFT JOIN Distrito dist ON dist.codigo = dir.ubigeoDomicilio"
                + " LEFT JOIN dist.provincia prv LEFT JOIN dist.departamento dep");
        JOINS.put(Fuente.PROVEEDOR, " LEFT JOIN l.proveedor prov");
        JOINS.put(Fuente.PROVEEDOR_ORIGEN, " LEFT JOIN l.proveedorOrigen provOrigen");
        JOINS.put(Fuente.CAMPANA, " LEFT JOIN l.campana camp");
        JOINS.put(Fuente.ORIGEN, " LEFT JOIN l.origen orig");
        JOINS.put(Fuente.PLAN, " LEFT JOIN l.plan pl");
        JOINS.put(Fuente.INTERNET, " LEFT JOIN pl.internet net");
        JOINS.put(Fuente.ZONA, " LEFT JOIN l.zona z");
        JOINS.put(Fuente.SEGUIMIENTO, " LEFT JOIN LeadSeguimiento seg ON seg.idLead = l.id");
        JOINS.put(Fuente.RESUMEN, " LEFT JOIN LeadEtapaResumen er ON er.idLead = l.id AND er.etapa = l.etapa");
        JOINS.put(Fuente.RESUMEN_PREVENTA, " LEFT JOIN LeadEtapaResumen rp ON rp.idLead = l.id"
                + " AND rp.etapa = pe.albrugroup.lead_service.entity.enums.Etapa.PREVENTA");
        JOINS.put(Fuente.CALENDARIO, " LEFT JOIN CalendarioFacturacionPostventa cal ON cal.lead = l AND cal.activo = true");
    }

    private final ExploradorLeadsFilter filter;
    private final VistaExplorador vista;
    private final CampoTipificacion rango;
    private final String hoyLiteral;
    private final List<ColumnaExplorador> columnas;
    private final ColumnaExplorador ordenarPor;
    private final Sort.Direction direccion;
    private final ColumnaExplorador agruparPor;

    private final Set<Fuente> joins = EnumSet.noneOf(Fuente.class);
    private final StringBuilder where = new StringBuilder();
    private final Map<String, Object> params = new HashMap<>();

    ExploradorLeadsQueryBuilder(
            ExploradorLeadsFilter filter,
            List<ColumnaExplorador> columnas,
            ColumnaExplorador ordenarPor,
            Sort.Direction direccion,
            ColumnaExplorador agruparPor,
            LocalDate hoy
    ) {
        this.filter = filter;
        this.vista = filter.getVista();
        this.rango = vista == VistaExplorador.PREVENTA
                ? (filter.getRangoTipificacion() != null ? filter.getRangoTipificacion() : CampoTipificacion.MAYOR)
                : CampoTipificacion.ULTIMA;
        // Literal y no parametro: la misma expresion de PAGO puede aparecer en SELECT, WHERE y ORDER BY,
        // y como parametro cada aparicion seria un bind distinto. La fecha la formatea el servidor.
        this.hoyLiteral = "{d '" + hoy + "'}";
        this.columnas = columnas;
        this.ordenarPor = ordenarPor;
        this.direccion = direccion;
        this.agruparPor = agruparPor;

        columnas.forEach(this::requireColumna);
        requireColumna(ordenarPor);
        if (agruparPor != null) {
            requireColumna(agruparPor);
        }
        buildWhere();
    }

    // ── Queries ──

    String dataQuery() {
        StringBuilder sb = new StringBuilder("SELECT l.id");
        for (ColumnaExplorador col : columnas) {
            sb.append(", ").append(expr(col));
        }
        // PAGO va acompanado del recibo al que se refiere (ultima posicion del SELECT).
        if (incluyeRecibo()) {
            sb.append(", ").append(PostventaSemaforoJpql.RECIBO_PAGO);
        }
        appendFromWhere(sb);
        appendOrderBy(sb);
        return sb.toString();
    }

    /** true si {@link #dataQuery()} agrega al final el numero de recibo de PAGO. */
    boolean incluyeRecibo() {
        return columnas.contains(ColumnaExplorador.PAGO);
    }

    String countQuery() {
        StringBuilder sb = new StringBuilder("SELECT COUNT(l)");
        appendFromWhere(sb);
        return sb.toString();
    }

    /** Conteo por grupo en SQL (columnas sin subconsulta). Columnas: [valor, cantidad]. */
    String groupCountQuery() {
        String g = expr(agruparPor);
        StringBuilder sb = new StringBuilder("SELECT ").append(g).append(", COUNT(l)");
        appendFromWhere(sb);
        sb.append(" GROUP BY ").append(g);
        sb.append(" ORDER BY ").append(g).append(" ASC NULLS LAST");
        return sb.toString();
    }

    /**
     * Valores de la columna de agrupacion para todas las filas (columnas derivadas por subconsulta):
     * agrupar por una subconsulta correlacionada no es portable, asi que se cuenta en Java.
     */
    String groupValuesQuery() {
        StringBuilder sb = new StringBuilder("SELECT ").append(expr(agruparPor));
        appendFromWhere(sb);
        return sb.toString();
    }

    /** Filas del .alb, en el mismo orden que la tabla. Formato fijo: lo consume el GTR. */
    String albQuery() {
        requireFuente(Fuente.DATOS_PREVENTA);
        StringBuilder sb = new StringBuilder("SELECT l.prefijo, l.lead, l.usermeta,"
                + " dp.numeroDocumentoTitularServicio, l.direccionSnapshot, dp.nombreTitularServicio");
        appendFromWhere(sb);
        appendOrderBy(sb);
        return sb.toString();
    }

    Map<String, Object> params() {
        return params;
    }

    // ── Expresiones ──

    String expr(ColumnaExplorador col) {
        return switch (col) {
            case TIPIFICACION -> switch (rango) {
                case PRIMERA -> "er.primeraCodigoTipificacion";
                case ULTIMA -> "er.ultimaCodigoTipificacion";
                case MAYOR -> "er.mayorRangoCodigoTipificacion";
            };
            case SUBTIPIFICACION -> switch (rango) {
                case PRIMERA -> "er.primeraCodigoSubtipificacion";
                case ULTIMA -> "er.ultimaCodigoSubtipificacion";
                case MAYOR -> "er.mayorRangoCodigoSubtipificacion";
            };
            case PAGO -> col.getJpql().replace(":hoy", hoyLiteral);
            default -> col.getJpql();
        };
    }

    /** Expresion(es) para ORDER BY: el corte ordena por mes y numero, no por el texto. */
    private String sortExpr(ColumnaExplorador col, String dir) {
        if (col == ColumnaExplorador.CORTE) {
            return "cal.mesCorteBase " + dir + " NULLS LAST, cal.numeroCorteBase " + dir + " NULLS LAST";
        }
        return expr(col) + " " + dir + " NULLS LAST";
    }

    private void appendOrderBy(StringBuilder sb) {
        String dir = direccion == Sort.Direction.ASC ? "ASC" : "DESC";
        sb.append(" ORDER BY ");
        if (agruparPor != null) {
            // Mismo orden que groupCountQuery: las filas salen en bloques contiguos por grupo.
            sb.append(expr(agruparPor)).append(" ASC NULLS LAST, ");
        }
        sb.append(sortExpr(ordenarPor, dir)).append(", l.id ").append(dir);
    }

    // ── Joins ──

    private void requireColumna(ColumnaExplorador col) {
        col.getFuentes().forEach(this::requireFuente);
    }

    private void requireFuente(Fuente fuente) {
        joins.add(fuente);
        if (fuente == Fuente.UBICACION) {
            joins.add(Fuente.DIRECCION);
        }
        if (fuente == Fuente.INTERNET) {
            joins.add(Fuente.PLAN);
        }
    }

    private void appendFromWhere(StringBuilder sb) {
        sb.append(" FROM Lead l");
        // El orden del enum Fuente respeta las dependencias (DIRECCION antes que UBICACION, etc.).
        for (Fuente f : Fuente.values()) {
            if (joins.contains(f)) {
                sb.append(JOINS.get(f));
            }
        }
        sb.append(" WHERE 1=1").append(where);
    }

    // ── Filtros ──

    private void buildWhere() {
        if (vista.isFiltraPorProveedorOrigen()) {
            where.append(" AND l.proveedorOrigen.id = :idProveedor");
        } else {
            where.append(" AND l.proveedor.id = :idProveedor");
        }
        params.put("idProveedor", filter.getIdProveedor());

        if (vista.getEtapa() != null) {
            where.append(" AND l.etapa = :etapa");
            params.put("etapa", vista.getEtapa());
        } else {
            requireFuente(Fuente.SEGUIMIENTO);
            where.append(" AND seg.fechaInstalacion IS NOT NULL");
        }

        if (vista.usaPeriodo()) {
            FechaExplorador fecha = filter.getFechaTipo() != null
                    ? filter.getFechaTipo()
                    : FechaExplorador.porDefecto(vista);
            requireFuente(fecha.usaSeguimiento() ? Fuente.SEGUIMIENTO : Fuente.RESUMEN);
            if (fecha.isSoloFecha()) {
                where.append(" AND ").append(fecha.getJpql()).append(" >= :desde");
                where.append(" AND ").append(fecha.getJpql()).append(" <= :hasta");
                params.put("desde", filter.getDesde());
                params.put("hasta", filter.getHasta());
            } else {
                where.append(" AND ").append(fecha.getJpql()).append(" >= :desde");
                where.append(" AND ").append(fecha.getJpql()).append(" < :hasta");
                params.put("desde", OperationalDateTime.startOfDay(filter.getDesde()));
                params.put("hasta", OperationalDateTime.endExclusiveOfDay(filter.getHasta()));
            }
        }

        if (notEmpty(filter.getEstados())) {
            where.append(" AND l.estado IN :estados");
            params.put("estados", filter.getEstados());
        }

        if (vista.usaTipificacion()) {
            if (notEmpty(filter.getCodigosTipificacion())) {
                requireFuente(Fuente.RESUMEN);
                where.append(" AND ").append(expr(ColumnaExplorador.TIPIFICACION)).append(" IN :tipis");
                params.put("tipis", filter.getCodigosTipificacion());
            }
            if (notEmpty(filter.getCodigosSubtipificacion())) {
                requireFuente(Fuente.RESUMEN);
                where.append(" AND ").append(expr(ColumnaExplorador.SUBTIPIFICACION)).append(" IN :subtipis");
                params.put("subtipis", filter.getCodigosSubtipificacion());
            }
        }

        if (vista.usaCorte() && (notEmpty(filter.getCortes()) || filter.isSinCorte())) {
            requireFuente(Fuente.CALENDARIO);
            StringBuilder or = new StringBuilder();
            List<ExploradorLeadsFilter.CorteRef> cortes = filter.getCortes() == null ? List.of() : filter.getCortes();
            for (int i = 0; i < cortes.size(); i++) {
                if (!or.isEmpty()) or.append(" OR ");
                or.append("(cal.mesCorteBase = :cm").append(i)
                  .append(" AND cal.numeroCorteBase = :cn").append(i).append(")");
                params.put("cm" + i, cortes.get(i).getMesCorteBase());
                params.put("cn" + i, cortes.get(i).getNumeroCorteBase());
            }
            if (filter.isSinCorte()) {
                if (!or.isEmpty()) or.append(" OR ");
                or.append("cal.id IS NULL");
            }
            where.append(" AND (").append(or).append(")");
        }

        if (notEmpty(filter.getEstadosCliente())) {
            addIn(ColumnaExplorador.ESTADO_CLIENTE, "estadosCliente",
                    filter.getEstadosCliente().stream().map(Enum::name).toList());
        }
        if (notEmpty(filter.getEstadosPago())) {
            addIn(ColumnaExplorador.PAGO, "estadosPago", filter.getEstadosPago());
        }
        if (notEmpty(filter.getEstadosServicio())) {
            addIn(ColumnaExplorador.SATISFACCION, "estadosServicio", filter.getEstadosServicio());
        }
        if (notEmpty(filter.getEstadosCredenciales())) {
            addIn(ColumnaExplorador.CREDENCIALES, "estadosCredenciales", filter.getEstadosCredenciales());
        }
        if (notEmpty(filter.getIds())) {
            where.append(" AND l.id IN :ids");
            params.put("ids", filter.getIds());
        }
    }

    private void addIn(ColumnaExplorador col, String param, Collection<String> values) {
        requireColumna(col);
        where.append(" AND ").append(expr(col)).append(" IN :").append(param);
        params.put(param, values);
    }

    private static boolean notEmpty(Collection<?> c) {
        return c != null && !c.isEmpty();
    }
}
