-- V67: asistencia de postulantes exclusiva del CAPACITADOR y retiro de tipificacion general.

DO $$
DECLARE
    v_permiso_id BIGINT;
    v_capacitador_id BIGINT;
BEGIN
    IF (SELECT COUNT(*) FROM roles WHERE nombre = 'CAPACITADOR') <> 1 THEN
        RAISE EXCEPTION 'Se esperaba exactamente un rol CAPACITADOR';
    END IF;
    IF (SELECT COUNT(*) FROM permisos WHERE nombre = 'UPDATE_ASISTENCIAS_CAPACITACION') > 1 THEN
        RAISE EXCEPTION 'Existe mas de un permiso UPDATE_ASISTENCIAS_CAPACITACION';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM permisos WHERE nombre = 'UPDATE_ASISTENCIAS_CAPACITACION') THEN
        INSERT INTO permisos (nombre, descripcion, recurso, accion)
        VALUES (
            'UPDATE_ASISTENCIAS_CAPACITACION',
            'Puede registrar asistencia diaria de postulantes en capacitacion',
            'GRUPO_CAPACITACION',
            'UPDATE_ATTENDANCE'
        );
    END IF;

    SELECT id INTO v_permiso_id
    FROM permisos
    WHERE nombre = 'UPDATE_ASISTENCIAS_CAPACITACION';

    IF (SELECT COUNT(*) FROM permisos
        WHERE id = v_permiso_id
          AND recurso = 'GRUPO_CAPACITACION'
          AND accion = 'UPDATE_ATTENDANCE') <> 1 THEN
        RAISE EXCEPTION 'UPDATE_ASISTENCIAS_CAPACITACION no tiene recurso o accion canonicos';
    END IF;

    SELECT id INTO v_capacitador_id FROM roles WHERE nombre = 'CAPACITADOR';

    IF EXISTS (
        SELECT 1 FROM rol_permiso rp
        WHERE rp.permiso_id = v_permiso_id AND rp.rol_id <> v_capacitador_id
    ) THEN
        RAISE EXCEPTION 'UPDATE_ASISTENCIAS_CAPACITACION esta asociado a otro rol';
    END IF;

    IF (SELECT COUNT(*) FROM rol_permiso
        WHERE rol_id = v_capacitador_id AND permiso_id = v_permiso_id) > 1 THEN
        RAISE EXCEPTION 'Existe una relacion duplicada para UPDATE_ASISTENCIAS_CAPACITACION';
    END IF;

    INSERT INTO rol_permiso (rol_id, permiso_id)
    VALUES (v_capacitador_id, v_permiso_id)
    ON CONFLICT (rol_id, permiso_id) DO NOTHING;

    DELETE FROM rol_permiso
    WHERE rol_id = v_capacitador_id
      AND permiso_id = (SELECT id FROM permisos WHERE nombre = 'TYPIFY_POSTULACIONES');

    IF EXISTS (
        SELECT 1
        FROM rol_permiso rp
        JOIN permisos p ON p.id = rp.permiso_id
        WHERE rp.rol_id = v_capacitador_id
          AND p.nombre = 'TYPIFY_POSTULACIONES'
    ) THEN
        RAISE EXCEPTION 'TYPIFY_POSTULACIONES no pudo retirarse del rol CAPACITADOR';
    END IF;

    IF (SELECT COUNT(*) FROM rol_permiso WHERE permiso_id = v_permiso_id) <> 1 THEN
        RAISE EXCEPTION 'UPDATE_ASISTENCIAS_CAPACITACION no quedo asociado exactamente al CAPACITADOR';
    END IF;
END $$;
