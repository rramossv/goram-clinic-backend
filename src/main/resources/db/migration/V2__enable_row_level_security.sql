-- FORCE (no solo ENABLE) es necesario porque goram_clinic es el DUENO de estas
-- tablas (las creo via Flyway), y Postgres exime por defecto al dueno de las
-- politicas RLS a menos que se fuerce explicitamente.

ALTER TABLE usuarios ENABLE ROW LEVEL SECURITY;
ALTER TABLE usuarios FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_usuarios ON usuarios
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

ALTER TABLE establecimientos ENABLE ROW LEVEL SECURITY;
ALTER TABLE establecimientos FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_establecimientos ON establecimientos
    USING (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    )
    WITH CHECK (
        current_setting('app.is_super_admin', true) = 'true'
        OR tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid
    );

-- tenants (la tabla maestra de clinicas) no lleva tenant_id propio -- no aplica
-- aislamiento por tenant aqui; su propio control de acceso se maneja a nivel
-- de aplicacion (solo SUPER_ADMIN lista/gestiona clinicas).
