package com.architecture.order.dto;

import java.util.List;

public record InventoryStockRequest(List<InventoryStockItem> items) {
}
