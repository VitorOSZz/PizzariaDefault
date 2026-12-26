package com.vitor.pizzaria.service.tenants;

import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class TenantContext {

    private final ThreadLocal<Tenant> currentTenant = new ThreadLocal<>();

    public void setTenant(UUID tenantId, String tenantSlug) {
        if (tenantId == null || tenantSlug == null || tenantSlug.isBlank()) {
            throw new IllegalArgumentException("A valid tenant is required.");
        }
        currentTenant.set(new Tenant(tenantId, tenantSlug));
    }

    public UUID getTenantId() {
        Tenant tenant = currentTenant.get();
        return tenant == null ? null : tenant.id();
    }

    public String getTenantSlug() {
        Tenant tenant = currentTenant.get();
        return tenant == null ? null : tenant.slug();
    }

    public void clear() {
        currentTenant.remove();
    }

    private record Tenant(UUID id, String slug) {}
}
