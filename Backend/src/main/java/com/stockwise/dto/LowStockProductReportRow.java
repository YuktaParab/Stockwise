package com.stockwise.dto;

import com.stockwise.entity.ProductHealthStatus;

public record LowStockProductReportRow(
        Long productId,
        String productName,
        String sku,
        int currentStock,
        int minimumStockLevel,
        int deficitQuantity,
        ProductHealthStatus stockStatus
) {
}
