package com.vitor.pizzaria.service.tenants;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TenantFilterTest {

    @Test
    void clearsCompleteContextAfterSuccessfulRequest() throws Exception {
        TenantContext context = new TenantContext();
        UUID tenantId = UUID.randomUUID();
        TenantRegistry registry = mock(TenantRegistry.class);
        when(registry.getRestaurantId("restaurant")).thenReturn(tenantId);
        TenantFilter filter = new TenantFilter(registry, context);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/restaurant/api/catalog");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            org.junit.jupiter.api.Assertions.assertEquals(tenantId, context.getTenantId());
            org.junit.jupiter.api.Assertions.assertEquals("restaurant", context.getTenantSlug());
        });

        assertNull(context.getTenantId());
        assertNull(context.getTenantSlug());
    }

    @Test
    void clearsCompleteContextAfterRequestFailure() throws Exception {
        TenantContext context = new TenantContext();
        TenantRegistry registry = mock(TenantRegistry.class);
        when(registry.getRestaurantId("restaurant")).thenReturn(UUID.randomUUID());
        TenantFilter filter = new TenantFilter(registry, context);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/restaurant/api/catalog");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(IllegalStateException.class, () -> filter.doFilter(request, response, (req, res) -> {
            throw new IllegalStateException("request failed");
        }));
        assertNull(context.getTenantId());
        assertNull(context.getTenantSlug());
    }

    @Test
    void resolutionFailureDoesNotLeaveContextOnReusedThread() throws Exception {
        TenantContext context = new TenantContext();
        TenantRegistry registry = mock(TenantRegistry.class);
        when(registry.getRestaurantId("restaurant")).thenThrow(new IllegalStateException("registry unavailable"));
        TenantFilter filter = new TenantFilter(registry, context);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/restaurant/api/catalog");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(IllegalStateException.class, () -> filter.doFilter(request, response, (req, res) -> {}));
        assertNull(context.getTenantId());
        assertNull(context.getTenantSlug());
    }

    @Test
    void reusedExecutorThreadDoesNotInheritPreviousRequestTenant() throws Exception {
        TenantContext context = new TenantContext();
        TenantRegistry registry = mock(TenantRegistry.class);
        when(registry.getRestaurantId("restaurant")).thenReturn(UUID.randomUUID());
        TenantFilter filter = new TenantFilter(registry, context);
        try (var executor = Executors.newSingleThreadExecutor()) {
            executor.submit(() -> {
                try {
                    filter.doFilter(new MockHttpServletRequest("GET", "/restaurant/catalog"), new MockHttpServletResponse(), (req, res) -> {});
                } catch (Exception exception) {
                    throw new IllegalStateException(exception);
                }
            }).get();
            executor.submit(() -> {
                assertNull(context.getTenantId());
                assertNull(context.getTenantSlug());
            }).get();
        }
    }
}
