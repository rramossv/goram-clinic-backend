-- Expediente completo (NOM-004-SSA3-2012 en Mexico; opcional en los demas
-- paises): historia clinica, notas firmadas que no se alteran (se corrigen con
-- notas aclaratorias), consentimiento informado con testigos, y datos del
-- medico (institucion que expidio el titulo) y del tutor de un menor.

ALTER TABLE usuarios ADD COLUMN institucion_titulo VARCHAR(200);
ALTER TABLE usuarios ADD COLUMN cedula_especialidad VARCHAR(30);
ALTER TABLE pacientes ADD COLUMN tutor_nombre VARCHAR(255);

ALTER TABLE consultas ADD COLUMN pronostico TEXT;
ALTER TABLE consultas ADD COLUMN firmada_en TIMESTAMPTZ;
ALTER TABLE consultas ADD COLUMN firmada_por UUID REFERENCES usuarios(id);

CREATE TABLE historias_clinicas (
    id                         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id                  UUID NOT NULL REFERENCES tenants(id),
    paciente_id                UUID NOT NULL UNIQUE REFERENCES pacientes(id),
    heredofamiliares           TEXT,
    personales_patologicos     TEXT,
    personales_no_patologicos  TEXT,
    gineco_obstetricos         TEXT,
    padecimiento_actual        TEXT,
    interrogatorio_sistemas    TEXT,
    exploracion_fisica         TEXT,
    estudios_previos           TEXT,
    diagnosticos               TEXT,
    plan_tratamiento           TEXT,
    pronostico                 TEXT,
    actualizada_en             TIMESTAMPTZ NOT NULL DEFAULT now(),
    actualizada_por            UUID REFERENCES usuarios(id)
);
ALTER TABLE historias_clinicas ENABLE ROW LEVEL SECURITY;
ALTER TABLE historias_clinicas FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_historias_clinicas ON historias_clinicas
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

CREATE TABLE notas_aclaratorias (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id    UUID NOT NULL REFERENCES tenants(id),
    consulta_id  UUID NOT NULL REFERENCES consultas(id),
    autor_id     UUID NOT NULL REFERENCES usuarios(id),
    texto        TEXT NOT NULL,
    creada_en    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_notas_aclaratorias_consulta ON notas_aclaratorias(consulta_id, creada_en);
ALTER TABLE notas_aclaratorias ENABLE ROW LEVEL SECURITY;
ALTER TABLE notas_aclaratorias FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_notas_aclaratorias ON notas_aclaratorias
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

-- una vez firmado no se modifica: no hay endpoint de edicion ni de borrado
CREATE TABLE consentimientos (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id            UUID NOT NULL REFERENCES tenants(id),
    paciente_id          UUID NOT NULL REFERENCES pacientes(id),
    medico_id            UUID NOT NULL REFERENCES usuarios(id),
    titulo               VARCHAR(200) NOT NULL,
    contenido            TEXT NOT NULL,
    firmante_nombre      VARCHAR(255) NOT NULL,
    firmante_parentesco  VARCHAR(80),
    firma_firmante       TEXT NOT NULL,
    testigo1_nombre      VARCHAR(255),
    testigo1_firma       TEXT,
    testigo2_nombre      VARCHAR(255),
    testigo2_firma       TEXT,
    creado_en            TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_consentimientos_paciente ON consentimientos(paciente_id, creado_en DESC);
ALTER TABLE consentimientos ENABLE ROW LEVEL SECURITY;
ALTER TABLE consentimientos FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_consentimientos ON consentimientos
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );
