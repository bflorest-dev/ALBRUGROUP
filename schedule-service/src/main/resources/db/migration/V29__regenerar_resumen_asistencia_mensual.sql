-- Regenera los resumenes mensuales cerrados con el criterio del expediente diario.
--
-- ResumenMensualService.calcular ahora toma falta / tardanza / minutos de tardanza del mismo detalle
-- diario que el drawer de Personal (MetricasAsistenciaResponse): cierre forzado = falta, minutos de
-- tardanza con tolerancia (retraso - (tol - 1)). Ademas, los snapshots ya cerrados no reflejaban los
-- dias no laborables (permisos, feriados) registrados despues del cierre, porque declararlos no
-- recalculaba nada.
--
-- No es cambio de esquema: resumen_asistencia_mensual es un snapshot materializado perezosamente
-- (se recalcula desde los hechos al primer acceso, ver ResumenMensualService.obtener / obtenerBulk).
-- Ningun otro servicio lo consume (planilla usa incidencias), asi que borrarlo es seguro: cada mes
-- pasado se vuelve a materializar con la formula nueva y los hechos actuales cuando RRHH lo consulte.
-- Las filas que aparecieron en produccion despues de la copia local tambien quedan cubiertas: se
-- borran todas.

DELETE FROM resumen_asistencia_mensual;
