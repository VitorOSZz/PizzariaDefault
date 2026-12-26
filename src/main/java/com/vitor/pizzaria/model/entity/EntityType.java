package com.vitor.pizzaria.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "entity_types")
public class EntityType {
    @Id
    @Column(name = "entity_type_id", nullable = false)
    private UUID id;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "label", nullable = false, length = 100)
    private String label;

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }
}
