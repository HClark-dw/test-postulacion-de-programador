package com.architecture.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record AvailabilityCheckRequest(
        @NotEmpty(message = "items must not be empty")
        List<@Valid StockItemRequest> items
) {
}
