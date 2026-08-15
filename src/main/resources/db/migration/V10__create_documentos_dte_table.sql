CREATE TABLE documentos_dte (
    id                  UUID PRIMARY KEY,
    tenant_id           UUID NOT NULL REFERENCES tenants(id),
    factura_id          UUID NOT NULL UNIQUE REFERENCES facturas(id),
    codigo_generacion   VARCHAR(36) NOT NULL,
    numero_control      VARCHAR(50) NOT NULL,
    sello_recepcion     VARCHAR(255),
    estado              VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
    ambiente            VARCHAR(2) NOT NULL DEFAULT '00',
    json_enviado        TEXT,
    json_respuesta      TEXT,
    creado_en           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_documentos_dte_estado CHECK (estado IN ('PENDIENTE', 'ACEPTADO', 'RECHAZADO'))
);

CREATE INDEX idx_documentos_dte_tenant_id ON documentos_dte(tenant_id);

ALTER TABLE documentos_dte ENABLE ROW LEVEL SECURITY;
ALTER TABLE documentos_dte FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_documentos_dte ON documentos_dte
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
