package com.vitor.pizzaria.service;

import com.vitor.pizzaria.model.dto.CategoryResponse;
import com.vitor.pizzaria.model.dto.ProductResponse;
import com.vitor.pizzaria.model.dto.SizeResponse;
import com.vitor.pizzaria.model.entity.Category;
import com.vitor.pizzaria.model.entity.Product;
import com.vitor.pizzaria.model.entity.ProductPrice;
import com.vitor.pizzaria.model.entity.Restaurant;
import com.vitor.pizzaria.model.entity.Size;
import com.vitor.pizzaria.repository.CategoryRepository;
import com.vitor.pizzaria.repository.ProductPriceRepository;
import com.vitor.pizzaria.repository.ProductRepository;
import com.vitor.pizzaria.repository.SizeRepository;
import com.vitor.pizzaria.repository.UpdateRepository;
import com.vitor.pizzaria.repository.UserAccountRepository;
import com.vitor.pizzaria.repository.EntityTypeRepository;
import com.vitor.pizzaria.service.tenants.TenantContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock ProductRepository products;
    @Mock ProductPriceRepository prices;
    @Mock CategoryRepository categories;
    @Mock TenantContext tenantContext;
    @Mock SizeRepository sizes;
    @Mock UpdateRepository updates;
    @Mock UserAccountRepository users;
    @Mock EntityTypeRepository entityTypes;

    private ProductService service;
    private UUID tenantId;
    private UUID categoryId;
    private UUID sizeId;

    @BeforeEach
    void setUp() {
        service = new ProductService(products, prices, categories, tenantContext, sizes, updates, users, entityTypes);
        tenantId = UUID.randomUUID();
        categoryId = UUID.randomUUID();
        sizeId = UUID.randomUUID();
        when(tenantContext.getTenantId()).thenReturn(tenantId);
    }

    @Test
    void should_ReturnCatalogWithAssociatedPrices_When_TenantHasCatalogData() {
        Category category = category(categoryId, tenantId, "Pizzas", 2);
        Size size = size(sizeId, tenantId, categoryId, "Grande", 1);
        Product product = product(UUID.randomUUID(), tenantId, category, "Margherita");
        ProductPrice price = price(product.getId(), sizeId, tenantId, 4590);
        when(products.getProductsByRestaurantIdAndActiveTrue(tenantId)).thenReturn(List.of(product));
        when(prices.getProductPricesByRestaurantIdAndActiveTrue(tenantId)).thenReturn(List.of(price));
        when(sizes.getSizesByRestaurantIdAndActiveTrueAndDeletedAtIsNull(tenantId)).thenReturn(List.of(size));
        when(categories.getCategoriesByRestaurantIdAndActiveTrueAndDeletedAtIsNull(tenantId)).thenReturn(List.of(category));

        List<CategoryResponse> result = service.getCatalog();

        assertEquals(1, result.size());
        assertEquals("Pizzas", result.getFirst().name());
        assertEquals(2, result.getFirst().sort_order());
        assertEquals(1, result.getFirst().sizes().size());
        SizeResponse returnedSize = result.getFirst().sizes().getFirst();
        assertEquals("Grande", returnedSize.name());
        assertEquals(1, returnedSize.products().size());
        ProductResponse returnedProduct = returnedSize.products().getFirst();
        assertEquals(product.getId(), returnedProduct.id());
        assertEquals(4590, returnedProduct.price());
        assertEquals(categoryId, returnedProduct.categoryId());
    }

    @Test
    void should_ExcludeAnotherTenantsProductsAndPrices_When_CatalogIsRequested() {
        UUID otherTenant = UUID.randomUUID();
        Category category = category(categoryId, tenantId, "Pizzas", 0);
        Size size = size(sizeId, tenantId, categoryId, "Grande", 0);
        Product product = product(UUID.randomUUID(), otherTenant, category, "Produto alheio");
        ProductPrice foreignPrice = price(product.getId(), sizeId, otherTenant, 5000);
        when(products.getProductsByRestaurantIdAndActiveTrue(tenantId)).thenReturn(List.of());
        when(prices.getProductPricesByRestaurantIdAndActiveTrue(tenantId)).thenReturn(List.of(foreignPrice));
        when(sizes.getSizesByRestaurantIdAndActiveTrueAndDeletedAtIsNull(tenantId)).thenReturn(List.of(size));
        when(categories.getCategoriesByRestaurantIdAndActiveTrueAndDeletedAtIsNull(tenantId)).thenReturn(List.of(category));

        List<CategoryResponse> result = service.getCatalog();

        assertEquals(1, result.size());
        assertTrue(result.getFirst().products().isEmpty());
        assertTrue(result.getFirst().sizes().getFirst().products().isEmpty());
        verify(products).getProductsByRestaurantIdAndActiveTrue(tenantId);
        verify(prices).getProductPricesByRestaurantIdAndActiveTrue(tenantId);
    }

    @Test
    void should_RejectNegativePrices_When_ProductIsCreated() {
        Category category = category(categoryId, tenantId, "Pizzas", 0);
        Size size = size(sizeId, tenantId, categoryId, "Grande", 0);
        when(categories.getCategoryByIdAndRestaurantId(categoryId, tenantId)).thenReturn(category);
        when(sizes.getSizesByRestaurantIdAndCategoryIdAndActiveTrueAndDeletedAtIsNull(tenantId, categoryId)).thenReturn(List.of(size));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.saveProduct(new ProductService.ProductRequest(categoryId, "Pizza", null, null, null, true,
                        List.of(new ProductService.PriceRequest(sizeId, -1))), null));

        assertEquals(400, exception.getStatusCode().value());
        verify(products, never()).save(any());
    }

    @Test
    void should_ReturnNotFound_When_ProductBelongsToAnotherTenant() {
        UUID foreignTenant = UUID.randomUUID();
        Product foreignProduct = product(UUID.randomUUID(), foreignTenant, category(categoryId, foreignTenant, "Pizzas", 0), "Pizza");
        when(products.findByIdAndRestaurantId(foreignProduct.getId(), tenantId)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> service.deleteProduct(foreignProduct.getId()));

        assertEquals(404, exception.getStatusCode().value());
        verify(products, never()).save(any());
        verify(prices, never()).saveAll(any());
    }

    private static Category category(UUID id, UUID tenant, String name, int order) {
        Category value = new Category(); value.setId(id); value.setRestaurantId(tenant); value.setName(name); value.setSortOrder(order); value.setActive(true); return value;
    }

    private static Size size(UUID id, UUID tenant, UUID categoryId, String name, int order) {
        Size value = new Size(); value.setId(id); value.setRestaurant(tenant); value.setCategory(categoryId); value.setName(name); value.setSortOrder(order); value.setActive(true); value.setMaxFlavors(1); return value;
    }

    private static Product product(UUID id, UUID tenant, Category category, String name) {
        Restaurant restaurant = new Restaurant(); restaurant.setId(tenant);
        Product value = new Product(); value.setId(id); value.setRestaurant(restaurant); value.setCategory(category); value.setName(name); value.setActive(true); value.setSortOrder(0); return value;
    }

    private static ProductPrice price(UUID productId, UUID sizeId, UUID tenant, int cents) {
        ProductPrice value = new ProductPrice(); value.setId(UUID.randomUUID()); value.setProductId(productId); value.setSizeId(sizeId); value.setRestaurant(tenant); value.setPriceCents(cents); value.setActive(true); return value;
    }
}
