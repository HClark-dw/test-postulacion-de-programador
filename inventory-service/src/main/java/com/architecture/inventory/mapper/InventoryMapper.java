package com.architecture.inventory.mapper;

import com.architecture.inventory.domain.InventoryItem;
import com.architecture.inventory.dto.InventoryItemResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface InventoryMapper {

    InventoryItemResponse toResponse(InventoryItem item);
}
