-- V19: soporta motivo/observacion del veredicto final y la causa automatica FALTAS.

DO $$
BEGIN
    IF to_regclass('public.grupo_capacitacion_detalle') IS NULL THEN
        RAISE EXCEPTION 'No existe grupo_capacitacion_detalle para aplicar V19';
    END IF;
    IF to_regclass('public.tipificacion') IS NULL OR to_regclass('public.subtipificacion') IS NULL THEN
        RAISE EXCEPTION 'No existen los catalogos de tipificacion para aplicar V19';
    END IF;
    IF (SELECT COUNT(*) FROM public.tipificacion WHERE etapa = 'CAPACITACION' AND codigo = 'DESAPROBADO') <> 1 THEN
        RAISE EXCEPTION 'Se esperaba exactamente una tipificacion CAPACITACION/DESAPROBADO';
    END IF;
END $$;

ALTER TABLE public.grupo_capacitacion_detalle
    ADD COLUMN IF NOT EXISTS motivo_resultado VARCHAR(100),
    ADD COLUMN IF NOT EXISTS observacion_resultado VARCHAR(500);

DO $$
DECLARE
    v_tipificacion_id BIGINT;
BEGIN
    SELECT id INTO v_tipificacion_id
    FROM public.tipificacion
    WHERE etapa = 'CAPACITACION' AND codigo = 'DESAPROBADO';

    IF (SELECT COUNT(*) FROM public.subtipificacion
        WHERE tipificacion_id = v_tipificacion_id AND codigo = 'FALTAS') > 1 THEN
        RAISE EXCEPTION 'Existe mas de una subtipificacion FALTAS en CAPACITACION/DESAPROBADO';
    END IF;

    INSERT INTO public.subtipificacion (
        tipificacion_id, codigo, descripcion, orden, alcance,
        etapa_destino, estado_destino, estado_bandeja_destino, activo
    )
    VALUES (
        v_tipificacion_id,
        'FALTAS',
        'Supera el maximo permitido de faltas durante capacitacion',
        99,
        'GENERAL',
        NULL,
        'CERRADA',
        'RECHAZADO',
        TRUE
    )
    ON CONFLICT (tipificacion_id, codigo) DO UPDATE
        SET descripcion = EXCLUDED.descripcion,
            alcance = EXCLUDED.alcance,
            etapa_destino = EXCLUDED.etapa_destino,
            estado_destino = EXCLUDED.estado_destino,
            estado_bandeja_destino = EXCLUDED.estado_bandeja_destino,
            activo = TRUE;

    IF (SELECT COUNT(*) FROM public.subtipificacion
        WHERE tipificacion_id = v_tipificacion_id AND codigo = 'FALTAS' AND activo = TRUE) <> 1 THEN
        RAISE EXCEPTION 'No se pudo registrar la subtipificacion FALTAS';
    END IF;
END $$;
