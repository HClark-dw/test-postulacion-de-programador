package com.architecture.inventory.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.architecture.common.error.ErrorCode;
import com.architecture.common.error.ResourceNotFoundException;
import com.architecture.common.error.StockInsufficientException;
import com.architecture.inventory.domain.InventoryItem;
import com.architecture.inventory.dto.AvailabilityCheckRequest;
import com.architecture.inventory.dto.StockItemRequest;
import com.architecture.inventory.mapper.InventoryMapper;
import com.architecture.inventory.repository.InventoryRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryRepository inventoryRepository;

    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        InventoryMapper mapper = Mappers.getMapper(InventoryMapper.class);
        inventoryService = new InventoryService(inventoryRepository, mapper);
    }

    @Test
    void checkAvailabilityReturnsTrueWhenStockSufficient() {
        InventoryItem laptop = item("SKU-LAPTOP-01", 10, "1250.00");
        when(inventoryRepository.findAllBySkuIn(anyCollection())).thenReturn(Flux.just(laptop));

        AvailabilityCheckRequest req = new AvailabilityCheckRequest(List.of(
                new StockItemRequest("SKU-LAPTOP-01", 3)
        ));

        StepVerifier.create(inventoryService.checkAvailability(req))
                .assertNext(res -> {
                    assertTrue(res.allAvailable());
                    assertEquals(1, res.items().size());
                    assertEquals(3, res.items().get(0).requestedQuantity());
                    assertTrue(res.items().get(0).available());
                })
                .verifyComplete();
    }

    @Test
    void checkAvailabilityReturnsFalseWhenInsufficient() {
        InventoryItem monitor = item("SKU-MONITOR-04", 2, "420.00");
        when(inventoryRepository.findAllBySkuIn(anyCollection())).thenReturn(Flux.just(monitor));

        AvailabilityCheckRequest req = new AvailabilityCheckRequest(List.of(
                new StockItemRequest("SKU-MONITOR-04", 5)
        ));

        StepVerifier.create(inventoryService.checkAvailability(req))
                .assertNext(res -> {
                    assertFalse(res.allAvailable());
                    assertFalse(res.items().get(0).available());
                })
                .verifyComplete();
    }

    @Test
    void checkAvailabilityThrowsProductNotFoundWhenSkuMissing() {
        when(inventoryRepository.findAllBySkuIn(anyCollection())).thenReturn(Flux.empty());

        AvailabilityCheckRequest req = new AvailabilityCheckRequest(List.of(
                new StockItemRequest("SKU-UNKNOWN", 1)
        ));

        StepVerifier.create(inventoryService.checkAvailability(req))
                .expectErrorMatches(ex -> ex instanceof ResourceNotFoundException rnf
                        && rnf.getErrorCode() == ErrorCode.PRODUCT_NOT_FOUND)
                .verify();
    }

    @Test
    void reserveStockAggregatesDuplicateSkusAndDeductsAtomically() {
        InventoryItem laptop = item("SKU-LAPTOP-01", 10, "1250.00");
        when(inventoryRepository.findAllBySkuIn(anyCollection())).thenReturn(Flux.just(laptop));
        when(inventoryRepository.deductStock("SKU-LAPTOP-01", 5)).thenReturn(Mono.just(1));

        AvailabilityCheckRequest req = new AvailabilityCheckRequest(List.of(
                new StockItemRequest("SKU-LAPTOP-01", 2),
                new StockItemRequest("SKU-LAPTOP-01", 3)
        ));

        StepVerifier.create(inventoryService.reserveStock(req))
                .assertNext(res -> {
                    assertTrue(res.allAvailable());
                    assertEquals(5, res.items().get(0).requestedQuantity());
                    assertEquals(5, res.items().get(0).availableQuantity());
                })
                .verifyComplete();

        verify(inventoryRepository).deductStock("SKU-LAPTOP-01", 5);
    }

    @Test
    void reserveStockThrowsStockInsufficientWhenUpdateAffectsZeroRows() {
        InventoryItem laptop = item("SKU-LAPTOP-01", 1, "1250.00");
        when(inventoryRepository.findAllBySkuIn(anyCollection())).thenReturn(Flux.just(laptop));
        when(inventoryRepository.deductStock("SKU-LAPTOP-01", 4)).thenReturn(Mono.just(0));

        AvailabilityCheckRequest req = new AvailabilityCheckRequest(List.of(
                new StockItemRequest("SKU-LAPTOP-01", 4)
        ));

        StepVerifier.create(inventoryService.reserveStock(req))
                .expectError(StockInsufficientException.class)
                .verify();
    }

    private InventoryItem item(String sku, int qty, String price) {
        return InventoryItem.builder()
                .id(1L)
                .sku(sku)
                .name("Test Item")
                .availableQuantity(qty)
                .unitPrice(new BigDecimal(price))
                .updatedAt(Instant.now())
                .build();
    }
}
