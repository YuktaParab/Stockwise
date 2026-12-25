package com.stockwise.dto;

import java.math.BigDecimal;

public record SupplierReportRow(
        Long supplierId,
        String supplierName,
        String contactPerson,
        String email,
        String phone,
        long orderCount,
        BigDecimal deliveredOrderValue
) {
}
