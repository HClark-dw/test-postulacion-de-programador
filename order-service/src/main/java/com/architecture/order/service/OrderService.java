package com.architecture.order.service;

import com.architecture.common.error.ErrorCode;
import com.architecture.common.error.ResourceNotFoundException;
import com.architecture.common.trace.TraceIdUtils;
import com.architecture.order.client.InventoryWebClient;
import com.architecture.order.domain.Order;
import com.architecture.order.domain.OrderItem;
import com.architecture.order.domain.OrderStatus;
import com.architecture.order.domain.OrderStatusHistory;
import com.architecture.order.dto.CancelOrderRequest;
import com.architecture.order.dto.CreateOrderRequest;
import com.architecture.order.dto.InventoryAvailabilityItem;
import com.architecture.order.dto.InventoryAvailabilityResponse;
import com.architecture.order.dto.InventoryStockItem;
import com.architecture.order.dto.OrderHistoryResponse;
import com.architecture.order.dto.OrderItemRequest;
import com.architecture.order.dto.OrderResponse;
import com.architecture.order.mapper.OrderMapper;
import com.architecture.order.repository.OrderItemRepository;
import com.architecture.order.repository.OrderRepository;
import com.architecture.order.repository.OrderStatusHistoryRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final InventoryWebClient inventoryWebClient;
    private final OrderMapper orderMapper;
    private final TransactionalOperator transactionalOperator;

    public Mono<OrderResponse> createOrder(CreateOrderRequest request) {
        return Mono.deferContextual(ctx -> {
            String traceId = TraceIdUtils.extractTraceId(ctx);
            Map<String, Integer> aggregatedItems = aggregateItems(request.items());
            List<InventoryStockItem> stockItems = aggregatedItems.entrySet().stream()
                    .map(e -> new InventoryStockItem(e.getKey(), e.getValue()))
                    .toList();

            return createPendingOrder(request.customerId().trim(), aggregatedItems, traceId)
                    .flatMap(pending -> inventoryWebClient.reserveStock(stockItems)
                            .flatMap(availability -> confirmOrder(pending.order(), pending.items(), availability, traceId))
                            .onErrorResume(ex -> markOrderFailed(pending.order(), ex.getMessage(), traceId)
                                    .then(Mono.error(ex))));
        });
    }

    public Mono<OrderResponse> getOrder(String orderId) {
        return findOrderOrThrow(orderId)
                .flatMap(order -> orderItemRepository.findAllByOrderId(order.getOrderId())
                        .collectList()
                        .map(items -> orderMapper.toOrderResponse(order, items)));
    }

    public Mono<OrderHistoryResponse> getOrderHistory(String orderId) {
        return findOrderOrThrow(orderId)
                .flatMap(order -> historyRepository.findAllByOrderIdOrderByChangedAtAscIdAsc(order.getOrderId())
                        .collectList()
                        .map(entries -> new OrderHistoryResponse(
                                order.getOrderId(),
                                order.getStatus(),
                                orderMapper.toHistoryEntries(entries)
                        )));
    }

    public Mono<OrderResponse> cancelOrder(String orderId, CancelOrderRequest request) {
        return Mono.deferContextual(ctx -> {
            String traceId = TraceIdUtils.extractTraceId(ctx);
            String reason = (request != null && request.reason() != null && !request.reason().isBlank())
                    ? request.reason().trim()
                    : "Order cancelled by customer";

            return findOrderOrThrow(orderId)
                    .flatMap(order -> {
                        OrderStatus previousStatus = order.getStatus();
                        previousStatus.validateTransitionTo(OrderStatus.CANCELLED);

                        return orderItemRepository.findAllByOrderId(order.getOrderId())
                                .collectList()
                                .flatMap(items -> {
                                    Mono<Void> releaseStep = previousStatus == OrderStatus.CONFIRMED
                                            ? inventoryWebClient.releaseStock(toStockItems(items))
                                            : Mono.empty();

                                    return releaseStep.then(transactionalOperator.transactional(
                                            updateOrderAndAppendHistory(
                                                    order,
                                                    previousStatus,
                                                    OrderStatus.CANCELLED,
                                                    reason,
                                                    traceId
                                            ).map(updated -> orderMapper.toOrderResponse(updated, items))
                                    ));
                                });
                    });
        });
    }

    private Mono<PendingOrderBundle> createPendingOrder(
            String customerId, Map<String, Integer> aggregatedItems, String traceId) {
        Instant now = Instant.now();
        String orderId = UUID.randomUUID().toString();

        Order order = Order.builder()
                .orderId(orderId)
                .customerId(customerId)
                .status(OrderStatus.PENDING)
                .totalAmount(BigDecimal.ZERO)
                .createdAt(now)
                .updatedAt(now)
                .build();

        List<OrderItem> items = aggregatedItems.entrySet().stream()
                .map(entry -> OrderItem.builder()
                        .orderId(orderId)
                        .sku(entry.getKey())
                        .quantity(entry.getValue())
                        .unitPrice(BigDecimal.ZERO)
                        .build())
                .toList();

        OrderStatusHistory initialHistory = OrderStatusHistory.builder()
                .orderId(orderId)
                .previousStatus(null)
                .newStatus(OrderStatus.PENDING)
                .reason("Order received")
                .traceId(traceId)
                .changedAt(now)
                .build();

        return transactionalOperator.transactional(
                orderRepository.save(order)
                        .flatMap(savedOrder -> orderItemRepository.saveAll(items).collectList()
                                .flatMap(savedItems -> historyRepository.save(initialHistory)
                                        .thenReturn(new PendingOrderBundle(savedOrder, savedItems))))
        );
    }

    private Mono<OrderResponse> confirmOrder(
            Order order,
            List<OrderItem> items,
            InventoryAvailabilityResponse availability,
            String traceId) {
        Map<String, InventoryAvailabilityItem> bySku = availability.items().stream()
                .collect(Collectors.toMap(InventoryAvailabilityItem::sku, Function.identity()));

        BigDecimal total = BigDecimal.ZERO;
        for (OrderItem item : items) {
            InventoryAvailabilityItem priced = bySku.get(item.getSku());
            BigDecimal unitPrice = priced != null && priced.unitPrice() != null
                    ? priced.unitPrice()
                    : BigDecimal.ZERO;
            item.setUnitPrice(unitPrice);
            total = total.add(unitPrice.multiply(BigDecimal.valueOf(item.getQuantity())));
        }

        order.setTotalAmount(total);
        return transactionalOperator.transactional(
                orderItemRepository.saveAll(items).collectList()
                        .flatMap(savedItems -> updateOrderAndAppendHistory(
                                order,
                                OrderStatus.PENDING,
                                OrderStatus.CONFIRMED,
                                "Inventory reserved and order confirmed",
                                traceId
                        ).map(updatedOrder -> orderMapper.toOrderResponse(updatedOrder, savedItems)))
        );
    }

    private Mono<Order> markOrderFailed(Order order, String reason, String traceId) {
        String safeReason = (reason != null && reason.length() > 255)
                ? reason.substring(0, 255)
                : reason;
        return transactionalOperator.transactional(
                updateOrderAndAppendHistory(
                        order,
                        OrderStatus.PENDING,
                        OrderStatus.FAILED,
                        safeReason != null ? safeReason : "Order failed during inventory reservation",
                        traceId
                )
        );
    }

    private Mono<Order> updateOrderAndAppendHistory(
            Order order,
            OrderStatus previousStatus,
            OrderStatus newStatus,
            String reason,
            String traceId) {
        Instant now = Instant.now();
        order.setStatus(newStatus);
        order.setUpdatedAt(now);

        OrderStatusHistory history = OrderStatusHistory.builder()
                .orderId(order.getOrderId())
                .previousStatus(previousStatus)
                .newStatus(newStatus)
                .reason(reason)
                .traceId(traceId)
                .changedAt(now)
                .build();

        return orderRepository.save(order)
                .flatMap(saved -> historyRepository.save(history).thenReturn(saved));
    }

    private Mono<Order> findOrderOrThrow(String orderId) {
        return orderRepository.findByOrderId(orderId)
                .switchIfEmpty(Mono.error(new ResourceNotFoundException(
                        ErrorCode.ORDER_NOT_FOUND,
                        "Order not found with id: " + orderId
                )));
    }

    private Map<String, Integer> aggregateItems(List<OrderItemRequest> items) {
        return items.stream()
                .collect(Collectors.toMap(
                        item -> item.sku().trim(),
                        OrderItemRequest::quantity,
                        Integer::sum,
                        TreeMap::new
                ));
    }

    private List<InventoryStockItem> toStockItems(List<OrderItem> items) {
        return items.stream()
                .map(i -> new InventoryStockItem(i.getSku(), i.getQuantity()))
                .toList();
    }

    private record PendingOrderBundle(Order order, List<OrderItem> items) {
    }
}
