CREATE TABLE consultas (
    id            UUID PRIMARY KEY,
    tenant_id     UUID NOT NULL REFERENCES tenants(id),
    cita_id       UUID NOT NULL UNIQUE REFERENCES citas(id),
    notas         TEXT,
    diagnostico   TEXT,
    receta        TEXT,
    creado_en     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_consultas_tenant_id ON consultas(tenant_id);

ALTER TABLE consultas ENABLE ROW LEVEL SECURITY;
ALTER TABLE consultas FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_consultas ON consultas
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
