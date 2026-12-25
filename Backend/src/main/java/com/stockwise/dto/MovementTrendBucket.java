package com.stockwise.dto;

import java.time.LocalDate;

public record MovementTrendBucket(LocalDate periodStart, long stockIn, long stockOut) {
}
