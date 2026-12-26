package com.vitor.pizzaria.controller;

import com.vitor.pizzaria.service.CatalogSettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.UUID;
import java.io.InputStream;
import java.io.IOException;

@RestController
@RequestMapping("/{slug}/api/admin/settings")
class AdminSettingsController {

    private final CatalogSettingsService settingsService;
    private final com.vitor.pizzaria.service.ImageService imageService;

    AdminSettingsController(CatalogSettingsService settingsService, com.vitor.pizzaria.service.ImageService imageService) {
        this.settingsService = settingsService;
        this.imageService = imageService;
    }

    @GetMapping
    public CatalogSettingsService.SettingsResponse getSettings() {
        return settingsService.getSettings();
    }

    @PostMapping("/categories")
    public ResponseEntity<?> createCategory(@RequestBody CatalogSettingsService.CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("category", settingsService.createCategory(request)));
    }

    @PutMapping("/categories/{id}")
    public CatalogSettingsService.CategorySetting updateCategory(
            @PathVariable UUID id,
            @RequestBody CatalogSettingsService.CategoryUpdateRequest request) {
        return settingsService.updateCategory(id, request);
    }

    @PutMapping(value = "/sizes/{id}/image", consumes = "multipart/form-data")
    public CatalogSettingsService.SizeSetting updateSizeImage(
            @PathVariable String slug,
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie uma imagem válida de até 10 MB.");
        }
        try (InputStream input = file.getInputStream()) {
            String imageName = imageService.upload(slug, input);
            try {
                return settingsService.updateSizeImage(id, imageName);
            } catch (RuntimeException exception) {
                try {
                    imageService.delete(slug, imageName);
                } catch (RuntimeException cleanupException) {
                    exception.addSuppressed(cleanupException);
                }
                throw exception;
            }
        }
    }

    @PutMapping("/categories/{id}/reactivate")
    public CatalogSettingsService.CategorySetting reactivateCategory(@PathVariable UUID id) {
        return settingsService.reactivateCategory(id);
    }

    @PutMapping("/categories/{id}/deactivate")
    public ResponseEntity<Void> deactivateCategory(@PathVariable UUID id) {
        settingsService.deactivateCategory(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/sizes/{id}/reactivate")
    public CatalogSettingsService.SizeSetting reactivateSize(@PathVariable UUID id) {
        return settingsService.reactivateSize(id);
    }

    @PutMapping("/sizes/{id}/deactivate")
    public ResponseEntity<Void> deactivateSize(@PathVariable UUID id) {
        settingsService.deactivateSize(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sizes")
    public ResponseEntity<?> createSize(@RequestBody CatalogSettingsService.SizeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("size", settingsService.createSize(request)));
    }

    @PutMapping("/sizes/{id}")
    public CatalogSettingsService.SizeSetting updateSize(
            @PathVariable UUID id,
            @RequestBody CatalogSettingsService.SizeUpdateRequest request) {
        return settingsService.updateSize(id, request);
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID id) {
        settingsService.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/sizes/{id}")
    public ResponseEntity<Void> deleteSize(@PathVariable UUID id) {
        settingsService.deleteSize(id);
        return ResponseEntity.noContent().build();
    }
}
