-- ============================================================
-- V6 - Estado PAGADO de las planillas partidas por empresa (reworks/62.AddPersonaEmpleoMultiempresa.md)
--
-- Regla de la app (PagoService.recalcularEstadoPlanilla): una planilla pasa a PAGADO cuando
-- todos sus empleados tienen pago registrado en el periodo. Antes del split (V5) la regla se
-- evaluaba sobre la planilla global; al partirla, alguna empresa puede quedar con todos sus
-- empleados pagados y sin estado PAGADO (ej. ALBRU Nov-2026). Se aplica la regla a todas.
--
-- SQL portable (Postgres y H2). Planillas sin empleados no se tocan.
-- ============================================================

UPDATE planilla_general
   SET estado = 'PAGADO'
 WHERE estado <> 'PAGADO'
   AND EXISTS (SELECT 1 FROM planilla_empleado pe
                WHERE pe.id_planilla_general = planilla_general.id)
   AND NOT EXISTS (SELECT 1
                     FROM planilla_empleado pe
                    WHERE pe.id_planilla_general = planilla_general.id
                      AND NOT EXISTS (SELECT 1
                                        FROM pago_empleado p
                                       WHERE p.id_empleado = pe.id_empleado
                                         AND p.anio = planilla_general.anio
                                         AND p.mes = planilla_general.mes));
