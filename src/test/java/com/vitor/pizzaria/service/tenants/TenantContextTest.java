package com.vitor.pizzaria.service.tenants;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TenantContextTest {

    @Test
    void concurrentThreadsKeepIndependentTenants() throws Exception {
        TenantContext context = new TenantContext();
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        CountDownLatch initialized = new CountDownLatch(2);
        CountDownLatch continueRequests = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<?> first = executor.submit(() -> verifyTenant(context, firstId, "first", initialized, continueRequests));
            Future<?> second = executor.submit(() -> verifyTenant(context, secondId, "second", initialized, continueRequests));
            initialized.await();
            continueRequests.countDown();
            first.get();
            second.get();
        }
    }

    @Test
    void contextIsRemovedBeforeAReusedThreadRunsNextRequest() throws Exception {
        TenantContext context = new TenantContext();
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            executor.submit(() -> {
                context.setTenant(UUID.randomUUID(), "first");
                context.clear();
            }).get();
            assertNull(executor.submit(context::getTenantId).get());
            assertNull(executor.submit(context::getTenantSlug).get());
        }
    }

    private void verifyTenant(TenantContext context, UUID tenantId, String slug, CountDownLatch initialized, CountDownLatch continueRequests) {
        try {
            context.setTenant(tenantId, slug);
            initialized.countDown();
            continueRequests.await();
            assertEquals(tenantId, context.getTenantId());
            assertEquals(slug, context.getTenantSlug());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        } finally {
            context.clear();
        }
    }
}
