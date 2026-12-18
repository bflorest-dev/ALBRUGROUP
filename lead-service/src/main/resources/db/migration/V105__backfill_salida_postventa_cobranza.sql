-- V100: reconstruye la salida de POSTVENTA para leads que ya estan en COBRANZA.
-- La fecha ancla es PeriodoFacturacionPostventa.fecha_cierre: se sello al cerrar el ultimo
-- periodo antes de la transicion operativa a COBRANZA. last_entry_at no es historico confiable.

DO $$
DECLARE
    total_cobranza BIGINT;
    total_con_fecha BIGINT;
    conflictos BIGINT;
    incompletos BIGINT;
BEGIN
    CREATE TEMP TABLE tmp_salida_postventa_cobranza ON COMMIT DROP AS
    SELECT l.id AS id_lead,
           MAX(p.fecha_cierre) AS fecha_salida
    FROM lead l
    JOIN periodo_facturacion_postventa p ON p.id_lead = l.id
    WHERE l.etapa = 'COBRANZA'
      AND p.estado <> 'ABIERTO'
      AND p.fecha_cierre IS NOT NULL
    GROUP BY l.id;

    SELECT COUNT(*) INTO total_cobranza
    FROM lead
    WHERE etapa = 'COBRANZA';

    SELECT COUNT(*) INTO total_con_fecha
    FROM tmp_salida_postventa_cobranza;

    IF total_cobranza <> total_con_fecha THEN
        RAISE EXCEPTION
            'BACKFILL INCOMPLETO: % leads COBRANZA, pero solo % tienen fecha_cierre deterministica',
            total_cobranza, total_con_fecha;
    END IF;

    SELECT COUNT(*) INTO conflictos
    FROM lead_etapa_resumen r
    JOIN tmp_salida_postventa_cobranza s ON s.id_lead = r.id_lead
    WHERE r.etapa = 'POSTVENTA'
      AND r.fecha_salida_etapa IS NOT NULL
      AND r.fecha_salida_etapa <> s.fecha_salida;

    IF conflictos > 0 THEN
        RAISE EXCEPTION
            'BACKFILL ABORTADO: % resumenes POSTVENTA tienen una fecha de salida distinta a fecha_cierre',
            conflictos;
    END IF;

    UPDATE lead_etapa_resumen r
    SET fecha_salida_etapa = s.fecha_salida,
        updated_at = CURRENT_TIMESTAMP
    FROM tmp_salida_postventa_cobranza s
    WHERE r.id_lead = s.id_lead
      AND r.etapa = 'POSTVENTA'
      AND r.fecha_salida_etapa IS NULL;

    INSERT INTO lead_etapa_resumen (
        id_lead,
        etapa,
        fecha_salida_etapa,
        numero_pasadas,
        total_tipificaciones,
        total_asignaciones,
        created_at
    )
    SELECT s.id_lead,
           'POSTVENTA',
           s.fecha_salida,
           1,
           0,
           0,
           s.fecha_salida
    FROM tmp_salida_postventa_cobranza s
    WHERE NOT EXISTS (
        SELECT 1
        FROM lead_etapa_resumen r
        WHERE r.id_lead = s.id_lead
          AND r.etapa = 'POSTVENTA'
    );

    SELECT COUNT(*) INTO incompletos
    FROM tmp_salida_postventa_cobranza s
    LEFT JOIN lead_etapa_resumen r
           ON r.id_lead = s.id_lead
          AND r.etapa = 'POSTVENTA'
    WHERE r.id IS NULL
       OR r.fecha_salida_etapa IS NULL
       OR r.fecha_salida_etapa <> s.fecha_salida;

    IF incompletos > 0 THEN
        RAISE EXCEPTION
            'BACKFILL INCOMPLETO: % leads COBRANZA siguen sin salida POSTVENTA consistente',
            incompletos;
    END IF;
END $$;





