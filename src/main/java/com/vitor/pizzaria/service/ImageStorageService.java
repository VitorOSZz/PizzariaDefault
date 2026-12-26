package com.vitor.pizzaria.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class ImageStorageService {

    private static final Pattern SLUG_PATTERN = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    private final String publicBaseUrl;
    private final String serviceRoleKey;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public ImageStorageService(
            @Value("${image.storage.base-url}") String publicBaseUrl,
            @Value("${image.storage.service-role-key:}") String serviceRoleKey
    ) {
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
        this.serviceRoleKey = serviceRoleKey;
    }

    public String store(String tenantSlug, byte[] optimizedImage) {
        validateTenantSlug(tenantSlug);
        if (optimizedImage == null || optimizedImage.length == 0 || optimizedImage.length > 10 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Imagem inválida.");
        }
        if (serviceRoleKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Armazenamento de imagens não configurado.");
        }
        String bucket = bucketName();
        String filename = UUID.randomUUID() + ".webp";
        String objectPath = tenantSlug + "/" + filename;
        String endpoint = storageApiBase() + "/object/" + bucket + "/" + objectPath;
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + serviceRoleKey)
                .header("apikey", serviceRoleKey)
                .header("Content-Type", "image/webp")
                .header("x-upsert", "false")
                .POST(HttpRequest.BodyPublishers.ofByteArray(optimizedImage))
                .build();
        send(request, HttpStatus.BAD_GATEWAY);
        return filename;
    }

    public void delete(String tenantSlug, String objectName) {
        validateTenantSlug(tenantSlug);
        if (objectName == null || !objectName.matches("[0-9a-fA-F-]{36}\\.webp")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Caminho de imagem inválido.");
        }
        if (serviceRoleKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Armazenamento de imagens não configurado.");
        }
        String bucket = bucketName();
        String endpoint = storageApiBase() + "/object/" + bucket + "/" + tenantSlug + "/" + objectName;
        send(HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + serviceRoleKey)
                .header("apikey", serviceRoleKey)
                .header("Content-Type", "application/json")
                .method("DELETE", HttpRequest.BodyPublishers.noBody()).build(), HttpStatus.BAD_GATEWAY);
    }

    private String bucketName() {
        String marker = "/object/public/";
        int bucketStart = publicBaseUrl.indexOf(marker);
        if (bucketStart < 0) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "URL pública do armazenamento inválida.");
        String bucketPath = publicBaseUrl.substring(bucketStart + marker.length());
        int bucketEnd = bucketPath.indexOf('/');
        String bucket = bucketEnd < 0 ? bucketPath : bucketPath.substring(0, bucketEnd);
        if (!bucket.matches("[A-Za-z0-9_-]+")) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Bucket do armazenamento inválido.");
        return bucket;
    }

    private String storageApiBase() {
        int bucketStart = publicBaseUrl.indexOf("/object/public/");
        if (bucketStart < 0) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "URL pública do armazenamento inválida.");
        return publicBaseUrl.substring(0, bucketStart);
    }

    private void validateTenantSlug(String tenantSlug) {
        if (tenantSlug == null || !SLUG_PATTERN.matcher(tenantSlug).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private void send(HttpRequest request, HttpStatus failureStatus) {
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ResponseStatusException(failureStatus, "Não foi possível atualizar o armazenamento de imagens.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(failureStatus, "Operação de imagem interrompida.");
        } catch (IOException | IllegalArgumentException exception) {
            throw new ResponseStatusException(failureStatus, "Falha na comunicação com o armazenamento de imagens.");
        }
    }
}
