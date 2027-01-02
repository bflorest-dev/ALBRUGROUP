package pe.albrugroup.lead_service.repository;

/** Misma expresión para detalle y count: CLARO usa instalación, WIN su corte operativo. */
final class PostventaCalendarioJpql {
    private PostventaCalendarioJpql() { }

    static final String NUMERO_RECIBO_MES = """
        CASE WHEN c.tipoReglaProveedor = pe.albrugroup.lead_service.entity.enums.TipoReglaFacturacion.CLARO
             THEN :anioMes - (YEAR(c.fechaInstalacion) * 12 + MONTH(c.fechaInstalacion))
                  - CASE WHEN DAY(c.fechaInstalacion) >= 12 THEN 1 ELSE 0 END + 1
             ELSE :anioMes - (YEAR(c.mesCorteBase) * 12 + MONTH(c.mesCorteBase))
                  - CASE WHEN c.numeroCorteBase = 2 THEN 1 ELSE 0 END + 1 END
        """;
}
