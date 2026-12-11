-- ============================================================
-- V28 - Mapa empleo -> persona (reworks/62.AddPersonaEmpleoMultiempresa.md)
--
-- Una persona puede tener varios empleos (empleadoId), uno por empresa contratista.
-- schedule-service sigue trabajando por empleadoId; este mapa solo sirve para validar
-- que los horarios de los empleos de una misma persona no se crucen.
--
-- No depende del orden de arranque respecto de rrhh-service: en docker-compose rrhh espera a
-- schedule, asi que esta migracion puede correr ANTES que rrhh V10. Si empleados.persona_id
-- aun no existe, usa id_persona = id_empleado, que es exactamente lo que rrhh V10 hace
-- (persona.id = empleados.id, 1:1, sin fusiones).
-- Lo mantiene al dia rrhh-service en cada sincronizacion de contrato.
-- ============================================================

CREATE TABLE empleado_persona (
    id_empleado BIGINT PRIMARY KEY,
    id_persona  BIGINT NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_empleado_persona_persona ON empleado_persona (id_persona);

DO $$
DECLARE
    v_sin_mapa TEXT;
BEGIN
    -- Base sin rrhh_db en el mismo servidor (ej. Testcontainers): solo es valido si schedule
    -- no tiene datos que mapear. Si los tiene, fallar ruidosamente.
    IF NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'rrhh_db') THEN
        IF EXISTS (SELECT 1 FROM horario) OR EXISTS (SELECT 1 FROM asistencia)
           OR EXISTS (SELECT 1 FROM resumen_asistencia_mensual) THEN
            RAISE EXCEPTION 'V28: no existe rrhh_db en este servidor y schedule tiene datos: no se puede construir empleado_persona.';
        END IF;
        RAISE NOTICE 'V28: sin rrhh_db y sin datos; empleado_persona nace vacia.';
        RETURN;
    END IF;

    CREATE EXTENSION IF NOT EXISTS dblink;

    IF EXISTS (SELECT 1
                 FROM dblink('dbname=rrhh_db',
                             $q$SELECT 1 FROM information_schema.columns
                                 WHERE table_schema = 'public' AND table_name = 'empleados'
                                   AND column_name = 'persona_id'$q$) AS c(existe INT)) THEN
        INSERT INTO empleado_persona (id_empleado, id_persona)
        SELECT id_empleado, id_persona
          FROM dblink('dbname=rrhh_db', 'SELECT id, persona_id FROM empleados')
               AS t(id_empleado BIGINT, id_persona BIGINT);
    ELSE
        -- rrhh V10 aun no corrio: la persona de cada empleo existente sera la de su mismo id.
        INSERT INTO empleado_persona (id_empleado, id_persona)
        SELECT id_empleado, id_empleado
          FROM dblink('dbname=rrhh_db', 'SELECT id FROM empleados')
               AS t(id_empleado BIGINT);
    END IF;

    IF (SELECT COUNT(*) FROM empleado_persona) = 0 THEN
        RAISE EXCEPTION 'V28: rrhh_db no devolvio empleos.';
    END IF;

    IF EXISTS (SELECT 1 FROM empleado_persona WHERE id_persona IS NULL) THEN
        RAISE EXCEPTION 'V28: hay empleos sin persona en rrhh_db.';
    END IF;

    SELECT string_agg(id_empleado::TEXT, ', ' ORDER BY id_empleado)
      INTO v_sin_mapa
      FROM (
            SELECT id_empleado FROM horario
            UNION SELECT id_empleado FROM asistencia
            UNION SELECT id_empleado FROM resumen_asistencia_mensual
           ) usados
     WHERE id_empleado NOT IN (SELECT id_empleado FROM empleado_persona);

    IF v_sin_mapa IS NOT NULL THEN
        RAISE EXCEPTION 'V28: id_empleado usados en schedule sin empleo en rrhh_db: %', v_sin_mapa;
    END IF;
END $$;
