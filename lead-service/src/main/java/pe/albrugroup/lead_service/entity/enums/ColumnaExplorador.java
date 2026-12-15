package pe.albrugroup.lead_service.entity.enums;

import lombok.Getter;
import pe.albrugroup.lead_service.repository.PostventaSemaforoJpql;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static pe.albrugroup.lead_service.entity.enums.VistaExplorador.COBRANZA;
import static pe.albrugroup.lead_service.entity.enums.VistaExplorador.INSTALADAS;
import static pe.albrugroup.lead_service.entity.enums.VistaExplorador.POSTVENTA;
import static pe.albrugroup.lead_service.entity.enums.VistaExplorador.PREVENTA;
import static pe.albrugroup.lead_service.entity.enums.VistaExplorador.VENTA;

/**
 * Catalogo de columnas del Explorador de Leads, agrupadas por significado (no por tabla). Cada
 * columna declara en que vistas tiene sentido; el frontend solo ofrece esas. La expresion JPQL es una
 * whitelist: orden y agrupacion solo aceptan columnas de este enum, nunca texto libre.
 */
@Getter
public enum ColumnaExplorador {

    // ── Cliente ──
    LEAD("Lead", Grupo.CLIENTE, Tipo.TEXTO, "COALESCE(NULLIF(l.lead, ''), l.usermeta)", Set.of(), todas(), false),
    NOMBRE_CONOCIDO("Nombre conocido", Grupo.CLIENTE, Tipo.TEXTO, "c.nombreConocido", Set.of(Fuente.CONTACTO), todas(), false),
    NOMBRE_TITULAR("Nombre titular", Grupo.CLIENTE, Tipo.TEXTO, "dp.nombreTitularServicio", Set.of(Fuente.DATOS_PREVENTA), todas(), false),
    TIPO_DOCUMENTO("Tipo documento", Grupo.CLIENTE, Tipo.TEXTO, "dp.tipoDocumento", Set.of(Fuente.DATOS_PREVENTA), todas(), true),
    DOCUMENTO("N° documento", Grupo.CLIENTE, Tipo.TEXTO, "dp.numeroDocumentoTitularServicio", Set.of(Fuente.DATOS_PREVENTA), todas(), false),
    CELULAR_REGISTRO("Celular registro", Grupo.CLIENTE, Tipo.TEXTO, "dp.celularRegistro", Set.of(Fuente.DATOS_PREVENTA), todas(), false),
    CELULAR_REFERENCIA("Celular referencia", Grupo.CLIENTE, Tipo.TEXTO, "dp.celularReferencia", Set.of(Fuente.DATOS_PREVENTA), todas(), false),
    CORREO("Correo", Grupo.CLIENTE, Tipo.TEXTO, "dp.correo", Set.of(Fuente.DATOS_PREVENTA), todas(), false),
    DEPARTAMENTO("Departamento", Grupo.CLIENTE, Tipo.TEXTO, "dep.nombre", Set.of(Fuente.UBICACION), todas(), true),
    PROVINCIA("Provincia", Grupo.CLIENTE, Tipo.TEXTO, "prv.nombre", Set.of(Fuente.UBICACION), todas(), true),
    DISTRITO("Distrito", Grupo.CLIENTE, Tipo.TEXTO, "dist.nombre", Set.of(Fuente.UBICACION), todas(), true),
    DIRECCION("Dirección", Grupo.CLIENTE, Tipo.TEXTO, "COALESCE(dir.direccion, l.direccionSnapshot)", Set.of(Fuente.DIRECCION), todas(), false),
    REFERENCIA("Referencia", Grupo.CLIENTE, Tipo.TEXTO, "dir.referencia", Set.of(Fuente.DIRECCION), todas(), false),
    COORDENADAS("Coordenadas", Grupo.CLIENTE, Tipo.TEXTO,
            "CASE WHEN dir.latitud IS NULL OR dir.longitud IS NULL THEN COALESCE(dir.latitud, dir.longitud)"
                    + " ELSE CONCAT(dir.latitud, ', ', dir.longitud) END",
            Set.of(Fuente.DIRECCION), todas(), false),

    // ── Comercial ──
    PROVEEDOR("Proveedor", Grupo.COMERCIAL, Tipo.TEXTO, "prov.nombre", Set.of(Fuente.PROVEEDOR), todas(), true),
    PROVEEDOR_ORIGEN("Proveedor de la campaña", Grupo.COMERCIAL, Tipo.TEXTO, "provOrigen.nombre", Set.of(Fuente.PROVEEDOR_ORIGEN), todas(), true),
    CAMPANA("Campaña", Grupo.COMERCIAL, Tipo.TEXTO, "camp.nombre", Set.of(Fuente.CAMPANA), todas(), true),
    ORIGEN("Origen", Grupo.COMERCIAL, Tipo.TEXTO, "orig.nombre", Set.of(Fuente.ORIGEN), todas(), true),
    PLAN("Plan", Grupo.COMERCIAL, Tipo.TEXTO, "COALESCE(pl.nombre, l.nombrePlanSnapshot)", Set.of(Fuente.PLAN), todas(), true),
    VELOCIDAD("Velocidad", Grupo.COMERCIAL, Tipo.TEXTO,
            "CONCAT(CAST(net.velocidad AS String), ' ', CAST(net.unidad AS String))", Set.of(Fuente.INTERNET), todas(), true),
    PRECIO_PLAN("Precio regular", Grupo.COMERCIAL, Tipo.NUMERO, "pl.precio", Set.of(Fuente.PLAN), todas(), false),
    PRECIO_FINAL("Precio final", Grupo.COMERCIAL, Tipo.NUMERO, "l.precioFinal", Set.of(), todas(), false),
    TECNOLOGIA("Tecnología", Grupo.COMERCIAL, Tipo.TEXTO, "l.tecnologia", Set.of(), todas(), true),
    ZONA("Zona", Grupo.COMERCIAL, Tipo.TEXTO, "z.nombre", Set.of(Fuente.ZONA), todas(), true),
    ASESOR_ASIGNADO("Asesor asignado", Grupo.COMERCIAL, Tipo.TEXTO, "l.nombreAsesorAsignado", Set.of(), todas(), true),
    ASESOR_PREVENTA("Asesor preventa", Grupo.COMERCIAL, Tipo.TEXTO, "rp.nombreAsesorMerito",
            Set.of(Fuente.RESUMEN_PREVENTA), EnumSet.of(VENTA, POSTVENTA, COBRANZA, INSTALADAS), true),

    // ── Gestion ──
    ETAPA("Etapa", Grupo.GESTION, Tipo.ENUM, "l.etapa", Set.of(), EnumSet.of(INSTALADAS), true),
    ESTADO("Estado", Grupo.GESTION, Tipo.ENUM, "l.estado", Set.of(), EnumSet.of(PREVENTA, VENTA), true),
    /** Expresion resuelta por el builder segun el rango elegido (PREVENTA) o ULTIMA (VENTA). */
    TIPIFICACION("Tipificación", Grupo.GESTION, Tipo.TEXTO, null, Set.of(Fuente.RESUMEN), EnumSet.of(PREVENTA, VENTA), true),
    SUBTIPIFICACION("Subtipificación", Grupo.GESTION, Tipo.TEXTO, null, Set.of(Fuente.RESUMEN), EnumSet.of(PREVENTA, VENTA), true),
    FECHA_INGRESO_ETAPA("Fecha ingreso a la etapa", Grupo.GESTION, Tipo.FECHA_HORA, "er.fechaIngresoEtapa", Set.of(Fuente.RESUMEN), EnumSet.of(PREVENTA, VENTA), false),
    FECHA_ULTIMA_GESTION("Fecha última gestión", Grupo.GESTION, Tipo.FECHA_HORA, "er.fechaUltimaGestion", Set.of(Fuente.RESUMEN), EnumSet.of(PREVENTA, VENTA), false),
    ASESOR_ULTIMA_GESTION("Asesor última gestión", Grupo.GESTION, Tipo.TEXTO, "er.nombreAsesorUltimaGestion", Set.of(Fuente.RESUMEN), EnumSet.of(PREVENTA, VENTA), true),
    ASESOR_MERITO("Asesor mérito", Grupo.GESTION, Tipo.TEXTO, "er.nombreAsesorMerito", Set.of(Fuente.RESUMEN), EnumSet.of(PREVENTA, VENTA), true),
    TOTAL_TIPIFICACIONES("Total tipificaciones", Grupo.GESTION, Tipo.NUMERO, "er.totalTipificaciones", Set.of(Fuente.RESUMEN), EnumSet.of(PREVENTA, VENTA), false),
    COMENTARIO("Comentario", Grupo.GESTION, Tipo.TEXTO, "l.comentario", Set.of(), todas(), false),
    COMENTARIO_PREVENTA("Comentario preventa", Grupo.GESTION, Tipo.TEXTO, "l.comentarioPreventa", Set.of(), todas(), false),
    COMENTARIO_VALIDACIONES("Comentario validaciones", Grupo.GESTION, Tipo.TEXTO, "l.comentarioValidaciones", Set.of(), todas(), false),
    COMENTARIO_SEGUIMIENTO("Comentario seguimiento", Grupo.GESTION, Tipo.TEXTO, "l.comentarioSeguimiento", Set.of(), todas(), false),

    // ── Seguimiento de la venta ──
    FECHA_REGISTRO_CRM("Fecha registro CRM", Grupo.SEGUIMIENTO, Tipo.FECHA_HORA, "seg.fechaRegistroCrm", Set.of(Fuente.SEGUIMIENTO), EnumSet.of(VENTA, INSTALADAS), false),
    FECHA_GRABACION("Fecha grabación", Grupo.SEGUIMIENTO, Tipo.FECHA_HORA, "seg.fechaGrabacion", Set.of(Fuente.SEGUIMIENTO), EnumSet.of(VENTA, INSTALADAS), false),
    FECHA_PROGRAMACION("Fecha programación", Grupo.SEGUIMIENTO, Tipo.FECHA_HORA, "seg.fechaProgramacion", Set.of(Fuente.SEGUIMIENTO), EnumSet.of(VENTA, INSTALADAS), false),
    FECHA_RECHAZO("Fecha rechazo", Grupo.SEGUIMIENTO, Tipo.FECHA, "seg.fechaRechazo", Set.of(Fuente.SEGUIMIENTO), EnumSet.of(VENTA), false),
    CUSTOMER_ID("Customer ID", Grupo.SEGUIMIENTO, Tipo.TEXTO, "l.customerId", Set.of(), EnumSet.of(VENTA, POSTVENTA, COBRANZA, INSTALADAS), false),
    SEC("SEC", Grupo.SEGUIMIENTO, Tipo.TEXTO, "l.sec", Set.of(), EnumSet.of(VENTA, POSTVENTA, COBRANZA, INSTALADAS), false),
    SOT("SOT", Grupo.SEGUIMIENTO, Tipo.TEXTO, "l.sot", Set.of(), EnumSet.of(VENTA, POSTVENTA, COBRANZA, INSTALADAS), false),

    // ── Postventa ──
    /** Seguimiento manda; si falta (leads antiguos cargados por backfill), la del calendario de facturacion. */
    FECHA_INSTALACION("Fecha instalación", Grupo.POSTVENTA, Tipo.FECHA, "COALESCE(seg.fechaInstalacion, cal.fechaInstalacion)",
            Set.of(Fuente.SEGUIMIENTO, Fuente.CALENDARIO), EnumSet.of(POSTVENTA, COBRANZA, INSTALADAS), false),
    /** Se selecciona como "yyyy-MM-dd|n" y se formatea en Java; ordena por mes y numero. */
    CORTE("Corte", Grupo.POSTVENTA, Tipo.CORTE,
            "CONCAT(CAST(cal.mesCorteBase AS String), '|', CAST(cal.numeroCorteBase AS String))",
            Set.of(Fuente.CALENDARIO), EnumSet.of(POSTVENTA, COBRANZA, INSTALADAS), true),
    ESTADO_CLIENTE("Estado cliente", Grupo.POSTVENTA, Tipo.ENUM, PostventaSemaforoJpql.ESTADO_CLIENTE, Set.of(), EnumSet.of(POSTVENTA, COBRANZA, INSTALADAS), true),
    PAGO("Pago", Grupo.POSTVENTA, Tipo.ENUM, PostventaSemaforoJpql.PAGO, Set.of(), EnumSet.of(POSTVENTA, COBRANZA, INSTALADAS), true),
    SATISFACCION("Satisfacción", Grupo.POSTVENTA, Tipo.ENUM, PostventaSemaforoJpql.SATISFACCION, Set.of(), EnumSet.of(POSTVENTA, COBRANZA, INSTALADAS), true),
    CREDENCIALES("Credenciales", Grupo.POSTVENTA, Tipo.ENUM, PostventaSemaforoJpql.CREDENCIALES, Set.of(), EnumSet.of(POSTVENTA, COBRANZA, INSTALADAS), true),
    FECHA_SUSPENSION("Fecha suspensión", Grupo.POSTVENTA, Tipo.FECHA_HORA, "seg.fechaSuspension", Set.of(Fuente.SEGUIMIENTO), EnumSet.of(POSTVENTA, COBRANZA, INSTALADAS), false),
    FECHA_BAJA("Fecha baja", Grupo.POSTVENTA, Tipo.FECHA_HORA, "seg.fechaBaja", Set.of(Fuente.SEGUIMIENTO), EnumSet.of(POSTVENTA, COBRANZA, INSTALADAS), false);

    private final String label;
    private final Grupo grupo;
    private final Tipo tipo;
    private final String jpql;
    private final Set<Fuente> fuentes;
    private final Set<VistaExplorador> vistas;
    private final boolean agrupable;

    ColumnaExplorador(String label, Grupo grupo, Tipo tipo, String jpql, Set<Fuente> fuentes,
                      Set<VistaExplorador> vistas, boolean agrupable) {
        this.label = label;
        this.grupo = grupo;
        this.tipo = tipo;
        this.jpql = jpql;
        this.fuentes = fuentes;
        this.vistas = vistas;
        this.agrupable = agrupable;
    }

    public boolean aplicaA(VistaExplorador vista) {
        return vistas.contains(vista);
    }

    /** Columnas con subconsulta correlacionada: se agrupan contando en Java (ver builder). */
    public boolean esDerivada() {
        return this == PAGO || this == SATISFACCION || this == CREDENCIALES;
    }

    private static Set<VistaExplorador> todas() {
        return EnumSet.allOf(VistaExplorador.class);
    }

    /** Columnas visibles por defecto en cada vista, en orden. */
    public static final Map<VistaExplorador, List<ColumnaExplorador>> POR_DEFECTO = Map.of(
            PREVENTA, List.of(LEAD, NOMBRE_CONOCIDO, CAMPANA, ESTADO, TIPIFICACION, SUBTIPIFICACION,
                    FECHA_INGRESO_ETAPA, FECHA_ULTIMA_GESTION, ASESOR_ULTIMA_GESTION),
            VENTA, List.of(LEAD, NOMBRE_TITULAR, DOCUMENTO, PLAN, ESTADO, TIPIFICACION, SUBTIPIFICACION,
                    FECHA_INGRESO_ETAPA, FECHA_REGISTRO_CRM, FECHA_PROGRAMACION, ASESOR_PREVENTA),
            POSTVENTA, List.of(LEAD, NOMBRE_TITULAR, DOCUMENTO, PLAN, FECHA_INSTALACION, CORTE,
                    ESTADO_CLIENTE, PAGO, SATISFACCION, CREDENCIALES),
            COBRANZA, List.of(LEAD, NOMBRE_TITULAR, DOCUMENTO, PLAN, FECHA_INSTALACION, CORTE, ESTADO_CLIENTE),
            // Replica el Excel de la vista INSTALADOS de Base de Leads.
            INSTALADAS, List.of(LEAD, ASESOR_PREVENTA, DOCUMENTO, NOMBRE_TITULAR, PLAN, VELOCIDAD, PRECIO_PLAN,
                    FECHA_INSTALACION, CORTE, ESTADO_CLIENTE, DEPARTAMENTO, PROVINCIA, DISTRITO, DIRECCION,
                    COORDENADAS, COMENTARIO)
    );

    @Getter
    public enum Grupo {
        CLIENTE("Cliente"),
        COMERCIAL("Comercial"),
        GESTION("Gestión"),
        SEGUIMIENTO("Seguimiento de la venta"),
        POSTVENTA("Postventa");

        private final String label;

        Grupo(String label) {
            this.label = label;
        }
    }

    public enum Tipo { TEXTO, NUMERO, FECHA, FECHA_HORA, ENUM, CORTE }

    /** Joins que necesita una columna o filtro. El builder resuelve las dependencias entre ellos. */
    public enum Fuente {
        CONTACTO, DATOS_PREVENTA, DIRECCION, UBICACION, PROVEEDOR, PROVEEDOR_ORIGEN, CAMPANA, ORIGEN,
        PLAN, INTERNET, ZONA, SEGUIMIENTO, RESUMEN, RESUMEN_PREVENTA, CALENDARIO
    }
}
