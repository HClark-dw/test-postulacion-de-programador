package com.architecture.inventory.domain;

import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Table("inventory_items")
public class InventoryItem {

    @Id
    private Long id;

    private String sku;

    private String name;

    @Column("available_quantity")
    private Integer availableQuantity;

    @Column("unit_price")
    private BigDecimal unitPrice;

    @Column("updated_at")
    private Instant updatedAt;
}
