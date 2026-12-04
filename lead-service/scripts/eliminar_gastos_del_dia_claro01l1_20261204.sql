-- Elimina todos los reportes de gasto de la campaña CLARO 01 L1
-- correspondientes al 2026-12-04.
-- No modifica la tabla gasto (gastos generales) ni otras campañas.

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
      AND g.reported_at >= TIMESTAMP '2026-12-04 00:00:00'
      AND g.reported_at <  TIMESTAMP '2026-12-05 00:00:00'
ORDER BY g.reported_at, g.id;

DO $$
DECLARE
    v_campanas INTEGER;
    v_id_campana BIGINT;
    v_reportes_antes INTEGER;
    v_reportes_borrados INTEGER;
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
    INTO v_reportes_antes
    FROM gasto_campana g
    WHERE g.id_campana = v_id_campana
      AND g.reported_at >= TIMESTAMP '2026-12-04 00:00:00'
      AND g.reported_at <  TIMESTAMP '2026-12-05 00:00:00';

    IF v_reportes_antes = 0 THEN
        RAISE NOTICE
            'Sin cambios: no quedan gastos de CLARO 01 L1 para el 2026-12-04.';
        RETURN;
    END IF;

    DELETE FROM gasto_campana g
    WHERE g.id_campana = v_id_campana
      AND g.reported_at >= TIMESTAMP '2026-12-04 00:00:00'
      AND g.reported_at <  TIMESTAMP '2026-12-05 00:00:00';

    GET DIAGNOSTICS v_reportes_borrados = ROW_COUNT;

    IF v_reportes_borrados <> v_reportes_antes THEN
        RAISE EXCEPTION
            'Safety stop: se esperaban eliminar % reportes y se eliminaron %',
            v_reportes_antes, v_reportes_borrados;
    END IF;

    IF EXISTS (
        SELECT 1
        FROM gasto_campana g
        WHERE g.id_campana = v_id_campana
          AND g.reported_at >= TIMESTAMP '2026-12-04 00:00:00'
          AND g.reported_at <  TIMESTAMP '2026-12-05 00:00:00'
    ) THEN
        RAISE EXCEPTION
            'Safety stop: quedaron reportes de gasto de la campaña en la fecha objetivo';
    END IF;

    RAISE NOTICE
        'Correccion aplicada: eliminados % reportes de CLARO 01 L1 del 2026-12-04.',
        v_reportes_borrados;
END $$;

SELECT 'DESPUES' AS momento,
       c.id AS id_campana,
       TRIM(c.nombre) AS campana,
       COUNT(g.id) AS reportes_del_dia,
       COALESCE(SUM(g.costo_total), 0) AS costo_total_del_dia,
       MAX(g.reported_at) AS ultimo_reporte_del_dia
FROM tmp_campana_objetivo t
JOIN campana c ON c.id = t.id_campana
LEFT JOIN gasto_campana g
       ON g.id_campana = c.id
      AND g.reported_at >= TIMESTAMP '2026-12-04 00:00:00'
      AND g.reported_at <  TIMESTAMP '2026-12-05 00:00:00'
GROUP BY c.id, c.nombre;

COMMIT;
