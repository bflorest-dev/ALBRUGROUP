-- ============================================================
-- V106 - Merito CLARO de Fabrizzio a su empleo LYBTEL (reworks/68.UpdateMeritoClaroFabrizzioLybtel.md)
--
-- Fabrizzio Veliz (persona 2) tiene dos empleos desde 2026-12-11:
--   empleo 2      = RUNA   (vende WIN)
--   empleo 950047 = LYBTEL (vende CLARO)
-- Antes del corte vendio CLARO con su unico usuario (empleo 2). Decision del usuario: todo el merito
-- CLARO pasa al empleo LYBTEL. Octubre/noviembre se liquidaron a mano; solo debe cuadrar desde diciembre.
--
-- Mueve solo la atribucion vigente:
--   - lead_etapa_resumen.id_asesor_merito  (dashboard, ranking, comisiones, ventas validas de planilla)
--   - lead.id_asesor_asignado               (leads CLARO aun asignados: los sigue trabajando con LYBTEL)
-- No toca historial (evento, id_asesor_ultima_gestion, lead_merito_correccion). El nombre snapshot es
-- el mismo en ambos empleos (misma persona), asi que no se reescribe.
--
-- No escribe en lead_merito_correccion: la app permite una sola correccion por lead/etapa y bloquearia
-- correcciones futuras de supervisores. La traza va a lead_merito_backfill_multiempresa.
-- ============================================================

CREATE TABLE lead_merito_backfill_multiempresa (
    id_lead            BIGINT       NOT NULL,
    etapa              VARCHAR(32)  NOT NULL,
    columna            VARCHAR(40)  NOT NULL,
    id_asesor_anterior BIGINT       NOT NULL,
    id_asesor_nuevo    BIGINT       NOT NULL,
    migracion          VARCHAR(20)  NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_lead_merito_backfill_multiempresa PRIMARY KEY (id_lead, etapa, columna)
);

DO $$
DECLARE
    c_empleo_runa    CONSTANT BIGINT := 2;
    c_empleo_lybtel  CONSTANT BIGINT := 950047;
    c_proveedor      CONSTANT BIGINT := 2;      -- CLARO
    v_id_claro       BIGINT;
    v_nombre_runa    TEXT;
    v_misma_persona  BOOLEAN;
    v_merito         INTEGER;
    v_asignado       INTEGER;
    v_restantes      INTEGER;
BEGIN
    -- 1. El proveedor 2 debe ser CLARO (los ids de catalogo son los mismos en local y prod).
    SELECT id INTO v_id_claro FROM proveedor WHERE id = c_proveedor AND UPPER(TRIM(nombre)) = 'CLARO';
    IF v_id_claro IS NULL THEN
        RAISE EXCEPTION 'V106: el proveedor % no es CLARO en esta base.', c_proveedor;
    END IF;

    -- 2. El empleo 950047 debe ser la misma persona que el empleo 2 (mismo nombre snapshot).
    --    lead_db no tiene tabla de empleados: la identidad se comprueba con los snapshots de nombre.
    SELECT nombre INTO v_nombre_runa FROM (
        SELECT nombre_asesor_merito AS nombre FROM lead_etapa_resumen
         WHERE id_asesor_merito = c_empleo_runa AND nombre_asesor_merito IS NOT NULL
        UNION ALL
        SELECT nombre_asesor_asignado FROM lead
         WHERE id_asesor_asignado = c_empleo_runa AND nombre_asesor_asignado IS NOT NULL
    ) n LIMIT 1;

    SELECT EXISTS (
        SELECT 1 FROM lead_etapa_resumen
         WHERE id_asesor_merito = c_empleo_lybtel AND nombre_asesor_merito = v_nombre_runa
        UNION ALL
        SELECT 1 FROM lead
         WHERE id_asesor_asignado = c_empleo_lybtel AND nombre_asesor_asignado = v_nombre_runa
    ) INTO v_misma_persona;

    IF v_nombre_runa IS NULL OR NOT v_misma_persona THEN
        RAISE EXCEPTION 'V106: no se pudo confirmar que el empleo % sea la misma persona que el empleo % (nombre=%). No se migra.',
            c_empleo_lybtel, c_empleo_runa, COALESCE(v_nombre_runa, '<sin datos>');
    END IF;

    -- 3. Traza y movimiento del merito (todas las etapas).
    INSERT INTO lead_merito_backfill_multiempresa (id_lead, etapa, columna, id_asesor_anterior, id_asesor_nuevo, migracion)
    SELECT r.id_lead, r.etapa, 'id_asesor_merito', c_empleo_runa, c_empleo_lybtel, 'V106'
      FROM lead_etapa_resumen r
      JOIN lead l ON l.id = r.id_lead
     WHERE l.id_proveedor = c_proveedor
       AND r.id_asesor_merito = c_empleo_runa;

    UPDATE lead_etapa_resumen r
       SET id_asesor_merito = c_empleo_lybtel,
           updated_at       = NOW()
      FROM lead l
     WHERE l.id = r.id_lead
       AND l.id_proveedor = c_proveedor
       AND r.id_asesor_merito = c_empleo_runa;
    GET DIAGNOSTICS v_merito = ROW_COUNT;

    -- 4. Traza y movimiento de la asignacion actual.
    INSERT INTO lead_merito_backfill_multiempresa (id_lead, etapa, columna, id_asesor_anterior, id_asesor_nuevo, migracion)
    SELECT l.id, COALESCE(l.etapa, 'SIN_ETAPA'), 'id_asesor_asignado', c_empleo_runa, c_empleo_lybtel, 'V106'
      FROM lead l
     WHERE l.id_proveedor = c_proveedor
       AND l.id_asesor_asignado = c_empleo_runa;

    UPDATE lead
       SET id_asesor_asignado = c_empleo_lybtel
     WHERE id_proveedor = c_proveedor
       AND id_asesor_asignado = c_empleo_runa;
    GET DIAGNOSTICS v_asignado = ROW_COUNT;

    -- 5. Validacion: no debe quedar nada CLARO apuntando al empleo RUNA.
    SELECT (SELECT COUNT(*) FROM lead_etapa_resumen r JOIN lead l ON l.id = r.id_lead
             WHERE l.id_proveedor = c_proveedor AND r.id_asesor_merito = c_empleo_runa)
         + (SELECT COUNT(*) FROM lead
             WHERE id_proveedor = c_proveedor AND id_asesor_asignado = c_empleo_runa)
      INTO v_restantes;
    IF v_restantes > 0 THEN
        RAISE EXCEPTION 'V106: quedaron % referencias CLARO al empleo %.', v_restantes, c_empleo_runa;
    END IF;

    RAISE NOTICE 'V106: merito CLARO movido % -> %: % filas de lead_etapa_resumen, % leads asignados.',
        c_empleo_runa, c_empleo_lybtel, v_merito, v_asignado;
END $$;
