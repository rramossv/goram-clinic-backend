-- El NIT ya no se pide al registrarse en El Salvador (21 dic 2026).
-- UNIQUE se mantiene: Postgres permite varios NULL.
ALTER TABLE tenants ALTER COLUMN nit DROP NOT NULL;
