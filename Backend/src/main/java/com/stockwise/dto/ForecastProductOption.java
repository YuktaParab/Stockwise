package com.stockwise.dto;

import java.math.BigDecimal;

public record ForecastProductOption(
        Long id,
        String productName,
        String sku,
        String category,
        int currentStock,
        BigDecimal unitPrice
) {
}
