package com.stockwise.dto;

import java.math.BigDecimal;

public record ProductValuationRow(
        Long productId,
        String productName,
        String sku,
        int currentStock,
        BigDecimal unitPrice,
        BigDecimal stockValue
) {
}
