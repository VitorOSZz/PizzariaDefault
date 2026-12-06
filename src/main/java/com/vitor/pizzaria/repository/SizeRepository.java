package com.vitor.pizzaria.repository;

import com.vitor.pizzaria.model.entity.Size;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.UUID;

public interface SizeRepository extends JpaRepository<Size, UUID> {
    List<Size> getSizesByRestaurantId(UUID tenant);

    List<Size> getSizesByRestaurantIdAndDeletedAtIsNull(UUID tenant);

    List<Size> getSizesByRestaurantIdAndCategoryId(UUID tenant, UUID categoryId);

    List<Size> getSizesByRestaurantIdAndActiveTrue(UUID tenant);

    List<Size> getSizesByRestaurantIdAndActiveTrueAndDeletedAtIsNull(UUID tenant);

    List<Size> getSizesByRestaurantIdAndCategoryIdAndActiveTrue(UUID tenant, UUID categoryId);

    List<Size> getSizesByRestaurantIdAndCategoryIdAndDeletedAtIsNull(UUID tenant, UUID categoryId);

    List<Size> getSizesByRestaurantIdAndCategoryIdAndActiveTrueAndDeletedAtIsNull(UUID tenant, UUID categoryId);
}
