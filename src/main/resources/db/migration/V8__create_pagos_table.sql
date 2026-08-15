CREATE TABLE pagos (
    id                    UUID PRIMARY KEY,
    tenant_id             UUID NOT NULL REFERENCES tenants(id),
    suscripcion_id        UUID NOT NULL REFERENCES suscripciones(id),
    monto                 NUMERIC(10,2) NOT NULL,
    metodo                VARCHAR(30) NOT NULL,
    estado                VARCHAR(20) NOT NULL,
    referencia_pasarela   VARCHAR(255),
    creado_en             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_pagos_estado CHECK (estado IN ('EXITOSO', 'FALLIDO'))
);

CREATE INDEX idx_pagos_tenant_id ON pagos(tenant_id);
CREATE INDEX idx_pagos_suscripcion_id ON pagos(suscripcion_id);

ALTER TABLE pagos ENABLE ROW LEVEL SECURITY;
ALTER TABLE pagos FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_pagos ON pagos
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
