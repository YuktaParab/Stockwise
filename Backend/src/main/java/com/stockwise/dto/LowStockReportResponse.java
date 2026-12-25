package com.stockwise.dto;

import java.util.List;

public record LowStockReportResponse(
        long lowStockProducts,
        long totalDeficitQuantity,
        List<LowStockProductReportRow> products
) {
}
