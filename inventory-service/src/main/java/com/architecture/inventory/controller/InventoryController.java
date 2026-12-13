package com.architecture.inventory.controller;

import com.architecture.inventory.dto.AvailabilityCheckRequest;
import com.architecture.inventory.dto.AvailabilityCheckResponse;
import com.architecture.inventory.dto.InventoryItemResponse;
import com.architecture.inventory.dto.UpsertInventoryRequest;
import com.architecture.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
@Tag(name = "Inventory", description = "Inventory lookup, availability verification, stock reservation and release")
public class InventoryController {

    private final InventoryService inventoryService;

    @GetMapping
    @Operation(summary = "List all inventory items")
    public Flux<InventoryItemResponse> getAllItems() {
        return inventoryService.getAllItems();
    }

    @GetMapping("/{sku}")
    @Operation(summary = "Get inventory details by SKU")
    public Mono<InventoryItemResponse> getBySku(@PathVariable String sku) {
        return inventoryService.getBySku(sku);
    }

    @PutMapping
    @Operation(summary = "Create or update an inventory item")
    public Mono<InventoryItemResponse> upsertItem(@Valid @RequestBody UpsertInventoryRequest request) {
        return inventoryService.upsertItem(request);
    }

    @PostMapping("/availability")
    @Operation(summary = "Check stock availability without deducting inventory")
    public Mono<AvailabilityCheckResponse> checkAvailability(@Valid @RequestBody AvailabilityCheckRequest request) {
        return inventoryService.checkAvailability(request);
    }

    @PostMapping("/reserve")
    @Operation(summary = "Atomically validate and deduct stock for an order")
    public Mono<AvailabilityCheckResponse> reserveStock(@Valid @RequestBody AvailabilityCheckRequest request) {
        return inventoryService.reserveStock(request);
    }

    @PostMapping("/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Release previously deducted stock when a confirmed order is cancelled")
    public Mono<Void> releaseStock(@Valid @RequestBody AvailabilityCheckRequest request) {
        return inventoryService.releaseStock(request);
    }
}
