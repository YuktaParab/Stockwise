package com.stockwise.dto;

import java.time.Instant;

public record DeliveredDemandRow(
        Long productId,
        Instant orderDate,
        Long quantity
) {
}
