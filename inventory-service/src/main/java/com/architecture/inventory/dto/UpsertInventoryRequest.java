package com.architecture.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record UpsertInventoryRequest(
        @NotBlank(message = "sku must not be blank")
        String sku,
        @NotBlank(message = "name must not be blank")
        String name,
        @NotNull(message = "availableQuantity must not be null")
        @Min(value = 0, message = "availableQuantity must be >= 0")
        Integer availableQuantity,
        @NotNull(message = "unitPrice must not be null")
        @DecimalMin(value = "0.0", inclusive = true, message = "unitPrice must be >= 0")
        BigDecimal unitPrice
) {
}
