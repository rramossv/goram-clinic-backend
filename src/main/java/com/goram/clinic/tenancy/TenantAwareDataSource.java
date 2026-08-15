package com.goram.clinic.tenancy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;

// Cada vez que Hikari entrega una conexion del pool, fijamos las variables de
// sesion de Postgres (app.current_tenant_id / app.is_super_admin) que las
// politicas RLS de la migracion V2 usan para filtrar filas. Se hace en cada
// checkout (no una sola vez) porque la conexion se reutiliza entre requests
// de distintos tenants, y set_config(..., false) es a nivel de sesion.
public class TenantAwareDataSource extends DelegatingDataSource {

    public TenantAwareDataSource(DataSource targetDataSource) {
        super(targetDataSource);
    }

    @Override
    public Connection getConnection() throws SQLException {
        Connection connection = super.getConnection();
        aplicarContextoTenant(connection);
        return connection;
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        Connection connection = super.getConnection(username, password);
        aplicarContextoTenant(connection);
        return connection;
    }

    private void aplicarContextoTenant(Connection connection) throws SQLException {
        String tenantId = TenantContext.getTenantId() != null ? TenantContext.getTenantId().toString() : "";
        String esSuperAdmin = TenantContext.isSuperAdmin() ? "true" : "false";

        try (PreparedStatement ps = connection.prepareStatement("SELECT set_config('app.current_tenant_id', ?, false)")) {
            ps.setString(1, tenantId);
            ps.execute();
        }
        try (PreparedStatement ps = connection.prepareStatement("SELECT set_config('app.is_super_admin', ?, false)")) {
            ps.setString(1, esSuperAdmin);
            ps.execute();
        }
    }
}
