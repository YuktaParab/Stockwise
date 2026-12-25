package com.stockwise.dto;

import com.stockwise.entity.Product;
import com.stockwise.entity.ProductHealthStatus;

public record InventoryProductHealthResponse(
        Long productId,
        String productName,
        String sku,
        int currentStock,
        int minimumStockLevel,
        ProductHealthStatus healthStatus,
        String explanation
) {
    public static InventoryProductHealthResponse from(Product product) {
        int stock = product.getCurrentStock();
        int minimum = product.getMinimumStockLevel();
        ProductHealthStatus status;
        String explanation;

        if (stock == 0 || stock < minimum) {
            status = ProductHealthStatus.CRITICAL;
            explanation = stock == 0
                    ? "Stock is depleted; record stock-in to replenish this product."
                    : "Stock is below the minimum level of " + minimum + ".";
        } else if (stock == minimum) {
            status = ProductHealthStatus.WARNING;
            explanation = "Stock is exactly at the minimum level of " + minimum + ".";
        } else {
            status = ProductHealthStatus.HEALTHY;
            explanation = "Stock is above the minimum level of " + minimum + ".";
        }

        return new InventoryProductHealthResponse(
                product.getId(),
                product.getProductName(),
                product.getSku(),
                stock,
                minimum,
                status,
                explanation
        );
    }
}
