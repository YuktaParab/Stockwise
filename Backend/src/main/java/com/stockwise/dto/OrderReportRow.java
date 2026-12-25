package com.stockwise.dto;

import com.stockwise.entity.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderReportRow(
        Long orderId,
        String orderNumber,
        String customerName,
        Instant orderDate,
        BigDecimal totalAmount,
        OrderStatus status
) {
}
