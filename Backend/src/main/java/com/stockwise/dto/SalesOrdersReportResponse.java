package com.stockwise.dto;

import java.math.BigDecimal;
import java.util.List;

public record SalesOrdersReportResponse(
        long totalOrders,
        BigDecimal totalSalesRevenue,
        long pendingOrders,
        long confirmedOrders,
        long shippedOrders,
        long deliveredOrders,
        long cancelledOrders,
        String trendInterval,
        List<OrderStatusCount> statusCounts,
        List<RevenueBucket> revenueTrend,
        List<OrderReportRow> orders
) {
}
