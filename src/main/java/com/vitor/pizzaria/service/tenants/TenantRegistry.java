package com.vitor.pizzaria.service.tenants;

import com.vitor.pizzaria.model.entity.Restaurant;
import com.vitor.pizzaria.repository.RestaurantRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.UUID;

@Service
public class TenantRegistry {

    private static final Pattern SAFE_SLUG = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    private final RestaurantRepository restaurantRepository;
    private final Map<String, UUID> tenants = new ConcurrentHashMap<>();

    public TenantRegistry(RestaurantRepository restaurantRepository) {
        this.restaurantRepository = restaurantRepository;
    }

    @PostConstruct
    public void loadTenants() {

        List<Restaurant> restaurants = restaurantRepository.findAll();
        Map<String, UUID> loadedTenants = new ConcurrentHashMap<>();
        for (Restaurant restaurant : restaurants) {
            loadedTenants.put(restaurant.getSlug(), restaurant.getId());
        }
        tenants.clear();
        tenants.putAll(loadedTenants);
    }

    public UUID getRestaurantId(String slug) {
        return slug == null || !SAFE_SLUG.matcher(slug).matches() ? null : tenants.get(slug);
    }

    public UUID findRestaurantId(String slug) {
        if (slug == null || !SAFE_SLUG.matcher(slug).matches()) return null;
        Restaurant restaurant = restaurantRepository.getRestaurantBySlug(slug);
        return restaurant == null ? null : restaurant.getId();
    }

}
