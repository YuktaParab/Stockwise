package com.stockwise.dto;

import com.stockwise.entity.MovementReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record StockMovementRequest(
        @NotNull(message = "Product is required.")
        @Positive(message = "Product ID must be positive.")
        Long productId,

        @NotNull(message = "Quantity is required.")
        @Positive(message = "Quantity must be greater than zero.")
        Integer quantity,

        @NotNull(message = "A movement reason is required.")
        MovementReason reason,

        @Size(max = 1000, message = "Notes must be 1000 characters or fewer.")
        String notes
) {
}
