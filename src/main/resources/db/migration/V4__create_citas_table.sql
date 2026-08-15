CREATE TABLE citas (
    id                  UUID PRIMARY KEY,
    tenant_id           UUID NOT NULL REFERENCES tenants(id),
    paciente_id         UUID NOT NULL REFERENCES pacientes(id),
    doctor_id           UUID NOT NULL REFERENCES usuarios(id),
    fecha_hora          TIMESTAMPTZ NOT NULL,
    duracion_minutos    INTEGER NOT NULL DEFAULT 30,
    estado              VARCHAR(20) NOT NULL DEFAULT 'PROGRAMADA',
    motivo              VARCHAR(500),
    creado_en           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_citas_estado CHECK (estado IN ('PROGRAMADA', 'CONFIRMADA', 'COMPLETADA', 'CANCELADA', 'NO_ASISTIO')),
    CONSTRAINT ck_citas_duracion CHECK (duracion_minutos > 0)
);

CREATE INDEX idx_citas_tenant_id ON citas(tenant_id);
CREATE INDEX idx_citas_doctor_fecha ON citas(doctor_id, fecha_hora);
CREATE INDEX idx_citas_paciente_id ON citas(paciente_id);

ALTER TABLE citas ENABLE ROW LEVEL SECURITY;
ALTER TABLE citas FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_citas ON citas
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
