-- V5 para H2 (tests / arranque sin Postgres): solo esquema. La particion de planillas
-- historicas vive en db/vendor/postgresql/V5__planilla_por_empresa.sql.
-- Una base H2 nace vacia, asi que no hay datos que partir.
ALTER TABLE planilla_general ADD COLUMN id_empresa_contratista BIGINT NOT NULL;
ALTER TABLE planilla_general ADD COLUMN empresa_contratista VARCHAR(255);
ALTER TABLE planilla_general DROP CONSTRAINT uk_planilla_general_periodo_tipo;
ALTER TABLE planilla_general ADD CONSTRAINT uk_planilla_general_periodo_tipo_empresa
    UNIQUE (anio, mes, tipo_planilla, id_empresa_contratista);
CREATE INDEX idx_planilla_general_periodo ON planilla_general (anio, mes, tipo_planilla);
