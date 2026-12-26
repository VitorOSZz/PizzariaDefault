package com.vitor.pizzaria.controller;

import com.vitor.pizzaria.service.tenants.TenantContext;
import com.vitor.pizzaria.service.tenants.TenantRegistry;
import com.vitor.pizzaria.model.entity.Restaurant;
import com.vitor.pizzaria.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PagesControllerTest {

    @Autowired
    PagesController pagesController;

    @Autowired
    TenantContext tenantContext;

    @Autowired
    TenantRegistry tenantRegistry;

    @Autowired
    RestaurantRepository restaurantRepository;

    private String slug;
    private Model model;

    @BeforeEach
    void setUp() {
        slug = "pizzaria-default";
        model = new ExtendedModelMap();
        Restaurant restaurant = restaurantRepository.getRestaurantBySlug(slug);
        if (restaurant == null) {
            restaurant = new Restaurant();
            restaurant.setId(java.util.UUID.randomUUID());
            restaurant.setStatus("ACTIVE");
            restaurant.setName("Pizzaria Default");
            restaurant.setSlug(slug);
            restaurant.setCreatedAt(java.time.OffsetDateTime.now());
            restaurant.setUpdatedAt(java.time.OffsetDateTime.now());
            restaurant = restaurantRepository.saveAndFlush(restaurant);
        }
        tenantRegistry.loadTenants();
        tenantContext.setTenant(restaurant.getId(), slug);
    }

    @AfterEach
    void clearTenantContext() {
        tenantContext.clear();
    }

    @Test
    void getHomePage() {
        String homePage = pagesController.getHomePage(slug, model);
        System.out.println(homePage);

        assertEquals("pizzaria-default/index", homePage);
    }

    @Test
    void getAdminPage() {
        String adminPage = pagesController.getAdminPage(slug);
        System.out.println(adminPage);

        assertEquals("pizzaria-default/admin", adminPage);
    }

    @Test
    void getCheckoutPage() {
        String checkoutPage = pagesController.getCheckoutPage(slug, model);
        System.out.println(checkoutPage);

        assertEquals("pizzaria-default/checkout", checkoutPage);
    }
}
