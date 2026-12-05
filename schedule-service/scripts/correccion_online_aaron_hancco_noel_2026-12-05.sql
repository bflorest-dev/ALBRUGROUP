/*
  Correccion puntual local/prod: Aaron Jafet Hancco Noel
  Empleado: 36 | Fecha solicitada: 2026-12-05 | Asistencia esperada: 4666

  Objetivo:
    - quitar la salida accidental de la asistencia;
    - dejar la asistencia ONLINE;
    - reabrir el tramo de presencia que termino en ese OFFLINE.

  El bloque falla si encuentra duplicados, una salida distinta, una presencia
  ambigua, tramos archivados o sesiones relacionadas. No borra registros y es
  idempotente: si ya quedo abierta y ONLINE, no vuelve a modificarla.
*/

BEGIN;

SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '30s';

DO $correccion$
DECLARE
    v_id_empleado       BIGINT := 36;
    v_fecha             DATE := DATE '2026-12-05';
    v_asistencia_id     BIGINT;
    v_estado            TEXT;
    v_ingreso           TIMESTAMP;
    v_salida            TIMESTAMP;
    v_salida_forzada    BOOLEAN;
    v_objetivo          INTEGER;
    v_jornadas          INTEGER;
    v_presencias_abiertas INTEGER;
    v_presencias_candidatas INTEGER;
    v_presencia_id      BIGINT;
    v_tramos            INTEGER;
    v_sesiones          INTEGER;
    v_afectadas         INTEGER;
BEGIN
    SELECT COUNT(*)
      INTO v_jornadas
      FROM public.asistencia
     WHERE id_empleado = v_id_empleado
       AND fecha = v_fecha;

    IF v_jornadas <> 1 THEN
        RAISE EXCEPTION
            'Se esperaba exactamente 1 asistencia para empleado % en %, se encontraron %',
            v_id_empleado, v_fecha, v_jornadas;
    END IF;

    SELECT id, estado_actual, fecha_hora_ingreso, fecha_hora_salida,
           salida_forzada, minutos_objetivo_dia
      INTO v_asistencia_id, v_estado, v_ingreso, v_salida,
           v_salida_forzada, v_objetivo
      FROM public.asistencia
     WHERE id_empleado = v_id_empleado
       AND fecha = v_fecha
     FOR UPDATE;

    IF v_estado = 'ONLINE' AND v_salida IS NULL THEN
        SELECT COUNT(*)
          INTO v_presencias_abiertas
          FROM public.presencia_tramo
         WHERE id_empleado = v_id_empleado
           AND fecha = v_fecha
           AND fin IS NULL;

        IF v_presencias_abiertas <> 1 THEN
            RAISE EXCEPTION
                'La asistencia ya esta ONLINE y sin salida, pero se esperaban 1 presencia abierta y se encontraron %',
                v_presencias_abiertas;
        END IF;

        RAISE NOTICE 'Sin cambios: la asistencia % ya esta ONLINE y sin salida.', v_asistencia_id;
        RETURN;
    END IF;

    IF v_ingreso IS NULL THEN
        RAISE EXCEPTION 'La asistencia % no tiene ingreso; no se convertira una falta en asistencia', v_asistencia_id;
    END IF;

    IF v_objetivo IS NULL THEN
        RAISE EXCEPTION 'La asistencia % no tiene minutos_objetivo_dia; no se recalcularan derivados a ciegas',
            v_asistencia_id;
    END IF;

    IF v_salida IS NULL OR v_estado IS DISTINCT FROM 'OFFLINE'
       OR v_salida_forzada IS DISTINCT FROM FALSE THEN
        RAISE EXCEPTION
            'La asistencia % no coincide con la salida OFFLINE esperada (estado=%, salida=%, salida_forzada=%)',
            v_asistencia_id, v_estado, v_salida, v_salida_forzada;
    END IF;

    SELECT COUNT(*)
      INTO v_tramos
      FROM public.asistencia_tramo
     WHERE asistencia_id = v_asistencia_id;
    IF v_tramos <> 0 THEN
        RAISE EXCEPTION 'La asistencia % tiene % tramos relacionados; correccion detenida',
            v_asistencia_id, v_tramos;
    END IF;

    SELECT COUNT(*)
      INTO v_sesiones
      FROM public.sesion_estado
     WHERE asistencia_id = v_asistencia_id;
    IF v_sesiones <> 0 THEN
        RAISE EXCEPTION 'La asistencia % tiene % sesiones relacionadas; correccion detenida',
            v_asistencia_id, v_sesiones;
    END IF;

    SELECT COUNT(*), MIN(p.id)
      INTO v_presencias_candidatas, v_presencia_id
      FROM public.presencia_tramo p
     WHERE p.id_empleado = v_id_empleado
       AND p.fecha = v_fecha
       AND p.fin IS NOT NULL
       AND p.origen_fin = 'CIERRE_MANUAL'
       AND p.estado_al_desconectar = 'OFFLINE'
       AND ABS(EXTRACT(EPOCH FROM (p.fin - v_salida))) <= 2;

    IF v_presencias_candidatas <> 1 THEN
        RAISE EXCEPTION
            'Se esperaba 1 presencia cerrada que corresponda a la salida %, se encontraron %',
            v_salida, v_presencias_candidatas;
    END IF;

    SELECT COUNT(*)
      INTO v_presencias_abiertas
      FROM public.presencia_tramo
     WHERE id_empleado = v_id_empleado
       AND fecha = v_fecha
       AND fin IS NULL;
    IF v_presencias_abiertas <> 0 THEN
        RAISE EXCEPTION
            'Hay % presencias abiertas antes de la correccion; se evita crear una cardinalidad ambigua',
            v_presencias_abiertas;
    END IF;

    UPDATE public.asistencia
       SET fecha_hora_salida = NULL,
           salida_forzada = NULL,
           estado_actual = 'ONLINE',
           minutos_trabajados = 0,
           minutos_balance = -v_objetivo,
           updated_at = CURRENT_TIMESTAMP
     WHERE id = v_asistencia_id
       AND fecha_hora_salida = v_salida
       AND estado_actual = 'OFFLINE'
       AND salida_forzada = FALSE;

    GET DIAGNOSTICS v_afectadas = ROW_COUNT;
    IF v_afectadas <> 1 THEN
        RAISE EXCEPTION 'La asistencia % no fue actualizada de forma exclusiva (filas=%)',
            v_asistencia_id, v_afectadas;
    END IF;

    UPDATE public.presencia_tramo
       SET fin = NULL,
           origen_fin = NULL,
           estado_al_desconectar = NULL
     WHERE id = v_presencia_id
       AND fin IS NOT NULL
       AND origen_fin = 'CIERRE_MANUAL'
       AND estado_al_desconectar = 'OFFLINE';

    GET DIAGNOSTICS v_afectadas = ROW_COUNT;
    IF v_afectadas <> 1 THEN
        RAISE EXCEPTION 'La presencia % no fue reabierta de forma exclusiva (filas=%)',
            v_presencia_id, v_afectadas;
    END IF;

    IF EXISTS (
        SELECT 1
          FROM public.asistencia
         WHERE id = v_asistencia_id
           AND (fecha_hora_salida IS NOT NULL OR estado_actual IS DISTINCT FROM 'ONLINE')
    ) THEN
        RAISE EXCEPTION 'Validacion posterior fallida para asistencia %', v_asistencia_id;
    END IF;

    IF NOT EXISTS (
        SELECT 1
          FROM public.presencia_tramo
         WHERE id = v_presencia_id
           AND fin IS NULL
           AND origen_fin IS NULL
           AND estado_al_desconectar IS NULL
    ) THEN
        RAISE EXCEPTION 'Validacion posterior fallida para presencia %', v_presencia_id;
    END IF;

    RAISE NOTICE
        'Corregido: asistencia %, presencia %, empleado %, fecha % ahora ONLINE y sin salida.',
        v_asistencia_id, v_presencia_id, v_id_empleado, v_fecha;
END
$correccion$;

-- Verificacion compacta antes de hacer COMMIT:
SELECT a.id,
       a.id_empleado,
       a.fecha,
       a.estado_actual,
       a.fecha_hora_ingreso,
       a.fecha_hora_salida,
       a.salida_forzada,
       a.minutos_objetivo_dia,
       a.minutos_trabajados,
       a.minutos_balance,
       p.id AS presencia_id,
       p.inicio AS presencia_inicio,
       p.fin AS presencia_fin,
       p.origen_fin,
       p.estado_al_desconectar
  FROM public.asistencia a
  LEFT JOIN public.presencia_tramo p
    ON p.id_empleado = a.id_empleado
   AND p.fecha = a.fecha
   AND p.fin IS NULL
 WHERE a.id = 4666;

COMMIT;
