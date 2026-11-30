-- V20: asistencia diaria de postulantes en grupos de capacitacion.

DO $$
BEGIN
    IF to_regclass('public.grupo_capacitacion_detalle') IS NULL THEN
        RAISE EXCEPTION 'No existe grupo_capacitacion_detalle para aplicar V20';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.grupo_capacitacion_detalle
        WHERE id IS NULL OR grupo_capacitacion_id IS NULL OR postulacion_id IS NULL
    ) THEN
        RAISE EXCEPTION 'Existen detalles de capacitacion incompletos para crear asistencia diaria';
    END IF;
END $$;

CREATE TABLE grupo_capacitacion_asistencia (
    id                              BIGSERIAL PRIMARY KEY,
    grupo_capacitacion_detalle_id   BIGINT NOT NULL REFERENCES grupo_capacitacion_detalle(id),
    fecha                           DATE NOT NULL,
    estado                          VARCHAR(30) NOT NULL,
    observacion                     VARCHAR(500),
    id_empleado_registrador         BIGINT NOT NULL,
    created_at                      TIMESTAMP WITH TIME ZONE,
    updated_at                      TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_asistencia_capacitacion_detalle_fecha
        UNIQUE (grupo_capacitacion_detalle_id, fecha),
    CONSTRAINT ck_asistencia_capacitacion_estado
        CHECK (estado IN ('ASISTIO', 'NO_ASISTIO'))
);

CREATE INDEX idx_asistencia_capacitacion_detalle_fecha
    ON grupo_capacitacion_asistencia (grupo_capacitacion_detalle_id, fecha);

DO $$
BEGIN
    IF to_regclass('public.grupo_capacitacion_asistencia') IS NULL THEN
        RAISE EXCEPTION 'No se pudo crear grupo_capacitacion_asistencia';
    END IF;
END $$;
