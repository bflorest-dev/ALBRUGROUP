package pe.albrugroup.lead_service.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import pe.albrugroup.lead_service.configuration.OperationalDateTime;
import pe.albrugroup.lead_service.entity.Origen;
import pe.albrugroup.lead_service.entity.enums.CampoTipificacion;
import pe.albrugroup.lead_service.entity.enums.ColumnaExplorador;
import pe.albrugroup.lead_service.entity.enums.FechaExplorador;
import pe.albrugroup.lead_service.entity.enums.VistaExplorador;
import pe.albrugroup.lead_service.entity.request.ExploradorLeadsAlbRequest;
import pe.albrugroup.lead_service.entity.request.ExploradorLeadsFilter;
import pe.albrugroup.lead_service.entity.request.ExploradorLeadsRequest;
import pe.albrugroup.lead_service.entity.response.AlbLeadRow;
import pe.albrugroup.lead_service.entity.response.ExploradorColumnasResponse;
import pe.albrugroup.lead_service.entity.response.ExploradorCortesResponse;
import pe.albrugroup.lead_service.entity.response.ExploradorLeadsPageResponse;
import pe.albrugroup.lead_service.exception.BadRequestException;
import pe.albrugroup.lead_service.repository.OrigenRepository;
import pe.albrugroup.lead_service.repository.ProveedorRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Explorador de Leads (admin): reemplaza a Base de Leads y al Buscador Universal. Filtra por
 * proveedor + vista (etapa) con filtros propios de cada vista, columnas a eleccion, orden, agrupacion
 * y descarga en Excel o .alb.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ExploradorLeadsService {

    // El Excel se arma en memoria antes de responder: tope para no tumbar el servicio.
    private static final int MAX_EXCEL_ROWS = 100_000;
    private static final int MAX_CORTES = 100;
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String[] MESES = {"ENE", "FEB", "MAR", "ABR", "MAY", "JUN", "JUL", "AGO", "SEP", "OCT", "NOV", "DIC"};

    private static final Set<String> PAGOS = Set.of("POR_EMITIR", "PENDIENTE_PAGO", "VENCIDA", "PAGADA");
    private static final Set<String> SERVICIOS = Set.of("SIN_CALIFICAR", "INSATISFECHO", "SATISFECHO", "MUY_SATISFECHO");
    private static final Set<String> CREDENCIALES = Set.of("ENTREGADAS", "PENDIENTES", "NO_REQUIERE");

    private final EntityManager entityManager;
    private final OrigenRepository origenRepository;
    private final ProveedorRepository proveedorRepository;
    private final AlbCryptoService albCryptoService;

    // ── Catalogos ──

    public ExploradorColumnasResponse columnas(VistaExplorador vista) {
        Map<ColumnaExplorador.Grupo, List<ExploradorColumnasResponse.Columna>> porGrupo = new LinkedHashMap<>();
        for (ColumnaExplorador.Grupo g : ColumnaExplorador.Grupo.values()) {
            porGrupo.put(g, new ArrayList<>());
        }
        for (ColumnaExplorador c : ColumnaExplorador.values()) {
            if (c.aplicaA(vista)) {
                porGrupo.get(c.getGrupo()).add(new ExploradorColumnasResponse.Columna(
                        c.name(), c.getLabel(), c.getTipo().name(), c.isAgrupable()));
            }
        }
        List<ExploradorColumnasResponse.GrupoColumnas> grupos = porGrupo.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .map(e -> new ExploradorColumnasResponse.GrupoColumnas(e.getKey().name(), e.getKey().getLabel(), e.getValue()))
                .toList();
        List<String> defecto = ColumnaExplorador.POR_DEFECTO.get(vista).stream().map(Enum::name).toList();
        return new ExploradorColumnasResponse(grupos, defecto, ordenPorDefecto(vista, null).name());
    }

    public ExploradorCortesResponse cortes(VistaExplorador vista, Long idProveedor) {
        if (vista == null || !vista.usaCorte()) {
            throw new BadRequestException("Los cortes solo aplican a POSTVENTA y COBRANZA", null, null);
        }
        if (idProveedor == null) {
            throw new BadRequestException("Selecciona un proveedor", null, null);
        }
        List<Object[]> rows = entityManager.createQuery("""
                        SELECT cal.mesCorteBase, cal.numeroCorteBase, COUNT(l)
                        FROM Lead l
                        LEFT JOIN CalendarioFacturacionPostventa cal ON cal.lead = l AND cal.activo = true
                        WHERE l.etapa = :etapa AND l.proveedor.id = :idProveedor
                        GROUP BY cal.mesCorteBase, cal.numeroCorteBase
                        ORDER BY cal.mesCorteBase DESC NULLS LAST, cal.numeroCorteBase DESC NULLS LAST
                        """, Object[].class)
                .setParameter("etapa", vista.getEtapa())
                .setParameter("idProveedor", idProveedor)
                .getResultList();
        long sinCorte = 0;
        List<ExploradorCortesResponse.Corte> cortes = new ArrayList<>();
        for (Object[] r : rows) {
            long cantidad = ((Number) r[2]).longValue();
            if (r[0] == null || r[1] == null) {
                sinCorte += cantidad;
            } else {
                cortes.add(new ExploradorCortesResponse.Corte((LocalDate) r[0], (Integer) r[1], cantidad));
            }
        }
        return new ExploradorCortesResponse(cortes, sinCorte);
    }

    // ── Busqueda ──

    public ExploradorLeadsPageResponse buscar(ExploradorLeadsRequest request) {
        Plan plan = planificar(request);
        ExploradorLeadsQueryBuilder b = plan.builder();

        long total = singleCount(b);
        List<ExploradorLeadsPageResponse.Grupo> grupos = request.getAgruparPor() == null || total == 0
                ? List.of()
                : contarGrupos(b, request.getAgruparPor());

        List<Map<String, Object>> content = List.of();
        long offset = (long) request.getPage() * request.getSize();
        if (total > 0 && offset < total) {
            TypedQuery<Object[]> q = entityManager.createQuery(b.dataQuery(), Object[].class);
            b.params().forEach(q::setParameter);
            q.setFirstResult((int) offset);
            q.setMaxResults(request.getSize());
            content = q.getResultList().stream().map(row -> toJsonRow(row, plan.columnas(), b.incluyeRecibo())).toList();
        }
        return new ExploradorLeadsPageResponse(content, total, request.getPage(), request.getSize(), grupos);
    }

    // ── Excel ──

    public byte[] exportExcel(ExploradorLeadsRequest request) {
        Plan plan = planificar(request);
        ExploradorLeadsQueryBuilder b = plan.builder();

        long total = singleCount(b);
        if (total == 0) {
            throw new BadRequestException("No hay leads que coincidan con los filtros", null, null);
        }
        if (total > MAX_EXCEL_ROWS) {
            throw new BadRequestException("Demasiados leads para un Excel (" + total
                    + "). Acota el filtro; el maximo es " + MAX_EXCEL_ROWS + ".", null, null);
        }

        TypedQuery<Object[]> q = entityManager.createQuery(b.dataQuery(), Object[].class);
        b.params().forEach(q::setParameter);
        List<Object[]> rows = q.getResultList();

        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Leads");

            CellStyle headerStyle = workbook.createCellStyle();
            Font bold = workbook.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
            CellStyle dateTimeStyle = workbook.createCellStyle();
            dateTimeStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy hh:mm"));

            List<ColumnaExplorador> cols = plan.columnas();
            Row header = sheet.createRow(0);
            for (int c = 0; c < cols.size(); c++) {
                Cell cell = header.createCell(c);
                cell.setCellValue(cols.get(c).getLabel());
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            boolean conRecibo = b.incluyeRecibo();
            for (Object[] r : rows) {
                Row row = sheet.createRow(rowIdx++);
                for (int c = 0; c < cols.size(); c++) {
                    if (conRecibo && cols.get(c) == ColumnaExplorador.PAGO && r[c + 1] != null) {
                        // Igual que en pantalla: "Pendiente R2", no solo "Pendiente de pago".
                        row.createCell(c).setCellValue(etiquetaPago(r[c + 1].toString(), r[r.length - 1]));
                        continue;
                    }
                    escribirCelda(row, c, cols.get(c), r[c + 1], dateStyle, dateTimeStyle);
                }
            }

            workbook.write(out);
            workbook.dispose();
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Error generando Excel del explorador", e);
        }
    }

    // ── .alb (GTR) ──

    public StreamingResponseBody exportAlb(ExploradorLeadsAlbRequest request) {
        validarFiltro(request.getFilter());
        Origen origen = origenRepository.findByCodigo(request.getOrigenCodigo())
                .orElseThrow(() -> new BadRequestException("Origen no encontrado: " + request.getOrigenCodigo(), null, null));

        // Validar la config de encriptacion ANTES de abrir el stream: dentro del StreamingResponseBody
        // la respuesta ya esta comprometida y el cliente recibiria un ZIP vacio en vez del error.
        albCryptoService.ensureConfigured();

        ExploradorLeadsQueryBuilder b = new ExploradorLeadsQueryBuilder(request.getFilter(), List.of(),
                ordenPorDefecto(request.getFilter().getVista(), request.getFilter().getFechaTipo()),
                Sort.Direction.DESC, null, OperationalDateTime.today());
        TypedQuery<Object[]> q = entityManager.createQuery(b.albQuery(), Object[].class);
        b.params().forEach(q::setParameter);
        List<AlbLeadRow> filas = q.getResultList().stream()
                .map(r -> new AlbLeadRow((String) r[0], (String) r[1], (String) r[2], (String) r[3], (String) r[4], (String) r[5]))
                .toList();
        if (filas.isEmpty()) {
            throw new BadRequestException("No hay leads que coincidan con los filtros", null, null);
        }

        String baseName = nombreArchivo(request.getFilter());
        int maxPorArchivo = request.getMaxLeadsPorArchivo();
        return outputStream -> {
            try (ZipOutputStream zos = new ZipOutputStream(outputStream)) {
                int fileIndex = 1;
                for (int i = 0; i < filas.size(); i += maxPorArchivo) {
                    List<AlbLeadRow> chunk = filas.subList(i, Math.min(i + maxPorArchivo, filas.size()));
                    byte[] albBytes = albCryptoService.encrypt(chunk, origen.getCodigo());
                    zos.putNextEntry(new ZipEntry(String.format("%s_%03d.alb", baseName, fileIndex++)));
                    zos.write(albBytes);
                    zos.closeEntry();
                }
            } catch (IOException e) {
                throw new RuntimeException("Error generando ZIP del explorador", e);
            }
        };
    }

    /** Nombre base de los archivos: LEADS_<VISTA>_<PROVEEDOR>_<desde>-<hasta> (o fecha de hoy). */
    public String nombreArchivo(ExploradorLeadsFilter filter) {
        String proveedor = proveedorRepository.findById(filter.getIdProveedor())
                .map(p -> sanitize(p.getNombre()))
                .orElse("PROVEEDOR");
        String periodo = filter.getVista().usaPeriodo() && filter.getDesde() != null && filter.getHasta() != null
                ? filter.getDesde().format(FILE_DATE) + "-" + filter.getHasta().format(FILE_DATE)
                : OperationalDateTime.today().format(FILE_DATE);
        return "LEADS_" + filter.getVista().name() + "_" + proveedor + "_" + periodo;
    }

    // ── Plan de la consulta (validacion + columnas + orden) ──

    private record Plan(ExploradorLeadsQueryBuilder builder, List<ColumnaExplorador> columnas) {}

    private Plan planificar(ExploradorLeadsRequest request) {
        ExploradorLeadsFilter filter = request.getFilter();
        validarFiltro(filter);
        VistaExplorador vista = filter.getVista();

        // Columnas: las pedidas (sin repetir) o las de por defecto. El grupo va primero.
        LinkedHashSet<ColumnaExplorador> cols = new LinkedHashSet<>();
        ColumnaExplorador grupo = request.getAgruparPor();
        if (grupo != null) {
            validarColumna(grupo, vista, "agrupar");
            if (!grupo.isAgrupable()) {
                throw new BadRequestException("No se puede agrupar por " + grupo.getLabel(), null, null);
            }
            cols.add(grupo);
        }
        List<ColumnaExplorador> pedidas = request.getColumnas() == null || request.getColumnas().isEmpty()
                ? ColumnaExplorador.POR_DEFECTO.get(vista)
                : request.getColumnas();
        for (ColumnaExplorador c : pedidas) {
            validarColumna(c, vista, "mostrar");
            cols.add(c);
        }

        ColumnaExplorador orden = request.getOrdenarPor() != null
                ? request.getOrdenarPor()
                : ordenPorDefecto(vista, filter.getFechaTipo());
        validarColumna(orden, vista, "ordenar");
        Sort.Direction dir = request.getDireccion() != null ? request.getDireccion() : Sort.Direction.DESC;

        List<ColumnaExplorador> columnas = List.copyOf(cols);
        ExploradorLeadsQueryBuilder builder = new ExploradorLeadsQueryBuilder(
                filter, columnas, orden, dir, grupo, OperationalDateTime.today());
        return new Plan(builder, columnas);
    }

    /** Orden por defecto: la fecha elegida en "Fecha de" (desc); corte en POSTVENTA/COBRANZA. */
    private ColumnaExplorador ordenPorDefecto(VistaExplorador vista, FechaExplorador fechaTipo) {
        if (vista.usaCorte()) {
            return ColumnaExplorador.CORTE;
        }
        FechaExplorador f = fechaTipo != null ? fechaTipo : FechaExplorador.porDefecto(vista);
        return switch (f) {
            case INGRESO_ETAPA -> ColumnaExplorador.FECHA_INGRESO_ETAPA;
            case ULTIMA_GESTION -> ColumnaExplorador.FECHA_ULTIMA_GESTION;
            case REGISTRO_CRM -> ColumnaExplorador.FECHA_REGISTRO_CRM;
            case GRABACION -> ColumnaExplorador.FECHA_GRABACION;
            case PROGRAMACION -> ColumnaExplorador.FECHA_PROGRAMACION;
            case RECHAZO -> ColumnaExplorador.FECHA_RECHAZO;
            case INSTALACION -> ColumnaExplorador.FECHA_INSTALACION;
        };
    }

    private void validarColumna(ColumnaExplorador c, VistaExplorador vista, String accion) {
        if (c == null || !c.aplicaA(vista)) {
            throw new BadRequestException("La columna " + (c == null ? "null" : c.getLabel())
                    + " no aplica a " + vista.getLabel() + " (" + accion + ")", null, null);
        }
    }

    /** Reglas por vista: obligatorios presentes y nada que no aplique. */
    void validarFiltro(ExploradorLeadsFilter f) {
        if (f == null || f.getVista() == null) {
            throw new BadRequestException("Selecciona una etapa", null, null);
        }
        if (f.getIdProveedor() == null) {
            throw new BadRequestException("Selecciona un proveedor", null, null);
        }
        VistaExplorador v = f.getVista();

        if (v.usaPeriodo()) {
            if (f.getDesde() == null || f.getHasta() == null) {
                throw new BadRequestException("Selecciona un periodo", null, null);
            }
            if (f.getDesde().isAfter(f.getHasta())) {
                throw new BadRequestException("El periodo es invalido: 'desde' es posterior a 'hasta'", null, null);
            }
            if (f.getFechaTipo() != null && !f.getFechaTipo().getVistas().contains(v)) {
                throw new BadRequestException("La fecha " + f.getFechaTipo() + " no aplica a " + v.getLabel(), null, null);
            }
        } else {
            rechazarSi(f.getFechaTipo() != null || f.getDesde() != null || f.getHasta() != null, "periodo", v);
        }

        if (v.usaTipificacion()) {
            if (v == VistaExplorador.VENTA && f.getRangoTipificacion() != null
                    && f.getRangoTipificacion() != CampoTipificacion.ULTIMA) {
                throw new BadRequestException("En Venta la tipificacion es siempre la ultima", null, null);
            }
        } else {
            rechazarSi(notEmpty(f.getEstados()), "estado de gestion", v);
            rechazarSi(f.getRangoTipificacion() != null, "rango de tipificacion", v);
            rechazarSi(notEmpty(f.getCodigosTipificacion()) || notEmpty(f.getCodigosSubtipificacion()), "tipificacion", v);
        }

        if (v.usaCorte()) {
            if (f.getCortes() != null && f.getCortes().size() > MAX_CORTES) {
                throw new BadRequestException("Demasiados cortes seleccionados (max " + MAX_CORTES + ")", null, null);
            }
        } else {
            rechazarSi(notEmpty(f.getCortes()) || f.isSinCorte(), "corte", v);
        }

        boolean semaforos = v == VistaExplorador.POSTVENTA;
        rechazarSi(!semaforos && v != VistaExplorador.INSTALADAS && notEmpty(f.getEstadosCliente()), "estado del cliente", v);
        rechazarSi(!semaforos && notEmpty(f.getEstadosPago()), "pago", v);
        rechazarSi(!semaforos && notEmpty(f.getEstadosServicio()), "satisfaccion", v);
        rechazarSi(!semaforos && notEmpty(f.getEstadosCredenciales()), "credenciales", v);
        validarValores(f.getEstadosPago(), PAGOS, "pago");
        validarValores(f.getEstadosServicio(), SERVICIOS, "satisfaccion");
        validarValores(f.getEstadosCredenciales(), CREDENCIALES, "credenciales");
    }

    private static void rechazarSi(boolean condicion, String filtro, VistaExplorador v) {
        if (condicion) {
            throw new BadRequestException("El filtro de " + filtro + " no aplica a " + v.getLabel(), null, null);
        }
    }

    private static void validarValores(Collection<String> valores, Set<String> permitidos, String filtro) {
        if (valores == null) return;
        for (String s : valores) {
            if (!permitidos.contains(s)) {
                throw new BadRequestException("Valor invalido para " + filtro + ": " + s, null, null);
            }
        }
    }

    // ── Helpers de consulta ──

    private long singleCount(ExploradorLeadsQueryBuilder b) {
        TypedQuery<Long> q = entityManager.createQuery(b.countQuery(), Long.class);
        b.params().forEach(q::setParameter);
        return q.getSingleResult();
    }

    private List<ExploradorLeadsPageResponse.Grupo> contarGrupos(ExploradorLeadsQueryBuilder b, ColumnaExplorador col) {
        if (col.esDerivada()) {
            Query q = entityManager.createQuery(b.groupValuesQuery());
            b.params().forEach(q::setParameter);
            @SuppressWarnings("unchecked")
            List<Object> valores = q.getResultList();
            // TreeMap con nulls al final: mismo orden que el ORDER BY ... ASC NULLS LAST de las filas.
            Map<String, Long> conteo = new TreeMap<>(Comparator.nullsLast(Comparator.naturalOrder()));
            for (Object v : valores) {
                conteo.merge((String) valorJson(col, v), 1L, Long::sum);
            }
            return conteo.entrySet().stream()
                    .map(e -> new ExploradorLeadsPageResponse.Grupo(e.getKey(), e.getValue()))
                    .toList();
        }
        TypedQuery<Object[]> q = entityManager.createQuery(b.groupCountQuery(), Object[].class);
        b.params().forEach(q::setParameter);
        return q.getResultList().stream()
                .map(r -> new ExploradorLeadsPageResponse.Grupo(
                        Objects.toString(valorJson(col, r[0]), null), ((Number) r[1]).longValue()))
                .toList();
    }

    // ── Formato de valores ──

    private Map<String, Object> toJsonRow(Object[] row, List<ColumnaExplorador> columnas, boolean conRecibo) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", row[0]);
        for (int i = 0; i < columnas.size(); i++) {
            map.put(columnas.get(i).name(), valorJson(columnas.get(i), row[i + 1]));
        }
        // Numero de recibo (= periodo) al que se refiere PAGO; el frontend muestra "Pendiente R2".
        if (conRecibo) {
            map.put("PAGO_RECIBO", row[row.length - 1]);
        }
        return map;
    }

    /** Etiqueta corta de PAGO con su recibo: PENDIENTE_PAGO + 2 -> "Pendiente R2". Sin recibo, la larga. */
    static String etiquetaPago(String estado, Object recibo) {
        if (!(recibo instanceof Number n)) return humanizar(estado);
        String corta = switch (estado) {
            case "PENDIENTE_PAGO" -> "Pendiente";
            case "VENCIDA" -> "Vencida";
            case "PAGADA" -> "Pagada";
            case "POR_EMITIR" -> "Por emitir";
            default -> humanizar(estado);
        };
        return corta + " R" + n.intValue();
    }

    /** Valor tal cual se envia al frontend (y se usa como clave de grupo). */
    private static Object valorJson(ColumnaExplorador col, Object v) {
        if (v == null) return null;
        if (col.getTipo() == ColumnaExplorador.Tipo.CORTE) return formatCorte(v.toString());
        if (v instanceof Enum<?> e) return e.name();
        if (col.getTipo() == ColumnaExplorador.Tipo.ENUM || col.getTipo() == ColumnaExplorador.Tipo.TEXTO) {
            return v.toString();
        }
        return v;
    }

    /** "2026-08-01|1" -> "AGO 2026 · Corte 1". */
    static String formatCorte(String raw) {
        int sep = raw.indexOf('|');
        if (sep < 0) return raw;
        try {
            LocalDate mes = LocalDate.parse(raw.substring(0, sep));
            return MESES[mes.getMonthValue() - 1] + " " + mes.getYear() + " · Corte " + raw.substring(sep + 1);
        } catch (RuntimeException e) {
            return raw;
        }
    }

    /** Etiquetas que la regla generica no deja bien (tildes). Mismas que muestra el frontend. */
    private static final Map<String, String> ETIQUETAS = Map.of(
            "EN_GESTION", "En gestión",
            "PENDIENTE_PAGO", "Pendiente de pago");

    /** "POR_EMITIR" -> "Por emitir". */
    static String humanizar(String codigo) {
        String fija = ETIQUETAS.get(codigo);
        if (fija != null) return fija;
        String s = codigo.replace('_', ' ').toLowerCase(Locale.ROOT);
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private void escribirCelda(Row row, int col, ColumnaExplorador c, Object raw,
                               CellStyle dateStyle, CellStyle dateTimeStyle) {
        Object v = valorJson(c, raw);
        if (v == null) return;
        if (c.getTipo() == ColumnaExplorador.Tipo.ENUM && v instanceof String s) {
            row.createCell(col).setCellValue(humanizar(s));
        } else if (v instanceof String s) {
            if (s.isBlank()) return;
            row.createCell(col).setCellValue(s);
        } else if (v instanceof BigDecimal b) {
            row.createCell(col).setCellValue(b.doubleValue());
        } else if (v instanceof Number n) {
            row.createCell(col).setCellValue(n.doubleValue());
        } else if (v instanceof LocalDate ld) {
            Cell cell = row.createCell(col);
            cell.setCellValue(ld);
            cell.setCellStyle(dateStyle);
        } else if (v instanceof Instant i) {
            Cell cell = row.createCell(col);
            cell.setCellValue(LocalDateTime.ofInstant(i, OperationalDateTime.ZONE));
            cell.setCellStyle(dateTimeStyle);
        } else if (v instanceof Boolean b) {
            row.createCell(col).setCellValue(b ? "Si" : "No");
        } else {
            row.createCell(col).setCellValue(String.valueOf(v));
        }
    }

    private static boolean notEmpty(Collection<?> c) {
        return c != null && !c.isEmpty();
    }

    private static String sanitize(String value) {
        if (value == null) return "";
        return value.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_").replaceAll("_+", "_");
    }
}
