-- V74: "Mi comision" del asesor de ventas (GET /leads/comisiones/mi-comision/{mensual|semanal}).
-- Self-scoped por token: el asesor solo ve SU calculo de Comision Mensual y Comision Semanal, sin
-- acceso a los tabs de admin (READ_POSTVENTA_GESTION_MENSUAL / READ_DASHBOARD_VENTA). OJT no comisiona.
-- Idempotente; falla ruidosamente si el rol no existe o el permiso no queda asignado.

DO $$
DECLARE
    v_permiso_id BIGINT;
    v_role_id    BIGINT;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM permisos WHERE nombre = 'READ_COMISION_SELF') THEN
        INSERT INTO permisos (nombre, descripcion, recurso, accion)
        VALUES (
            'READ_COMISION_SELF',
            'Puede ver el calculo de su propia comision mensual y semanal',
            'COMISION',
            'READ_SELF'
        );
    END IF;

    SELECT id INTO v_permiso_id FROM permisos WHERE nombre = 'READ_COMISION_SELF';

    SELECT id INTO v_role_id FROM roles WHERE nombre = 'ASESOR_VENTAS';
    IF v_role_id IS NULL THEN
        RAISE EXCEPTION 'V74: rol ASESOR_VENTAS no encontrado';
    END IF;

    INSERT INTO rol_permiso (rol_id, permiso_id)
    VALUES (v_role_id, v_permiso_id)
    ON CONFLICT (rol_id, permiso_id) DO NOTHING;

    IF NOT EXISTS (
        SELECT 1 FROM rol_permiso WHERE rol_id = v_role_id AND permiso_id = v_permiso_id
    ) THEN
        RAISE EXCEPTION 'V74: READ_COMISION_SELF no quedo asignado a ASESOR_VENTAS';
    END IF;
END $$;
