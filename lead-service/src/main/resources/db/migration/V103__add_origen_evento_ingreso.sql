-- Plan reworks/63.UpdateEventoOrigenYFinanzasEnVivo.md (Fases 1.1 y 2).
--
-- lead.id_origen solo guarda el origen del ULTIMO ingreso: cada reingreso lo sobrescribe. Finanzas
-- necesita saber si cada REGISTRO fue un clic de campaña (origen.es_campana), asi que el origen pasa
-- a guardarse en el propio evento de ingreso. Esta migracion agrega la columna, reconstruye el
-- historico y deja una restriccion que obliga al codigo a informarlo en todo ingreso nuevo.

ALTER TABLE evento
    ADD COLUMN id_origen BIGINT NULL,
    ADD CONSTRAINT fk_evento_origen FOREIGN KEY (id_origen) REFERENCES origen (id);

-- ── Precondiciones: fallar antes de escribir si el backfill no puede ser completo ──
DO $$
DECLARE
    faltantes TEXT;
    huerfanos BIGINT;
BEGIN
    SELECT string_agg(c.codigo, ', ')
      INTO faltantes
      FROM (VALUES ('PREDICTIVO'), ('WHATSAPP'), ('SIN_IDENTIFICAR')) AS c (codigo)
     WHERE NOT EXISTS (SELECT 1 FROM origen o WHERE o.codigo = c.codigo);

    IF faltantes IS NOT NULL THEN
        RAISE EXCEPTION 'V103: faltan origenes requeridos por el backfill: %', faltantes;
    END IF;

    SELECT COUNT(*)
      INTO huerfanos
      FROM evento e
      LEFT JOIN lead l ON l.id = e.id_lead
     WHERE e.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
       AND (l.id IS NULL OR l.id_origen IS NULL);

    IF huerfanos > 0 THEN
        RAISE EXCEPTION 'V103: % eventos de ingreso sin lead o con lead sin origen; no se puede reconstruir', huerfanos;
    END IF;
END $$;

-- ── Backfill 1: ultimo ingreso de cada lead → lead.id_origen (exacto) ──
WITH ultimo AS (
    SELECT e.id,
           ROW_NUMBER() OVER (PARTITION BY e.id_lead ORDER BY e.created_at DESC, e.id DESC) AS rn
      FROM evento e
     WHERE e.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
)
UPDATE evento e
   SET id_origen = l.id_origen
  FROM ultimo u, lead l
 WHERE e.id = u.id
   AND u.rn = 1
   AND l.id = e.id_lead;

-- ── Backfill 2: ingresos anteriores (su origen fue sobrescrito) → regla por rol y campaña ──
-- Medida sobre los ultimos ingresos, donde el origen es exacto:
--   ADMINISTRADOR (carga masiva)        → PREDICTIVO      (98.4 % con campaña)
--   otro rol con campaña                → WHATSAPP        (99.5 %; MIGRACION ~81 %, solo antes de 2026-06-02)
--   otro rol sin campaña                → SIN_IDENTIFICAR (no inferible; sin campaña no afecta a Finanzas)
UPDATE evento e
   SET id_origen = (
       SELECT o.id
         FROM origen o
        WHERE o.codigo = CASE
                             WHEN e.rol_actor = 'ADMINISTRADOR' THEN 'PREDICTIVO'
                             WHEN e.id_campana IS NOT NULL      THEN 'WHATSAPP'
                             ELSE 'SIN_IDENTIFICAR'
                         END)
 WHERE e.accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
   AND e.id_origen IS NULL;

-- ── Cobertura total: ningun ingreso puede quedar sin origen ──
DO $$
DECLARE
    sin_origen BIGINT;
BEGIN
    SELECT COUNT(*)
      INTO sin_origen
      FROM evento
     WHERE accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD')
       AND id_origen IS NULL;

    IF sin_origen > 0 THEN
        RAISE EXCEPTION 'V103: backfill de evento.id_origen incompleto (% ingresos sin origen)', sin_origen;
    END IF;
END $$;

-- Desde aqui todo ingreso nuevo debe traer su origen; un camino de codigo que lo olvide falla.
ALTER TABLE evento
    ADD CONSTRAINT ck_evento_ingreso_origen
        CHECK (accion NOT IN ('REGISTRO', 'NUEVA_OPORTUNIDAD') OR id_origen IS NOT NULL);

CREATE INDEX idx_evento_ingreso_campana
    ON evento (id_campana, created_at)
    WHERE accion IN ('REGISTRO', 'NUEVA_OPORTUNIDAD');
