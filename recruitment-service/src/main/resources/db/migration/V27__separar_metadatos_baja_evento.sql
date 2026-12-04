-- V27: conserva el comentario libre de la baja separado de sus metadatos.

DO $$
BEGIN
    IF to_regclass('public.evento') IS NULL THEN
        RAISE EXCEPTION 'No existe la tabla public.evento para aplicar V27';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'evento'
          AND column_name = 'observacion'
    ) THEN
        RAISE EXCEPTION 'No existe la columna public.evento.observacion para aplicar V27';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'evento'
          AND column_name = 'motivo_baja'
          AND NOT (data_type = 'character varying' AND character_maximum_length = 120)
    ) THEN
        RAISE EXCEPTION 'public.evento.motivo_baja tiene un tipo incompatible con V27';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'evento'
          AND column_name = 'estado_bandeja_anterior'
          AND NOT (data_type = 'character varying' AND character_maximum_length = 50)
    ) THEN
        RAISE EXCEPTION 'public.evento.estado_bandeja_anterior tiene un tipo incompatible con V27';
    END IF;
END $$;

CREATE TEMP TABLE v27_evento_observacion_snapshot ON COMMIT DROP AS
SELECT id, observacion
FROM public.evento;

ALTER TABLE public.evento
    ALTER COLUMN observacion TYPE TEXT;

ALTER TABLE public.evento
    ADD COLUMN IF NOT EXISTS motivo_baja VARCHAR(120),
    ADD COLUMN IF NOT EXISTS estado_bandeja_anterior VARCHAR(50);

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM v27_evento_observacion_snapshot snapshot
        JOIN public.evento evento ON evento.id = snapshot.id
        WHERE evento.observacion IS DISTINCT FROM snapshot.observacion
    ) THEN
        RAISE EXCEPTION 'V27 modificó observaciones históricas de evento';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'evento'
          AND column_name = 'observacion'
          AND data_type = 'text'
    ) THEN
        RAISE EXCEPTION 'V27 no pudo cambiar evento.observacion a TEXT';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'evento'
          AND column_name = 'motivo_baja'
          AND data_type = 'character varying'
          AND character_maximum_length = 120
    ) THEN
        RAISE EXCEPTION 'V27 no pudo crear evento.motivo_baja';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'evento'
          AND column_name = 'estado_bandeja_anterior'
          AND data_type = 'character varying'
          AND character_maximum_length = 50
    ) THEN
        RAISE EXCEPTION 'V27 no pudo crear evento.estado_bandeja_anterior';
    END IF;
END $$;
