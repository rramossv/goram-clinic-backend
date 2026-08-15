CREATE TABLE facturas (
    id           UUID PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenants(id),
    paciente_id  UUID NOT NULL REFERENCES pacientes(id),
    tipo_dte     VARCHAR(20) NOT NULL,
    subtotal     NUMERIC(10,2) NOT NULL,
    iva          NUMERIC(10,2) NOT NULL,
    total        NUMERIC(10,2) NOT NULL,
    estado       VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
    creado_en    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_facturas_tipo_dte CHECK (tipo_dte IN ('SIMPLE', 'FE')),
    CONSTRAINT ck_facturas_estado CHECK (estado IN ('PENDIENTE', 'EMITIDA', 'RECHAZADA', 'ANULADA'))
);

CREATE INDEX idx_facturas_tenant_id ON facturas(tenant_id);
CREATE INDEX idx_facturas_paciente_id ON facturas(paciente_id);

ALTER TABLE facturas ENABLE ROW LEVEL SECURITY;
ALTER TABLE facturas FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_facturas ON facturas
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

-- Sin tenant_id/RLS propios a proposito: solo se accede via el agregado
-- Factura (JPA @OneToMany), nunca por un repositorio/endpoint directo. El
-- aislamiento de la factura padre ya cubre el acceso en la practica.
CREATE TABLE factura_items (
    id               UUID PRIMARY KEY,
    factura_id       UUID NOT NULL REFERENCES facturas(id) ON DELETE CASCADE,
    descripcion      VARCHAR(255) NOT NULL,
    cantidad         INTEGER NOT NULL,
    precio_unitario  NUMERIC(10,2) NOT NULL,
    subtotal         NUMERIC(10,2) NOT NULL,
    CONSTRAINT ck_factura_items_cantidad CHECK (cantidad > 0),
    CONSTRAINT ck_factura_items_precio CHECK (precio_unitario >= 0)
);

CREATE INDEX idx_factura_items_factura_id ON factura_items(factura_id);
