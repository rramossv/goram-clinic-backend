-- Cobro automatico mensual con Wompi (EnlacePagoRecurrente). Cada clinica
-- tiene su propio enlace recurrente: por su monto exacto y su dia de cobro,
-- y asi cada cargo que Wompi avisa se sabe de que clinica es.
ALTER TABLE suscripciones ADD COLUMN recurrente_id VARCHAR(100);
ALTER TABLE suscripciones ADD COLUMN recurrente_url VARCHAR(500);
ALTER TABLE suscripciones ADD COLUMN recurrente_monto NUMERIC(10, 2);
ALTER TABLE suscripciones ADD COLUMN recurrente_dia INT
    CONSTRAINT ck_suscripciones_recurrente_dia CHECK (recurrente_dia IS NULL OR recurrente_dia BETWEEN 1 AND 28);
-- cuando se vio por primera vez la tarjeta afiliada en Wompi
ALTER TABLE suscripciones ADD COLUMN recurrente_afiliado_en TIMESTAMPTZ;

CREATE UNIQUE INDEX ux_suscripciones_recurrente ON suscripciones (recurrente_id) WHERE recurrente_id IS NOT NULL;
