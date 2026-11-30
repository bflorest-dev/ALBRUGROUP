-- Elimina unicamente el contrato no vigente de Yadira Esthefany Chafloque Rodriguez.
-- Conserva el contrato vigente y no modifica horarios, asistencias ni el empleado.

BEGIN;

SELECT 'ANTES' AS momento,
       e.id AS id_empleado,
       e.nombres,
       e.apellidos,
       e.estado_operativo,
       c.id AS id_contrato,
       c.fecha_contratacion,
       c.fecha_fin_contrato,
       c.modalidad,
       c.categoria_personal,
       (SELECT COUNT(*) FROM pago p WHERE p.contrato_id = c.id) AS pagos_relacionados
FROM empleados e
JOIN contrato c ON c.empleado_id = e.id
WHERE e.id = 950026
ORDER BY c.id;

DO $$
DECLARE
    v_empleado_id CONSTANT BIGINT := 950026;
    v_contrato_inicial CONSTANT DATE := DATE '2026-11-02';
    v_contrato_id BIGINT;
    v_empleado_count INTEGER;
    v_contrato_count INTEGER;
    v_vigente_count INTEGER;
    v_objetivo_count INTEGER;
    v_pagos_count INTEGER;
    v_rows INTEGER;
BEGIN
    PERFORM pg_advisory_xact_lock(hashtext('eliminar-contrato-empleado-' || v_empleado_id));

    SELECT COUNT(*)
    INTO v_empleado_count
    FROM empleados
    WHERE id = v_empleado_id
      AND nombres = 'Yadira Esthefany'
      AND apellidos = 'Chafloque Rodríguez'
      AND numero_documento = '75456178';

    IF v_empleado_count <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: el empleado % no coincide exactamente con Yadira Chafloque (% filas)',
            v_empleado_id, v_empleado_count;
    END IF;

    SELECT COUNT(*)
    INTO v_contrato_count
    FROM contrato
    WHERE empleado_id = v_empleado_id;

    SELECT COUNT(*)
    INTO v_vigente_count
    FROM contrato
    WHERE empleado_id = v_empleado_id
      AND fecha_fin_contrato IS NULL;

    SELECT COUNT(*)
    INTO v_objetivo_count
    FROM contrato
    WHERE empleado_id = v_empleado_id
      AND fecha_contratacion = v_contrato_inicial
      AND fecha_fin_contrato IS NOT NULL;

    -- Idempotencia: si ya queda solamente el contrato vigente, no vuelve a modificar.
    IF v_contrato_count = 1
       AND v_vigente_count = 1
       AND v_objetivo_count = 0 THEN
        RAISE NOTICE
            'El contrato no vigente de Yadira ya fue eliminado; no se modifica ninguna fila.';
        RETURN;
    END IF;

    IF v_contrato_count <> 2
       OR v_vigente_count <> 1
       OR v_objetivo_count <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: se esperaban 2 contratos, 1 vigente y 1 objetivo iniciado el 02; se obtuvo contratos=%, vigentes=%, objetivo=%',
            v_contrato_count, v_vigente_count, v_objetivo_count;
    END IF;

    SELECT c.id
    INTO v_contrato_id
    FROM contrato c
    WHERE c.empleado_id = v_empleado_id
      AND c.fecha_contratacion = v_contrato_inicial
      AND c.fecha_fin_contrato IS NOT NULL
    FOR UPDATE;

    SELECT COUNT(*)
    INTO v_pagos_count
    FROM pago
    WHERE contrato_id = v_contrato_id;

    IF v_pagos_count <> 0 THEN
        RAISE EXCEPTION
            'Safety stop: el contrato % tiene % pagos asociados; no se elimina',
            v_contrato_id, v_pagos_count;
    END IF;

    DELETE FROM contrato
    WHERE id = v_contrato_id
      AND empleado_id = v_empleado_id
      AND fecha_contratacion = v_contrato_inicial
      AND fecha_fin_contrato IS NOT NULL;

    GET DIAGNOSTICS v_rows = ROW_COUNT;

    IF v_rows <> 1 THEN
        RAISE EXCEPTION
            'Safety stop: se esperaba eliminar 1 contrato y se eliminaron %',
            v_rows;
    END IF;

    RAISE NOTICE
        'Contrato no vigente eliminado: empleado %, contrato %.',
        v_empleado_id, v_contrato_id;
END $$;

SELECT 'DESPUES' AS momento,
       e.id AS id_empleado,
       e.nombres,
       e.apellidos,
       e.estado_operativo,
       c.id AS id_contrato,
       c.fecha_contratacion,
       c.fecha_fin_contrato,
       c.modalidad,
       c.categoria_personal
FROM empleados e
JOIN contrato c ON c.empleado_id = e.id
WHERE e.id = 950026
ORDER BY c.id;

COMMIT;
