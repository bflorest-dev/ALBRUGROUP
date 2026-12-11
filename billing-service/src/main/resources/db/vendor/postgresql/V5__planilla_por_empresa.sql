-- ============================================================
-- V5 - Una planilla por empresa contratista (reworks/62.AddPersonaEmpleoMultiempresa.md)
--
-- Antes: una planilla_general por (anio, mes, tipo) con todos los empleados.
-- Ahora: una por (anio, mes, tipo, empresa). Las existentes se PARTEN por empresa:
--   - la fila original se queda con la empresa que tiene mas empleados (empate: menor id de empresa);
--   - por cada otra empresa se crea una planilla_general nueva (copia estado, aprobacion, matriz,
--     version y moneda) y se le mueven sus planilla_empleado (tramos, detalle y bonos cuelgan
--     de planilla_empleado, asi que viajan solos);
--   - los totales se recalculan desde las filas.
-- La empresa se toma de la empresa ACTUAL del empleo en rrhh (no hay otra fuente historica).
--
-- Requiere rrhh-service V10 aplicada. Orden de despliegue: rrhh -> auth -> schedule -> billing.
-- ============================================================

ALTER TABLE planilla_general ADD COLUMN id_empresa_contratista BIGINT;
ALTER TABLE planilla_general ADD COLUMN empresa_contratista VARCHAR(255);
-- El unique viejo (anio, mes, tipo) impide insertar las planillas partidas del mismo periodo.
ALTER TABLE planilla_general DROP CONSTRAINT uk_planilla_general_periodo_tipo;

DO $$
DECLARE
    v_lista  TEXT;
    v_p      RECORD;
    v_e      RECORD;
    v_nueva  BIGINT;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM planilla_general) THEN
        RAISE NOTICE 'V5: sin planillas que partir.';
        RETURN;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'rrhh_db') THEN
        RAISE EXCEPTION 'V5: hay planillas pero no existe rrhh_db en este servidor: no se puede asignar empresa.';
    END IF;

    CREATE EXTENSION IF NOT EXISTS dblink;

    CREATE TEMP TABLE tmp_empresa_empleo ON COMMIT DROP AS
    SELECT *
      FROM dblink('dbname=rrhh_db',
                  'SELECT e.id, e.empresa_contratista_id, ec.nombre
                     FROM empleados e
                     JOIN empresa_contratista ec ON ec.id = e.empresa_contratista_id')
           AS t(id_empleado BIGINT, id_empresa BIGINT, empresa VARCHAR(255));

    IF NOT EXISTS (SELECT 1 FROM tmp_empresa_empleo) THEN
        RAISE EXCEPTION 'V5: rrhh_db no devolvio empleos con empresa. Aplicar primero rrhh-service V10.';
    END IF;

    -- Toda fila de planilla debe tener empresa.
    SELECT string_agg(DISTINCT pe.id_empleado::TEXT, ', ')
      INTO v_lista
      FROM planilla_empleado pe
      LEFT JOIN tmp_empresa_empleo m ON m.id_empleado = pe.id_empleado
     WHERE m.id_empresa IS NULL;
    IF v_lista IS NOT NULL THEN
        RAISE EXCEPTION 'V5: empleados en planilla sin empresa en rrhh_db: %', v_lista;
    END IF;

    -- Planillas vacias: no hay de donde sacar la empresa.
    SELECT string_agg(g.id::TEXT, ', ')
      INTO v_lista
      FROM planilla_general g
     WHERE NOT EXISTS (SELECT 1 FROM planilla_empleado pe WHERE pe.id_planilla_general = g.id);
    IF v_lista IS NOT NULL THEN
        RAISE EXCEPTION 'V5: planillas sin empleados, no se puede asignar empresa: %', v_lista;
    END IF;

    -- Totales originales por periodo, para validar el split.
    CREATE TEMP TABLE tmp_totales_antes ON COMMIT DROP AS
    SELECT anio, mes, tipo_planilla,
           SUM(cantidad_empleados)   AS cantidad,
           SUM(total_gasto_planilla) AS gasto,
           SUM(total_descuentos)     AS descuentos,
           SUM(total_bonificaciones) AS bonificaciones
      FROM planilla_general
     GROUP BY anio, mes, tipo_planilla;

    FOR v_p IN SELECT * FROM planilla_general ORDER BY id LOOP
        -- Empresas de la planilla, la dominante primero.
        FOR v_e IN
            SELECT m.id_empresa, m.empresa, COUNT(*) AS n,
                   ROW_NUMBER() OVER (ORDER BY COUNT(*) DESC, m.id_empresa) AS orden
              FROM planilla_empleado pe
              JOIN tmp_empresa_empleo m ON m.id_empleado = pe.id_empleado
             WHERE pe.id_planilla_general = v_p.id
             GROUP BY m.id_empresa, m.empresa
             ORDER BY orden
        LOOP
            IF v_e.orden = 1 THEN
                UPDATE planilla_general
                   SET id_empresa_contratista = v_e.id_empresa,
                       empresa_contratista    = v_e.empresa
                 WHERE id = v_p.id;
            ELSE
                INSERT INTO planilla_general (
                    anio, mes, tipo_planilla, estado, moneda, version_calculo,
                    approved_at, approved_by,
                    total_gasto_planilla, total_descuentos, total_bonificaciones, cantidad_empleados,
                    id_matriz_calculo, id_empresa_contratista, empresa_contratista,
                    created_at, updated_at)
                VALUES (
                    v_p.anio, v_p.mes, v_p.tipo_planilla, v_p.estado, v_p.moneda, v_p.version_calculo,
                    v_p.approved_at, v_p.approved_by,
                    0, 0, 0, 0,
                    v_p.id_matriz_calculo, v_e.id_empresa, v_e.empresa,
                    v_p.created_at, NOW())
                RETURNING id INTO v_nueva;

                UPDATE planilla_empleado pe
                   SET id_planilla_general = v_nueva
                  FROM tmp_empresa_empleo m
                 WHERE m.id_empleado = pe.id_empleado
                   AND pe.id_planilla_general = v_p.id
                   AND m.id_empresa = v_e.id_empresa;
            END IF;
        END LOOP;
    END LOOP;

    -- Totales recalculados desde las filas.
    UPDATE planilla_general g
       SET cantidad_empleados   = s.cantidad,
           total_gasto_planilla = s.gasto,
           total_descuentos     = s.descuentos,
           total_bonificaciones = s.bonificaciones
      FROM (SELECT id_planilla_general,
                   COUNT(*)                  AS cantidad,
                   SUM(remuneracion_neta)    AS gasto,
                   SUM(total_descuento)      AS descuentos,
                   SUM(total_bonificaciones) AS bonificaciones
              FROM planilla_empleado
             GROUP BY id_planilla_general) s
     WHERE s.id_planilla_general = g.id;

    -- Validacion: por periodo, la suma de las planillas partidas = la planilla original.
    SELECT string_agg(a.anio || '-' || a.mes || ' ' || a.tipo_planilla, ', ')
      INTO v_lista
      FROM tmp_totales_antes a
      JOIN (SELECT anio, mes, tipo_planilla,
                   SUM(cantidad_empleados)   AS cantidad,
                   SUM(total_gasto_planilla) AS gasto,
                   SUM(total_descuentos)     AS descuentos,
                   SUM(total_bonificaciones) AS bonificaciones
              FROM planilla_general
             GROUP BY anio, mes, tipo_planilla) d
        ON d.anio = a.anio AND d.mes = a.mes AND d.tipo_planilla = a.tipo_planilla
     WHERE (a.cantidad, a.gasto, a.descuentos, a.bonificaciones)
           IS DISTINCT FROM (d.cantidad, d.gasto, d.descuentos, d.bonificaciones);
    IF v_lista IS NOT NULL THEN
        RAISE EXCEPTION 'V5: los totales partidos no coinciden con los originales en: %', v_lista;
    END IF;

    -- Validacion: cada fila quedo en la planilla de su empresa.
    IF EXISTS (SELECT 1
                 FROM planilla_empleado pe
                 JOIN planilla_general g ON g.id = pe.id_planilla_general
                 JOIN tmp_empresa_empleo m ON m.id_empleado = pe.id_empleado
                WHERE g.id_empresa_contratista IS DISTINCT FROM m.id_empresa) THEN
        RAISE EXCEPTION 'V5: quedaron filas de planilla en una planilla de otra empresa.';
    END IF;

    IF EXISTS (SELECT 1 FROM planilla_general WHERE id_empresa_contratista IS NULL) THEN
        RAISE EXCEPTION 'V5: quedaron planillas sin empresa.';
    END IF;
END $$;

ALTER TABLE planilla_general ALTER COLUMN id_empresa_contratista SET NOT NULL;
ALTER TABLE planilla_general ADD CONSTRAINT uk_planilla_general_periodo_tipo_empresa
    UNIQUE (anio, mes, tipo_planilla, id_empresa_contratista);
CREATE INDEX idx_planilla_general_periodo ON planilla_general (anio, mes, tipo_planilla);
