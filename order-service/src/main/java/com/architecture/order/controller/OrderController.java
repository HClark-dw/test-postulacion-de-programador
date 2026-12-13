package com.architecture.order.controller;

import com.architecture.order.dto.CancelOrderRequest;
import com.architecture.order.dto.CreateOrderRequest;
import com.architecture.order.dto.OrderHistoryResponse;
import com.architecture.order.dto.OrderResponse;
import com.architecture.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
@Tag(name = "Orders", description = "Order creation, status query, status history, and cancellation")
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create and confirm an order after reserving inventory stock")
    public Mono<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        return orderService.createOrder(request);
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Get order details and current status")
    public Mono<OrderResponse> getOrder(@PathVariable String orderId) {
        return orderService.getOrder(orderId);
    }

    @GetMapping("/{orderId}/history")
    @Operation(summary = "Get order status transition history")
    public Mono<OrderHistoryResponse> getOrderHistory(@PathVariable String orderId) {
        return orderService.getOrderHistory(orderId);
    }

    @PatchMapping("/{orderId}/cancel")
    @Operation(summary = "Cancel an existing order if transition is valid")
    public Mono<OrderResponse> cancelOrder(
            @PathVariable String orderId,
            @Valid @RequestBody(required = false) CancelOrderRequest request) {
        return orderService.cancelOrder(orderId, request);
    }
}
