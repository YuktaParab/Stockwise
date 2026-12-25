package com.stockwise.dto;

import java.math.BigDecimal;

public record SupplierOrderTotals(Long supplierId, long orderCount, BigDecimal deliveredOrderValue) {
}
