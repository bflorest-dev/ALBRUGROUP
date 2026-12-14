-- V70: rol de acceso minimo para Community Junior.
-- Solo puede consultar y registrar su propia asistencia.

INSERT INTO roles (nombre, descripcion)
VALUES ('COMMUNITY_JUNIOR', 'Community Junior - Acceso basico y asistencia')
ON CONFLICT (nombre) DO UPDATE
SET descripcion = EXCLUDED.descripcion;

DO $$
DECLARE
    v_role_id       BIGINT;
    v_read_id       BIGINT;
    v_update_id     BIGINT;
    v_extra         TEXT;
BEGIN
    IF (SELECT COUNT(*) FROM roles WHERE nombre = 'COMMUNITY_JUNIOR') <> 1 THEN
        RAISE EXCEPTION 'V70: se esperaba exactamente un rol COMMUNITY_JUNIOR';
    END IF;

    IF (SELECT COUNT(*)
        FROM permisos
        WHERE nombre = 'READ_ASISTENCIAS_SELF'
          AND recurso = 'ASISTENCIA'
          AND accion = 'READ_SELF') <> 1 THEN
        RAISE EXCEPTION 'V70: falta o es ambiguo el permiso canonico READ_ASISTENCIAS_SELF';
    END IF;

    IF (SELECT COUNT(*)
        FROM permisos
        WHERE nombre = 'UPDATE_ASISTENCIAS'
          AND recurso = 'ASISTENCIA'
          AND accion = 'UPDATE') <> 1 THEN
        RAISE EXCEPTION 'V70: falta o es ambiguo el permiso canonico UPDATE_ASISTENCIAS';
    END IF;

    SELECT id INTO v_role_id FROM roles WHERE nombre = 'COMMUNITY_JUNIOR';
    SELECT id INTO v_read_id FROM permisos WHERE nombre = 'READ_ASISTENCIAS_SELF';
    SELECT id INTO v_update_id FROM permisos WHERE nombre = 'UPDATE_ASISTENCIAS';

    SELECT string_agg(p.nombre, ', ' ORDER BY p.nombre)
      INTO v_extra
      FROM rol_permiso rp
      JOIN permisos p ON p.id = rp.permiso_id
     WHERE rp.rol_id = v_role_id
       AND p.nombre NOT IN ('READ_ASISTENCIAS_SELF', 'UPDATE_ASISTENCIAS');

    IF v_extra IS NOT NULL THEN
        RAISE EXCEPTION 'V70: COMMUNITY_JUNIOR ya tiene permisos fuera del conjunto minimo: %', v_extra;
    END IF;

    INSERT INTO rol_permiso (rol_id, permiso_id)
    VALUES (v_role_id, v_read_id), (v_role_id, v_update_id)
    ON CONFLICT (rol_id, permiso_id) DO NOTHING;

    IF (
        SELECT COUNT(*)
        FROM rol_permiso rp
        WHERE rp.rol_id = v_role_id
          AND rp.permiso_id IN (v_read_id, v_update_id)
    ) <> 2 THEN
        RAISE EXCEPTION 'V70: COMMUNITY_JUNIOR no quedo asociado a los dos permisos esperados';
    END IF;

    IF (
        SELECT COUNT(*)
        FROM rol_permiso rp
        JOIN permisos p ON p.id = rp.permiso_id
        WHERE rp.rol_id = v_role_id
          AND p.nombre IN ('READ_ASISTENCIAS_SELF', 'UPDATE_ASISTENCIAS')
    ) <> 2 THEN
        RAISE EXCEPTION 'V70: existe una relacion faltante o duplicada para COMMUNITY_JUNIOR';
    END IF;
END $$;
