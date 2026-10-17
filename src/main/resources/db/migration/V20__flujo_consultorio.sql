-- Flujo real del consultorio: el paciente llega (sala de espera), pasa a
-- consulta y sale atendido. Se guardan las horas para medir la espera.
ALTER TABLE citas DROP CONSTRAINT ck_citas_estado;
ALTER TABLE citas ADD CONSTRAINT ck_citas_estado
    CHECK (estado IN ('PROGRAMADA', 'CONFIRMADA', 'EN_ESPERA', 'EN_CONSULTA', 'COMPLETADA', 'CANCELADA', 'NO_ASISTIO'));
ALTER TABLE citas ADD COLUMN llegada_en TIMESTAMPTZ;
ALTER TABLE citas ADD COLUMN atencion_inicio_en TIMESTAMPTZ;

-- Horario de atencion semanal de cada medico (puede tener manana y tarde).
-- dia_semana sigue ISO-8601: 1 = lunes ... 7 = domingo. Horas locales de El Salvador.
CREATE TABLE horarios_atencion (
    id           UUID PRIMARY KEY,
    tenant_id    UUID NOT NULL REFERENCES tenants(id),
    doctor_id    UUID NOT NULL REFERENCES usuarios(id),
    dia_semana   SMALLINT NOT NULL,
    hora_inicio  TIME NOT NULL,
    hora_fin     TIME NOT NULL,
    CONSTRAINT ck_horarios_dia CHECK (dia_semana BETWEEN 1 AND 7),
    CONSTRAINT ck_horarios_rango CHECK (hora_inicio < hora_fin)
);
CREATE INDEX idx_horarios_atencion_doctor ON horarios_atencion(doctor_id);

-- Tiempo en que el medico no atiende: vacaciones, congresos, cirugias.
CREATE TABLE bloqueos_agenda (
    id          UUID PRIMARY KEY,
    tenant_id   UUID NOT NULL REFERENCES tenants(id),
    doctor_id   UUID NOT NULL REFERENCES usuarios(id),
    desde       TIMESTAMPTZ NOT NULL,
    hasta       TIMESTAMPTZ NOT NULL,
    motivo      VARCHAR(200),
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_bloqueos_rango CHECK (desde < hasta)
);
CREATE INDEX idx_bloqueos_agenda_doctor ON bloqueos_agenda(doctor_id, desde);

ALTER TABLE horarios_atencion ENABLE ROW LEVEL SECURITY;
ALTER TABLE horarios_atencion FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_horarios_atencion ON horarios_atencion
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

ALTER TABLE bloqueos_agenda ENABLE ROW LEVEL SECURITY;
ALTER TABLE bloqueos_agenda FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_bloqueos_agenda ON bloqueos_agenda
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
