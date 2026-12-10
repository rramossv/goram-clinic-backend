-- Fotos y archivos del expediente (resultados de laboratorio, imagenes,
-- documentos). Las fotos llegan ya comprimidas desde el navegador (WebP de
-- ~100-250 KB); se guardan en la base (bytea) para quedar aisladas por RLS
-- y entrar en el mismo respaldo que el resto del expediente.
CREATE TABLE archivos_paciente (
    id              UUID PRIMARY KEY,
    tenant_id       UUID NOT NULL REFERENCES tenants(id),
    paciente_id     UUID NOT NULL REFERENCES pacientes(id),
    descripcion     VARCHAR(200),
    nombre_archivo  VARCHAR(255) NOT NULL,
    tipo_contenido  VARCHAR(100) NOT NULL,
    tamano_bytes    INTEGER NOT NULL,
    contenido       BYTEA NOT NULL,
    subido_por      UUID REFERENCES usuarios(id),
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_archivos_paciente_tamano CHECK (tamano_bytes > 0 AND tamano_bytes <= 5242880)
);
CREATE INDEX idx_archivos_paciente_tenant ON archivos_paciente(tenant_id);
CREATE INDEX idx_archivos_paciente_paciente ON archivos_paciente(paciente_id, creado_en DESC);

ALTER TABLE archivos_paciente ENABLE ROW LEVEL SECURITY;
ALTER TABLE archivos_paciente FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_archivos_paciente ON archivos_paciente
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'goram_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON archivos_paciente TO goram_app;
    END IF;
END $$;
