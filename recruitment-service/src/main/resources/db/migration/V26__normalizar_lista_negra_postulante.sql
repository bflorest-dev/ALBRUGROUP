-- Normaliza el indicador global de lista negra sin inferir ni recuperar datos históricos.
DO $$
BEGIN
    IF to_regclass('public.postulante') IS NULL THEN
        RAISE EXCEPTION 'No existe la tabla public.postulante; no se puede normalizar lista_negra';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = 'postulante'
          AND column_name = 'lista_negra'
    ) THEN
        RAISE EXCEPTION 'No existe la columna public.postulante.lista_negra';
    END IF;
END $$;

UPDATE public.postulante
SET lista_negra = FALSE
WHERE lista_negra IS NULL;

ALTER TABLE public.postulante
    ALTER COLUMN lista_negra SET DEFAULT FALSE,
    ALTER COLUMN lista_negra SET NOT NULL;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM public.postulante
        WHERE lista_negra IS NULL
    ) THEN
        RAISE EXCEPTION 'La migración V26 dejó postulantes sin valor en lista_negra';
    END IF;
END $$;
