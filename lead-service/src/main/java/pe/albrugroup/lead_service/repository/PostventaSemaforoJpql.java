package pe.albrugroup.lead_service.repository;

/**
 * Expresiones JPQL de los "semaforos" de POSTVENTA (credenciales, pago, satisfaccion), derivados en
 * la base de datos. Son la UNICA fuente de esa logica: las usan la bandeja del asesor POSTVENTA
 * ({@link CalendarioFacturacionPostventaRepository#listarBandejaPostventa}) y el Explorador de Leads
 * del admin, para que ambos den siempre los mismos estados y totales.
 *
 * <p>Contrato: el lead se llama {@code l} en la query que las usa, y {@link #PAGO} necesita el
 * parametro {@code :hoy} (LocalDate operativo). Son constantes de compilacion para poder concatenarse
 * dentro de {@code @Query}.
 */
public final class PostventaSemaforoJpql {

    private PostventaSemaforoJpql() {
    }

    /** ACTIVO / SUSPENDIDO / BAJA como texto; un lead sin estado cuenta como ACTIVO. */
    public static final String ESTADO_CLIENTE =
            "COALESCE(CAST(l.estadoClientePostventa AS String), 'ACTIVO')";

    /** ENTREGADAS / PENDIENTES / NO_REQUIERE segun plataforma ofrecida y la ultima entrega. */
    public static final String CREDENCIALES = """
            (CASE
               WHEN l.plataformaDigitalOfrecida IS NULL THEN 'NO_REQUIERE'
               ELSE COALESCE((
                   SELECT CASE
                            WHEN ent.estado IN (
                                pe.albrugroup.lead_service.entity.enums.EstadoEntregaCredencial.CANCELADA,
                                pe.albrugroup.lead_service.entity.enums.EstadoEntregaCredencial.REEMPLAZADA,
                                pe.albrugroup.lead_service.entity.enums.EstadoEntregaCredencial.EXPIRADA
                            ) THEN 'PENDIENTES'
                            WHEN cred.estado IN (
                                pe.albrugroup.lead_service.entity.enums.EstadoCredencialPlataforma.EXPIRADA,
                                pe.albrugroup.lead_service.entity.enums.EstadoCredencialPlataforma.SUSPENDIDA
                            ) THEN 'PENDIENTES'
                            ELSE 'ENTREGADAS'
                          END
                   FROM EntregaCredencialPlataforma ent
                   JOIN ent.credencial cred
                   WHERE ent.lead = l
                     AND NOT EXISTS (
                         SELECT 1 FROM EntregaCredencialPlataforma ent2
                         WHERE ent2.lead = l
                           AND (ent2.createdAt > ent.createdAt
                                OR (ent2.createdAt = ent.createdAt AND ent2.id > ent.id)))
               ), 'PENDIENTES')
             END)""";

    /** POR_EMITIR / PENDIENTE_PAGO / VENCIDA / PAGADA del periodo vigente (mayor numero) frente a :hoy. */
    public static final String PAGO = """
            COALESCE((
               SELECT CASE
                        WHEN per.estado IN (
                            pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa.CERRADO_PAGO_CLIENTE,
                            pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa.CERRADO_PAGO_EMPRESA
                        ) THEN 'PAGADA'
                        WHEN per.estado IN (
                            pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa.CERRADO_BAJA,
                            pe.albrugroup.lead_service.entity.enums.EstadoPeriodoFacturacionPostventa.CERRADO_BAJA_ADEUDO
                        ) THEN 'VENCIDA'
                        WHEN COALESCE(per.fechaVencimientoConfirmado, per.fechaVencimientoEstimado) < :hoy
                            THEN 'VENCIDA'
                        WHEN COALESCE(per.fechaEmisionConfirmada, per.fechaEmisionEstimada) > :hoy
                            THEN 'POR_EMITIR'
                        ELSE 'PENDIENTE_PAGO'
                      END
               FROM PeriodoFacturacionPostventa per
               WHERE per.lead = l
                 AND per.numeroPeriodo = (
                     SELECT MAX(per2.numeroPeriodo) FROM PeriodoFacturacionPostventa per2
                     WHERE per2.lead = l)
            ), 'POR_EMITIR')""";

    /**
     * Numero del periodo al que se refiere {@link #PAGO} (el mayor del lead): un recibo por periodo, asi
     * que periodo 2 = recibo R2. NULL si el lead aun no tiene periodos (PAGO cae en POR_EMITIR sin recibo).
     */
    public static final String RECIBO_PAGO =
            "(SELECT MAX(perR.numeroPeriodo) FROM PeriodoFacturacionPostventa perR WHERE perR.lead = l)";

    /** SIN_CALIFICAR / INSATISFECHO / SATISFECHO / MUY_SATISFECHO segun la ultima encuesta. */
    public static final String SATISFACCION = """
            COALESCE((
               SELECT CASE
                        WHEN enc.calificacion IS NULL THEN 'SIN_CALIFICAR'
                        WHEN enc.calificacion <= 6 THEN 'INSATISFECHO'
                        WHEN enc.calificacion <= 8 THEN 'SATISFECHO'
                        ELSE 'MUY_SATISFECHO'
                      END
               FROM EncuestaPostventa enc
               WHERE enc.lead = l
                 AND NOT EXISTS (
                     SELECT 1 FROM EncuestaPostventa enc2
                     WHERE enc2.lead = l
                       AND (enc2.createdAt > enc.createdAt
                            OR (enc2.createdAt = enc.createdAt AND enc2.id > enc.id)))
            ), 'SIN_CALIFICAR')""";
}
