-- V25: agrega la tercera franja de Meet para CLARO.

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM public.horario_meet_reclutamiento
        WHERE negocio = 'CLARO'
          AND hora_inicio = TIME '18:00'
          AND codigo <> 'CLARO_18'
    ) THEN
        RAISE EXCEPTION 'No se puede agregar CLARO_18: ya existe otro código para CLARO a las 18:00';
    END IF;

    INSERT INTO public.horario_meet_reclutamiento (
        negocio, codigo, etiqueta, hora_inicio, activo
    )
    VALUES (
        'CLARO', 'CLARO_18', '6:00 p. m.', TIME '18:00', TRUE
    )
    ON CONFLICT (negocio, codigo) DO UPDATE
        SET etiqueta = EXCLUDED.etiqueta,
            hora_inicio = EXCLUDED.hora_inicio,
            activo = TRUE,
            updated_at = CURRENT_TIMESTAMP;

    IF NOT EXISTS (
        SELECT 1
        FROM public.horario_meet_reclutamiento
        WHERE negocio = 'CLARO'
          AND codigo = 'CLARO_18'
          AND etiqueta = '6:00 p. m.'
          AND hora_inicio = TIME '18:00'
          AND activo = TRUE
    ) THEN
        RAISE EXCEPTION 'La migración no pudo validar el horario activo CLARO_18 a las 18:00';
    END IF;
END $$;
