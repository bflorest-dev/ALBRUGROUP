-- Plan 71: normalización única CLARO. Emisiones y vencimientos confirmados NO NULL
-- también se normalizan por autorización expresa. Las ediciones manuales futuras
-- siguen siendo prioritarias y no se recalculan al reiniciar o consultar.
SET LOCAL lock_timeout = '30s';
LOCK TABLE lead, proveedor, evento, calendario_facturacion_postventa,
    periodo_facturacion_postventa, pago_postventa IN SHARE ROW EXCLUSIVE MODE;

CREATE TEMP TABLE p71_matriz (
    desde integer, hasta integer, ciclo integer PRIMARY KEY,
    dia_pago integer, desfase integer
) ON COMMIT DROP;
INSERT INTO p71_matriz VALUES
    (28,31,1,19,0),(1,2,3,21,0),(3,3,4,22,0),(4,4,5,23,0),
    (5,5,6,24,0),(6,7,8,26,0),(8,8,9,28,0),(9,10,11,29,0),
    (11,11,12,30,0),(12,13,14,1,1),(14,15,16,3,1),(16,17,18,5,1),
    (18,18,19,6,1),(19,19,20,8,1),(20,21,22,10,1),(22,23,24,12,1),
    (24,24,25,14,1),(25,25,26,15,1),(26,27,28,17,1);

CREATE TEMP TABLE p71_objetivo ON COMMIT DROP AS
SELECT l.id AS id_lead, c.id AS id_calendario, c.tipo_regla_proveedor,
       pr.tipo_regla_facturacion AS tipo_canonico,
       c.fecha_instalacion AS fecha_calendario,
       ev.fecha_instalacion AS fecha_evento,
       COALESCE(c.fecha_instalacion, ev.fecha_instalacion) AS instalacion,
       c.corte_corregido, c.fecha_correccion_corte
FROM lead l
LEFT JOIN proveedor pr ON pr.id = COALESCE(l.id_proveedor, l.id_proveedor_origen)
LEFT JOIN calendario_facturacion_postventa c ON c.id_lead = l.id
LEFT JOIN LATERAL (
    SELECT e.fecha_instalacion
    FROM evento e
    WHERE e.id_lead = l.id AND e.accion = 'TIPIFICACION'
      AND e.etapa = 'VENTA' AND e.tipificacion = 'INSTALADO'
      AND e.fecha_instalacion IS NOT NULL
    ORDER BY e.created_at DESC NULLS LAST, e.id DESC LIMIT 1
) ev ON TRUE
WHERE l.etapa IN ('POSTVENTA','COBRANZA')
  AND (pr.tipo_regla_facturacion = 'CLARO' OR c.tipo_regla_proveedor = 'CLARO'
       OR UPPER(TRIM(l.nombre_proveedor_snapshot)) = 'CLARO'
       OR UPPER(TRIM(c.proveedor_snapshot)) = 'CLARO');

DO $$
DECLARE ids text;
BEGIN
    IF EXISTS (
        SELECT d FROM generate_series(1,31) d
        LEFT JOIN p71_matriz m ON d BETWEEN m.desde AND m.hasta
        GROUP BY d HAVING COUNT(m.ciclo) <> 1
    ) OR (SELECT COUNT(*) FROM p71_matriz) <> 19 THEN
        RAISE EXCEPTION 'P71: matriz CLARO incompleta o superpuesta';
    END IF;
    SELECT string_agg(id_lead::text, ', ' ORDER BY id_lead) INTO ids
    FROM p71_objetivo
    WHERE tipo_canonico IS DISTINCT FROM 'CLARO'
       OR tipo_regla_proveedor IS DISTINCT FROM 'CLARO' OR id_calendario IS NULL;
    IF ids IS NOT NULL THEN
        RAISE EXCEPTION 'P71: proveedor ambiguo o calendario ausente. Leads: %', ids;
    END IF;
    SELECT string_agg(id_lead::text, ', ' ORDER BY id_lead) INTO ids
    FROM p71_objetivo WHERE instalacion IS NULL
       OR (fecha_calendario IS NOT NULL AND fecha_evento IS NOT NULL AND fecha_calendario <> fecha_evento
           AND (id_lead, fecha_calendario, fecha_evento) NOT IN (
               -- Excepciones exactas autorizadas por el usuario: conservar calendario.
               (30025, DATE '2026-08-01', DATE '2026-08-29'),
               (28349, DATE '2026-07-10', DATE '2026-07-13'),
               (31523, DATE '2026-08-18', DATE '2026-08-19'),
               (30956, DATE '2026-08-12', DATE '2026-08-08'),
               (29784, DATE '2026-07-31', DATE '2026-08-01')))
       OR corte_corregido IS TRUE OR fecha_correccion_corte IS NOT NULL;
    IF ids IS NOT NULL THEN
        RAISE EXCEPTION 'P71: instalacion ausente/discrepante o correccion manual pendiente. Leads: %', ids;
    END IF;
    IF EXISTS (SELECT id_lead FROM p71_objetivo GROUP BY id_lead HAVING COUNT(*) <> 1)
       OR EXISTS (
         SELECT 1 FROM p71_objetivo o WHERE NOT EXISTS (
           SELECT 1 FROM periodo_facturacion_postventa p
           WHERE p.id_calendario_facturacion = o.id_calendario AND p.id_lead = o.id_lead AND p.numero_periodo = 1
         )
       ) OR EXISTS (
         SELECT 1 FROM periodo_facturacion_postventa p
         JOIN p71_objetivo o ON p.id_calendario_facturacion = o.id_calendario OR p.id_lead = o.id_lead
         WHERE p.id_calendario_facturacion <> o.id_calendario OR p.id_lead <> o.id_lead
            OR p.numero_periodo IS NULL OR p.numero_periodo < 1
       ) OR EXISTS (
         SELECT p.id_lead, p.numero_periodo FROM periodo_facturacion_postventa p
         JOIN p71_objetivo o ON p.id_lead = o.id_lead
         GROUP BY p.id_lead, p.numero_periodo HAVING COUNT(*) <> 1
       ) THEN
        RAISE EXCEPTION 'P71: calendario duplicado, P1 ausente, periodo invalido o relacion huerfana';
    END IF;
END $$;

CREATE TEMP TABLE p71_calculado ON COMMIT DROP AS
SELECT o.*, m.ciclo, m.dia_pago, m.desfase,
       (date_trunc('month', o.instalacion) +
        CASE WHEN EXTRACT(DAY FROM o.instalacion) >= 28 THEN INTERVAL '1 month' ELSE INTERVAL '0 month' END)::date
        AS primera_emision
FROM p71_objetivo o JOIN p71_matriz m ON EXTRACT(DAY FROM o.instalacion) BETWEEN m.desde AND m.hasta;

CREATE TEMP TABLE p71_periodos ON COMMIT DROP AS
WITH meses AS (
    SELECT p.id, c.instalacion, p.numero_periodo, c.ciclo,
           (c.primera_emision + make_interval(months => p.numero_periodo - 1))::date AS mes_emision,
           (c.primera_emision + make_interval(months => p.numero_periodo - 1 + c.desfase))::date AS mes_pago,
           c.dia_pago
    FROM periodo_facturacion_postventa p
    JOIN p71_calculado c ON c.id_calendario = p.id_calendario_facturacion
), nominal AS (
    SELECT *, (mes_pago + (LEAST(dia_pago,
        EXTRACT(DAY FROM mes_pago + INTERVAL '1 month - 1 day')::integer) - 1))::date AS pago_nominal
    FROM meses
)
SELECT id,
       (instalacion + make_interval(months => numero_periodo - 1))::date AS inicio,
       (mes_emision + (ciclo - 1))::date AS emision,
       (pago_nominal + CASE WHEN EXTRACT(ISODOW FROM pago_nominal) = 7 THEN 1 ELSE 0 END)::date AS vencimiento
FROM nominal;

DO $$
DECLARE ids text;
BEGIN
    SELECT string_agg(p.id::text, ', ' ORDER BY p.id) INTO ids
    FROM periodo_facturacion_postventa p JOIN p71_periodos n ON n.id = p.id
    WHERE n.vencimiento < n.emision;
    IF ids IS NOT NULL THEN
        RAISE EXCEPTION 'P71: vencimiento calculado anterior a emision calculada. Periodos: %', ids;
    END IF;
END $$;

-- Snapshot transaccional: comprobar columnas protegidas y filas fuera del alcance.
CREATE TEMP TABLE p71_antes_calendario ON COMMIT DROP AS
SELECT c.id, to_jsonb(c) AS datos FROM calendario_facturacion_postventa c;
CREATE TEMP TABLE p71_antes_periodo ON COMMIT DROP AS
SELECT p.id, to_jsonb(p) AS datos FROM periodo_facturacion_postventa p;
CREATE TEMP TABLE p71_antes_lead ON COMMIT DROP AS
SELECT l.id, to_jsonb(l) AS datos FROM lead l JOIN p71_objetivo o ON o.id_lead = l.id;
CREATE TEMP TABLE p71_antes_pago ON COMMIT DROP AS
SELECT p.id, to_jsonb(p) AS datos FROM pago_postventa p;

UPDATE calendario_facturacion_postventa c
SET fecha_instalacion = n.instalacion, dia_corte = n.ciclo,
    dia_emision_estimado = n.ciclo, dia_vencimiento = n.dia_pago,
    mes_corte_base = COALESCE(c.mes_corte_base, date_trunc('month', n.instalacion)::date),
    numero_corte_base = COALESCE(c.numero_corte_base, CASE WHEN EXTRACT(DAY FROM n.instalacion) >= 12 THEN 2 ELSE 1 END),
    bloque_facturacion = CASE WHEN EXTRACT(DAY FROM n.instalacion) >= 12 THEN 'MES_SIGUIENTE' ELSE 'MISMO_MES' END,
    updated_at = CURRENT_TIMESTAMP
FROM p71_calculado n WHERE c.id = n.id_calendario
  AND (c.fecha_instalacion, c.dia_corte, c.dia_emision_estimado, c.dia_vencimiento, c.mes_corte_base, c.numero_corte_base, c.bloque_facturacion)
      IS DISTINCT FROM
      (n.instalacion, n.ciclo, n.ciclo, n.dia_pago,
       COALESCE(c.mes_corte_base, date_trunc('month', n.instalacion)::date),
       COALESCE(c.numero_corte_base, CASE WHEN EXTRACT(DAY FROM n.instalacion) >= 12 THEN 2 ELSE 1 END),
       CASE WHEN EXTRACT(DAY FROM n.instalacion) >= 12 THEN 'MES_SIGUIENTE' ELSE 'MISMO_MES' END);

UPDATE lead l SET dia_corte_facturacion = n.ciclo, updated_at = CURRENT_TIMESTAMP
FROM p71_calculado n WHERE l.id = n.id_lead AND l.dia_corte_facturacion IS DISTINCT FROM n.ciclo;

UPDATE periodo_facturacion_postventa p
SET fecha_inicio_periodo = n.inicio, fecha_fin_periodo = n.vencimiento,
    fecha_corte_estimada = n.emision, fecha_emision_estimada = n.emision,
    fecha_emision_confirmada = CASE WHEN p.fecha_emision_confirmada IS NOT NULL THEN n.emision END,
    fecha_vencimiento_estimado = n.vencimiento,
    fecha_vencimiento_confirmado = CASE WHEN p.fecha_vencimiento_confirmado IS NOT NULL THEN n.vencimiento END,
    updated_at = CURRENT_TIMESTAMP
FROM p71_periodos n WHERE p.id = n.id
  AND (p.fecha_inicio_periodo, p.fecha_fin_periodo, p.fecha_corte_estimada, p.fecha_emision_estimada,p.fecha_emision_confirmada,
       p.fecha_vencimiento_estimado, p.fecha_vencimiento_confirmado) IS DISTINCT FROM
      (n.inicio, n.vencimiento, n.emision, n.emision,
       CASE WHEN p.fecha_emision_confirmada IS NOT NULL THEN n.emision END, n.vencimiento,
       CASE WHEN p.fecha_vencimiento_confirmado IS NOT NULL THEN n.vencimiento END);

DO $$
DECLARE calendarios integer; periodos integer; confirmados integer;
BEGIN
    IF EXISTS (
        SELECT 1 FROM p71_calculado n JOIN calendario_facturacion_postventa c ON c.id = n.id_calendario
        JOIN lead l ON l.id = n.id_lead
        WHERE c.fecha_instalacion IS DISTINCT FROM n.instalacion OR c.dia_corte IS DISTINCT FROM n.ciclo
           OR c.dia_emision_estimado IS DISTINCT FROM n.ciclo OR c.dia_vencimiento IS DISTINCT FROM n.dia_pago
           OR c.mes_corte_base IS NULL OR c.numero_corte_base IS NULL OR l.dia_corte_facturacion IS DISTINCT FROM n.ciclo
    ) OR EXISTS (
        SELECT 1 FROM p71_periodos n JOIN periodo_facturacion_postventa p ON p.id = n.id
        JOIN p71_antes_periodo a ON a.id = p.id
        WHERE (p.fecha_inicio_periodo, p.fecha_fin_periodo, p.fecha_corte_estimada, p.fecha_emision_estimada,p.fecha_emision_confirmada,
               p.fecha_vencimiento_estimado, p.fecha_vencimiento_confirmado) IS DISTINCT FROM
              (n.inicio, n.vencimiento, n.emision, n.emision,
               CASE WHEN a.datos->>'fecha_emision_confirmada' IS NOT NULL THEN n.emision END, n.vencimiento,
               CASE WHEN a.datos->>'fecha_vencimiento_confirmado' IS NOT NULL THEN n.vencimiento END)
           OR EXTRACT(ISODOW FROM n.vencimiento) = 7
    ) THEN
        RAISE EXCEPTION 'P71: ciclos o fechas no coinciden con la matriz';
    END IF;

    IF EXISTS (
        SELECT 1 FROM p71_antes_calendario a FULL JOIN calendario_facturacion_postventa c USING (id)
        LEFT JOIN p71_objetivo o ON o.id_calendario = a.id
        WHERE a.id IS NULL OR c.id IS NULL OR
          CASE WHEN o.id_calendario IS NULL THEN a.datos IS DISTINCT FROM to_jsonb(c)
          ELSE (a.datos - ARRAY['fecha_instalacion','dia_corte','dia_emision_estimado','dia_vencimiento',
                               'mes_corte_base','numero_corte_base','bloque_facturacion','updated_at'])
               IS DISTINCT FROM (to_jsonb(c) - ARRAY['fecha_instalacion','dia_corte','dia_emision_estimado','dia_vencimiento',
                               'mes_corte_base','numero_corte_base','bloque_facturacion','updated_at']) END
    ) OR EXISTS (
        SELECT 1 FROM p71_antes_periodo a FULL JOIN periodo_facturacion_postventa p USING (id)
        LEFT JOIN p71_periodos n ON n.id = a.id
        WHERE a.id IS NULL OR p.id IS NULL OR
          CASE WHEN n.id IS NULL THEN a.datos IS DISTINCT FROM to_jsonb(p)
          ELSE (a.datos - ARRAY['fecha_inicio_periodo','fecha_fin_periodo','fecha_corte_estimada','fecha_emision_estimada','fecha_emision_confirmada',
                               'fecha_vencimiento_estimado','fecha_vencimiento_confirmado','updated_at'])
               IS DISTINCT FROM (to_jsonb(p) - ARRAY['fecha_inicio_periodo','fecha_fin_periodo','fecha_corte_estimada','fecha_emision_estimada','fecha_emision_confirmada',
                               'fecha_vencimiento_estimado','fecha_vencimiento_confirmado','updated_at']) END
    ) OR EXISTS (
        SELECT 1 FROM p71_antes_lead a JOIN lead l USING (id)
        WHERE (a.datos - ARRAY['dia_corte_facturacion','updated_at'])
              IS DISTINCT FROM (to_jsonb(l) - ARRAY['dia_corte_facturacion','updated_at'])
    ) OR EXISTS (
        SELECT 1 FROM p71_antes_pago a FULL JOIN pago_postventa p USING (id)
        WHERE a.datos IS DISTINCT FROM to_jsonb(p)
    ) THEN
        RAISE EXCEPTION 'P71: se alteraron datos protegidos, pagos o filas ajenas al backfill';
    END IF;
    SELECT COUNT(*) INTO calendarios FROM p71_calculado;
    SELECT COUNT(*), COUNT(*) FILTER (WHERE p.fecha_vencimiento_confirmado IS NOT NULL)
      INTO periodos, confirmados
    FROM p71_periodos n JOIN periodo_facturacion_postventa p ON p.id = n.id;
    RAISE NOTICE 'P71: % calendarios, % periodos, % vencimientos confirmados normalizados', calendarios, periodos, confirmados;
END $$;
