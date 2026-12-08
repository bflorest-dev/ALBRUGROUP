-- V68: habilita a ADMINISTRADOR para operar las vistas de Supervisión,
-- Reclutamiento y Capacitación sin modificar los permisos de los roles operativos.

DO $$
DECLARE
    v_admin_id BIGINT;
BEGIN
    IF (SELECT COUNT(*)
        FROM roles
        WHERE nombre IN (
            'ADMINISTRADOR',
            'SUPERVISOR_RECLUTAMIENTO',
            'RECLUTADOR',
            'CAPACITADOR'
        )) <> 4 THEN
        RAISE EXCEPTION 'Se esperaban exactamente los cuatro roles de reclutamiento y ADMINISTRADOR';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM (VALUES
            ('CLOSE_POSTULACIONES', 'POSTULACION', 'CLOSE'),
            ('READ_POSTULACIONES_SUPERVISOR', 'POSTULACION', 'READ_SUPERVISOR'),
            ('UPDATE_DATOS_POSTULANTE', 'POSTULANTE', 'UPDATE'),
            ('UPDATE_RESULTADOS_CAPACITACION', 'GRUPO_CAPACITACION', 'UPDATE_RESULT'),
            ('UPDATE_ASISTENCIAS_CAPACITACION', 'GRUPO_CAPACITACION', 'UPDATE_ATTENDANCE')
        ) AS expected(nombre, recurso, accion)
        WHERE (
            SELECT COUNT(*)
            FROM permisos p
            WHERE p.nombre = expected.nombre
              AND p.recurso = expected.recurso
              AND p.accion = expected.accion
        ) <> 1
    ) THEN
        RAISE EXCEPTION 'Uno o más permisos de reclutamiento no existen o no tienen la definición canónica';
    END IF;

    SELECT id INTO v_admin_id
    FROM roles
    WHERE nombre = 'ADMINISTRADOR';

    INSERT INTO rol_permiso (rol_id, permiso_id)
    SELECT v_admin_id, p.id
    FROM permisos p
    JOIN (VALUES
        ('CLOSE_POSTULACIONES', 'POSTULACION', 'CLOSE'),
        ('READ_POSTULACIONES_SUPERVISOR', 'POSTULACION', 'READ_SUPERVISOR'),
        ('UPDATE_DATOS_POSTULANTE', 'POSTULANTE', 'UPDATE'),
        ('UPDATE_RESULTADOS_CAPACITACION', 'GRUPO_CAPACITACION', 'UPDATE_RESULT'),
        ('UPDATE_ASISTENCIAS_CAPACITACION', 'GRUPO_CAPACITACION', 'UPDATE_ATTENDANCE')
    ) AS expected(nombre, recurso, accion)
      ON p.nombre = expected.nombre
     AND p.recurso = expected.recurso
     AND p.accion = expected.accion
    ON CONFLICT (rol_id, permiso_id) DO NOTHING;

    IF (
        SELECT COUNT(*)
        FROM rol_permiso rp
        JOIN permisos p ON p.id = rp.permiso_id
        WHERE rp.rol_id = v_admin_id
          AND (p.nombre, p.recurso, p.accion) IN (
              ('CLOSE_POSTULACIONES', 'POSTULACION', 'CLOSE'),
              ('READ_POSTULACIONES_SUPERVISOR', 'POSTULACION', 'READ_SUPERVISOR'),
              ('UPDATE_DATOS_POSTULANTE', 'POSTULANTE', 'UPDATE'),
              ('UPDATE_RESULTADOS_CAPACITACION', 'GRUPO_CAPACITACION', 'UPDATE_RESULT'),
              ('UPDATE_ASISTENCIAS_CAPACITACION', 'GRUPO_CAPACITACION', 'UPDATE_ATTENDANCE')
          )
    ) <> 5 THEN
        RAISE EXCEPTION 'ADMINISTRADOR no quedo asociado exactamente a los cinco permisos de reclutamiento';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM (VALUES
            ('CLOSE_POSTULACIONES'),
            ('READ_POSTULACIONES_SUPERVISOR'),
            ('UPDATE_DATOS_POSTULANTE'),
            ('UPDATE_RESULTADOS_CAPACITACION'),
            ('UPDATE_ASISTENCIAS_CAPACITACION')
        ) AS expected(nombre)
        WHERE (
            SELECT COUNT(*)
            FROM rol_permiso rp
            JOIN permisos p ON p.id = rp.permiso_id
            WHERE rp.rol_id = v_admin_id
              AND p.nombre = expected.nombre
        ) <> 1
    ) THEN
        RAISE EXCEPTION 'Existe una relacion faltante o duplicada para ADMINISTRADOR';
    END IF;
END $$;
