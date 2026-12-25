package com.stockwise.dto;

import java.time.Instant;

public record CompletedOrderDemand(
        String orderNumber,
        Instant orderDate,
        Long productId,
        long quantity
) {
}
