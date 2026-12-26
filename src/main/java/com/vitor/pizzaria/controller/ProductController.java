package com.vitor.pizzaria.controller;

import com.vitor.pizzaria.model.dto.*;
import com.vitor.pizzaria.service.ProductService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.multipart.MultipartFile;
import java.io.InputStream;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import java.util.Map;
import java.util.UUID;

import java.util.List;

@RestController
@RequestMapping("/{slug}/api")
class ProductController {

    private final ProductService productService;
    private final com.vitor.pizzaria.service.ImageService imageService;
    ProductController(ProductService productService, com.vitor.pizzaria.service.ImageService imageService) {
        this.productService = productService;
        this.imageService = imageService;
    }

    @GetMapping("/catalog")
    public List<CategoryResponse> getCatalog() {
        return productService.getCatalog();
    }

    @GetMapping("/admin/catalog")
    public List<CategoryResponse> getAdminCatalog() {
        return productService.getAdminCatalog();
    }

    @PostMapping(value = "/admin/images", consumes = "multipart/form-data")
    public ResponseEntity<?> uploadImage(@PathVariable String slug, @RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie uma imagem válida de até 10 MB.");
        }
        try (InputStream input = file.getInputStream()) {
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("imageUrl", imageService.upload(slug, input)));
        }
    }

    @PostMapping("/admin/products")
    public ResponseEntity<?> createProduct(@RequestBody ProductService.ProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", productService.saveProduct(request, null).getId()));
    }

    @PutMapping("/admin/products/{id}")
    public ResponseEntity<?> updateProduct(@PathVariable UUID id, @RequestBody ProductService.ProductRequest request) {
        productService.saveProduct(request, id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/admin/products/{id}")
    public ResponseEntity<Void> deleteProduct(@PathVariable UUID id) {
        productService.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }

}
