package com.architecture.order.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.architecture.common.error.ErrorCode;
import com.architecture.common.error.ExternalServiceException;
import com.architecture.common.error.ResourceNotFoundException;
import com.architecture.common.error.StockInsufficientException;
import com.architecture.common.trace.TraceConstants;
import com.architecture.order.dto.InventoryStockItem;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class InventoryWebClientTest {

    @Test
    void propagatesTraceIdHeaderAndParsesSuccessResponse() {
        AtomicReference<String> capturedTraceId = new AtomicReference<>();
        String body = """
                {
                  "allAvailable": true,
                  "items": [
                    {
                      "sku": "SKU-1",
                      "requestedQuantity": 2,
                      "availableQuantity": 8,
                      "unitPrice": 100.00,
                      "available": true
                    }
                  ]
                }
                """;

        ExchangeFunction exchange = req -> {
            capturedTraceId.set(req.headers().getFirst(TraceConstants.TRACE_ID_HEADER));
            return Mono.just(ClientResponse.create(HttpStatus.OK)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body(body)
                    .build());
        };

        InventoryWebClient client = new InventoryWebClient(WebClient.builder().exchangeFunction(exchange).build());

        StepVerifier.create(client.reserveStock(List.of(new InventoryStockItem("SKU-1", 2)))
                        .contextWrite(ctx -> ctx.put(TraceConstants.TRACE_ID_CONTEXT_KEY, "trace-wc-01")))
                .assertNext(res -> {
                    assertTrue(res.allAvailable());
                    assertEquals("SKU-1", res.items().get(0).sku());
                })
                .verifyComplete();

        assertEquals("trace-wc-01", capturedTraceId.get());
    }

    @Test
    void maps409StockInsufficientToDomainException() {
        String errorJson = """
                {
                  "timestamp": "2026-12-12T12:00:00Z",
                  "status": 409,
                  "code": "STOCK_INSUFFICIENT",
                  "message": "Not enough stock",
                  "traceId": "trace-wc-02"
                }
                """;
        ExchangeFunction exchange = req -> Mono.just(ClientResponse.create(HttpStatus.CONFLICT)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(errorJson)
                .build());

        InventoryWebClient client = new InventoryWebClient(WebClient.builder().exchangeFunction(exchange).build());

        StepVerifier.create(client.reserveStock(List.of(new InventoryStockItem("SKU-1", 99))))
                .expectErrorMatches(ex -> ex instanceof StockInsufficientException
                        && "Not enough stock".equals(ex.getMessage()))
                .verify();
    }

    @Test
    void maps404ProductNotFoundToResourceNotFoundException() {
        String errorJson = """
                {
                  "timestamp": "2026-12-12T12:00:00Z",
                  "status": 404,
                  "code": "PRODUCT_NOT_FOUND",
                  "message": "SKU missing",
                  "traceId": "trace-wc-03"
                }
                """;
        ExchangeFunction exchange = req -> Mono.just(ClientResponse.create(HttpStatus.NOT_FOUND)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(errorJson)
                .build());

        InventoryWebClient client = new InventoryWebClient(WebClient.builder().exchangeFunction(exchange).build());

        StepVerifier.create(client.reserveStock(List.of(new InventoryStockItem("SKU-NONE", 1))))
                .expectErrorMatches(ex -> ex instanceof ResourceNotFoundException rnf
                        && rnf.getErrorCode() == ErrorCode.PRODUCT_NOT_FOUND)
                .verify();
    }

    @Test
    void mapsConnectionFailureToInventoryServiceUnavailable() {
        ExchangeFunction exchange = req -> Mono.error(new RuntimeException("Connection refused"));
        InventoryWebClient client = new InventoryWebClient(WebClient.builder().exchangeFunction(exchange).build());

        StepVerifier.create(client.reserveStock(List.of(new InventoryStockItem("SKU-1", 1))))
                .expectErrorMatches(ex -> ex instanceof ExternalServiceException ese
                        && ese.getErrorCode() == ErrorCode.INVENTORY_SERVICE_UNAVAILABLE)
                .verify();
    }
}
