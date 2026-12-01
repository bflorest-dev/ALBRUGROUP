-- Reabre el ultimo periodo de postventa del lead cuyo DNI es 42382057.
-- Conserva eventos y pagos: solo revierte el cierre operativo del periodo y
-- devuelve el lead al pool POSTVENTA.

BEGIN;

CREATE TEMP TABLE tmp_lead_objetivo (
    id_lead BIGINT NOT NULL,
    documento TEXT NOT NULL
) ON COMMIT DROP;

INSERT INTO tmp_lead_objetivo (id_lead, documento)
SELECT l.id,
       TRIM(l.numero_documento_titular_servicio_snapshot)
FROM lead l
WHERE TRIM(l.numero_documento_titular_servicio_snapshot) = '42382057';

SELECT 'ANTES' AS momento,
       l.id,
       l.numero_documento_titular_servicio_snapshot AS documento,
       l.etapa,
       l.estado,
       l.estado_cliente_postventa,
       l.last_entry_at,
       p.id AS id_periodo,
       p.numero_periodo,
       p.estado AS estado_periodo,
       p.fecha_cierre,
       c.meses_permanencia_snapshot,
       (SELECT COUNT(*)
        FROM pago_postventa pg
        WHERE pg.id_periodo_facturacion = p.id
          AND pg.estado IN ('PAGADO_CLIENTE', 'PAGADO_EMPRESA')) AS pagos_confirmados,
       (SELECT COUNT(*)
        FROM periodo_facturacion_postventa po
        WHERE po.id_lead = l.id
          AND po.estado = 'ABIERTO') AS periodos_abiertos,
       (SELECT COUNT(*)
        FROM lead_etapa_resumen r
        WHERE r.id_lead = l.id
          AND r.etapa = 'POSTVENTA'
          AND r.fecha_salida_etapa IS NULL) AS resumen_postventa_abierto
FROM tmp_lead_objetivo t
JOIN lead l ON l.id = t.id_lead
JOIN LATERAL (
    SELECT p.*
    FROM periodo_facturacion_postventa p
    WHERE p.id_lead = l.id
    ORDER BY p.numero_periodo DESC NULLS LAST, p.id DESC
    LIMIT 1
) p ON TRUE
JOIN calendario_facturacion_postventa c ON c.id = p.id_calendario_facturacion;

DO $$
DECLARE
    v_objetivos INTEGER;
    v_id_lead BIGINT;
    v_etapa TEXT;
    v_estado TEXT;
    v_estado_cliente TEXT;
    v_periodo_id BIGINT;
    v_numero_periodo INTEGER;
    v_estado_periodo TEXT;
    v_fecha_cierre TIMESTAMPTZ;
    v_permanencia INTEGER;
    v_periodos_abiertos INTEGER;
    v_ultimo_periodo INTEGER;
    v_ultimos_periodos INTEGER;
    v_pagos_confirmados INTEGER;
    v_resumen_postventa_abierto INTEGER;
    v_ultima_accion TEXT;
    v_ultima_etapa TEXT;
    v_ultima_tipificacion TEXT;
    v_ultima_subtipificacion TEXT;
    v_rows INTEGER;
BEGIN
    SELECT COUNT(*)
    INTO v_objetivos
    FROM tmp_lead_objetivo;

    IF v_objetivos <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: el documento 42382057 debe resolver exactamente un lead; encontrados %',
            v_objetivos;
    END IF;

    SELECT t.id_lead,
           l.etapa,
           l.estado,
           l.estado_cliente_postventa
    INTO v_id_lead, v_etapa, v_estado, v_estado_cliente
    FROM tmp_lead_objetivo t
    JOIN lead l ON l.id = t.id_lead;

    SELECT COUNT(*)
    INTO v_periodos_abiertos
    FROM periodo_facturacion_postventa
    WHERE id_lead = v_id_lead
      AND estado = 'ABIERTO';

    SELECT MAX(numero_periodo)
    INTO v_ultimo_periodo
    FROM periodo_facturacion_postventa
    WHERE id_lead = v_id_lead;

    IF v_ultimo_periodo IS NULL THEN
        RAISE EXCEPTION
            'Safety stop: el lead % no tiene periodos de postventa',
            v_id_lead;
    END IF;

    SELECT COUNT(*)
    INTO v_ultimos_periodos
    FROM periodo_facturacion_postventa
    WHERE id_lead = v_id_lead
      AND numero_periodo = v_ultimo_periodo;

    IF v_ultimos_periodos <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: el ultimo numero de periodo % tiene % filas para el lead %',
            v_ultimo_periodo, v_ultimos_periodos, v_id_lead;
    END IF;

    SELECT p.id,
           p.numero_periodo,
           p.estado,
           p.fecha_cierre,
           c.meses_permanencia_snapshot
    INTO v_periodo_id, v_numero_periodo, v_estado_periodo, v_fecha_cierre, v_permanencia
    FROM periodo_facturacion_postventa p
    JOIN calendario_facturacion_postventa c
      ON c.id = p.id_calendario_facturacion
    WHERE p.id_lead = v_id_lead
      AND p.numero_periodo = v_ultimo_periodo;

    SELECT COUNT(*)
    INTO v_pagos_confirmados
    FROM pago_postventa pg
    WHERE pg.id_periodo_facturacion = v_periodo_id
      AND pg.estado IN ('PAGADO_CLIENTE', 'PAGADO_EMPRESA');

    SELECT COUNT(*)
    INTO v_resumen_postventa_abierto
    FROM lead_etapa_resumen r
    WHERE r.id_lead = v_id_lead
      AND r.etapa = 'POSTVENTA'
      AND r.fecha_salida_etapa IS NULL;

    SELECT e.accion,
           e.etapa,
           e.tipificacion,
           e.subtipificacion
    INTO v_ultima_accion, v_ultima_etapa, v_ultima_tipificacion, v_ultima_subtipificacion
    FROM evento e
    WHERE e.id_lead = v_id_lead
    ORDER BY e.created_at DESC NULLS LAST, e.id DESC
    LIMIT 1;

    IF v_etapa = 'POSTVENTA'
       AND v_estado_periodo = 'ABIERTO'
       AND v_fecha_cierre IS NULL THEN
        IF v_periodos_abiertos <> 1 THEN
            RAISE EXCEPTION
                'Safety stop: el lead ya parece corregido, pero tiene % periodos abiertos',
                v_periodos_abiertos;
        END IF;

        RAISE NOTICE
            'Sin cambios: el lead % ya esta en POSTVENTA y su ultimo periodo % ya esta ABIERTO.',
            v_id_lead, v_periodo_id;
        RETURN;
    END IF;

    IF v_etapa <> 'COBRANZA' THEN
        RAISE EXCEPTION
            'Safety stop: se esperaba etapa COBRANZA antes de revertir y se encontro %',
            v_etapa;
    END IF;

    IF v_estado <> 'NUEVO' THEN
        RAISE EXCEPTION
            'Safety stop: el lead % tiene estado operativo inesperado: %',
            v_id_lead, v_estado;
    END IF;

    IF COALESCE(v_estado_cliente, 'ACTIVO') <> 'ACTIVO' THEN
        RAISE EXCEPTION
            'Safety stop: el estado del cliente postventa es inesperado: %',
            v_estado_cliente;
    END IF;

    IF v_periodos_abiertos <> 0 THEN
        RAISE EXCEPTION
            'Safety stop: el lead ya tiene % periodos abiertos antes de la correccion',
            v_periodos_abiertos;
    END IF;

    IF v_estado_periodo <> 'CERRADO_PAGO_CLIENTE' OR v_fecha_cierre IS NULL THEN
        RAISE EXCEPTION
            'Safety stop: el ultimo periodo % no esta cerrado como CERRADO_PAGO_CLIENTE con fecha de cierre',
            v_periodo_id;
    END IF;

    IF v_permanencia IS NULL OR v_numero_periodo <> v_permanencia THEN
        RAISE EXCEPTION
            'Safety stop: el periodo ultimo % no coincide con la permanencia configurada %',
            v_numero_periodo, v_permanencia;
    END IF;

    IF v_pagos_confirmados <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: el ultimo periodo % debe tener exactamente un pago confirmado; encontrados %',
            v_periodo_id, v_pagos_confirmados;
    END IF;

    IF v_resumen_postventa_abierto <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: se esperaba exactamente un resumen de POSTVENTA abierto; encontrados %',
            v_resumen_postventa_abierto;
    END IF;

    IF v_ultima_accion <> 'TIPIFICACION'
       OR v_ultima_etapa <> 'POSTVENTA'
       OR v_ultima_tipificacion <> 'COBRANZA'
       OR v_ultima_subtipificacion <> 'PAGO CONFIRMADO' THEN
        RAISE EXCEPTION
            'Safety stop: la ultima interaccion no es POSTVENTA / COBRANZA / PAGO CONFIRMADO (actual: % / % / % / %)',
            v_ultima_accion, v_ultima_etapa, v_ultima_tipificacion, v_ultima_subtipificacion;
    END IF;

    UPDATE periodo_facturacion_postventa
    SET estado = 'ABIERTO',
        fecha_cierre = NULL,
        updated_at = CURRENT_TIMESTAMP
    WHERE id = v_periodo_id
      AND estado = 'CERRADO_PAGO_CLIENTE'
      AND fecha_cierre IS NOT NULL;

    GET DIAGNOSTICS v_rows = ROW_COUNT;
    IF v_rows <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: se esperaba reabrir exactamente un periodo y se actualizaron %',
            v_rows;
    END IF;

    UPDATE lead
    SET etapa = 'POSTVENTA',
        last_entry_at = CURRENT_TIMESTAMP,
        updated_at = CURRENT_TIMESTAMP
    WHERE id = v_id_lead
      AND etapa = 'COBRANZA';

    GET DIAGNOSTICS v_rows = ROW_COUNT;
    IF v_rows <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: se esperaba devolver exactamente un lead a POSTVENTA y se actualizaron %',
            v_rows;
    END IF;

    RAISE NOTICE
        'Correccion aplicada: lead % en POSTVENTA; periodo % reabierto. Eventos y pagos conservados.',
        v_id_lead, v_periodo_id;
END $$;

SELECT 'DESPUES' AS momento,
       l.id,
       l.numero_documento_titular_servicio_snapshot AS documento,
       l.etapa,
       l.estado,
       l.estado_cliente_postventa,
       l.last_entry_at,
       p.id AS id_periodo,
       p.numero_periodo,
       p.estado AS estado_periodo,
       p.fecha_cierre,
       (SELECT COUNT(*)
        FROM periodo_facturacion_postventa po
        WHERE po.id_lead = l.id
          AND po.estado = 'ABIERTO') AS periodos_abiertos,
       (SELECT COUNT(*)
        FROM evento e
        WHERE e.id_lead = l.id) AS eventos_conservados,
       (SELECT COUNT(*)
        FROM pago_postventa pg
        WHERE pg.id_periodo_facturacion = p.id
          AND pg.estado IN ('PAGADO_CLIENTE', 'PAGADO_EMPRESA')) AS pagos_confirmados_conservados
FROM tmp_lead_objetivo t
JOIN lead l ON l.id = t.id_lead
JOIN LATERAL (
    SELECT p.*
    FROM periodo_facturacion_postventa p
    WHERE p.id_lead = l.id
    ORDER BY p.numero_periodo DESC NULLS LAST, p.id DESC
    LIMIT 1
) p ON TRUE;

COMMIT;
