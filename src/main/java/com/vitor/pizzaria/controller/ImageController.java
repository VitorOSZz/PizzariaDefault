package com.vitor.pizzaria.controller;

import com.vitor.pizzaria.service.tenants.TenantRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/{slug}/api/images")
class ImageController {

    private static final String IMAGE_ENDPOINT_PREFIX = "/api/images/";
    private final String imageStorageBaseUrl;
    private final TenantRegistry tenantRegistry;

    ImageController(@Value("${image.storage.base-url}") String imageStorageBaseUrl, TenantRegistry tenantRegistry) {
        this.imageStorageBaseUrl = imageStorageBaseUrl.endsWith("/")
                ? imageStorageBaseUrl.substring(0, imageStorageBaseUrl.length() - 1)
                : imageStorageBaseUrl;
        this.tenantRegistry = tenantRegistry;
    }

    @GetMapping("/**")
    ResponseEntity<Void> getImage(@org.springframework.web.bind.annotation.PathVariable String slug, HttpServletRequest request) {
        if (tenantRegistry.getRestaurantId(slug) == null) {
            return ResponseEntity.notFound().build();
        }
        String requestUri = request.getRequestURI();
        String tenantPrefix = "/" + slug + IMAGE_ENDPOINT_PREFIX;
        if (!requestUri.startsWith(tenantPrefix)) return ResponseEntity.badRequest().build();
        String imagePath = requestUri.substring(tenantPrefix.length());
        if (!isSafeObjectPath(imagePath)) {
            return ResponseEntity.badRequest().build();
        }

        String encodedPath = java.util.Arrays.stream(imagePath.split("/", -1))
                .map(part -> UriUtils.encodePathSegment(part, StandardCharsets.UTF_8))
                .collect(java.util.stream.Collectors.joining("/"));
        String imageUri = imageStorageBaseUrl + "/" + slug + "/" + encodedPath;

        return ResponseEntity
                .status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, imageUri)
                .build();
    }

    String getImage(String slug, String image) {
        if (tenantRegistry.getRestaurantId(slug) == null || !isSafeObjectPath(image)) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return imageStorageBaseUrl + "/" + slug + "/" + image;
    }

    @GetMapping("/getImageStorage")
    public String getImageStorage(@org.springframework.web.bind.annotation.PathVariable String slug) {
        if (tenantRegistry.getRestaurantId(slug) == null) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return imageStorageBaseUrl + "/" + slug + "/";
    }

    private boolean isSafeObjectPath(String imagePath) {
        if (imagePath == null || imagePath.isBlank() || imagePath.contains("\\") || imagePath.contains("%") || imagePath.contains("..")) return false;
        return imagePath.matches("[A-Za-z0-9._/-]+") && !imagePath.startsWith("/") && !imagePath.endsWith("/")
                && java.util.Arrays.stream(imagePath.split("/", -1)).noneMatch(part -> part.isBlank() || part.equals(".") || part.equals(".."));
    }

}
