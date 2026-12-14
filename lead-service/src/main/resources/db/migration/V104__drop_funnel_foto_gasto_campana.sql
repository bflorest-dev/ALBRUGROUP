-- Plan reworks/63, Fase 5: Finanzas calcula contactos, preventas y ventas en vivo desde evento
-- (FinanzasCampanaQueryRepository). Estas columnas eran la foto congelada al registrar el gasto y ya no
-- se leen. Sin IF EXISTS a proposito: si alguna ya no esta, la migracion debe fallar ruidosamente.
-- Respaldo: pg_dump de produccion previo al deploy.
ALTER TABLE gasto_campana
    DROP COLUMN leads_reales,
    DROP COLUMN cantidad_preventas,
    DROP COLUMN cantidad_ventas;
