-- ============================================================
-- V69 - Username por dominio de empresa contratista (reworks/62.AddPersonaEmpleoMultiempresa.md)
--
-- No depende del orden de arranque respecto de rrhh-service: en docker-compose rrhh espera a
-- auth, asi que esta migracion puede correr ANTES que rrhh V10. Si dominio_usuario aun no
-- existe, aplica el mismo mapeo que rrhh V10 (pasos 1 y 2): nombre de empresa -> dominio y
-- las 3 empresas pendientes por id + DNI. Cualquier caso no contemplado falla abajo.
--
-- 1. Quita el UNIQUE de usuarios.email: los empleos de una misma persona pueden compartir
--    correo (personal). La identidad unica es el username.
-- 2. username = <prefijo actual> || '@' || dominio de la empresa del empleo.
-- 3. Guarda la traza viejo -> nuevo (aviso en login) y revoca las sesiones de quienes cambian.
-- ============================================================

-- ------------------------------------------------------------
-- 1. UNIQUE de email (el nombre del constraint varia segun como nacio el esquema)
-- ------------------------------------------------------------
DO $$
DECLARE
    v_constraint TEXT;
BEGIN
    FOR v_constraint IN
        SELECT con.conname
          FROM pg_constraint con
          JOIN pg_class rel ON rel.oid = con.conrelid
         WHERE rel.relname = 'usuarios'
           AND con.contype = 'u'
           AND array_length(con.conkey, 1) = 1
           AND con.conkey[1] = (SELECT attnum FROM pg_attribute
                                 WHERE attrelid = rel.oid AND attname = 'email')
    LOOP
        EXECUTE format('ALTER TABLE usuarios DROP CONSTRAINT %I', v_constraint);
    END LOOP;
END $$;

CREATE INDEX IF NOT EXISTS idx_usuarios_email ON usuarios (email);

-- ------------------------------------------------------------
-- 2. Dominio de cada usuario segun la empresa de su empleo (rrhh_db via dblink)
-- ------------------------------------------------------------
CREATE EXTENSION IF NOT EXISTS dblink;

CREATE TEMP TABLE tmp_dominio_empleo (
    empleado_id     BIGINT,
    dominio_usuario VARCHAR
) ON COMMIT DROP;

DO $$
BEGIN
    IF EXISTS (SELECT 1
                 FROM dblink('dbname=rrhh_db',
                             $q$SELECT 1 FROM information_schema.columns
                                 WHERE table_schema = 'public' AND table_name = 'empresa_contratista'
                                   AND column_name = 'dominio_usuario'$q$) AS c(existe INT)) THEN
        INSERT INTO tmp_dominio_empleo (empleado_id, dominio_usuario)
        SELECT empleado_id, dominio_usuario
          FROM dblink(
                'dbname=rrhh_db',
                $sql$
                    SELECT e.id, ec.dominio_usuario
                      FROM empleados e
                      JOIN empresa_contratista ec ON ec.id = e.empresa_contratista_id
                $sql$
               ) AS t(empleado_id BIGINT, dominio_usuario VARCHAR);
    ELSE
        -- Espejo de rrhh V10 pasos 1-2 (mantener sincronizado si se edita alguno de los dos).
        INSERT INTO tmp_dominio_empleo (empleado_id, dominio_usuario)
        SELECT empleado_id, dominio_usuario
          FROM dblink(
                'dbname=rrhh_db',
                $sql$
                    SELECT e.id,
                           CASE UPPER(TRIM(ec.nombre))
                               WHEN 'ALBRU'  THEN 'albru.pe'
                               WHEN 'RUNA'   THEN 'runa.pe'
                               WHEN 'LYBTEL' THEN 'lybtel.pe'
                           END
                      FROM empleados e
                      JOIN empresa_contratista ec
                        ON ec.id = e.empresa_contratista_id
                        OR (e.empresa_contratista_id IS NULL AND (
                               (e.id = 950010 AND e.numero_documento = '61177842' AND UPPER(ec.nombre) = 'RUNA')
                            OR (e.id = 950035 AND e.numero_documento = '75413802' AND UPPER(ec.nombre) = 'ALBRU')
                            OR (e.id = 950045 AND e.numero_documento = '72048204' AND UPPER(ec.nombre) = 'ALBRU')))
                $sql$
               ) AS t(empleado_id BIGINT, dominio_usuario VARCHAR);
    END IF;
END $$;

CREATE TEMP TABLE tmp_username_nuevo ON COMMIT DROP AS
SELECT u.id AS usuario_id,
       u.username AS username_anterior,
       split_part(u.username, '@', 1) || '@' || d.dominio_usuario AS username_nuevo
  FROM usuarios u
  LEFT JOIN tmp_dominio_empleo d ON d.empleado_id = u.empleado_id;

DO $$
DECLARE
    v_sin_dominio TEXT;
    v_colisiones  TEXT;
BEGIN
    IF (SELECT COUNT(*) FROM tmp_dominio_empleo) = 0 THEN
        RAISE EXCEPTION 'V69: rrhh_db no devolvio empleos con dominio. Aplicar primero rrhh-service V10.';
    END IF;

    SELECT string_agg(usuario_id || ':' || username_anterior, ', ')
      INTO v_sin_dominio
      FROM tmp_username_nuevo
     WHERE username_nuevo IS NULL;

    IF v_sin_dominio IS NOT NULL THEN
        RAISE EXCEPTION 'V69: usuarios sin empleo/dominio en rrhh_db (usuario:username): %', v_sin_dominio;
    END IF;

    SELECT string_agg(username_nuevo, ', ')
      INTO v_colisiones
      FROM (SELECT username_nuevo FROM tmp_username_nuevo GROUP BY 1 HAVING COUNT(*) > 1) c;

    IF v_colisiones IS NOT NULL THEN
        RAISE EXCEPTION 'V69: el nuevo username colisiona: %', v_colisiones;
    END IF;
END $$;

-- ------------------------------------------------------------
-- 3. Traza, actualizacion y revocacion de sesiones (solo quienes cambian)
-- ------------------------------------------------------------
CREATE TABLE usuario_username_dominio_migracion (
    usuario_id        BIGINT PRIMARY KEY REFERENCES usuarios (id),
    username_anterior VARCHAR(255) NOT NULL,
    username_nuevo    VARCHAR(255) NOT NULL,
    migrated_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_uudm_username_anterior ON usuario_username_dominio_migracion (LOWER(username_anterior));

INSERT INTO usuario_username_dominio_migracion (usuario_id, username_anterior, username_nuevo)
SELECT usuario_id, username_anterior, username_nuevo
  FROM tmp_username_nuevo
 WHERE username_nuevo <> username_anterior;

UPDATE refresh_tokens rt
   SET revoked_at = NOW()
  FROM usuario_username_dominio_migracion m
 WHERE rt.usuario_id = m.usuario_id
   AND rt.revoked_at IS NULL;

UPDATE usuarios u
   SET username = t.username_nuevo
  FROM tmp_username_nuevo t
 WHERE t.usuario_id = u.id
   AND t.username_nuevo <> u.username;

-- Validacion final: todo usuario con empleo queda con el dominio de su empresa.
DO $$
DECLARE
    v_mal TEXT;
BEGIN
    SELECT string_agg(u.username, ', ')
      INTO v_mal
      FROM usuarios u
      JOIN tmp_dominio_empleo d ON d.empleado_id = u.empleado_id
     WHERE split_part(u.username, '@', 2) <> d.dominio_usuario;

    IF v_mal IS NOT NULL THEN
        RAISE EXCEPTION 'V69: usuarios con dominio distinto al de su empresa: %', v_mal;
    END IF;
END $$;
