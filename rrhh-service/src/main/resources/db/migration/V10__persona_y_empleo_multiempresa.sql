-- ============================================================
-- V10 - Persona + Empleo multiempresa (reworks/62.AddPersonaEmpleoMultiempresa.md)
--
-- `empleados` pasa a representar el EMPLEO (persona x empresa contratista).
-- La identidad (DNI y datos personales) se mueve a la nueva tabla `persona`.
-- Las columnas personales viejas de `empleados` se MANTIENEN sin uso hasta la
-- Fase 5 (limpieza); las filas nuevas las dejan en NULL.
-- ============================================================

-- ------------------------------------------------------------
-- 1. Dominio de usuario por empresa contratista
-- ------------------------------------------------------------
ALTER TABLE empresa_contratista ADD COLUMN dominio_usuario VARCHAR(100);

UPDATE empresa_contratista SET dominio_usuario = 'albru.pe'  WHERE UPPER(TRIM(nombre)) = 'ALBRU';
UPDATE empresa_contratista SET dominio_usuario = 'runa.pe'   WHERE UPPER(TRIM(nombre)) = 'RUNA';
UPDATE empresa_contratista SET dominio_usuario = 'lybtel.pe' WHERE UPPER(TRIM(nombre)) = 'LYBTEL';

DO $$
DECLARE
    v_sin_dominio TEXT;
BEGIN
    SELECT string_agg(id || ':' || COALESCE(nombre, '<null>'), ', ')
      INTO v_sin_dominio
      FROM empresa_contratista
     WHERE dominio_usuario IS NULL;

    IF v_sin_dominio IS NOT NULL THEN
        RAISE EXCEPTION 'V10: empresas contratistas sin dominio_usuario definido: %. Agregar su dominio a esta migracion.', v_sin_dominio;
    END IF;
END $$;

ALTER TABLE empresa_contratista ALTER COLUMN dominio_usuario SET NOT NULL;
ALTER TABLE empresa_contratista ADD CONSTRAINT uk_empresa_contratista_dominio UNIQUE (dominio_usuario);

-- ------------------------------------------------------------
-- 2. Empleados sin empresa: asignacion decidida por el usuario (2026-12-10)
--    Se valida id + documento y solo si aun no tienen empresa.
-- ------------------------------------------------------------
UPDATE empleados e
   SET empresa_contratista_id = ec.id
  FROM empresa_contratista ec
 WHERE e.empresa_contratista_id IS NULL
   AND (
        (e.id = 950010 AND e.numero_documento = '61177842' AND UPPER(ec.nombre) = 'RUNA')
     OR (e.id = 950035 AND e.numero_documento = '75413802' AND UPPER(ec.nombre) = 'ALBRU')
     OR (e.id = 950045 AND e.numero_documento = '72048204' AND UPPER(ec.nombre) = 'ALBRU')
   );

DO $$
DECLARE
    v_sin_empresa TEXT;
BEGIN
    SELECT string_agg(id::TEXT, ', ' ORDER BY id)
      INTO v_sin_empresa
      FROM empleados
     WHERE empresa_contratista_id IS NULL;

    IF v_sin_empresa IS NOT NULL THEN
        RAISE EXCEPTION 'V10: empleados sin empresa contratista (ids: %). Definir su empresa antes de migrar.', v_sin_empresa;
    END IF;
END $$;

ALTER TABLE empleados ALTER COLUMN empresa_contratista_id SET NOT NULL;

-- ------------------------------------------------------------
-- 3. Tabla persona
-- ------------------------------------------------------------
CREATE TABLE persona (
    id               BIGSERIAL PRIMARY KEY,
    tipo_documento   VARCHAR(255),
    numero_documento VARCHAR(255) NOT NULL,
    nombres          VARCHAR(255),
    apellidos        VARCHAR(255),
    nacionalidad     VARCHAR(255),
    fecha_nacimiento DATE,
    estado_civil     VARCHAR(255),
    tiene_hijos      BOOLEAN,
    celular_personal VARCHAR(255),
    correo_personal  VARCHAR(255),
    distrito         VARCHAR(255),
    direccion        VARCHAR(255),
    lista_negra      BOOLEAN NOT NULL DEFAULT FALSE,
    created_at       TIMESTAMP WITH TIME ZONE,
    updated_at       TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_persona_numero_documento UNIQUE (numero_documento),
    CONSTRAINT uk_persona_celular_personal UNIQUE (celular_personal),
    CONSTRAINT uk_persona_correo_personal  UNIQUE (correo_personal)
);

-- ------------------------------------------------------------
-- 4. Backfill 1:1 (persona.id = empleados.id). Sin fusiones.
-- ------------------------------------------------------------
DO $$
DECLARE
    v_sin_dni TEXT;
BEGIN
    SELECT string_agg(id::TEXT, ', ' ORDER BY id)
      INTO v_sin_dni
      FROM empleados
     WHERE numero_documento IS NULL OR TRIM(numero_documento) = '';

    IF v_sin_dni IS NOT NULL THEN
        RAISE EXCEPTION 'V10: empleados sin numero_documento (ids: %). No se puede crear su persona.', v_sin_dni;
    END IF;
END $$;

INSERT INTO persona (id, tipo_documento, numero_documento, nombres, apellidos, nacionalidad,
                     fecha_nacimiento, estado_civil, tiene_hijos, celular_personal, correo_personal,
                     distrito, direccion, lista_negra, created_at, updated_at)
SELECT id, tipo_documento, TRIM(numero_documento), nombres, apellidos, nacionalidad,
       fecha_nacimiento, estado_civil, tiene_hijos, celular_personal, correo_personal,
       distrito, direccion, COALESCE(lista_negra, FALSE), created_at, updated_at
  FROM empleados;

SELECT setval(pg_get_serial_sequence('persona', 'id'), GREATEST((SELECT COALESCE(MAX(id), 0) FROM persona), 1));

ALTER TABLE empleados ADD COLUMN persona_id BIGINT;
UPDATE empleados SET persona_id = id;

DO $$
DECLARE
    v_empleados BIGINT;
    v_personas  BIGINT;
    v_sin_persona BIGINT;
BEGIN
    SELECT COUNT(*) INTO v_empleados FROM empleados;
    SELECT COUNT(*) INTO v_personas FROM persona;
    SELECT COUNT(*) INTO v_sin_persona FROM empleados WHERE persona_id IS NULL;

    IF v_empleados <> v_personas OR v_sin_persona > 0 THEN
        RAISE EXCEPTION 'V10: backfill de persona inconsistente (empleados=%, personas=%, sin persona=%)',
            v_empleados, v_personas, v_sin_persona;
    END IF;
END $$;

ALTER TABLE empleados ALTER COLUMN persona_id SET NOT NULL;
ALTER TABLE empleados ADD CONSTRAINT fk_empleados_persona FOREIGN KEY (persona_id) REFERENCES persona (id);
ALTER TABLE empleados ADD CONSTRAINT uk_empleado_persona_empresa UNIQUE (persona_id, empresa_contratista_id);
CREATE INDEX idx_empleados_persona ON empleados (persona_id);
