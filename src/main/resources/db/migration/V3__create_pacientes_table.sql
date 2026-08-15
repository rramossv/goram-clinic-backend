CREATE TABLE pacientes (
    id                    UUID PRIMARY KEY,
    tenant_id             UUID NOT NULL REFERENCES tenants(id),
    nombre                VARCHAR(255) NOT NULL,
    documento_identidad   VARCHAR(30),
    fecha_nacimiento      DATE,
    telefono              VARCHAR(30),
    email                 VARCHAR(255),
    direccion             VARCHAR(500),
    alergias              TEXT,
    antecedentes          TEXT,
    activo                BOOLEAN NOT NULL DEFAULT true,
    creado_en             TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- unico por clinica (dos clinicas distintas si pueden compartir un mismo DUI/NIT
-- de paciente; NULLs no colisionan, para pacientes sin documento aun)
CREATE UNIQUE INDEX uq_pacientes_tenant_documento
    ON pacientes (tenant_id, documento_identidad)
    WHERE documento_identidad IS NOT NULL;

CREATE INDEX idx_pacientes_tenant_id ON pacientes(tenant_id);

ALTER TABLE pacientes ENABLE ROW LEVEL SECURITY;
ALTER TABLE pacientes FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_pacientes ON pacientes
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
