-- Simplificacion deliberada para este MVP: una nota de credito siempre anula
-- la factura completa (no hay anulaciones/ajustes parciales). Tampoco se
-- transmite como su propio DTE ante Hacienda (codigo 05) -- es un registro
-- interno mientras no haya integracion real (ver EmisorDTE).
CREATE TABLE notas_credito (
    id           UUID PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenants(id),
    factura_id   UUID NOT NULL REFERENCES facturas(id),
    motivo       VARCHAR(500) NOT NULL,
    monto        NUMERIC(10,2) NOT NULL,
    creado_en    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_notas_credito_monto CHECK (monto > 0)
);

CREATE INDEX idx_notas_credito_tenant_id ON notas_credito(tenant_id);
CREATE INDEX idx_notas_credito_factura_id ON notas_credito(factura_id);

ALTER TABLE notas_credito ENABLE ROW LEVEL SECURITY;
ALTER TABLE notas_credito FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_notas_credito ON notas_credito
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
