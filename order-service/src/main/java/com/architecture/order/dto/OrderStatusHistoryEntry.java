package com.architecture.order.dto;

import com.architecture.order.domain.OrderStatus;
import java.time.Instant;

public record OrderStatusHistoryEntry(
        OrderStatus previousStatus,
        OrderStatus newStatus,
        String reason,
        String traceId,
        Instant changedAt
) {
}
