CREATE TABLE suscripciones (
    id                    UUID PRIMARY KEY,
    tenant_id             UUID NOT NULL UNIQUE REFERENCES tenants(id),
    plan_id               UUID NOT NULL REFERENCES planes(id),
    estado                VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE_PAGO',
    fecha_inicio          TIMESTAMPTZ NOT NULL DEFAULT now(),
    proxima_fecha_cobro   TIMESTAMPTZ NOT NULL,
    creado_en             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_suscripciones_estado CHECK (estado IN ('ACTIVA', 'PENDIENTE_PAGO', 'SUSPENDIDA', 'CANCELADA'))
);

CREATE INDEX idx_suscripciones_tenant_id ON suscripciones(tenant_id);
CREATE INDEX idx_suscripciones_proxima_cobro ON suscripciones(proxima_fecha_cobro)
    WHERE estado IN ('ACTIVA', 'PENDIENTE_PAGO');

ALTER TABLE suscripciones ENABLE ROW LEVEL SECURITY;
ALTER TABLE suscripciones FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_suscripciones ON suscripciones
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
