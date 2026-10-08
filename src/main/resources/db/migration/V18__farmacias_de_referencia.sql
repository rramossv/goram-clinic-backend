-- Vinculos a las tiendas en linea de farmacias que cada clinica usa: el
-- medico consulta disponibilidad en el sitio de la farmacia, no en el nuestro.
-- url_busqueda (opcional) lleva {medicamento} donde va el termino buscado.
CREATE TABLE farmacias (
    id             UUID PRIMARY KEY,
    tenant_id      UUID NOT NULL REFERENCES tenants(id),
    nombre         VARCHAR(120) NOT NULL,
    url            VARCHAR(500) NOT NULL,
    url_busqueda   VARCHAR(500),
    creado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_farmacias_url CHECK (url ~ '^https://'),
    CONSTRAINT ck_farmacias_url_busqueda CHECK (url_busqueda IS NULL OR url_busqueda ~ '^https://.*\{medicamento\}')
);

CREATE INDEX idx_farmacias_tenant_id ON farmacias(tenant_id);

ALTER TABLE farmacias ENABLE ROW LEVEL SECURITY;
ALTER TABLE farmacias FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_farmacias ON farmacias
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
