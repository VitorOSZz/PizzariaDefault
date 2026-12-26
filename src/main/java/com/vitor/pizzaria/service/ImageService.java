package com.vitor.pizzaria.service;

import com.vitor.pizzaria.service.tenants.TenantRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.io.InputStream;

@Service
public class ImageService {

    private final ImageOptimizationService optimizationService;
    private final ImageStorageService storageService;
    private final TenantRegistry tenantRegistry;

    public ImageService(ImageOptimizationService optimizationService, ImageStorageService storageService, TenantRegistry tenantRegistry) {
        this.optimizationService = optimizationService;
        this.storageService = storageService;
        this.tenantRegistry = tenantRegistry;
    }

    public String upload(String tenantSlug, InputStream file) throws IOException {
        if (tenantSlug == null || tenantRegistry.getRestaurantId(tenantSlug) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return storageService.store(tenantSlug, optimizationService.optimize(readBounded(file)));
    }

    public void delete(String tenantSlug, String objectName) {
        if (tenantSlug == null || tenantRegistry.getRestaurantId(tenantSlug) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        storageService.delete(tenantSlug, objectName);
    }

    private byte[] readBounded(InputStream input) throws IOException {
        try (java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > 10 * 1024 * 1024) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie uma imagem válida de até 10 MB.");
                output.write(buffer, 0, read);
            }
            if (total == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie uma imagem válida de até 10 MB.");
            return output.toByteArray();
        }
    }
}
