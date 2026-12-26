package com.vitor.pizzaria.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.*;

class ImageStorageServiceTest {

    @Test
    void uploadsWebpWithContentTypeAndTenantScopedPath() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/storage/v1/object/menu/", exchange -> {
            assertEquals("image/webp", exchange.getRequestHeaders().getFirst("Content-Type"));
            assertEquals("Bearer secret", exchange.getRequestHeaders().getFirst("Authorization"));
            assertTrue(exchange.getRequestURI().getPath().matches("/storage/v1/object/menu/restaurant/[0-9a-f-]+\\.webp"));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            ImageStorageService storage = new ImageStorageService(
                    "http://127.0.0.1:" + port + "/storage/v1/object/public/menu", "secret");
            assertTrue(storage.store("restaurant", new byte[]{1, 2, 3}).endsWith(".webp"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reportsSupabaseUploadFailure() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/storage/v1/object/menu/", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
        try {
            ImageStorageService storage = new ImageStorageService(
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/storage/v1/object/public/menu", "secret");
            org.springframework.web.server.ResponseStatusException error = assertThrows(
                    org.springframework.web.server.ResponseStatusException.class,
                    () -> storage.store("restaurant", new byte[]{1}));
            assertEquals(502, error.getStatusCode().value());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void refusesTenantTraversalAndInvalidObjectNames() throws Exception {
        ImageStorageService storage = new ImageStorageService("https://example.test/storage/v1/object/public/menu", "secret");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> storage.store("../other", new byte[]{1}));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> storage.delete("restaurant", "../secret.webp"));
    }

    @Test
    void deletesOnlyServerNamedObjectsUnderValidatedTenantPath() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/storage/v1/object/menu/restaurant/", exchange -> {
            assertEquals("DELETE", exchange.getRequestMethod());
            assertTrue(exchange.getRequestURI().getPath().matches("/storage/v1/object/menu/restaurant/[0-9a-f-]{36}\\.webp"));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            ImageStorageService storage = new ImageStorageService(
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/storage/v1/object/public/menu", "secret");
            storage.delete("restaurant", "123e4567-e89b-12d3-a456-426614174000.webp");
        } finally {
            server.stop(0);
        }
    }
}
