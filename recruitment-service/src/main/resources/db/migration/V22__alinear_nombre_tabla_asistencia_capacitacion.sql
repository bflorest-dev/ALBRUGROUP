-- V22: alinea el nombre físico de la tabla con la entidad JPA AsistenciaCapacitacion.

DO $$
BEGIN
    IF to_regclass('public.grupo_capacitacion_asistencia') IS NULL THEN
        RAISE EXCEPTION 'No existe grupo_capacitacion_asistencia para aplicar V22';
    END IF;

    IF to_regclass('public.asistencia_capacitacion') IS NOT NULL THEN
        RAISE EXCEPTION 'Ya existe asistencia_capacitacion; no se puede renombrar sin ambigüedad';
    END IF;
END $$;

ALTER TABLE grupo_capacitacion_asistencia
    RENAME TO asistencia_capacitacion;

DO $$
BEGIN
    IF to_regclass('public.asistencia_capacitacion') IS NULL THEN
        RAISE EXCEPTION 'No se pudo crear asistencia_capacitacion';
    END IF;
END $$;
