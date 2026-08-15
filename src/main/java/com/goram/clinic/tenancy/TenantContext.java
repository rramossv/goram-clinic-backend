package com.goram.clinic.tenancy;

import java.util.UUID;

// ThreadLocal: seguro porque Tomcat asigna un hilo por request a la vez y
// TenantContextFilter siempre limpia en el finally, incluso si la request falla.
public final class TenantContext {

    private static final ThreadLocal<UUID> TENANT_ID = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> SUPER_ADMIN = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(UUID tenantId, boolean superAdmin) {
        TENANT_ID.set(tenantId);
        SUPER_ADMIN.set(superAdmin);
    }

    public static UUID getTenantId() {
        return TENANT_ID.get();
    }

    public static boolean isSuperAdmin() {
        return Boolean.TRUE.equals(SUPER_ADMIN.get());
    }

    public static void clear() {
        TENANT_ID.remove();
        SUPER_ADMIN.remove();
    }
}
