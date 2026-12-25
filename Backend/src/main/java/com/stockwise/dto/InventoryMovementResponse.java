package com.stockwise.dto;

import com.stockwise.entity.InventoryMovement;
import com.stockwise.entity.MovementReason;
import com.stockwise.entity.MovementType;

import java.time.Instant;

public record InventoryMovementResponse(
        Long id,
        Long productId,
        String productName,
        String sku,
        MovementType movementType,
        int quantity,
        MovementReason reason,
        String notes,
        int stockBefore,
        int stockAfter,
        String performedBy,
        Instant createdAt
) {
    public static InventoryMovementResponse from(InventoryMovement movement) {
        return new InventoryMovementResponse(
                movement.getId(),
                movement.getProduct().getId(),
                movement.getProduct().getProductName(),
                movement.getProduct().getSku(),
                movement.getMovementType(),
                movement.getQuantity(),
                movement.getReason(),
                movement.getNotes(),
                movement.getStockBefore(),
                movement.getStockAfter(),
                movement.getPerformedBy().getEmail(),
                movement.getCreatedAt()
        );
    }
}
