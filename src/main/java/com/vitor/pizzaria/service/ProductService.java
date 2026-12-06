package com.vitor.pizzaria.service;

import com.vitor.pizzaria.model.dto.*;
import com.vitor.pizzaria.model.entity.*;
import com.vitor.pizzaria.enums.ImageFitType;
import com.vitor.pizzaria.repository.*;
import com.vitor.pizzaria.service.tenants.TenantContext;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;
import java.time.OffsetDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductPriceRepository productPriceRepository;
    private final CategoryRepository categoryRepository;
    private final TenantContext tenantContext;
    private final SizeRepository sizeRepository;


    public ProductService(ProductRepository productRepository, ProductPriceRepository productPriceRepository, CategoryRepository categoryRepository, TenantContext tenantContext, SizeRepository sizeRepository) {
        this.productRepository = productRepository;
        this.productPriceRepository = productPriceRepository;
        this.categoryRepository = categoryRepository;
        this.tenantContext = tenantContext;
        this.sizeRepository = sizeRepository;
    }

    public List<CategoryResponse> getCatalog() {
        return getCatalog(false);
    }

    private List<CategoryResponse> getCatalog(boolean includeInactive) {
        UUID tenant = tenantContext.getTenantId();
        List<CategoryResponse> catalog = new ArrayList<>();

        // Queries

        Map<UUID, Product> products = (includeInactive
                ? productRepository.getProductsByRestaurantId(tenant)
                : productRepository.getProductsByRestaurantIdAndActiveTrue(tenant))
                .stream()
                .collect(Collectors.toMap(
                        Product::getId,
                        product -> product
                ));

        Map<UUID, ProductPrice> productPrices = (includeInactive
                ? productPriceRepository.getProductPricesByRestaurantId(tenant)
                : productPriceRepository.getProductPricesByRestaurantIdAndActiveTrue(tenant))
                .stream()
                .collect(Collectors.toMap(
                        ProductPrice::getId,
                        productPrice -> productPrice
                ));

        Map<UUID, Size> sizes = (includeInactive
                ? sizeRepository.getSizesByRestaurantIdAndDeletedAtIsNull(tenant)
                : sizeRepository.getSizesByRestaurantIdAndActiveTrueAndDeletedAtIsNull(tenant))
                .stream()
                .collect(Collectors.toMap(
                        Size::getId,
                        size -> size
                ));

        List<Category> categories = includeInactive
                ? categoryRepository.getCategoriesByRestaurantIdAndDeletedAtIsNull(tenant)
                : categoryRepository.getCategoriesByRestaurantIdAndActiveTrueAndDeletedAtIsNull(tenant);
        for (Category category : categories) {
            HashMap<UUID, SizeResponse> sizesResponse = new HashMap<>();
            List<ProductResponse> productsInCategory = products.values().stream()
                    .filter(product -> category.getId().equals(product.getCategory().getId()))
                    .map(product -> {
                        ProductPrice price = productPrices.values().stream()
                                .filter(productPrice -> product.getId().equals(productPrice.getProductId()))
                                .filter(productPrice -> tenant.equals(productPrice.getRestaurantId()))
                                .filter(productPrice -> includeInactive || Boolean.TRUE.equals(productPrice.getActive()))
                                .findFirst()
                                .orElse(null);
                        if (price == null) return null;
                        return new ProductResponse(
                                product.getId(), product.getName(), product.getDescription(),
                                price.getPriceCents(), product.getImageUrl(), product.getImageFit(),
                                product.getSortOrder(), category.getId(), category.getName(),
                                Boolean.TRUE.equals(product.getActive())
                        );
                    })
                    .filter(Objects::nonNull)
                    .toList();

            for (Size size : sizes
                    .values()
                    .stream()
                    .filter(size -> ( size.getCategoryId().equals(category.getId()))).toList()
            ) {
                // Filter by productPrice
                List<ProductPrice> productsInThatSize = productPrices
                        .values()
                        .stream()
                        .filter(productPrice -> (
                                size.getId().equals(productPrice.getSizeId())
                                ))
                        .filter(productPrice -> (
                                tenant.equals(productPrice.getRestaurantId())
                                ))
                        .toList();

                List<ProductResponse> productsResponsesInThatSize = new ArrayList<>();
                for (ProductPrice productPrice : productsInThatSize) {
                    Product product = products.get(productPrice.getProductId());
                    if (product == null) continue;
                    if (!Boolean.TRUE.equals(productPrice.getActive()) && Boolean.TRUE.equals(product.getActive())) continue;

                    productsResponsesInThatSize.add(
                            new ProductResponse(
                                    productPrice.getProductId(),
                                    product.getName(),
                                    product.getDescription(),
                                    productPrice.getPriceCents(),
                                    product.getImageUrl(),
                                    product.getImageFit(),
                                    product.getSortOrder(),
                                    product.getCategory().getId(),
                                    product.getCategory().getName(),
                                    Boolean.TRUE.equals(product.getActive())
                            )
                    );
                }

                System.out.println("Products in that size: " + productsResponsesInThatSize);
                sizesResponse.put(
                        size.getId(),
                        new SizeResponse (
                                size.getId(),
                                productsResponsesInThatSize,
                                size.getName(),
                                size.getImageUrl(),
                                size.getImageFit(),
                                size.getSortOrder(),
                                size.getMaxFlavors() == null ? 1 : size.getMaxFlavors(),
                                Boolean.TRUE.equals(size.getActive())
                        )
                );
            }

            catalog.add(
                    new CategoryResponse(
                            category.getId(),
                            sizesResponse.values().stream().toList(),
                            productsInCategory,
                            category.getName(),
                            category.getDescription(),
                            category.getImageUrl(),
                            category.getSortOrder(),
                            Boolean.TRUE.equals(category.getActive())
                    )
            );
        }

        catalog.sort(Comparator.comparing(CategoryResponse::sort_order).reversed());

        return catalog;
    }

    @Transactional
    public List<CategoryResponse> getAdminCatalog() {
        return getCatalog(true);
    }

    @Transactional
    public Product saveProduct(ProductRequest request, UUID productId) {
        UUID tenant = tenantContext.getTenantId();
        if (tenant == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Category category = categoryRepository.getCategoryByIdAndRestaurantId(request.categoryId(), tenant);
        if (category == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Categoria inválida.");
        if (request.name() == null || request.name().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nome obrigatório.");
        if (request.prices() == null || request.prices().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe ao menos um preço.");

        Product product = productId == null ? new Product() : productRepository.findById(productId)
                .filter(existing -> tenant.equals(existing.getRestaurant().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (productId == null) {
            product.setId(UUID.randomUUID());
            product.setRestaurant(new Restaurant());
            product.getRestaurant().setId(tenant);
            product.setSortOrder(0);
            OffsetDateTime now = OffsetDateTime.now();
            product.setCreatedAt(now);
            product.setUpdatedAt(now);
        }
        product.setCategory(category);
        product.setName(request.name().trim());
        product.setDescription(request.description());
        product.setImageUrl(request.imageUrl());
        List<Size> sizes = sizeRepository.getSizesByRestaurantIdAndCategoryIdAndActiveTrueAndDeletedAtIsNull(tenant, category.getId());
        Map<UUID, Integer> prices = new HashMap<>();
        for (PriceRequest price : request.prices()) {
            if (price.priceCents() == null || price.priceCents() < 0 || prices.put(price.sizeId(), price.priceCents()) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Preços inválidos.");
            }
        }
        Set<UUID> allowedSizes = sizes.stream().map(Size::getId).collect(Collectors.toSet());
        if (prices.isEmpty() || !allowedSizes.containsAll(prices.keySet())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tamanho inválido.");
        product.setImageFit(request.imageFit() == null ? ImageFitType.COVER : request.imageFit());
        product.setActive(Boolean.TRUE.equals(request.active()));
        product = productRepository.save(product);
        List<ProductPrice> existingPrices = productPriceRepository.getProductPricesByRestaurantIdAndProductId(tenant, product.getId());
        for (ProductPrice existing : existingPrices) {
            if (prices.containsKey(existing.getSizeId())) {
                existing.setPriceCents(prices.get(existing.getSizeId()));
                existing.setActive(true);
            } else {
                existing.setActive(false);
            }
        }
        Set<UUID> knownSizes = existingPrices.stream().map(ProductPrice::getSizeId).collect(Collectors.toSet());
        for (Map.Entry<UUID, Integer> price : prices.entrySet()) {
            if (!knownSizes.contains(price.getKey())) {
                ProductPrice newPrice = new ProductPrice();
                newPrice.setId(UUID.randomUUID());
                newPrice.setProductId(product.getId());
                newPrice.setRestaurant(tenant);
                newPrice.setActive(true);
                newPrice.setPriceCents(price.getValue());
                newPrice.setSizeId(price.getKey());
                newPrice.setCreatedAt(OffsetDateTime.now());
                newPrice.setUpdatedAt(OffsetDateTime.now());
                existingPrices.add(newPrice);
            }
        }
        productPriceRepository.saveAll(existingPrices);
        return product;
    }

    @Transactional
    public void deleteProduct(UUID productId) {
        UUID tenant = tenantContext.getTenantId();
        Product product = productRepository.findById(productId)
                .filter(existing -> tenant != null && tenant.equals(existing.getRestaurant().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        product.setActive(false);
        productRepository.save(product);
        List<ProductPrice> prices = productPriceRepository.getProductPricesByRestaurantIdAndProductId(tenant, productId);
        prices.forEach(price -> price.setActive(false));
        productPriceRepository.saveAll(prices);
    }

    public record ProductRequest(UUID categoryId, String name, String description, String imageUrl, ImageFitType imageFit, Boolean active, List<PriceRequest> prices) {}
    public record PriceRequest(UUID sizeId, Integer priceCents) {}
}
