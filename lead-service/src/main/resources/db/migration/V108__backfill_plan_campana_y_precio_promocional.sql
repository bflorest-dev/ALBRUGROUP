-- Rework 69, Fase 2: backfill de campañas de plan y precios promocionales desde los datos actuales.
-- Todo se calcula en tiempo de migración, así cubre planes/leads creados en prod después de la copia local.
-- Cualquier inconsistencia aborta la migración (RAISE EXCEPTION) en vez de dejar datos a medias.

DO $$
DECLARE
    v_sin_proveedor   INTEGER;
    v_promo_incompleta INTEGER;
    v_planes_promo    INTEGER;
    v_opciones        INTEGER;
    v_leads_esperados INTEGER;
    v_leads_backfill  INTEGER;
    v_sin_mapear      INTEGER;
BEGIN
    SELECT count(*) INTO v_sin_proveedor FROM plan WHERE id_proveedor IS NULL;
    IF v_sin_proveedor > 0 THEN
        RAISE EXCEPTION 'V108: % planes sin id_proveedor; no se puede asignar campaña por proveedor', v_sin_proveedor;
    END IF;

    SELECT count(*) INTO v_promo_incompleta
    FROM plan WHERE (precio_promocional IS NULL) <> (meses_promocion_precio IS NULL);
    IF v_promo_incompleta > 0 THEN
        RAISE EXCEPTION 'V108: % planes con precio_promocional sin meses (o viceversa)', v_promo_incompleta;
    END IF;

    -- Respaldo del nombre original antes de reescribirlo (se elimina en la Fase 5 del rework).
    CREATE TABLE plan_nombre_legacy (
        id_plan BIGINT PRIMARY KEY REFERENCES plan(id),
        nombre  VARCHAR(255)
    );
    INSERT INTO plan_nombre_legacy (id_plan, nombre) SELECT id, nombre FROM plan;

    -- 2.1 Campaña derivada del nombre normalizado.
    CREATE TEMP TABLE tmp_plan_campana ON COMMIT DROP AS
    WITH n AS (
        SELECT id, id_proveedor,
               upper(regexp_replace(btrim(coalesce(nombre, '')), '\s+', ' ', 'g')) AS nom
        FROM plan
    )
    SELECT id, id_proveedor,
           CASE
               WHEN nom = '' THEN NULL
               WHEN nom ~ '^[123] PLAY$' THEN NULL
               WHEN nom ~ ' - CAMPAÑA ' THEN
                   NULLIF(NULLIF(btrim(substring(nom FROM ' - CAMPAÑA (.*)$')), ''), 'REGULAR')
               WHEN nom ~ '^[123] PLAY ' THEN NULL
               ELSE nom
           END AS campana
    FROM n;

    INSERT INTO plan_campana (id_proveedor, nombre)
    SELECT DISTINCT id_proveedor, campana FROM tmp_plan_campana WHERE campana IS NOT NULL
    ON CONFLICT DO NOTHING;

    UPDATE plan p
    SET id_plan_campana = c.id
    FROM tmp_plan_campana t
    JOIN plan_campana c ON c.id_proveedor = t.id_proveedor AND upper(c.nombre) = t.campana
    WHERE p.id = t.id AND t.campana IS NOT NULL;

    SELECT count(*) INTO v_sin_mapear
    FROM tmp_plan_campana t JOIN plan p ON p.id = t.id
    WHERE t.campana IS NOT NULL AND p.id_plan_campana IS NULL;
    IF v_sin_mapear > 0 THEN
        RAISE EXCEPTION 'V108: % planes con campaña calculada quedaron sin id_plan_campana', v_sin_mapear;
    END IF;

    -- 2.2 Opción de precio promocional única de cada plan.
    INSERT INTO plan_precio_promocional (id_plan, precio, meses, orden, activo)
    SELECT id, precio_promocional, meses_promocion_precio, 0, TRUE
    FROM plan WHERE precio_promocional IS NOT NULL;

    SELECT count(*) INTO v_planes_promo FROM plan WHERE precio_promocional IS NOT NULL;
    SELECT count(*) INTO v_opciones FROM plan_precio_promocional;
    IF v_planes_promo <> v_opciones THEN
        RAISE EXCEPTION 'V108: planes con promo (%) <> opciones creadas (%)', v_planes_promo, v_opciones;
    END IF;

    -- 2.3 Leads: el precio promocional que hoy se asume implícito queda explícito y congelado.
    SELECT count(*) INTO v_leads_esperados
    FROM lead l JOIN plan p ON p.id = l.id_plan
    WHERE p.precio_promocional IS NOT NULL;

    UPDATE lead l
    SET id_plan_precio_promocional      = o.id,
        precio_promocional_snapshot     = o.precio,
        meses_promocion_precio_snapshot = o.meses
    FROM plan_precio_promocional o
    WHERE o.id_plan = l.id_plan;
    GET DIAGNOSTICS v_leads_backfill = ROW_COUNT;

    IF v_leads_backfill <> v_leads_esperados THEN
        RAISE EXCEPTION 'V108: leads esperados (%) <> leads actualizados (%)', v_leads_esperados, v_leads_backfill;
    END IF;

    -- 2.4 plan.nombre pasa a ser la etiqueta calculada: "<CAMPAÑA> · <N> PLAY" o "<N> PLAY" si es Regular.
    -- lead.nombre_plan_snapshot NO se toca: es la historia de lo vendido.
    UPDATE plan p
    SET nombre = concat_ws(' · ',
                     (SELECT c.nombre FROM plan_campana c WHERE c.id = p.id_plan_campana),
                     CASE
                         WHEN (p.id_internet IS NOT NULL)::int + (p.id_television IS NOT NULL)::int
                              + (p.id_telefono IS NOT NULL)::int > 0
                         THEN ((p.id_internet IS NOT NULL)::int + (p.id_television IS NOT NULL)::int
                              + (p.id_telefono IS NOT NULL)::int) || ' PLAY'
                     END);

    RAISE NOTICE 'V108: campañas=%, opciones=%, leads=%',
        (SELECT count(*) FROM plan_campana), v_opciones, v_leads_backfill;
END $$;
