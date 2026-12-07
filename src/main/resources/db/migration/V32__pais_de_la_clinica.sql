-- Expansion a Centroamerica: cada clinica tiene su pais. Las existentes
-- quedan como El Salvador (SV) y siguen funcionando exactamente igual.
ALTER TABLE tenants ADD COLUMN pais VARCHAR(2) NOT NULL DEFAULT 'SV';
ALTER TABLE tenants ADD CONSTRAINT ck_tenants_pais CHECK (pais IN ('SV', 'GT', 'HN'));
