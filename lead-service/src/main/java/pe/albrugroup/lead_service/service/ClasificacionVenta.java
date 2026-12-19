package pe.albrugroup.lead_service.service;

import java.util.HashSet;
import java.util.Set;

/**
 * Fuente única del mapeo "código de tipificación VENTA → bloque del dashboard". Cada proveedor tiene su propia
 * matriz (WIN: NO GESTIONABLE / GRABADO / RECUPERABLE; CLARO: NO RECUPERABLE), pero el dashboard muestra
 * siempre los mismos bloques. Todo conteo de VENTA (Dashboard Venta, ranking de asesores, Mis Preventas V2 y el
 * drill-down {@link VentaMetricaSpec}) clasifica con estos conjuntos para que los números cuadren entre vistas.
 *
 * <ul>
 *   <li><b>Sin ingresar</b>: última nula, {@code SIN INGRESAR} o {@code GRABADO} (WIN: pendiente de score/pago).</li>
 *   <li><b>Subsanable</b>: {@code SUBSANABLE} o {@code RECUPERABLE} (WIN: cancelada rescatable). Estado vivo.</li>
 *   <li><b>Rechazada</b> (terminal): {@code NO RECUPERABLE} o {@code NO GESTIONABLE} (WIN).</li>
 * </ul>
 *
 * <p>"Alcanzó INGRESADO" se decide por ORDEN del mayor rango, no por código: en WIN SUBSANABLE (5) y RECUPERABLE
 * (7) están por encima de INGRESADO, en CLARO SUBSANABLE (2) está por debajo. INGRESADO ocupa el orden 4 en ambas
 * matrices; {@code mayorRangoOrden} guarda el orden vigente al tipificar, así que los registros de la matriz vieja
 * de WIN (SUBSANABLE en orden 2) siguen clasificando como "no ingresó".</p>
 *
 * <p>Si se renombra o agrega una tipificación en la matriz VENTA de algún proveedor, actualizar estos conjuntos.</p>
 */
public final class ClasificacionVenta {

    private ClasificacionVenta() {}

    public static final int ORDEN_INGRESADO = 4;

    public static final String SIN_INGRESAR = "SIN INGRESAR";
    public static final String GRABADO = "GRABADO";
    public static final String INGRESADO = "INGRESADO";
    public static final String PROGRAMADO = "PROGRAMADO";
    public static final String SUBSANABLE = "SUBSANABLE";
    public static final String RECUPERABLE = "RECUPERABLE";
    public static final String NO_RECUPERABLE = "NO RECUPERABLE";
    public static final String NO_GESTIONABLE = "NO GESTIONABLE";
    public static final String INSTALADO = "INSTALADO";

    /** Códigos explícitos de "sin ingresar" (además de la última nula). */
    public static final Set<String> CODIGOS_SIN_INGRESAR = Set.of(SIN_INGRESAR, GRABADO);
    public static final Set<String> CODIGOS_SUBSANABLE = Set.of(SUBSANABLE, RECUPERABLE);
    public static final Set<String> CODIGOS_RECHAZO_TERMINAL = Set.of(NO_RECUPERABLE, NO_GESTIONABLE);
    /** Rechazo en sentido amplio (embudo de conversiones): subsanables + terminales. */
    public static final Set<String> CODIGOS_RECHAZO = union(CODIGOS_SUBSANABLE, CODIGOS_RECHAZO_TERMINAL);
    /** Estados vivos de GESTIÓN GENERAL (acumulados al cierre): registradas, programadas y subsanables. */
    public static final Set<String> CODIGOS_VIVOS_GENERAL = union(Set.of(INGRESADO, PROGRAMADO), CODIGOS_SUBSANABLE);
    /** "Programada alguna vez" por mayor rango (todo INSTALADO pasó por PROGRAMADO). */
    public static final Set<String> CODIGOS_PROGRAMADA_O_MAS = Set.of(PROGRAMADO, INSTALADO);

    public static boolean esSinIngresar(String codigo) {
        return codigo == null || codigo.isBlank() || CODIGOS_SIN_INGRESAR.contains(codigo);
    }

    public static boolean esSubsanable(String codigo) {
        return codigo != null && CODIGOS_SUBSANABLE.contains(codigo);
    }

    public static boolean esRechazoTerminal(String codigo) {
        return codigo != null && CODIGOS_RECHAZO_TERMINAL.contains(codigo);
    }

    public static boolean esRechazo(String codigo) {
        return codigo != null && CODIGOS_RECHAZO.contains(codigo);
    }

    public static boolean alcanzoIngresado(Integer mayorRangoOrden) {
        return mayorRangoOrden != null && mayorRangoOrden >= ORDEN_INGRESADO;
    }

    /** Preventa válida: todo MENOS el rechazo terminal que nunca llegó a INGRESADO. */
    public static boolean esPreventa(String ultima, Integer mayorRangoOrden) {
        return !(esRechazoTerminal(ultima) && !alcanzoIngresado(mayorRangoOrden));
    }

    /**
     * Bloque del cohorte "Del período" por última actual. Partición de las preventas válidas. Devuelve null para
     * el rechazo terminal que nunca ingresó (fuera de PREVENTAS) y para un código que este mapeo no conoce.
     */
    public static Bloque bloqueCohorte(String ultima, Integer mayorRangoOrden) {
        if (esSinIngresar(ultima)) return Bloque.SIN_INGRESAR;
        if (INGRESADO.equals(ultima)) return Bloque.REGISTRADA;
        if (PROGRAMADO.equals(ultima)) return Bloque.PROGRAMADA;
        if (esSubsanable(ultima)) return Bloque.SUBSANABLE;
        if (INSTALADO.equals(ultima)) return Bloque.INSTALADA;
        if (esRechazoTerminal(ultima)) return alcanzoIngresado(mayorRangoOrden) ? Bloque.RECHAZADA : null;
        return null;
    }

    /** True si el código no pertenece a ningún bloque: la matriz se editó sin actualizar este mapeo. */
    public static boolean esDesconocido(String codigo) {
        return !esSinIngresar(codigo) && !INGRESADO.equals(codigo) && !PROGRAMADO.equals(codigo)
                && !esSubsanable(codigo) && !INSTALADO.equals(codigo) && !esRechazoTerminal(codigo);
    }

    public enum Bloque { SIN_INGRESAR, REGISTRADA, PROGRAMADA, SUBSANABLE, RECHAZADA, INSTALADA }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> out = new HashSet<>(a);
        out.addAll(b);
        return Set.copyOf(out);
    }
}
