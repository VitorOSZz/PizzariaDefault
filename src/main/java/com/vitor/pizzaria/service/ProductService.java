package com.vitor.pizzaria.service;

import com.vitor.pizzaria.model.dto.*;
import com.vitor.pizzaria.model.entity.*;
import com.vitor.pizzaria.enums.ImageFitType;
import com.vitor.pizzaria.enums.UpdateAction;
import com.vitor.pizzaria.repository.*;
import com.vitor.pizzaria.service.tenants.TenantContext;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;
import java.time.OffsetDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.context.SecurityContextHolder;
@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductPriceRepository productPriceRepository;
    private final CategoryRepository categoryRepository;
    private final TenantContext tenantContext;
    private final SizeRepository sizeRepository;
    private final UpdateRepository updateRepository;
    private final UserAccountRepository userAccountRepository;
    private final EntityTypeRepository entityTypeRepository;


    public ProductService(ProductRepository productRepository, ProductPriceRepository productPriceRepository, CategoryRepository categoryRepository, TenantContext tenantContext, SizeRepository sizeRepository, UpdateRepository updateRepository, UserAccountRepository userAccountRepository, EntityTypeRepository entityTypeRepository) {
        this.productRepository = productRepository;
        this.productPriceRepository = productPriceRepository;
        this.categoryRepository = categoryRepository;
        this.tenantContext = tenantContext;
        this.sizeRepository = sizeRepository;
        this.updateRepository = updateRepository;
        this.userAccountRepository = userAccountRepository;
        this.entityTypeRepository = entityTypeRepository;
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
                .filter(product -> product.getDeletedAt() == null)
                .filter(product -> includeInactive || Boolean.TRUE.equals(product.getCategory().getActive()))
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
                        .filter(productPrice -> Boolean.TRUE.equals(productPrice.getActive()))
                        .toList();

                List<ProductResponse> productsResponsesInThatSize = new ArrayList<>();
                for (ProductPrice productPrice : productsInThatSize) {
                    Product product = products.get(productPrice.getProductId());
                    if (product == null) continue;
                    if (!includeInactive && !Boolean.TRUE.equals(productPrice.getActive()) && Boolean.TRUE.equals(product.getActive())) continue;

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

        boolean creating = productId == null;
        Product product = creating ? new Product() : productRepository.findByIdAndRestaurantId(productId, tenant)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Map<String, Object> before = creating ? null : snapshot(product);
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
        product.setUpdatedAt(OffsetDateTime.now());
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
        Update update = newUpdate(product, creating ? UpdateAction.INSERT : UpdateAction.UPDATE,
                before, snapshot(product));
        update = updateRepository.saveAndFlush(update);
        product.setLastUpdate(update);
        productRepository.save(product);
        return product;
    }

    @Transactional
    public void deleteProduct(UUID productId) {
        UUID tenant = tenantContext.getTenantId();
        Product product = productRepository.findByIdAndRestaurantId(productId, tenant)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Map<String, Object> before = snapshot(product);
        Update update = updateRepository.saveAndFlush(newUpdate(product, UpdateAction.DELETE, before, null));
        product.setLastUpdate(update);
        product.setActive(false);
        product.setDeletedAt(OffsetDateTime.now());
        product.setUpdatedAt(OffsetDateTime.now());
        productRepository.save(product);
        List<ProductPrice> prices = productPriceRepository.getProductPricesByRestaurantIdAndProductId(tenant, productId);
        prices.forEach(price -> price.setActive(false));
        productPriceRepository.saveAll(prices);
    }

    private Update newUpdate(Product product, UpdateAction action, Map<String, Object> before, Map<String, Object> after) {
        String email = SecurityContextHolder.getContext().getAuthentication() == null ? null
                : SecurityContextHolder.getContext().getAuthentication().getName();
        if (email == null || email.equals("anonymousUser")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        UserAccount user = userAccountRepository.findByEmail(email)
                .filter(account -> account.getRestaurant() != null && product.getRestaurant().getId().equals(account.getRestaurant().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        Update update = new Update();
        update.setAction(action);
        update.setEntityId(product.getId());
        update.setRestaurant(product.getRestaurant());
        update.setEntityType(entityTypeRepository.findByCode("product")
                .orElseThrow(() -> new IllegalStateException("Entity type 'product' is not configured.")));
        update.setUser(user);
        update.setCreatedAt(OffsetDateTime.now());
        update.setRowBefore(before);
        update.setRowAfter(after);
        return update;
    }

    private Map<String, Object> snapshot(Product product) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("entity_type", "PRODUCT");
        values.put("product_id", product.getId().toString());
        values.put("restaurant_id", product.getRestaurant().getId().toString());
        values.put("category_id", product.getCategory() == null ? null : product.getCategory().getId().toString());
        values.put("active", product.getActive());
        values.put("sort_order", product.getSortOrder());
        values.put("name", product.getName());
        values.put("description", product.getDescription());
        values.put("image_url", product.getImageUrl());
        values.put("image_fit", product.getImageFit() == null ? null : product.getImageFit().name());
        values.put("created_at", product.getCreatedAt() == null ? null : product.getCreatedAt().toString());
        values.put("updated_at", product.getUpdatedAt() == null ? null : product.getUpdatedAt().toString());
        values.put("deleted_at", product.getDeletedAt() == null ? null : product.getDeletedAt().toString());
        return values;
    }

    public record ProductRequest(UUID categoryId, String name, String description, String imageUrl, ImageFitType imageFit, Boolean active, List<PriceRequest> prices) {}
    public record PriceRequest(UUID sizeId, Integer priceCents) {}
}
