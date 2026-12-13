package com.architecture.order.domain;

import com.architecture.common.error.ErrorCode;
import com.architecture.common.error.InvalidOrderTransitionException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Finite state machine for order lifecycle transitions.
 */
public enum OrderStatus {
    PENDING,
    CONFIRMED,
    CANCELLED,
    FAILED;

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(PENDING, EnumSet.of(CONFIRMED, FAILED, CANCELLED));
        ALLOWED_TRANSITIONS.put(CONFIRMED, EnumSet.of(CANCELLED));
        ALLOWED_TRANSITIONS.put(CANCELLED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED_TRANSITIONS.put(FAILED, EnumSet.noneOf(OrderStatus.class));
    }

    public boolean canTransitionTo(OrderStatus target) {
        return target != null && ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    public void validateTransitionTo(OrderStatus target) {
        if (this == CANCELLED && target == CANCELLED) {
            throw new InvalidOrderTransitionException(
                    ErrorCode.ORDER_ALREADY_CANCELLED,
                    "Order is already cancelled"
            );
        }
        if (!canTransitionTo(target)) {
            throw new InvalidOrderTransitionException(
                    ErrorCode.INVALID_ORDER_TRANSITION,
                    String.format("Invalid order transition from %s to %s", this, target)
            );
        }
    }
}
