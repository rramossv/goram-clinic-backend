-- Costa Rica, Panama, Nicaragua y Mexico, y la zona horaria de cada clinica
-- (Panama va una hora adelante; Mexico tiene varias). Las clinicas existentes
-- quedan con la hora de El Salvador, igual que siempre.
ALTER TABLE tenants DROP CONSTRAINT ck_tenants_pais;
ALTER TABLE tenants ADD CONSTRAINT ck_tenants_pais CHECK (pais IN ('SV', 'GT', 'HN', 'NI', 'CR', 'PA', 'MX'));
ALTER TABLE tenants ADD COLUMN zona_horaria VARCHAR(40) NOT NULL DEFAULT 'America/El_Salvador';
UPDATE tenants SET zona_horaria = 'America/Guatemala' WHERE pais = 'GT';
UPDATE tenants SET zona_horaria = 'America/Tegucigalpa' WHERE pais = 'HN';
ALTER TABLE tenants ADD CONSTRAINT ck_tenants_zona_horaria CHECK (zona_horaria IN (
    'America/El_Salvador', 'America/Guatemala', 'America/Tegucigalpa', 'America/Managua', 'America/Costa_Rica',
    'America/Panama', 'America/Mexico_City', 'America/Cancun', 'America/Mazatlan', 'America/Hermosillo', 'America/Tijuana'));
