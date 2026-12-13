package com.architecture.order.dto;

import java.math.BigDecimal;

public record InventoryAvailabilityItem(
        String sku,
        Integer requestedQuantity,
        Integer availableQuantity,
        BigDecimal unitPrice,
        boolean available
) {
}
