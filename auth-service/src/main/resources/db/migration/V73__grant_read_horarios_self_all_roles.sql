-- V73: "Mi horario" es comun a todos los empleados. GET /schedule/horarios/mes (self-scoped por token)
-- exige READ_HORARIOS_SELF, que solo tenian ADMINISTRADOR y RRHH. Regla: todo rol que puede ver su
-- propia asistencia (READ_ASISTENCIAS_SELF) tambien puede ver su propio horario.
-- Idempotente; falla ruidosamente si algun rol con READ_ASISTENCIAS_SELF queda sin READ_HORARIOS_SELF.

DO $$
DECLARE
    v_horarios_id   BIGINT;
    v_asistencia_id BIGINT;
    v_faltantes     TEXT;
BEGIN
    SELECT id INTO v_horarios_id FROM permisos WHERE nombre = 'READ_HORARIOS_SELF';
    IF v_horarios_id IS NULL THEN
        RAISE EXCEPTION 'V73: falta el permiso canonico READ_HORARIOS_SELF';
    END IF;

    SELECT id INTO v_asistencia_id FROM permisos WHERE nombre = 'READ_ASISTENCIAS_SELF';
    IF v_asistencia_id IS NULL THEN
        RAISE EXCEPTION 'V73: falta el permiso canonico READ_ASISTENCIAS_SELF';
    END IF;

    INSERT INTO rol_permiso (rol_id, permiso_id)
    SELECT rp.rol_id, v_horarios_id
      FROM rol_permiso rp
     WHERE rp.permiso_id = v_asistencia_id
    ON CONFLICT (rol_id, permiso_id) DO NOTHING;

    SELECT string_agg(r.nombre, ', ' ORDER BY r.nombre)
      INTO v_faltantes
      FROM rol_permiso rp
      JOIN roles r ON r.id = rp.rol_id
     WHERE rp.permiso_id = v_asistencia_id
       AND NOT EXISTS (
           SELECT 1 FROM rol_permiso x
            WHERE x.rol_id = rp.rol_id AND x.permiso_id = v_horarios_id
       );

    IF v_faltantes IS NOT NULL THEN
        RAISE EXCEPTION 'V73: roles sin READ_HORARIOS_SELF tras el grant: %', v_faltantes;
    END IF;
END $$;
