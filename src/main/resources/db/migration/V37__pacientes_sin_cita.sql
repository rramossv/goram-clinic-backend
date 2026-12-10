-- Pacientes que llegan sin cita (orden de llegada): entran directo a sala de espera.
ALTER TABLE citas DROP CONSTRAINT ck_citas_origen;
ALTER TABLE citas ADD CONSTRAINT ck_citas_origen CHECK (origen IN ('CLINICA', 'EN_LINEA', 'SIN_CITA'));
