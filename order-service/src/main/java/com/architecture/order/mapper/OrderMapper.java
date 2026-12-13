package com.architecture.order.mapper;

import com.architecture.order.domain.Order;
import com.architecture.order.domain.OrderItem;
import com.architecture.order.domain.OrderStatusHistory;
import com.architecture.order.dto.OrderItemResponse;
import com.architecture.order.dto.OrderResponse;
import com.architecture.order.dto.OrderStatusHistoryEntry;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface OrderMapper {

    OrderItemResponse toItemResponse(OrderItem item);

    List<OrderItemResponse> toItemResponses(List<OrderItem> items);

    @Mapping(target = "items", source = "items")
    OrderResponse toOrderResponse(Order order, List<OrderItem> items);

    OrderStatusHistoryEntry toHistoryEntry(OrderStatusHistory history);

    List<OrderStatusHistoryEntry> toHistoryEntries(List<OrderStatusHistory> historyList);
}
