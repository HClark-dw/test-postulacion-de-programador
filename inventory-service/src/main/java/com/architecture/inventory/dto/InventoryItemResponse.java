package com.architecture.inventory.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record InventoryItemResponse(
        String sku,
        String name,
        Integer availableQuantity,
        BigDecimal unitPrice,
        Instant updatedAt
) {
}
