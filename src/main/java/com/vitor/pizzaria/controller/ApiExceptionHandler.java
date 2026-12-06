package com.vitor.pizzaria.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice(assignableTypes = {ProductController.class, ImageController.class, AdminSettingsController.class})
class ApiExceptionHandler {

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<Map<String, String>> handleUnsupportedMediaTypeException() {
        return ResponseEntity
                .status(415)
                .body(Map.of("message", "Content-Type não suportado."));
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    ResponseEntity<Map<String, String>> handleResponseStatusException(org.springframework.web.server.ResponseStatusException exception) {
        String message = exception.getReason() == null ? "Falha na solicitação." : exception.getReason();
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message", message, "detail", message));
    }
}
