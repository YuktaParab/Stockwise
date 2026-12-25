package com.stockwise.dto;

import java.util.List;

public record StockMovementReportResponse(
        long totalStockIn,
        long totalStockOut,
        long netMovement,
        String trendInterval,
        List<MovementTrendBucket> movementTrend,
        List<MovementReportRow> movements
) {
}
