package com.architecture.inventory.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.architecture.common.error.ErrorResponse;
import com.architecture.common.trace.TraceConstants;
import com.architecture.inventory.domain.InventoryItem;
import com.architecture.inventory.dto.AvailabilityCheckRequest;
import com.architecture.inventory.dto.AvailabilityCheckResponse;
import com.architecture.inventory.dto.StockItemRequest;
import com.architecture.inventory.repository.InventoryRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
class InventoryControllerIntegrationTest {

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private InventoryRepository inventoryRepository;

    @BeforeEach
    void setUp() {
        inventoryRepository.deleteAll()
                .then(inventoryRepository.save(InventoryItem.builder()
                        .sku("SKU-A")
                        .name("Item A")
                        .availableQuantity(10)
                        .unitPrice(new BigDecimal("100.00"))
                        .updatedAt(Instant.now())
                        .build()))
                .then(inventoryRepository.save(InventoryItem.builder()
                        .sku("SKU-B")
                        .name("Item B")
                        .availableQuantity(1)
                        .unitPrice(new BigDecimal("50.00"))
                        .updatedAt(Instant.now())
                        .build()))
                .block();
    }

    @Test
    void reserveRollsBackAllItemsWhenOneHasInsufficientStockAndReturnsTraceId() {
        AvailabilityCheckRequest req = new AvailabilityCheckRequest(List.of(
                new StockItemRequest("SKU-A", 3),
                new StockItemRequest("SKU-B", 5)
        ));


        webTestClient.post()
                .uri("/api/v1/inventory/reserve")
                .header(TraceConstants.TRACE_ID_HEADER, "trace-inv-409")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(req)
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectHeader().valueEquals(TraceConstants.TRACE_ID_HEADER, "trace-inv-409")
                .expectBody(ErrorResponse.class)
                .value(err -> {
                    assertEquals(409, err.status());
                    assertEquals("STOCK_INSUFFICIENT", err.code());
                    assertEquals("trace-inv-409", err.traceId());
                });

        InventoryItem itemA = inventoryRepository.findBySku("SKU-A").block();
        assertEquals(10, itemA.getAvailableQuantity());
    }

    @Test
    void reserveAndReleaseUpdateStockCorrectly() {
        AvailabilityCheckRequest req = new AvailabilityCheckRequest(List.of(
                new StockItemRequest("SKU-A", 4)
        ));

        webTestClient.post()
                .uri("/api/v1/inventory/reserve")
                .header(TraceConstants.TRACE_ID_HEADER, "trace-inv-200")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(req)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(TraceConstants.TRACE_ID_HEADER, "trace-inv-200")
                .expectBody(AvailabilityCheckResponse.class)
                .value(res -> assertEquals(6, res.items().get(0).availableQuantity()));

        webTestClient.post()
                .uri("/api/v1/inventory/release")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(req)
                .exchange()
                .expectStatus().isNoContent();

        InventoryItem itemA = inventoryRepository.findBySku("SKU-A").block();
        assertEquals(10, itemA.getAvailableQuantity());
    }

    @Test
    void validationErrorReturnsStandardErrorJson() {
        webTestClient.post()
                .uri("/api/v1/inventory/availability")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"items\":[]}")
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
