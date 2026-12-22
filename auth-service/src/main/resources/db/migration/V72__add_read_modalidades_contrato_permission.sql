-- V72: permiso acotado para leer SOLO la modalidad de contrato por dia (GET /rrhh/contratos/modalidades-mes).
-- Lo usa Comision Semanal/Mensual para saber la cuota de cada asesor. Separado de READ_CONTRATOS para que
-- SUPERVISOR_VENTAS vea la modalidad sin acceder a sueldos ni al resto del contrato.

DO $$
DECLARE
    v_permiso_id BIGINT;
    v_role_names TEXT[] := ARRAY['ADMINISTRADOR', 'SUPERVISOR_VENTAS'];
    v_role_name  TEXT;
    v_role_id    BIGINT;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM permisos WHERE nombre = 'READ_MODALIDADES_CONTRATO') THEN
        INSERT INTO permisos (nombre, descripcion, recurso, accion)
        VALUES (
            'READ_MODALIDADES_CONTRATO',
            'Puede ver la modalidad de contrato por dia de los empleados (sin sueldo ni datos del contrato)',
            'CONTRATO',
            'READ_MODALIDAD'
        );
    END IF;

    SELECT id INTO v_permiso_id FROM permisos WHERE nombre = 'READ_MODALIDADES_CONTRATO';

    FOREACH v_role_name IN ARRAY v_role_names LOOP
        SELECT id INTO v_role_id FROM roles WHERE nombre = v_role_name;
        IF v_role_id IS NULL THEN
            RAISE EXCEPTION 'V72: rol % no encontrado', v_role_name;
        END IF;

        INSERT INTO rol_permiso (rol_id, permiso_id)
        VALUES (v_role_id, v_permiso_id)
        ON CONFLICT (rol_id, permiso_id) DO NOTHING;
    END LOOP;

    IF (
        SELECT COUNT(*)
        FROM rol_permiso rp
        JOIN roles r ON r.id = rp.rol_id
        WHERE rp.permiso_id = v_permiso_id
          AND r.nombre = ANY (v_role_names)
    ) <> array_length(v_role_names, 1) THEN
        RAISE EXCEPTION 'V72: READ_MODALIDADES_CONTRATO no quedo asignado a ADMINISTRADOR y SUPERVISOR_VENTAS';
    END IF;
END $$;
