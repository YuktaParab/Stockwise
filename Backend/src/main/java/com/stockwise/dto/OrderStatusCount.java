package com.stockwise.dto;

import com.stockwise.entity.OrderStatus;

public record OrderStatusCount(OrderStatus status, long count) {
}
