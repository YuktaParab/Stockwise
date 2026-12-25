package com.stockwise.dto;

import java.time.LocalDate;
import java.util.List;

public record ForecastEngineRequest(
        Long targetProductId,
        List<ProductDemandSeries> products
) {

    public record ProductDemandSeries(
            Long productId,
            String category,
            List<WeeklyDemandPoint> weeklyDemand
    ) {
    }

    public record WeeklyDemandPoint(
            LocalDate weekStart,
            long quantity
    ) {
    }
}
