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

@Service
public class ImageStorageService {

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
        if (serviceRoleKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Armazenamento de imagens não configurado.");
        }
        String marker = "/object/public/";
        int bucketStart = publicBaseUrl.indexOf(marker);
        if (bucketStart < 0) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "URL pública do armazenamento inválida.");
        }
        String bucketPath = publicBaseUrl.substring(bucketStart + marker.length());
        int bucketEnd = bucketPath.indexOf('/');
        String bucket = bucketEnd < 0 ? bucketPath : bucketPath.substring(0, bucketEnd);
        if (bucket.isBlank()) throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Bucket do armazenamento inválido.");
        String filename = UUID.randomUUID() + ".webp";
        String objectPath = tenantSlug + "/" + filename;
        String endpoint = publicBaseUrl.substring(0, bucketStart) + "/object/" + bucket + "/" + objectPath;
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + serviceRoleKey)
                .header("apikey", serviceRoleKey)
                .header("Content-Type", "image/webp")
                .header("x-upsert", "false")
                .POST(HttpRequest.BodyPublishers.ofByteArray(optimizedImage))
                .build();
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível armazenar a imagem.");
            }
            return filename;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Envio da imagem interrompido.");
        } catch (IOException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Falha ao enviar a imagem ao armazenamento.", exception);
        }
    }
}
