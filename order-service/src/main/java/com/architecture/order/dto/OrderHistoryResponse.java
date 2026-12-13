package com.architecture.order.dto;

import com.architecture.order.domain.OrderStatus;
import java.util.List;

public record OrderHistoryResponse(
        String orderId,
        OrderStatus currentStatus,
        List<OrderStatusHistoryEntry> history
) {
}
