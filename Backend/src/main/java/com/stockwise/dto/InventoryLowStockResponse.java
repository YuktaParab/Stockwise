package com.stockwise.dto;

import java.util.List;

public record InventoryLowStockResponse(
        String message,
        long lowStockCount,
        List<InventoryProductHealthResponse> products
) {
}
