/*
  Correccion puntual de dos leads de POSTVENTA.
  Elimina la ultima pareja ASIGNACION + TIPIFICACION (COBRANZA/PAGO CONFIRMADO),
  devuelve el lead a POSTVENTA, reabre el periodo mas reciente y conserva los
  pagos registrados. La operacion es transaccional, acotada e idempotente.
*/

BEGIN;

SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '30s';

DO $correccion$
DECLARE
    r RECORD;
    v_cantidad INTEGER;
    v_asistencia INTEGER;
    v_tip_evento_id BIGINT;
    v_tip_created TIMESTAMPTZ;
    v_tip_actor BIGINT;
    v_tip_actor_nombre TEXT;
    v_tip_codigo TEXT;
    v_tip_subcodigo TEXT;
    v_asig_evento_id BIGINT;
    v_asig_created TIMESTAMPTZ;
    v_asig_actor BIGINT;
    v_prev_evento_id BIGINT;
    v_prev_created TIMESTAMPTZ;
    v_prev_actor BIGINT;
    v_prev_actor_nombre TEXT;
    v_prev_codigo TEXT;
    v_prev_subcodigo TEXT;
    v_prev_tip_id BIGINT;
    v_prev_sub_id BIGINT;
    v_prev_orden INTEGER;
    v_tip_orden INTEGER;
    v_resumen_id BIGINT;
    v_resumen_fecha_ingreso TIMESTAMPTZ;
    v_total_tipificaciones INTEGER;
    v_total_asignaciones INTEGER;
    v_ultima_codigo TEXT;
    v_ultima_subcodigo TEXT;
    v_ultima_orden INTEGER;
    v_mayor_codigo TEXT;
    v_mayor_subcodigo TEXT;
    v_mayor_orden INTEGER;
    v_periodo_id BIGINT;
    v_periodo_numero INTEGER;
    v_periodo_estado TEXT;
    v_periodo_cierre TIMESTAMPTZ;
    v_periodos_max INTEGER;
    v_pagos_confirmados INTEGER;
    v_eventos_borrados INTEGER;
BEGIN
    SELECT COUNT(*)
      INTO v_cantidad
      FROM public.lead l
      JOIN (VALUES ('75447079'), ('44998098')) d(dni)
        ON d.dni = l.numero_documento_titular_servicio_snapshot;

    IF v_cantidad <> 2 THEN
        RAISE EXCEPTION
            'Se esperaban exactamente 2 leads por DNI y se encontraron %', v_cantidad;
    END IF;

    FOR r IN
        SELECT l.id,
               l.numero_documento_titular_servicio_snapshot AS dni,
               l.etapa,
               l.estado,
               l.id_asesor_asignado,
               l.codigo_tipificacion,
               l.codigo_subtipificacion
          FROM public.lead l
          JOIN (VALUES ('75447079'), ('44998098')) d(dni)
            ON d.dni = l.numero_documento_titular_servicio_snapshot
         ORDER BY l.id
    LOOP
        SELECT p.id, p.numero_periodo, p.estado, p.fecha_cierre
          INTO v_periodo_id, v_periodo_numero, v_periodo_estado, v_periodo_cierre
          FROM public.periodo_facturacion_postventa p
         WHERE p.id_lead = r.id
         ORDER BY p.numero_periodo DESC NULLS LAST, p.id DESC
         LIMIT 1
         FOR UPDATE;

        IF v_periodo_id IS NULL OR v_periodo_numero IS NULL THEN
            RAISE EXCEPTION 'El lead % no tiene un ultimo periodo valido', r.dni;
        END IF;

        SELECT COUNT(*)
          INTO v_periodos_max
          FROM public.periodo_facturacion_postventa p
         WHERE p.id_lead = r.id
           AND p.numero_periodo = v_periodo_numero;

        IF v_periodos_max <> 1 THEN
            RAISE EXCEPTION
                'El lead % tiene % periodos con numero %',
                r.dni, v_periodos_max, v_periodo_numero;
        END IF;

        SELECT e.id,
               e.created_at,
               e.id_actor,
               e.nombre_actor,
               COALESCE(e.tipificacion_resultado, e.tipificacion),
               COALESCE(e.subtipificacion_resultado, e.subtipificacion)
          INTO v_tip_evento_id, v_tip_created, v_tip_actor,
               v_tip_actor_nombre, v_tip_codigo, v_tip_subcodigo
          FROM public.evento e
         WHERE e.id_lead = r.id
           AND e.etapa = 'POSTVENTA'
           AND e.accion = 'TIPIFICACION'
         ORDER BY e.created_at DESC, e.id DESC
         LIMIT 1;

        IF v_tip_evento_id IS NULL THEN
            RAISE EXCEPTION 'El lead % no tiene tipificaciones de POSTVENTA', r.dni;
        END IF;

        -- Segunda ejecucion: la correccion ya fue aplicada.
        IF r.etapa = 'POSTVENTA'
           AND r.estado = 'GESTIONADO'
           AND r.id_asesor_asignado IS NULL
           AND v_periodo_estado = 'ABIERTO'
           AND v_tip_subcodigo IS DISTINCT FROM 'PAGO CONFIRMADO'
           AND COALESCE(r.codigo_tipificacion, '') = COALESCE(v_tip_codigo, '')
           AND COALESCE(r.codigo_subtipificacion, '') = COALESCE(v_tip_subcodigo, '') THEN
            RAISE NOTICE 'Sin cambios para DNI %: ya esta en POSTVENTA con el periodo abierto.', r.dni;
            CONTINUE;
        END IF;

        IF r.etapa IS DISTINCT FROM 'COBRANZA'
           OR r.estado IS DISTINCT FROM 'NUEVO'
           OR r.id_asesor_asignado IS NOT NULL
           OR r.codigo_tipificacion IS NOT NULL
           OR r.codigo_subtipificacion IS NOT NULL THEN
            RAISE EXCEPTION
                'El lead % no esta en el estado COBRANZA/NUEVO esperado para revertir', r.dni;
        END IF;

        IF v_tip_codigo IS DISTINCT FROM 'COBRANZA'
           OR v_tip_subcodigo IS DISTINCT FROM 'PAGO CONFIRMADO' THEN
            RAISE EXCEPTION
                'La ultima gestion del lead % no es COBRANZA/PAGO CONFIRMADO', r.dni;
        END IF;

        SELECT e.id, e.created_at, e.id_actor
          INTO v_asig_evento_id, v_asig_created, v_asig_actor
          FROM public.evento e
         WHERE e.id_lead = r.id
           AND e.etapa = 'POSTVENTA'
           AND e.accion = 'ASIGNACION'
           AND e.created_at <= v_tip_created
         ORDER BY e.created_at DESC, e.id DESC
         LIMIT 1;

        IF v_asig_evento_id IS NULL
           OR v_tip_created - v_asig_created > INTERVAL '10 minutes'
           OR v_asig_actor IS DISTINCT FROM v_tip_actor THEN
            RAISE EXCEPTION
                'No se encontro una asignacion unica y coherente para la ultima gestion del lead %', r.dni;
        END IF;

        SELECT e.id,
               e.created_at,
               e.id_actor,
               e.nombre_actor,
               COALESCE(e.tipificacion_resultado, e.tipificacion),
               COALESCE(e.subtipificacion_resultado, e.subtipificacion),
               e.id_tipificacion_resultado,
               e.id_subtipificacion_resultado
          INTO v_prev_evento_id, v_prev_created, v_prev_actor,
               v_prev_actor_nombre, v_prev_codigo, v_prev_subcodigo,
               v_prev_tip_id, v_prev_sub_id
          FROM public.evento e
         WHERE e.id_lead = r.id
           AND e.etapa = 'POSTVENTA'
           AND e.accion = 'TIPIFICACION'
           AND e.id <> v_tip_evento_id
         ORDER BY e.created_at DESC, e.id DESC
         LIMIT 1;

        IF v_prev_evento_id IS NULL
           OR v_prev_tip_id IS NULL
           OR v_prev_sub_id IS NULL
           OR v_prev_codigo IS NULL
           OR v_prev_subcodigo IS NULL THEN
            RAISE EXCEPTION
                'La tipificacion anterior del lead % no permite reconstruir el estado previo', r.dni;
        END IF;

        SELECT t.orden INTO v_tip_orden
          FROM public.tipificacion t
         WHERE t.id = (
             SELECT e.id_tipificacion_resultado
               FROM public.evento e
              WHERE e.id = v_tip_evento_id
         );

        SELECT t.orden INTO v_prev_orden
          FROM public.tipificacion t
         WHERE t.id = v_prev_tip_id;

        IF v_tip_orden IS NULL OR v_prev_orden IS NULL OR v_tip_orden <> v_prev_orden THEN
            RAISE EXCEPTION
                'El orden de tipificacion del lead % no es reconstruible de forma segura', r.dni;
        END IF;

        SELECT COUNT(*)
          INTO v_cantidad
          FROM public.lead_etapa_resumen rsm
         WHERE rsm.id_lead = r.id
           AND rsm.etapa = 'POSTVENTA';

        IF v_cantidad <> 1 THEN
            RAISE EXCEPTION
                'Se esperaba un LeadEtapaResumen POSTVENTA para el lead % y se encontraron %',
                r.dni, v_cantidad;
        END IF;

        SELECT rsm.id,
               rsm.fecha_ingreso_etapa,
               rsm.total_tipificaciones,
               rsm.total_asignaciones,
               rsm.ultima_codigo_tipificacion,
               rsm.ultima_codigo_subtipificacion,
               rsm.ultima_tipificacion_orden,
               rsm.mayor_rango_codigo_tipificacion,
               rsm.mayor_rango_codigo_subtipificacion,
               rsm.mayor_rango_orden
          INTO v_resumen_id, v_resumen_fecha_ingreso,
               v_total_tipificaciones, v_total_asignaciones,
               v_ultima_codigo, v_ultima_subcodigo, v_ultima_orden,
               v_mayor_codigo, v_mayor_subcodigo, v_mayor_orden
          FROM public.lead_etapa_resumen rsm
         WHERE rsm.id_lead = r.id
           AND rsm.etapa = 'POSTVENTA'
         FOR UPDATE;

        SELECT COUNT(*) INTO v_cantidad
          FROM public.evento e
         WHERE e.id_lead = r.id
           AND e.etapa = 'POSTVENTA'
           AND e.accion = 'TIPIFICACION';
        IF v_total_tipificaciones <> v_cantidad THEN
            RAISE EXCEPTION 'El contador de tipificaciones del lead % no coincide con eventos', r.dni;
        END IF;

        SELECT COUNT(*) INTO v_cantidad
          FROM public.evento e
         WHERE e.id_lead = r.id
           AND e.etapa = 'POSTVENTA'
           AND e.accion = 'ASIGNACION';
        IF v_total_asignaciones <> v_cantidad THEN
            RAISE EXCEPTION 'El contador de asignaciones del lead % no coincide con eventos', r.dni;
        END IF;

        IF v_ultima_codigo IS DISTINCT FROM v_tip_codigo
           OR v_ultima_subcodigo IS DISTINCT FROM v_tip_subcodigo
           OR v_ultima_orden IS DISTINCT FROM v_tip_orden
           OR v_mayor_codigo IS DISTINCT FROM v_tip_codigo
           OR v_mayor_subcodigo IS DISTINCT FROM v_tip_subcodigo
           OR v_mayor_orden IS DISTINCT FROM v_tip_orden THEN
            RAISE EXCEPTION 'El resumen del lead % no refleja la ultima gestion esperada', r.dni;
        END IF;

        IF v_periodo_estado IS DISTINCT FROM 'CERRADO_PAGO_CLIENTE'
           OR v_periodo_cierre IS NULL
           OR ABS(EXTRACT(EPOCH FROM (v_periodo_cierre - v_tip_created))) > 2 THEN
            RAISE EXCEPTION
                'El ultimo periodo del lead % no coincide con el cierre de la ultima gestion', r.dni;
        END IF;

        SELECT COUNT(*)
          INTO v_pagos_confirmados
          FROM public.pago_postventa p
         WHERE p.id_periodo_facturacion = v_periodo_id
           AND p.estado = 'PAGADO_CLIENTE';

        IF v_pagos_confirmados <> 1 THEN
            RAISE EXCEPTION
                'El ultimo periodo del lead % no tiene exactamente un pago confirmado de cliente', r.dni;
        END IF;

        DELETE FROM public.evento
         WHERE id IN (v_tip_evento_id, v_asig_evento_id);

        GET DIAGNOSTICS v_eventos_borrados = ROW_COUNT;
        IF v_eventos_borrados <> 2 THEN
            RAISE EXCEPTION
                'Se esperaban 2 eventos borrados para el lead % y se borraron %',
                r.dni, v_eventos_borrados;
        END IF;

        UPDATE public.lead_etapa_resumen
           SET total_tipificaciones = v_total_tipificaciones - 1,
               total_asignaciones = v_total_asignaciones - 1,
               ultima_codigo_tipificacion = v_prev_codigo,
               ultima_codigo_subtipificacion = v_prev_subcodigo,
               ultima_tipificacion_orden = v_prev_orden,
               mayor_rango_codigo_tipificacion = v_prev_codigo,
               mayor_rango_codigo_subtipificacion = v_prev_subcodigo,
               mayor_rango_orden = v_prev_orden,
               mayor_rango_at = v_prev_created,
               id_asesor_ultima_gestion = v_prev_actor,
               nombre_asesor_ultima_gestion = v_prev_actor_nombre,
               fecha_ultima_gestion = v_prev_created,
               updated_at = CURRENT_TIMESTAMP
         WHERE id = v_resumen_id
           AND total_tipificaciones = v_total_tipificaciones
           AND total_asignaciones = v_total_asignaciones;

        GET DIAGNOSTICS v_asistencia = ROW_COUNT;
        IF v_asistencia <> 1 THEN
            RAISE EXCEPTION 'No se actualizo de forma exclusiva el resumen del lead %', r.dni;
        END IF;

        UPDATE public.lead
           SET etapa = 'POSTVENTA',
               estado = 'GESTIONADO',
               id_asesor_asignado = NULL,
               nombre_asesor_asignado = NULL,
               id_tipificacion = v_prev_tip_id,
               codigo_tipificacion = v_prev_codigo,
               id_subtipificacion = v_prev_sub_id,
               codigo_subtipificacion = v_prev_subcodigo,
               last_entry_at = v_resumen_fecha_ingreso,
               updated_at = CURRENT_TIMESTAMP
         WHERE id = r.id
           AND etapa = 'COBRANZA'
           AND estado = 'NUEVO'
           AND id_asesor_asignado IS NULL
           AND codigo_tipificacion IS NULL
           AND codigo_subtipificacion IS NULL;

        GET DIAGNOSTICS v_asistencia = ROW_COUNT;
        IF v_asistencia <> 1 THEN
            RAISE EXCEPTION 'No se actualizo de forma exclusiva el lead %', r.dni;
        END IF;

        UPDATE public.periodo_facturacion_postventa
           SET estado = 'ABIERTO',
               fecha_cierre = NULL,
               updated_at = CURRENT_TIMESTAMP
         WHERE id = v_periodo_id
           AND estado = 'CERRADO_PAGO_CLIENTE'
           AND fecha_cierre = v_periodo_cierre;

        GET DIAGNOSTICS v_asistencia = ROW_COUNT;
        IF v_asistencia <> 1 THEN
            RAISE EXCEPTION 'No se reabrio de forma exclusiva el periodo del lead %', r.dni;
        END IF;

        RAISE NOTICE
            'DNI % corregido: eventos %, lead % en POSTVENTA, periodo % ABIERTO; pagos conservados.',
            r.dni, v_eventos_borrados, r.id, v_periodo_id;
    END LOOP;
END
$correccion$;

SELECT l.numero_documento_titular_servicio_snapshot AS dni,
       l.id AS id_lead,
       l.etapa,
       l.estado,
       l.codigo_tipificacion,
       l.codigo_subtipificacion,
       p.id AS id_periodo,
       p.numero_periodo,
       p.estado AS estado_periodo,
       p.fecha_cierre,
       r.total_tipificaciones,
       r.total_asignaciones,
       r.ultima_codigo_tipificacion,
       r.ultima_codigo_subtipificacion,
       r.fecha_ultima_gestion,
       (SELECT COUNT(*)
          FROM public.pago_postventa pp
         WHERE pp.id_periodo_facturacion = p.id
           AND pp.estado = 'PAGADO_CLIENTE') AS pagos_confirmados
  FROM public.lead l
  JOIN public.periodo_facturacion_postventa p
    ON p.id_lead = l.id
   AND p.numero_periodo = (
       SELECT MAX(p2.numero_periodo)
         FROM public.periodo_facturacion_postventa p2
        WHERE p2.id_lead = l.id
   )
  JOIN public.lead_etapa_resumen r
    ON r.id_lead = l.id
   AND r.etapa = 'POSTVENTA'
 WHERE l.numero_documento_titular_servicio_snapshot IN ('75447079', '44998098')
 ORDER BY dni;

COMMIT;
