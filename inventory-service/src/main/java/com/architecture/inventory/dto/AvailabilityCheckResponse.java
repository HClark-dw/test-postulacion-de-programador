package com.architecture.inventory.dto;

import java.util.List;

public record AvailabilityCheckResponse(
        boolean allAvailable,
        List<AvailabilityItemResult> items
) {
}
