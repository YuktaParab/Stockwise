package com.stockwise.service;

import com.stockwise.dto.DemandConfidence;

import java.math.BigDecimal;

public record DemandProfile(
        long saleMovementUnits,
        long completedOrderFallbackUnits,
        int observationDays,
        BigDecimal averageDailyDemand,
        DemandConfidence confidence
) {
    public long totalUnits() {
        return saleMovementUnits + completedOrderFallbackUnits;
    }
}
