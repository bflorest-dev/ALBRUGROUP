-- Marca DOMINGO como descanso principal en los horarios detectados sin principal.
-- No modifica laborabilidad, horas, almuerzos ni los descansos secundarios.

BEGIN;

CREATE TEMP TABLE tmp_horarios_objetivo (
    id_empleado BIGINT NOT NULL,
    id_horario BIGINT NOT NULL,
    PRIMARY KEY (id_empleado, id_horario)
) ON COMMIT DROP;

INSERT INTO tmp_horarios_objetivo (id_empleado, id_horario)
VALUES
    (15, 953126),
    (17, 953134),
    (26, 953092),
    (900042, 953137),
    (950012, 953121),
    (950027, 953098),
    (950028, 953123),
    (950029, 953135),
    (950030, 953124),
    (950032, 953122),
    (950032, 953130),
    (950033, 953132),
    (950033, 953138),
    (950040, 953139),
    (950042, 953131);

SELECT 'ANTES' AS momento,
       t.id_empleado,
       t.id_horario,
       h.fecha_inicio,
       h.fecha_fin,
       COUNT(hd.id) AS detalles,
       COUNT(*) FILTER (WHERE hd.laborable IS FALSE) AS descansos,
       COUNT(*) FILTER (
           WHERE hd.laborable IS FALSE
             AND hd.descanso_principal IS TRUE
       ) AS principales,
       COUNT(*) FILTER (
           WHERE hd.dia = 'DOMINGO'
             AND hd.laborable IS FALSE
             AND hd.descanso_principal IS TRUE
       ) AS domingo_principal
FROM tmp_horarios_objetivo t
LEFT JOIN horario h
       ON h.id = t.id_horario
      AND h.id_empleado = t.id_empleado
LEFT JOIN horario_detalle hd ON hd.horario_id = h.id
GROUP BY t.id_empleado, t.id_horario, h.fecha_inicio, h.fecha_fin
ORDER BY t.id_empleado, t.id_horario;

DO $$
DECLARE
    v_objetivos INTEGER;
    v_horarios_invalidos INTEGER;
    v_rows INTEGER;
BEGIN
    SELECT COUNT(*) INTO v_objetivos
    FROM tmp_horarios_objetivo;

    IF v_objetivos <> 15 THEN
        RAISE EXCEPTION
            'Safety stop: se esperaban 15 horarios objetivo y se cargaron %',
            v_objetivos;
    END IF;

    SELECT COUNT(*)
    INTO v_horarios_invalidos
    FROM (
        SELECT t.id_empleado,
               t.id_horario,
               COUNT(DISTINCT h.id) AS horarios,
               COUNT(hd.id) AS detalles,
               COUNT(*) FILTER (
                   WHERE hd.dia = 'DOMINGO'
                     AND hd.laborable IS FALSE
               ) AS domingos_descanso,
               COUNT(*) FILTER (
                   WHERE hd.laborable IS FALSE
                     AND hd.descanso_principal IS TRUE
               ) AS principales,
               COUNT(*) FILTER (
                   WHERE hd.laborable IS TRUE
                     AND hd.descanso_principal IS TRUE
               ) AS principales_en_dia_laborable,
               COUNT(*) FILTER (
                   WHERE hd.dia = 'DOMINGO'
                     AND hd.laborable IS FALSE
                     AND hd.descanso_principal IS TRUE
               ) AS domingos_principales
        FROM tmp_horarios_objetivo t
        LEFT JOIN horario h
               ON h.id = t.id_horario
              AND h.id_empleado = t.id_empleado
        LEFT JOIN horario_detalle hd ON hd.horario_id = h.id
        GROUP BY t.id_empleado, t.id_horario
        HAVING COUNT(DISTINCT h.id) <> 1
            OR COUNT(hd.id) <> 7
            OR COUNT(*) FILTER (
                   WHERE hd.dia = 'DOMINGO'
                     AND hd.laborable IS FALSE
               ) <> 1
            OR COUNT(*) FILTER (
                   WHERE hd.laborable IS FALSE
                     AND hd.descanso_principal IS TRUE
               ) > 1
            OR COUNT(*) FILTER (
                   WHERE hd.laborable IS TRUE
                     AND hd.descanso_principal IS TRUE
               ) <> 0
            OR (
                COUNT(*) FILTER (
                    WHERE hd.laborable IS FALSE
                      AND hd.descanso_principal IS TRUE
                ) = 1
                AND COUNT(*) FILTER (
                    WHERE hd.dia = 'DOMINGO'
                      AND hd.laborable IS FALSE
                      AND hd.descanso_principal IS TRUE
                ) <> 1
            )
    ) inconsistencias;

    IF v_horarios_invalidos <> 0 THEN
        RAISE EXCEPTION
            'Safety stop: se detectaron % horarios con cardinalidad o descanso principal inesperado',
            v_horarios_invalidos;
    END IF;

    UPDATE horario_detalle hd
    SET descanso_principal = TRUE
    FROM tmp_horarios_objetivo t
    WHERE hd.horario_id = t.id_horario
      AND hd.dia = 'DOMINGO'
      AND hd.laborable IS FALSE
      AND hd.descanso_principal IS FALSE;

    GET DIAGNOSTICS v_rows = ROW_COUNT;

    IF v_rows < 0 OR v_rows > 15 THEN
        RAISE EXCEPTION
            'Safety stop: se esperaba actualizar entre 0 y 15 domingos y se actualizaron %',
            v_rows;
    END IF;

    IF EXISTS (
        SELECT 1
        FROM (
            SELECT t.id_empleado,
                   t.id_horario,
                   COUNT(*) FILTER (
                       WHERE hd.laborable IS FALSE
                         AND hd.descanso_principal IS TRUE
                   ) AS principales,
                   COUNT(*) FILTER (
                       WHERE hd.dia = 'DOMINGO'
                         AND hd.laborable IS FALSE
                         AND hd.descanso_principal IS TRUE
                   ) AS domingos_principales
            FROM tmp_horarios_objetivo t
            JOIN horario h
              ON h.id = t.id_horario
             AND h.id_empleado = t.id_empleado
            JOIN horario_detalle hd ON hd.horario_id = h.id
            GROUP BY t.id_empleado, t.id_horario
        ) verificacion
        WHERE principales <> 1
           OR domingos_principales <> 1
    ) THEN
        RAISE EXCEPTION
            'Safety stop: no todos los horarios quedaron con exactamente un descanso principal en DOMINGO';
    END IF;

    RAISE NOTICE
        'Correccion aplicada: % domingos quedaron como descanso principal.',
        v_rows;
END $$;

SELECT 'DESPUES' AS momento,
       t.id_empleado,
       t.id_horario,
       COUNT(*) FILTER (
           WHERE hd.laborable IS FALSE
             AND hd.descanso_principal IS TRUE
       ) AS principales,
       COUNT(*) FILTER (
           WHERE hd.dia = 'DOMINGO'
             AND hd.laborable IS FALSE
             AND hd.descanso_principal IS TRUE
       ) AS domingo_principal,
       COUNT(*) FILTER (
           WHERE hd.laborable IS FALSE
             AND hd.dia <> 'DOMINGO'
             AND hd.descanso_principal IS FALSE
       ) AS descansos_secundarios
FROM tmp_horarios_objetivo t
JOIN horario h
  ON h.id = t.id_horario
 AND h.id_empleado = t.id_empleado
JOIN horario_detalle hd ON hd.horario_id = h.id
GROUP BY t.id_empleado, t.id_horario
ORDER BY t.id_empleado, t.id_horario;

COMMIT;
