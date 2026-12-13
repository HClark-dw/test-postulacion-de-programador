package com.architecture.order.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.architecture.common.error.ErrorCode;
import com.architecture.common.error.InvalidOrderTransitionException;
import org.junit.jupiter.api.Test;

class OrderStatusTest {

    @Test
    void allowsValidTransitions() {
        assertTrue(OrderStatus.PENDING.canTransitionTo(OrderStatus.CONFIRMED));
        assertTrue(OrderStatus.PENDING.canTransitionTo(OrderStatus.FAILED));
        assertTrue(OrderStatus.PENDING.canTransitionTo(OrderStatus.CANCELLED));
        assertTrue(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.CANCELLED));

        assertDoesNotThrow(() -> OrderStatus.CONFIRMED.validateTransitionTo(OrderStatus.CANCELLED));
    }

    @Test
    void rejectsDuplicateCancellationWithSpecificErrorCode() {
        InvalidOrderTransitionException ex = assertThrows(
                InvalidOrderTransitionException.class,
                () -> OrderStatus.CANCELLED.validateTransitionTo(OrderStatus.CANCELLED)
        );
        assertEquals(ErrorCode.ORDER_ALREADY_CANCELLED, ex.getErrorCode());
    }

    @Test
    void rejectsInvalidTransitionsFromTerminalStates() {
        assertFalse(OrderStatus.FAILED.canTransitionTo(OrderStatus.CONFIRMED));
        assertFalse(OrderStatus.FAILED.canTransitionTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.PENDING));

        InvalidOrderTransitionException ex = assertThrows(
                InvalidOrderTransitionException.class,
                () -> OrderStatus.FAILED.validateTransitionTo(OrderStatus.CANCELLED)
        );
        assertEquals(ErrorCode.INVALID_ORDER_TRANSITION, ex.getErrorCode());
    }
}
