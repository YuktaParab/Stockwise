package com.stockwise.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RevenueBucket(LocalDate periodStart, BigDecimal revenue) {
}
