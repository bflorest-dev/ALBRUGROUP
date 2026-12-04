-- Elimina el reporte de gasto de campaña id=2177:
-- CLARO 01 L1, costo_total 32.86, reportado el 2026-12-04 08:14.
-- No modifica gastos generales de la tabla gasto.

BEGIN;

CREATE TEMP TABLE tmp_campana_objetivo (
    id_campana BIGINT NOT NULL,
    nombre TEXT NOT NULL
) ON COMMIT DROP;

INSERT INTO tmp_campana_objetivo (id_campana, nombre)
SELECT c.id,
       TRIM(c.nombre)
FROM campana c
WHERE TRIM(c.nombre) = 'CLARO 01 L1';

SELECT 'ANTES' AS momento,
       c.id AS id_campana,
       TRIM(c.nombre) AS campana,
       g.id AS id_gasto_campana,
       g.reported_at,
       g.costo_total,
       g.leads_reportados,
       g.leads_reales,
       g.cantidad_preventas,
       g.cantidad_ventas
FROM tmp_campana_objetivo t
JOIN campana c ON c.id = t.id_campana
LEFT JOIN gasto_campana g
       ON g.id_campana = c.id
      AND g.id = 2177
ORDER BY g.id;

DO $$
DECLARE
    v_campanas INTEGER;
    v_id_campana BIGINT;
    v_target_count INTEGER;
    v_timestamp_count INTEGER;
    v_target_id BIGINT := 2177;
    v_reported_at TIMESTAMP;
    v_rows INTEGER;
    v_newest_id BIGINT;
    v_newest_reported_at TIMESTAMP;
BEGIN
    SELECT COUNT(*), MIN(id_campana)
    INTO v_campanas, v_id_campana
    FROM tmp_campana_objetivo;

    IF v_campanas <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: CLARO 01 L1 debe resolver exactamente una campana; encontradas %',
            v_campanas;
    END IF;

    SELECT COUNT(*)
    INTO v_target_count
    FROM gasto_campana g
    WHERE g.id = v_target_id
      AND g.id_campana = v_id_campana
      AND g.reported_at = TIMESTAMP '2026-12-04 08:14:00'
      AND g.costo_total = 32.86
      AND g.leads_reportados = 4
      AND g.leads_reales = 0
      AND g.cantidad_preventas = 0
      AND COALESCE(g.cantidad_ventas, 0) = 0;

    IF v_target_count = 0 THEN
        SELECT COUNT(*)
        INTO v_timestamp_count
        FROM gasto_campana g
        WHERE g.id_campana = v_id_campana
          AND g.reported_at = TIMESTAMP '2026-12-04 08:14:00';

        IF v_timestamp_count = 0 THEN
            RAISE NOTICE
                'Sin cambios: el gasto de campaña id % ya no existe.',
                v_target_id;
            RETURN;
        END IF;

        RAISE EXCEPTION
            'Safety stop: existe un registro en la fecha/hora objetivo, pero no coincide con todos los datos esperados';
    END IF;

    SELECT g.reported_at
    INTO v_reported_at
    FROM gasto_campana g
    WHERE g.id = v_target_id;

    SELECT g.id, g.reported_at
    INTO v_newest_id, v_newest_reported_at
    FROM gasto_campana g
    WHERE g.id_campana = v_id_campana
      AND g.reported_at::date = v_reported_at::date
    ORDER BY g.reported_at DESC, g.id DESC
    LIMIT 1;

    IF v_newest_id <> v_target_id THEN
        RAISE EXCEPTION
            'Safety stop: el registro id % no es el ultimo reporte del dia; el ultimo es id % (%).',
            v_target_id, v_newest_id, v_newest_reported_at;
    END IF;

    DELETE FROM gasto_campana
    WHERE id = v_target_id
      AND id_campana = v_id_campana
      AND costo_total = 32.86;

    GET DIAGNOSTICS v_rows = ROW_COUNT;

    IF v_rows <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: se esperaba eliminar un gasto de campaña y se eliminaron %',
            v_rows;
    END IF;

    RAISE NOTICE
        'Correccion aplicada: eliminado gasto_campana id % de la campana %.',
        v_target_id, v_id_campana;
END $$;

SELECT 'DESPUES' AS momento,
       c.id AS id_campana,
       TRIM(c.nombre) AS campana,
       g.id AS ultimo_id_gasto_campana_del_dia,
       g.reported_at AS ultimo_reported_at_del_dia,
       g.costo_total AS costo_total_resultante,
       (SELECT COUNT(*)
        FROM gasto_campana gx
        WHERE gx.id_campana = c.id
          AND gx.reported_at::date = DATE '2026-12-04') AS reportes_del_dia
FROM tmp_campana_objetivo t
JOIN campana c ON c.id = t.id_campana
LEFT JOIN LATERAL (
    SELECT g.*
    FROM gasto_campana g
    WHERE g.id_campana = c.id
      AND g.reported_at::date = DATE '2026-12-04'
    ORDER BY g.reported_at DESC, g.id DESC
    LIMIT 1
) g ON TRUE;

COMMIT;
