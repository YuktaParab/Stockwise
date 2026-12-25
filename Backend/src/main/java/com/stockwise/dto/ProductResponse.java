package com.stockwise.dto;

import com.stockwise.entity.Product;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        Long id,
        String productName,
        String sku,
        String description,
        String category,
        BigDecimal unitPrice,
        int currentStock,
        int minimumStockLevel,
        String supplierName,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProductResponse from(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getProductName(),
                product.getSku(),
                product.getDescription(),
                product.getCategory(),
                product.getUnitPrice(),
                product.getCurrentStock(),
                product.getMinimumStockLevel(),
                product.getSupplierName(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
