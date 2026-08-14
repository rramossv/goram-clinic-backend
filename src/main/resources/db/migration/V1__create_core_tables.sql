CREATE TABLE tenants (
    id              UUID PRIMARY KEY,
    nombre          VARCHAR(255) NOT NULL,
    nit             VARCHAR(20)  NOT NULL,
    nrc             VARCHAR(20),
    giro            VARCHAR(255),
    estado          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVO',
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_tenants_nit UNIQUE (nit),
    CONSTRAINT ck_tenants_estado CHECK (estado IN ('ACTIVO', 'SUSPENDIDO'))
);

CREATE TABLE usuarios (
    id              UUID PRIMARY KEY,
    tenant_id       UUID REFERENCES tenants(id),
    nombre          VARCHAR(255) NOT NULL,
    email           VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    rol             VARCHAR(30)  NOT NULL,
    activo          BOOLEAN      NOT NULL DEFAULT true,
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_usuarios_email UNIQUE (email),
    CONSTRAINT ck_usuarios_rol CHECK (rol IN ('SUPER_ADMIN', 'ADMIN_CLINICA', 'DOCTOR', 'RECEPCIONISTA', 'PACIENTE')),
    CONSTRAINT ck_usuarios_super_admin_sin_tenant CHECK (
        (rol = 'SUPER_ADMIN' AND tenant_id IS NULL) OR
        (rol <> 'SUPER_ADMIN' AND tenant_id IS NOT NULL)
    )
);

CREATE INDEX idx_usuarios_tenant_id ON usuarios(tenant_id);

CREATE TABLE establecimientos (
    id                          UUID PRIMARY KEY,
    tenant_id                   UUID NOT NULL REFERENCES tenants(id),
    nombre                      VARCHAR(255) NOT NULL,
    codigo_establecimiento_mh   VARCHAR(50),
    tipo_establecimiento        VARCHAR(50),
    direccion                   VARCHAR(500),
    es_principal                BOOLEAN NOT NULL DEFAULT false,
    creado_en                   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_establecimientos_tenant_id ON establecimientos(tenant_id);
