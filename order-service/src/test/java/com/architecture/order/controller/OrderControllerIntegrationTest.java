package com.architecture.order.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.architecture.common.error.ErrorResponse;
import com.architecture.common.error.StockInsufficientException;
import com.architecture.common.trace.TraceConstants;
import com.architecture.order.client.InventoryWebClient;
import com.architecture.order.domain.Order;
import com.architecture.order.domain.OrderStatus;
import com.architecture.order.dto.CancelOrderRequest;
import com.architecture.order.dto.CreateOrderRequest;
import com.architecture.order.dto.InventoryAvailabilityItem;
import com.architecture.order.dto.InventoryAvailabilityResponse;
import com.architecture.order.dto.OrderHistoryResponse;
import com.architecture.order.dto.OrderItemRequest;
import com.architecture.order.dto.OrderResponse;
import com.architecture.order.repository.OrderItemRepository;
import com.architecture.order.repository.OrderRepository;
import com.architecture.order.repository.OrderStatusHistoryRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
class OrderControllerIntegrationTest {

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private OrderStatusHistoryRepository historyRepository;

    @MockBean
    private InventoryWebClient inventoryWebClient;

    @BeforeEach
    void setUp() {
        historyRepository.deleteAll()
                .then(orderItemRepository.deleteAll())
                .then(orderRepository.deleteAll())
                .block();
    }

    @Test
    void createOrderConfirmsPersistsHistoryAndReleasesOnCancel() {
        when(inventoryWebClient.reserveStock(anyList())).thenReturn(Mono.just(
                new InventoryAvailabilityResponse(true, List.of(
                        new InventoryAvailabilityItem("SKU-LAPTOP-01", 2, 13, new BigDecimal("1250.00"), true)
                ))
        ));
        when(inventoryWebClient.releaseStock(anyList())).thenReturn(Mono.empty());

        CreateOrderRequest request = new CreateOrderRequest(
                "cust-101",
                List.of(new OrderItemRequest("SKU-LAPTOP-01", 2))
        );

        OrderResponse created = webTestClient.post()
                .uri("/api/v1/orders")
                .header(TraceConstants.TRACE_ID_HEADER, "trace-ord-001")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().valueEquals(TraceConstants.TRACE_ID_HEADER, "trace-ord-001")
                .expectBody(OrderResponse.class)
                .returnResult()
                .getResponseBody();

        assertNotNull(created);
        assertEquals(OrderStatus.CONFIRMED, created.status());
        assertEquals(0, new BigDecimal("2500.00").compareTo(created.totalAmount()));

        webTestClient.patch()
                .uri("/api/v1/orders/{orderId}/cancel", created.orderId())
                .header(TraceConstants.TRACE_ID_HEADER, "trace-ord-002")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new CancelOrderRequest("Changed my mind"))
                .exchange()
                .expectStatus().isOk()
                .expectBody(OrderResponse.class)
                .value(res -> assertEquals(OrderStatus.CANCELLED, res.status()));

        verify(inventoryWebClient).releaseStock(anyList());

        webTestClient.patch()
                .uri("/api/v1/orders/{orderId}/cancel", created.orderId())
                .contentType(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody(ErrorResponse.class)
                .value(err -> assertEquals("ORDER_ALREADY_CANCELLED", err.code()));

        webTestClient.get()
                .uri("/api/v1/orders/{orderId}/history", created.orderId())
                .exchange()
                .expectStatus().isOk()
                .expectBody(OrderHistoryResponse.class)
                .value(hist -> {
                    assertEquals(OrderStatus.CANCELLED, hist.currentStatus());
                    assertEquals(3, hist.history().size());
                    assertEquals(OrderStatus.PENDING, hist.history().get(0).newStatus());
                    assertEquals(OrderStatus.CONFIRMED, hist.history().get(1).newStatus());
                    assertEquals(OrderStatus.CANCELLED, hist.history().get(2).newStatus());
                });
    }

    @Test
    void createOrderSavesFailedStatusAndReturns409WhenStockInsufficient() {
        when(inventoryWebClient.reserveStock(anyList()))
                .thenReturn(Mono.error(new StockInsufficientException("Insufficient stock for SKU-MONITOR-04")));

        CreateOrderRequest request = new CreateOrderRequest(
                "cust-202",
                List.of(new OrderItemRequest("SKU-MONITOR-04", 99))
        );

        webTestClient.post()
                .uri("/api/v1/orders")
                .header(TraceConstants.TRACE_ID_HEADER, "trace-fail-409")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectHeader().valueEquals(TraceConstants.TRACE_ID_HEADER, "trace-fail-409")
                .expectBody(ErrorResponse.class)
                .value(err -> {
                    assertEquals(409, err.status());
                    assertEquals("STOCK_INSUFFICIENT", err.code());
                    assertEquals("trace-fail-409", err.traceId());
                });

        Order savedOrder = orderRepository.findAll().blockFirst();
        assertNotNull(savedOrder);
        assertEquals(OrderStatus.FAILED, savedOrder.getStatus());

        var history = historyRepository.findAllByOrderIdOrderByChangedAtAscIdAsc(savedOrder.getOrderId())
                .collectList()
                .block();
        assertNotNull(history);
        assertEquals(2, history.size());
        assertEquals(OrderStatus.PENDING, history.get(0).getNewStatus());
        assertEquals(OrderStatus.FAILED, history.get(1).getNewStatus());
    }

    @Test
    void returns404WhenOrderNotFound() {
        webTestClient.get()
                .uri("/api/v1/orders/non-existent-id")
                .header(TraceConstants.TRACE_ID_HEADER, "trace-404")
                .exchange()
                .expectStatus().isNotFound()
                .expectBody(ErrorResponse.class)
                .value(err -> {
                    assertEquals(404, err.status());
                    assertEquals("ORDER_NOT_FOUND", err.code());
                    assertEquals("trace-404", err.traceId());
                });
    }

    @Test
    void returns400WhenRequestInvalid() {
        webTestClient.post()
                .uri("/api/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"customerId\":\"\",\"items\":[]}")
                .exchange()
                .expectStatus().isBadRequest()
                .expectHeader().exists(TraceConstants.TRACE_ID_HEADER)
                .expectBody(ErrorResponse.class)
                .value(err -> {
                    assertEquals(400, err.status());
                    assertEquals("VALIDATION_ERROR", err.code());
                });
    }
}
