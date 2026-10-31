-- Quien vio o cambio cada expediente (datos de salud: CLAUDE.md seccion 8 y
-- LPDP). Solo se agrega: la aplicacion no puede editar ni borrar registros.
CREATE TABLE auditoria (
    id              BIGSERIAL PRIMARY KEY,
    tenant_id       UUID NOT NULL REFERENCES tenants(id),
    usuario_id      UUID,
    usuario_nombre  VARCHAR(255),
    accion          VARCHAR(20) NOT NULL,
    entidad         VARCHAR(30) NOT NULL,
    entidad_id      UUID,
    paciente_id     UUID,
    detalle         VARCHAR(255),
    ip              VARCHAR(64),
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_auditoria_tenant_fecha ON auditoria(tenant_id, creado_en DESC);
CREATE INDEX idx_auditoria_paciente ON auditoria(paciente_id, creado_en DESC);

ALTER TABLE auditoria ENABLE ROW LEVEL SECURITY;
ALTER TABLE auditoria FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_auditoria ON auditoria
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

-- el rol de la aplicacion (V22) solo puede leer y agregar
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'goram_app') THEN
        REVOKE UPDATE, DELETE, TRUNCATE ON auditoria FROM goram_app;
        GRANT SELECT, INSERT ON auditoria TO goram_app;
        GRANT USAGE, SELECT ON SEQUENCE auditoria_id_seq TO goram_app;
    END IF;
END $$;
