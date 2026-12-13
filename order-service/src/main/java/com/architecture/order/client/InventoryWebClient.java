package com.architecture.order.client;

import com.architecture.common.error.BusinessException;
import com.architecture.common.error.ErrorCode;
import com.architecture.common.error.ErrorResponse;
import com.architecture.common.error.ExternalServiceException;
import com.architecture.common.error.ResourceNotFoundException;
import com.architecture.common.error.StockInsufficientException;
import com.architecture.common.trace.TraceConstants;
import com.architecture.common.trace.TraceIdUtils;
import com.architecture.order.dto.InventoryAvailabilityResponse;
import com.architecture.order.dto.InventoryStockItem;
import com.architecture.order.dto.InventoryStockRequest;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * Non-blocking reactive HTTP client for inventory-service with X-Trace-Id propagation.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryWebClient {

    private final WebClient inventoryServiceWebClient;

    public Mono<InventoryAvailabilityResponse> reserveStock(List<InventoryStockItem> items) {
        return Mono.deferContextual(ctx -> {
            String traceId = TraceIdUtils.extractTraceId(ctx);
            TraceIdUtils.withMdc(traceId, () ->
                    log.debug("Calling inventory-service /reserve for {} item(s)", items.size()));

            return inventoryServiceWebClient.post()
                    .uri("/api/v1/inventory/reserve")
                    .header(TraceConstants.TRACE_ID_HEADER, traceId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(new InventoryStockRequest(items))
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, this::mapErrorResponse)
                    .bodyToMono(InventoryAvailabilityResponse.class)
                    .onErrorMap(
                            ex -> !(ex instanceof BusinessException),
                            ex -> new ExternalServiceException(
                                    ErrorCode.INVENTORY_SERVICE_UNAVAILABLE,
                                    "Inventory service is unavailable: " + ex.getMessage(),
                                    ex
                            )
                    );
        });
    }

    public Mono<Void> releaseStock(List<InventoryStockItem> items) {
        return Mono.deferContextual(ctx -> {
            String traceId = TraceIdUtils.extractTraceId(ctx);
            TraceIdUtils.withMdc(traceId, () ->
                    log.debug("Calling inventory-service /release for {} item(s)", items.size()));

            return inventoryServiceWebClient.post()
                    .uri("/api/v1/inventory/release")
                    .header(TraceConstants.TRACE_ID_HEADER, traceId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(new InventoryStockRequest(items))
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, this::mapErrorResponse)
                    .toBodilessEntity()
                    .then()
                    .onErrorMap(
                            ex -> !(ex instanceof BusinessException),
                            ex -> new ExternalServiceException(
                                    ErrorCode.INVENTORY_SERVICE_UNAVAILABLE,
                                    "Inventory service is unavailable during stock release: " + ex.getMessage(),
                                    ex
                            )
                    );
        });
    }

    private Mono<? extends Throwable> mapErrorResponse(ClientResponse response) {
        return response.bodyToMono(ErrorResponse.class)
                .defaultIfEmpty(ErrorResponse.of(
                        response.statusCode().value(),
                        ErrorCode.INVENTORY_SERVICE_UNAVAILABLE.getCode(),
                        "Inventory service returned HTTP " + response.statusCode().value(),
                        "N/A"
                ))
                .map(this::translateError);
    }

    private BusinessException translateError(ErrorResponse error) {
        if (ErrorCode.STOCK_INSUFFICIENT.getCode().equals(error.code())) {
            return new StockInsufficientException(error.message());
        }
        if (ErrorCode.PRODUCT_NOT_FOUND.getCode().equals(error.code())) {
            return new ResourceNotFoundException(ErrorCode.PRODUCT_NOT_FOUND, error.message());
        }
        if (ErrorCode.VALIDATION_ERROR.getCode().equals(error.code())) {
            return new BusinessException(ErrorCode.VALIDATION_ERROR, error.message());
        }
        return new ExternalServiceException(
                ErrorCode.INVENTORY_SERVICE_UNAVAILABLE,
                error.message() != null ? error.message() : "Inventory service error"
        );
    }
}
