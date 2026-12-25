package com.stockwise.dto;

import java.math.BigDecimal;
import java.util.List;

public record InventoryValuationResponse(
        long totalProducts,
        long totalInventoryUnits,
        BigDecimal totalInventoryValue,
        List<ProductValuationRow> products
) {
}
