package com.vitor.pizzaria.service.tenants;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
class TenantFilter extends OncePerRequestFilter {

    private final TenantRegistry tenantRegistry;
    private final TenantContext tenantContext;

    public TenantFilter(TenantRegistry tenantRegistry, TenantContext tenantContext) {
        this.tenantRegistry = tenantRegistry;
        this.tenantContext = tenantContext;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();
        String[] pathParts = path.split("/", 3);
        String slug = pathParts.length > 1 ? pathParts[1] : "";
        try {
            if (slug.isBlank()) {
                filterChain.doFilter(request, response);
                return;
            }
            UUID tenantId = tenantRegistry.getRestaurantId(slug);
            if (tenantId == null) {
                filterChain.doFilter(request, response);
                return;
            }
            tenantContext.setTenant(tenantId, slug);
            filterChain.doFilter(request, response);
        } finally {
            tenantContext.clear();
        }
    }
}
