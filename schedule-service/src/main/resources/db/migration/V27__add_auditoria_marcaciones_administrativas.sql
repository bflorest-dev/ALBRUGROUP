-- V27: identifica la ultima edicion administrativa de la asistencia diaria.
ALTER TABLE asistencia
    ADD COLUMN marcacion_editada_administrativamente BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN marcacion_editada_por BIGINT,
    ADD COLUMN marcacion_editada_at TIMESTAMPTZ;

-- Backfill conservador: el comentario existente prueba una correccion administrativa,
-- pero la implementacion anterior no conservaba el operador ni el momento historico.
UPDATE asistencia
SET marcacion_editada_administrativamente = TRUE
WHERE comentario_marcacion IS NOT NULL
  AND BTRIM(comentario_marcacion) <> '';
