package com.stockwise.dto;

import com.stockwise.entity.OrderStatus;
import jakarta.validation.constraints.NotNull;

public record OrderStatusRequest(
        @NotNull(message = "Order status is required.")
        OrderStatus status
) {
}
