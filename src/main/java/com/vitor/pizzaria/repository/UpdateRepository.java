package com.vitor.pizzaria.repository;

import com.vitor.pizzaria.model.entity.Update;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UpdateRepository extends JpaRepository<Update, UUID> {
}
