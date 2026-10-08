-- Datos de contacto de la clinica: salen en el encabezado de recetas y
-- facturas impresas.
ALTER TABLE tenants ADD COLUMN telefono VARCHAR(30);
ALTER TABLE tenants ADD COLUMN direccion VARCHAR(500);

ALTER TABLE pacientes ADD COLUMN sexo VARCHAR(1);
ALTER TABLE pacientes ADD CONSTRAINT ck_pacientes_sexo CHECK (sexo IN ('F', 'M'));

-- Catalogo de servicios y tarifas de cada clinica (consulta general,
-- control, procedimientos...): llena las lineas de factura con un clic.
CREATE TABLE servicios (
    id          UUID PRIMARY KEY,
    tenant_id   UUID NOT NULL REFERENCES tenants(id),
    nombre      VARCHAR(255) NOT NULL,
    precio      NUMERIC(10,2) NOT NULL,
    activo      BOOLEAN NOT NULL DEFAULT true,
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_servicios_precio CHECK (precio >= 0)
);

CREATE INDEX idx_servicios_tenant_id ON servicios(tenant_id);

ALTER TABLE servicios ENABLE ROW LEVEL SECURITY;
ALTER TABLE servicios FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_servicios ON servicios
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
