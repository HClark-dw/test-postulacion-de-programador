package com.architecture.inventory.dto;

import java.math.BigDecimal;

public record AvailabilityItemResult(
        String sku,
        Integer requestedQuantity,
        Integer availableQuantity,
        BigDecimal unitPrice,
        boolean available
) {
}
