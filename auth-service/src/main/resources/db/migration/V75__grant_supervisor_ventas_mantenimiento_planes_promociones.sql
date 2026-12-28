-- SUPERVISOR_VENTAS accede a Mantenimiento (solo Planes y Promociones) acotado a los proveedores
-- de su equipo. El acotamiento lo aplica lead-service (equipo -> equipo_proveedor); aqui solo se
-- otorgan los permisos. READ_PROVEEDORES es seguro: /proveedores ya filtra por equipo.
-- No se otorga CREATE_ADICIONALES: el supervisor solo asocia adicionales existentes a sus planes.
DO $$
DECLARE
    permisos_esperados CONSTANT TEXT[] := ARRAY[
        'READ_PROVEEDORES',
        'READ_PLANES',
        'CREATE_PLANES',
        'UPDATE_PLANES',
        'DELETE_PLANES',
        'READ_ADICIONALES',
        'READ_ZONAS',
        'READ_PROMOCIONES',
        'CREATE_PROMOCIONES',
        'DELETE_PROMOCIONES'
    ];
    faltantes TEXT[];
    v_rol_id BIGINT;
BEGIN
    SELECT id INTO v_rol_id FROM roles WHERE nombre = 'SUPERVISOR_VENTAS';
    IF v_rol_id IS NULL THEN
        RAISE EXCEPTION 'No existe el rol SUPERVISOR_VENTAS';
    END IF;

    SELECT ARRAY_AGG(nombre ORDER BY nombre)
    INTO faltantes
    FROM unnest(permisos_esperados) AS esperado(nombre)
    WHERE NOT EXISTS (SELECT 1 FROM permisos p WHERE p.nombre = esperado.nombre);
    IF faltantes IS NOT NULL THEN
        RAISE EXCEPTION 'Faltan permisos de mantenimiento para SUPERVISOR_VENTAS: %', faltantes;
    END IF;

    INSERT INTO rol_permiso (rol_id, permiso_id)
    SELECT v_rol_id, p.id
    FROM permisos p
    WHERE p.nombre = ANY(permisos_esperados)
    ON CONFLICT (rol_id, permiso_id) DO NOTHING;

    IF (
        SELECT COUNT(*)
        FROM rol_permiso rp
        JOIN permisos p ON p.id = rp.permiso_id
        WHERE rp.rol_id = v_rol_id
          AND p.nombre = ANY(permisos_esperados)
    ) <> cardinality(permisos_esperados) THEN
        RAISE EXCEPTION 'No se pudieron asociar todos los permisos de mantenimiento a SUPERVISOR_VENTAS';
    END IF;
END $$;
