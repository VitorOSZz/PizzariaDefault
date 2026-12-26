package com.vitor.pizzaria.repository;

import com.vitor.pizzaria.model.entity.EntityType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EntityTypeRepository extends JpaRepository<EntityType, UUID> {
    Optional<EntityType> findByCode(String code);
}
