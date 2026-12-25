package com.stockwise.dto;

public record StockRiskCounts(
        long critical,
        long high,
        long medium,
        long low
) {
}
