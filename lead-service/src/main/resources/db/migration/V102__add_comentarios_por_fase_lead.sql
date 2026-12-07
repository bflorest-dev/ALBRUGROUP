ALTER TABLE lead
    ADD COLUMN IF NOT EXISTS comentario_preventa TEXT,
    ADD COLUMN IF NOT EXISTS comentario_validaciones TEXT,
    ADD COLUMN IF NOT EXISTS comentario_seguimiento TEXT;

-- La reconstruccion depende de todos los eventos de tipificacion. Un evento huérfano impediría
-- saber a qué lead pertenecía el comentario y no debe quedar oculto durante el backfill.
DO $$
DECLARE
    cantidad BIGINT;
BEGIN
    SELECT COUNT(*)
      INTO cantidad
      FROM evento e
      LEFT JOIN lead l ON l.id = e.id_lead
     WHERE e.accion = 'TIPIFICACION'
       AND l.id IS NULL;

    IF cantidad > 0 THEN
        RAISE EXCEPTION 'V102 no puede reconstruir % eventos TIPIFICACION sin lead asociado', cantidad;
    END IF;
END $$;

CREATE TEMP TABLE _lead_comentarios_por_fase (
    id_lead BIGINT PRIMARY KEY,
    comentario_global TEXT,
    comentario_preventa TEXT,
    comentario_validaciones TEXT,
    comentario_seguimiento TEXT
) ON COMMIT DROP;

-- Replay historico en el mismo orden en que se aplicaron las tipificaciones. Evento.etapa es la
-- etapa previa a la tipificacion. Para los eventos informativos de GTR, que se registran como
-- PREVENTA aunque el lead permanezca en otra etapa, se conserva la etapa simulada y no se muta
-- el codigo previo. Si falta la metadata necesaria para reconstruir una transicion, se aborta.
DO $$
DECLARE
    lead_row RECORD;
    evento_row RECORD;
    subtipificacion_resultado_etapa TEXT;
    etapa_simulada TEXT;
    codigo_tipificacion_previo TEXT;
    comentario_global TEXT;
    comentario_preventa TEXT;
    comentario_validaciones TEXT;
    comentario_seguimiento TEXT;
    evento_informativo BOOLEAN;
BEGIN
    FOR lead_row IN
        SELECT l.id
          FROM lead l
         WHERE EXISTS (
             SELECT 1
               FROM evento e
              WHERE e.id_lead = l.id
                AND e.accion = 'TIPIFICACION'
         )
         ORDER BY l.id
    LOOP
        etapa_simulada := NULL;
        codigo_tipificacion_previo := NULL;
        comentario_global := NULL;
        comentario_preventa := NULL;
        comentario_validaciones := NULL;
        comentario_seguimiento := NULL;

        FOR evento_row IN
            SELECT e.*
              FROM evento e
             WHERE e.id_lead = lead_row.id
               AND e.accion = 'TIPIFICACION'
             ORDER BY e.created_at NULLS FIRST, e.id
        LOOP
            evento_informativo := FALSE;
            IF evento_row.created_at IS NULL THEN
                RAISE EXCEPTION 'V102 no puede ordenar el historial del lead %: evento % sin created_at',
                    lead_row.id, evento_row.id;
            END IF;
            IF evento_row.etapa IS NULL THEN
                RAISE EXCEPTION 'V102 no puede reconstruir el lead %: evento % sin etapa',
                    lead_row.id, evento_row.id;
            END IF;
            IF evento_row.etapa NOT IN ('PREVENTA', 'VENTA', 'POSTVENTA', 'COBRANZA') THEN
                RAISE EXCEPTION 'V102 encontró una etapa no soportada (%) en evento % del lead %',
                    evento_row.etapa, evento_row.id, lead_row.id;
            END IF;

            -- El primer evento fija el estado histórico inicial conocido.
            IF etapa_simulada IS NULL THEN
                etapa_simulada := evento_row.etapa;
            END IF;

            -- Un evento PREVENTA con el lead simulado en otra etapa es una atención GTR informativa:
            -- el comentario se atribuye a la etapa real y no altera la tipificacion previa. Si la
            -- etapa cambia sin que el historial antiguo tenga la metadata de resultado, el propio
            -- Evento.etapa abre un nuevo tramo histórico y el codigo previo queda indeterminado.
            IF evento_row.etapa <> etapa_simulada
               AND evento_row.etapa = 'PREVENTA'
               AND evento_row.rol_actor IN ('ASESOR_GTR', 'SUPERVISOR_GTR') THEN
                evento_informativo := TRUE;
            ELSIF evento_row.etapa <> etapa_simulada THEN
                etapa_simulada := evento_row.etapa;
                codigo_tipificacion_previo := NULL;
            END IF;

            IF evento_row.comentario IS NOT NULL AND BTRIM(evento_row.comentario) <> '' THEN
                comentario_global := evento_row.comentario;

                IF etapa_simulada = 'PREVENTA' THEN
                    comentario_preventa := evento_row.comentario;
                ELSIF etapa_simulada = 'VENTA' THEN
                    IF UPPER(BTRIM(COALESCE(codigo_tipificacion_previo, ''))) IN ('PROGRAMADO', 'INSTALADO') THEN
                        comentario_seguimiento := evento_row.comentario;
                    ELSE
                        comentario_validaciones := evento_row.comentario;
                    END IF;
                END IF;
            END IF;

            -- Los eventos informativos PREVENTA no aplican su resultado. En los demás casos se
            -- reconstruye la etapa destino desde la subtipificacion resultado persistida.
            IF NOT evento_informativo THEN
                subtipificacion_resultado_etapa := NULL;
                IF evento_row.id_subtipificacion_resultado IS NOT NULL THEN
                    SELECT s.etapa_cambio
                      INTO subtipificacion_resultado_etapa
                      FROM subtipificacion s
                     WHERE s.id = evento_row.id_subtipificacion_resultado;
                    IF NOT FOUND THEN
                        RAISE EXCEPTION 'V102 no encuentra la subtipificacion resultado % del evento % del lead %',
                            evento_row.id_subtipificacion_resultado, evento_row.id, lead_row.id;
                    END IF;
                ELSIF NULLIF(BTRIM(COALESCE(evento_row.tipificacion_resultado, '')), '') IS NULL
                  AND NULLIF(BTRIM(COALESCE(evento_row.subtipificacion_resultado, '')), '') IS NULL THEN
                    SELECT s.etapa_cambio
                      INTO subtipificacion_resultado_etapa
                      FROM subtipificacion s
                      JOIN tipificacion t ON t.id = s.tipificacion_id
                      JOIN matriz_tipificacion m ON m.id = t.matriz_id
                     WHERE m.etapa = evento_row.etapa
                       AND t.codigo = evento_row.tipificacion
                       AND s.codigo = evento_row.subtipificacion
                     ORDER BY s.id
                     LIMIT 1;
                ELSIF evento_row.tipificacion_resultado IS DISTINCT FROM evento_row.tipificacion
                   OR evento_row.subtipificacion_resultado IS DISTINCT FROM evento_row.subtipificacion THEN
                    RAISE EXCEPTION 'V102 no puede reconstruir la transicion del lead %: evento % no tiene id de subtipificacion resultado',
                        lead_row.id, evento_row.id;
                ELSE
                    SELECT s.etapa_cambio
                      INTO subtipificacion_resultado_etapa
                      FROM subtipificacion s
                      JOIN tipificacion t ON t.id = s.tipificacion_id
                      JOIN matriz_tipificacion m ON m.id = t.matriz_id
                     WHERE m.etapa = evento_row.etapa
                       AND t.codigo = evento_row.tipificacion
                       AND s.codigo = evento_row.subtipificacion
                     ORDER BY s.id
                     LIMIT 1;
                END IF;

                IF subtipificacion_resultado_etapa IS NOT NULL
                   AND subtipificacion_resultado_etapa <> etapa_simulada THEN
                    etapa_simulada := subtipificacion_resultado_etapa;
                    codigo_tipificacion_previo := NULL;
                ELSE
                    codigo_tipificacion_previo := NULLIF(BTRIM(COALESCE(evento_row.tipificacion_resultado, evento_row.tipificacion)), '');
                END IF;
            END IF;
        END LOOP;

        INSERT INTO _lead_comentarios_por_fase (
            id_lead,
            comentario_global,
            comentario_preventa,
            comentario_validaciones,
            comentario_seguimiento
        ) VALUES (
            lead_row.id,
            comentario_global,
            comentario_preventa,
            comentario_validaciones,
            comentario_seguimiento
        );
    END LOOP;
END $$;

UPDATE lead l
   SET comentario = b.comentario_global,
       comentario_preventa = b.comentario_preventa,
       comentario_validaciones = b.comentario_validaciones,
       comentario_seguimiento = b.comentario_seguimiento
  FROM _lead_comentarios_por_fase b
 WHERE b.id_lead = l.id
   AND b.comentario_global IS NOT NULL;

DO $$
DECLARE
    inconsistencias BIGINT;
BEGIN
    SELECT COUNT(*)
      INTO inconsistencias
      FROM _lead_comentarios_por_fase b
      JOIN lead l ON l.id = b.id_lead
     WHERE (b.comentario_global IS NOT NULL AND l.comentario IS DISTINCT FROM b.comentario_global)
        OR l.comentario_preventa IS DISTINCT FROM b.comentario_preventa
        OR l.comentario_validaciones IS DISTINCT FROM b.comentario_validaciones
        OR l.comentario_seguimiento IS DISTINCT FROM b.comentario_seguimiento;

    IF inconsistencias > 0 THEN
        RAISE EXCEPTION 'V102 detectó % leads con backfill inconsistente', inconsistencias;
    END IF;
END $$;
