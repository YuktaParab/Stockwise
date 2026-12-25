package com.stockwise.dto;

import java.time.Instant;

public record SalesMovementDemand(
        Long productId,
        int quantity,
        Instant occurredAt,
        String notes
) {
}
