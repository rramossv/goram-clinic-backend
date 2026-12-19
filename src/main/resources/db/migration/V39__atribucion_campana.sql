-- Atribucion de anuncios (Meta Pixel + Conversions API). Se guarda al
-- registrarse para mandar a Meta, desde el servidor, la prueba iniciada y el
-- primer pago con los mismos identificadores del navegador. origen_campana:
-- los utm_* con que llego (para saber que anuncio trajo a cada clinica).
ALTER TABLE tenants ADD COLUMN meta_fbp VARCHAR(255);
ALTER TABLE tenants ADD COLUMN meta_fbc VARCHAR(500);
ALTER TABLE tenants ADD COLUMN meta_ip VARCHAR(64);
ALTER TABLE tenants ADD COLUMN meta_user_agent VARCHAR(500);
ALTER TABLE tenants ADD COLUMN origen_campana VARCHAR(500);
