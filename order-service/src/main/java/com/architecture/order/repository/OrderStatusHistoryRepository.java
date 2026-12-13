package com.architecture.order.repository;

import com.architecture.order.domain.OrderStatusHistory;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

public interface OrderStatusHistoryRepository extends ReactiveCrudRepository<OrderStatusHistory, Long> {

    Flux<OrderStatusHistory> findAllByOrderIdOrderByChangedAtAscIdAsc(String orderId);
}
