package com.stockwise.dto;

import java.util.List;

public record InventoryHealthResponse(
        long totalProducts,
        long healthyProducts,
        long warningProducts,
        long criticalProducts,
        long lowStockProducts,
        List<InventoryProductHealthResponse> products
) {
}
