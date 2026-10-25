-- Notificaciones push al telefono/computadora del medico (Web Push).

-- Par de claves VAPID del servidor: se genera solo al primer arranque y vive
-- en la base, nunca en el repositorio. Una sola fila; sin tenant (es del sistema).
CREATE TABLE claves_vapid (
    id          SMALLINT PRIMARY KEY CHECK (id = 1),
    publica     TEXT NOT NULL,
    privada     TEXT NOT NULL,
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Cada navegador/telefono donde un usuario activo los avisos.
CREATE TABLE push_suscripciones (
    id           UUID PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenants(id),
    usuario_id   UUID NOT NULL REFERENCES usuarios(id),
    endpoint     TEXT NOT NULL UNIQUE,
    p256dh       TEXT NOT NULL,
    auth         TEXT NOT NULL,
    dispositivo  VARCHAR(200),
    creado_en    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_push_suscripciones_usuario ON push_suscripciones(usuario_id);

ALTER TABLE push_suscripciones ENABLE ROW LEVEL SECURITY;
ALTER TABLE push_suscripciones FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_push_suscripciones ON push_suscripciones
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

-- Preferencias de aviso de cada usuario. 0 minutos = sin aviso previo.
ALTER TABLE usuarios ADD COLUMN aviso_cita_minutos SMALLINT NOT NULL DEFAULT 15;
ALTER TABLE usuarios ADD COLUMN aviso_llegada BOOLEAN NOT NULL DEFAULT true;
ALTER TABLE usuarios ADD COLUMN resumen_diario BOOLEAN NOT NULL DEFAULT true;

-- Para no avisar dos veces la misma cita.
ALTER TABLE citas ADD COLUMN aviso_push_enviado_en TIMESTAMPTZ;
