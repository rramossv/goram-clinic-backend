-- Agenda en linea: los pacientes se agendan solos desde un enlace publico de
-- la clinica, y confirman su asistencia por correo la manana de la cita.
-- Incluida en los planes Clinica ($50) y Clinica Plus ($80).

ALTER TABLE planes ADD COLUMN incluye_agenda_en_linea BOOLEAN NOT NULL DEFAULT false;
UPDATE planes SET incluye_agenda_en_linea = true WHERE codigo IN ('CLINICA', 'CLINICA_PLUS');

ALTER TABLE tenants ADD COLUMN agenda_slug VARCHAR(60);
ALTER TABLE tenants ADD CONSTRAINT uq_tenants_agenda_slug UNIQUE (agenda_slug);
ALTER TABLE tenants ADD CONSTRAINT ck_tenants_agenda_slug CHECK (agenda_slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$');
ALTER TABLE tenants ADD COLUMN agenda_activa BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE tenants ADD COLUMN agenda_duracion_minutos SMALLINT NOT NULL DEFAULT 30;
ALTER TABLE tenants ADD CONSTRAINT ck_tenants_agenda_duracion CHECK (agenda_duracion_minutos BETWEEN 10 AND 120);

ALTER TABLE citas ADD COLUMN origen VARCHAR(20) NOT NULL DEFAULT 'CLINICA';
ALTER TABLE citas ADD CONSTRAINT ck_citas_origen CHECK (origen IN ('CLINICA', 'EN_LINEA'));
-- enlace secreto del paciente para confirmar o cancelar sin cuenta
ALTER TABLE citas ADD COLUMN token_paciente VARCHAR(64);
UPDATE citas SET token_paciente = replace(gen_random_uuid()::text, '-', '') || replace(gen_random_uuid()::text, '-', '');
ALTER TABLE citas ALTER COLUMN token_paciente SET NOT NULL;
ALTER TABLE citas ADD CONSTRAINT uq_citas_token_paciente UNIQUE (token_paciente);
ALTER TABLE citas ADD COLUMN confirmacion_enviada_en TIMESTAMPTZ;
ALTER TABLE citas ADD COLUMN confirmada_por_paciente_en TIMESTAMPTZ;
ALTER TABLE citas ADD COLUMN cancelada_por_paciente_en TIMESTAMPTZ;

-- el job de confirmaciones busca las citas del dia que aun no tienen correo
CREATE INDEX idx_citas_confirmacion_pendiente ON citas (fecha_hora)
    WHERE confirmacion_enviada_en IS NULL AND estado = 'PROGRAMADA';
