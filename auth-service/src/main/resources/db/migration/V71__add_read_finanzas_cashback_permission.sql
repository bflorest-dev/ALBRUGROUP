-- V71: permiso para ver el cashback de preventa en Finanzas de campañas (Gasto Cashback, Gasto Total y el
-- Costo por Venta que lo usa). Separado de READ_DASHBOARD_FINANCIERO para que COMMUNITY lo vea en Finanzas
-- sin obtener acceso al dashboard financiero.

DO $$
DECLARE
    v_permiso_id BIGINT;
    v_role_names TEXT[] := ARRAY['ADMINISTRADOR', 'COMMUNITY'];
    v_role_name  TEXT;
    v_role_id    BIGINT;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM permisos WHERE nombre = 'READ_FINANZAS_CASHBACK') THEN
        INSERT INTO permisos (nombre, descripcion, recurso, accion)
        VALUES (
            'READ_FINANZAS_CASHBACK',
            'Puede ver el gasto de cashback de preventa y el gasto total en Finanzas de campañas',
            'FINANZAS',
            'READ_CASHBACK'
        );
    END IF;

    SELECT id INTO v_permiso_id FROM permisos WHERE nombre = 'READ_FINANZAS_CASHBACK';

    FOREACH v_role_name IN ARRAY v_role_names LOOP
        SELECT id INTO v_role_id FROM roles WHERE nombre = v_role_name;
        IF v_role_id IS NULL THEN
            RAISE EXCEPTION 'V71: rol % no encontrado', v_role_name;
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
        RAISE EXCEPTION 'V71: READ_FINANZAS_CASHBACK no quedo asignado a ADMINISTRADOR y COMMUNITY';
    END IF;
END $$;
