package com.architecture.order.domain;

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
@Table("order_status_history")
public class OrderStatusHistory {

    @Id
    private Long id;

    @Column("order_id")
    private String orderId;

    @Column("previous_status")
    private OrderStatus previousStatus;

    @Column("new_status")
    private OrderStatus newStatus;

    private String reason;

    @Column("trace_id")
    private String traceId;

    @Column("changed_at")
    private Instant changedAt;
}
