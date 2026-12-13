package com.architecture.order.dto;

import java.util.List;

public record InventoryAvailabilityResponse(
        boolean allAvailable,
        List<InventoryAvailabilityItem> items
) {
}
