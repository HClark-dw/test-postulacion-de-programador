package com.architecture.order.dto;

import java.math.BigDecimal;

public record OrderItemResponse(
        String sku,
        Integer quantity,
        BigDecimal unitPrice
) {
}
