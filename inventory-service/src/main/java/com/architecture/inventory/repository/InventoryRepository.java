package com.architecture.inventory.repository;

import com.architecture.inventory.domain.InventoryItem;
import java.util.Collection;
import org.springframework.data.r2dbc.repository.Modifying;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface InventoryRepository extends ReactiveCrudRepository<InventoryItem, Long> {

    Mono<InventoryItem> findBySku(String sku);

    Flux<InventoryItem> findAllBySkuIn(Collection<String> skus);

    @Modifying
    @Query("UPDATE inventory_items "
            + "SET available_quantity = available_quantity - :quantity, updated_at = CURRENT_TIMESTAMP "
            + "WHERE sku = :sku AND available_quantity >= :quantity")
    Mono<Integer> deductStock(String sku, Integer quantity);

    @Modifying
    @Query("UPDATE inventory_items "
            + "SET available_quantity = available_quantity + :quantity, updated_at = CURRENT_TIMESTAMP "
            + "WHERE sku = :sku")
    Mono<Integer> releaseStock(String sku, Integer quantity);
}
