package com.vitor.pizzaria.model.dto;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CategoryResponse(
        UUID id,
        List<SizeResponse> sizes,
        List<ProductResponse> products,
        String name,
        String description,
        String imageUrl,
        // String image,
        int sort_order,
        boolean active
) {
}
