-- Prueba gratis de 7 dias sin tarjeta (campana de anuncios). prueba_hasta es
-- el fin del dia 7 en la zona de la clinica; null = se registro por el flujo
-- normal (paga antes de entrar). prueba_ultimo_aviso: ultimo dia de prueba
-- (5 o 6) cuyo correo de "le quedan X dias" ya se envio.
ALTER TABLE suscripciones ADD COLUMN prueba_hasta TIMESTAMPTZ;
ALTER TABLE suscripciones ADD COLUMN prueba_ultimo_aviso INTEGER;
