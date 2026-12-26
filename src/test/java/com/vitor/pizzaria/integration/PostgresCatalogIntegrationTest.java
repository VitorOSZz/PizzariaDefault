package com.vitor.pizzaria.integration;

import com.vitor.pizzaria.enums.ImageFitType;
import com.vitor.pizzaria.model.entity.Category;
import com.vitor.pizzaria.model.entity.Product;
import com.vitor.pizzaria.model.entity.ProductPrice;
import com.vitor.pizzaria.model.entity.Restaurant;
import com.vitor.pizzaria.model.entity.Size;
import com.vitor.pizzaria.repository.CategoryRepository;
import com.vitor.pizzaria.repository.ProductPriceRepository;
import com.vitor.pizzaria.repository.ProductRepository;
import com.vitor.pizzaria.repository.RestaurantRepository;
import com.vitor.pizzaria.repository.SizeRepository;
import com.vitor.pizzaria.repository.UserAccountRepository;
import com.vitor.pizzaria.service.tenants.TenantRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@LocalPostgresTest
class PostgresCatalogIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired RestaurantRepository restaurantRepository;
    @Autowired CategoryRepository categoryRepository;
    @Autowired SizeRepository sizeRepository;
    @Autowired ProductRepository productRepository;
    @Autowired ProductPriceRepository priceRepository;
    @Autowired TenantRegistry tenantRegistry;
    @Autowired UserAccountRepository userAccountRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    private Restaurant first;
    private Restaurant second;
    private final List<Product> firstProducts = new ArrayList<>();
    private final List<Product> secondProducts = new ArrayList<>();

    @BeforeEach
    void setUpIsolatedDatabaseData() {
        jdbc.update("delete from product_prices");
        jdbc.update("delete from products");
        jdbc.update("delete from sizes");
        jdbc.update("delete from categories");
        jdbc.update("delete from users");
        jdbc.update("delete from restaurants");
        firstProducts.clear();
        secondProducts.clear();
        first = restaurant("integ-one");
        second = restaurant("integ-two");
        saveAdmin("one-admin@pizzaria.test", first);
        saveAdmin("two-admin@pizzaria.test", second);
        List<Category> firstCategories = categories(first, 3);
        List<Category> secondCategories = categories(second, 3);
        List<Size> allSizes = new ArrayList<>();
        for (Category category : firstCategories) allSizes.addAll(sizes(first, category, 4));
        int firstSizesCount = allSizes.size();
        for (Category category : secondCategories) allSizes.addAll(sizes(second, category, 4));
        makeProducts(first, firstCategories, allSizes.subList(0, firstSizesCount), 10, firstProducts);
        makeProducts(second, secondCategories, allSizes.subList(firstSizesCount, allSizes.size()), 15, secondProducts);
        tenantRegistry.loadTenants();
    }

    @Test
    void should_ReturnExactCatalogAndIsolateRestaurants_When_CatalogEndpointsAreRequested() throws Exception {
        mockMvc.perform(get("/integ-one/api/catalog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(3)))
                .andExpect(jsonPath("$[0].sizes", org.hamcrest.Matchers.hasSize(4)));
        mockMvc.perform(get("/integ-two/api/catalog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(3)));

        List<String> firstNames = jdbc.queryForList("select name from products where restaurant_id = ? order by name", String.class, first.getId());
        List<String> secondNames = jdbc.queryForList("select name from products where restaurant_id = ? order by name", String.class, second.getId());
        assertEquals(10, firstNames.size());
        assertEquals(15, secondNames.size());
        assertTrue(firstNames.stream().noneMatch(name -> name.startsWith("two-")));
        assertTrue(secondNames.stream().noneMatch(name -> name.startsWith("one-")));

        mockMvc.perform(get("/integ-one/api/catalog"))
                .andExpect(jsonPath("$[*].sizes[*].products[*].id", org.hamcrest.Matchers.hasSize(10)));
        mockMvc.perform(get("/integ-two/api/catalog"))
                .andExpect(jsonPath("$[*].sizes[*].products[*].id", org.hamcrest.Matchers.hasSize(15)));
    }

    @Test
    void should_PersistCrudAndRejectForeignTenantMutation_When_ProductIsUpdatedAndDeleted() {
        Product target = firstProducts.getFirst();
        Product foreign = secondProducts.getFirst();
        target.setName("Alterado no PostgreSQL");
        productRepository.saveAndFlush(target);
        assertEquals("Alterado no PostgreSQL", productRepository.findById(target.getId()).orElseThrow().getName());

        long productCountBefore = productRepository.count();
        productRepository.delete(target);
        productRepository.flush();
        assertTrue(productRepository.findById(target.getId()).isEmpty());
        assertEquals(productCountBefore - 1, productRepository.count());

        assertTrue(productRepository.findById(foreign.getId()).isPresent());
        assertEquals(second.getId(), productRepository.findById(foreign.getId()).orElseThrow().getRestaurant().getId());
        assertEquals(24, productRepository.count());
        assertEquals(25, priceRepository.count());
    }

    @Test
    void should_KeepTenantCatalogsIsolated_When_RequestsRunConcurrently() throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<String> firstRequest = () -> mockMvc.perform(get("/integ-one/api/catalog"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            Callable<String> secondRequest = () -> mockMvc.perform(get("/integ-two/api/catalog"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            var firstResult = executor.submit(firstRequest);
            var secondResult = executor.submit(secondRequest);
            String firstCatalog = firstResult.get();
            String secondCatalog = secondResult.get();
            assertTrue(firstCatalog.contains("one-product-"));
            assertTrue(!firstCatalog.contains("two-product-"));
            assertTrue(secondCatalog.contains("two-product-"));
            assertTrue(!secondCatalog.contains("one-product-"));
        }
    }

    @Test
    void should_RejectForeignTenantImageUploadAndDelete_When_AdminChangesSlug() throws Exception {
        var sessionCookie = login("one-admin@pizzaria.test");
        MockMultipartFile file = new MockMultipartFile("file", "photo.png", "image/png", new byte[]{1, 2, 3});
        mockMvc.perform(multipart("/integ-two/api/admin/images").file(file).with(csrf()).cookie(sessionCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/integ-two/api/admin/images/123e4567-e89b-12d3-a456-426614174000.webp")
                        .with(csrf()).cookie(sessionCookie))
                .andExpect(status().isForbidden());
    }

    private Restaurant restaurant(String slug) {
        Restaurant value = new Restaurant();
        value.setId(UUID.randomUUID()); value.setStatus("ACTIVE"); value.setName(slug); value.setSlug(slug);
        value.setCreatedAt(OffsetDateTime.now()); value.setUpdatedAt(OffsetDateTime.now());
        return restaurantRepository.saveAndFlush(value);
    }

    private void saveAdmin(String email, Restaurant restaurant) {
        var now = OffsetDateTime.now();
        var user = new com.vitor.pizzaria.model.entity.UserAccount();
        user.setId(UUID.randomUUID()); user.setRestaurant(restaurant); user.setName(email); user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("integration-password")); user.setRole("ADMIN"); user.setActive(true);
        user.setCreatedAt(now); user.setUpdatedAt(now);
        userAccountRepository.saveAndFlush(user);
    }

    private jakarta.servlet.http.Cookie login(String email) throws Exception {
        var result = mockMvc.perform(post("/login").with(csrf()).param("username", email).param("password", "integration-password"))
                .andExpect(status().is3xxRedirection()).andReturn();
        return result.getResponse().getCookie("JSESSIONID");
    }

    private List<Category> categories(Restaurant restaurant, int count) {
        List<Category> result = new ArrayList<>();
        for (int index = 1; index <= count; index++) {
            Category category = new Category(); category.setRestaurantId(restaurant.getId()); category.setName(restaurant.getSlug() + "-category-" + index);
            category.setSortOrder(index); category.setActive(true); category.setCreatedAt(OffsetDateTime.now()); category.setUpdatedAt(OffsetDateTime.now());
            result.add(categoryRepository.saveAndFlush(category));
        }
        return result;
    }

    private List<Size> sizes(Restaurant restaurant, Category category, int count) {
        List<Size> result = new ArrayList<>();
        for (int index = 1; index <= count; index++) {
            Size size = new Size(); size.setId(UUID.randomUUID()); size.setRestaurant(restaurant.getId()); size.setCategory(category.getId());
            size.setName(restaurant.getSlug() + "-size-" + index); size.setSortOrder(index); size.setMaxFlavors(1); size.setActive(true);
            size.setCreatedAt(OffsetDateTime.now()); size.setUpdatedAt(OffsetDateTime.now()); size.setImageFit(ImageFitType.COVER.name());
            result.add(sizeRepository.saveAndFlush(size));
        }
        return result;
    }

    private void makeProducts(Restaurant restaurant, List<Category> categories, List<Size> sizes, int count, List<Product> target) {
        for (int index = 0; index < count; index++) {
            Category category = categories.get(index % categories.size());
            Product product = new Product(); product.setId(UUID.randomUUID()); product.setRestaurant(restaurant); product.setCategory(category);
            product.setName((restaurant == first ? "one-" : "two-") + "product-" + index); product.setActive(true); product.setSortOrder(index);
            product.setImageFit(ImageFitType.COVER); product.setCreatedAt(OffsetDateTime.now()); product.setUpdatedAt(OffsetDateTime.now());
            product = productRepository.saveAndFlush(product);
            ProductPrice price = new ProductPrice(); price.setId(UUID.randomUUID()); price.setProductId(product.getId()); price.setRestaurant(restaurant.getId());
            price.setSizeId(sizes.stream().filter(size -> size.getCategoryId().equals(category.getId())).toList().get(index % 4).getId()); price.setPriceCents(1000 + index); price.setActive(true);
            price.setCreatedAt(OffsetDateTime.now()); price.setUpdatedAt(OffsetDateTime.now()); priceRepository.saveAndFlush(price);
            target.add(product);
        }
    }
}
