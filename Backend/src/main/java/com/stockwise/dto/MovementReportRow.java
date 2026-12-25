package com.stockwise.dto;

import com.stockwise.entity.MovementReason;
import com.stockwise.entity.MovementType;

import java.time.Instant;

public record MovementReportRow(
        Long movementId,
        Long productId,
        String productName,
        String sku,
        MovementType movementType,
        int quantity,
        MovementReason reason,
        Instant createdAt,
        String reference
) {
}
