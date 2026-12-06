package com.vitor.pizzaria.service;

import com.vitor.pizzaria.service.tenants.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ImageService {

    private final ImageOptimizationService optimizationService;
    private final ImageStorageService storageService;
    private final TenantContext tenantContext;

    public ImageService(ImageOptimizationService optimizationService, ImageStorageService storageService, TenantContext tenantContext) {
        this.optimizationService = optimizationService;
        this.storageService = storageService;
        this.tenantContext = tenantContext;
    }

    public String upload(byte[] file) {
        if (tenantContext.getTenantId() == null || tenantContext.getTenantSlug() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return storageService.store(tenantContext.getTenantSlug(), optimizationService.optimize(file));
    }
}
