-- V26: comentario administrativo único por asistencia y fecha.
ALTER TABLE asistencia
    ADD COLUMN comentario_marcacion VARCHAR(500);
