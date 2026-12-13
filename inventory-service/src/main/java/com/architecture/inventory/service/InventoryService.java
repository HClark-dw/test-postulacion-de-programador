package com.architecture.inventory.service;

import com.architecture.common.error.ErrorCode;
import com.architecture.common.error.ResourceNotFoundException;
import com.architecture.common.error.StockInsufficientException;
import com.architecture.inventory.domain.InventoryItem;
import com.architecture.inventory.dto.AvailabilityCheckRequest;
import com.architecture.inventory.dto.AvailabilityCheckResponse;
import com.architecture.inventory.dto.AvailabilityItemResult;
import com.architecture.inventory.dto.InventoryItemResponse;
import com.architecture.inventory.dto.StockItemRequest;
import com.architecture.inventory.dto.UpsertInventoryRequest;
import com.architecture.inventory.mapper.InventoryMapper;
import com.architecture.inventory.repository.InventoryRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryMapper inventoryMapper;

    public Flux<InventoryItemResponse> getAllItems() {
        return inventoryRepository.findAll()
                .map(inventoryMapper::toResponse);
    }

    public Mono<InventoryItemResponse> getBySku(String sku) {
        return inventoryRepository.findBySku(sku.trim())
                .switchIfEmpty(Mono.error(new ResourceNotFoundException(
                        ErrorCode.PRODUCT_NOT_FOUND, "Product SKU not found: " + sku)))
                .map(inventoryMapper::toResponse);
    }

    public Mono<InventoryItemResponse> upsertItem(UpsertInventoryRequest request) {
        String normalizedSku = request.sku().trim();
        return inventoryRepository.findBySku(normalizedSku)
                .flatMap(existing -> {
                    existing.setName(request.name().trim());
                    existing.setAvailableQuantity(request.availableQuantity());
                    existing.setUnitPrice(request.unitPrice());
                    existing.setUpdatedAt(Instant.now());
                    return inventoryRepository.save(existing);
                })
                .switchIfEmpty(Mono.defer(() -> inventoryRepository.save(
                        InventoryItem.builder()
                                .sku(normalizedSku)
                                .name(request.name().trim())
                                .availableQuantity(request.availableQuantity())
                                .unitPrice(request.unitPrice())
                                .updatedAt(Instant.now())
                                .build()
                )))
                .map(inventoryMapper::toResponse);
    }

    public Mono<AvailabilityCheckResponse> checkAvailability(AvailabilityCheckRequest request) {
        Map<String, Integer> aggregated = aggregateQuantities(request.items());
        return loadAllExistingItems(aggregated)
                .map(itemsBySku -> {
                    List<AvailabilityItemResult> results = aggregated.entrySet().stream()
                            .map(entry -> {
                                InventoryItem item = itemsBySku.get(entry.getKey());
                                int requested = entry.getValue();
                                boolean available = item.getAvailableQuantity() >= requested;
                                return new AvailabilityItemResult(
                                        item.getSku(),
                                        requested,
                                        item.getAvailableQuantity(),
                                        item.getUnitPrice(),
                                        available
                                );
                            })
                            .toList();
                    boolean allAvailable = results.stream().allMatch(AvailabilityItemResult::available);
                    return new AvailabilityCheckResponse(allAvailable, results);
                });
    }

    @Transactional
    public Mono<AvailabilityCheckResponse> reserveStock(AvailabilityCheckRequest request) {
        Map<String, Integer> aggregated = aggregateQuantities(request.items());
        return loadAllExistingItems(aggregated)
                .flatMap(itemsBySku -> Flux.fromIterable(aggregated.entrySet())
                        .concatMap(entry -> deductOrFail(entry.getKey(), entry.getValue(), itemsBySku.get(entry.getKey())))
                        .collectList()
                        .map(results -> new AvailabilityCheckResponse(true, results)));
    }

    @Transactional
    public Mono<Void> releaseStock(AvailabilityCheckRequest request) {
        Map<String, Integer> aggregated = aggregateQuantities(request.items());
        return loadAllExistingItems(aggregated)
                .flatMapMany(itemsBySku -> Flux.fromIterable(aggregated.entrySet())
                        .concatMap(entry -> inventoryRepository.releaseStock(entry.getKey(), entry.getValue())))
                .then();
    }

    private Mono<AvailabilityItemResult> deductOrFail(String sku, int requestedQty, InventoryItem item) {
        return inventoryRepository.deductStock(sku, requestedQty)
                .flatMap(rowsUpdated -> {
                    if (rowsUpdated == null || rowsUpdated == 0) {
                        return Mono.error(new StockInsufficientException(
                                String.format("Insufficient stock for SKU %s: requested=%d, available=%d",
                                        sku, requestedQty, item.getAvailableQuantity())));
                    }
                    int remaining = item.getAvailableQuantity() - requestedQty;
                    return Mono.just(new AvailabilityItemResult(
                            sku,
                            requestedQty,
                            remaining,
                            item.getUnitPrice(),
                            true
                    ));
                });
    }

    private Mono<Map<String, InventoryItem>> loadAllExistingItems(Map<String, Integer> aggregated) {
        return inventoryRepository.findAllBySkuIn(aggregated.keySet())
                .collectMap(InventoryItem::getSku)
                .flatMap(itemsBySku -> {
                    List<String> missingSkus = aggregated.keySet().stream()
                            .filter(sku -> !itemsBySku.containsKey(sku))
                            .toList();
                    if (!missingSkus.isEmpty()) {
                        return Mono.error(new ResourceNotFoundException(
                                ErrorCode.PRODUCT_NOT_FOUND,
                                "Product SKU(s) not found: " + String.join(", ", missingSkus)));
                    }
                    return Mono.just(itemsBySku);
                });
    }

    /**
     * Merges duplicate SKUs and sorts keys deterministically to prevent row-lock deadlocks.
     */
    private Map<String, Integer> aggregateQuantities(List<StockItemRequest> items) {
        return items.stream()
                .collect(Collectors.toMap(
                        item -> item.sku().trim(),
                        StockItemRequest::quantity,
                        Integer::sum,
                        TreeMap::new
                ));
    }
}
