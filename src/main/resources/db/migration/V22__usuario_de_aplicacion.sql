-- En produccion (Railway) la base viene con un superusuario, y PostgreSQL
-- ignora RLS para superusuarios: el aislamiento entre clinicas dejaria de
-- funcionar sin avisar. Las migraciones corren como ese superusuario (dueno
-- de las tablas) y la aplicacion se conecta como goram_app, un rol sin
-- privilegios especiales al que RLS si se le aplica.
--
-- Solo actua cuando APP_DB_PASSWORD trae valor (placeholder app_password).
-- En desarrollo queda vacio y no hace nada: ahi la app ya usa un rol sin
-- BYPASSRLS (goram_clinic).
DO $$
BEGIN
    IF '${app_password}' <> '' THEN
        IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'goram_app') THEN
            EXECUTE format('CREATE ROLE goram_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS PASSWORD %L', '${app_password}');
        ELSE
            EXECUTE format('ALTER ROLE goram_app WITH LOGIN NOSUPERUSER NOBYPASSRLS PASSWORD %L', '${app_password}');
        END IF;
        EXECUTE format('GRANT CONNECT ON DATABASE %I TO goram_app', current_database());
        GRANT USAGE ON SCHEMA public TO goram_app;
        GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO goram_app;
        GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO goram_app;
        -- las tablas de migraciones futuras quedan cubiertas solas
        ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO goram_app;
        ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO goram_app;
    END IF;
END $$;
