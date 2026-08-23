ALTER TABLE citas ADD COLUMN recordatorio_enviado_en TIMESTAMPTZ;

-- Usado por el job de recordatorios para encontrar citas proximas que
-- todavia no han recibido su email (recordatorio_enviado_en IS NULL).
CREATE INDEX idx_citas_recordatorio ON citas(fecha_hora) WHERE recordatorio_enviado_en IS NULL;
