package com.stockwise.dto;

import com.stockwise.entity.Supplier;
import com.stockwise.entity.SupplierStatus;

import java.time.Instant;

public record SupplierResponse(
        Long id,
        String supplierName,
        String contactPerson,
        String email,
        String phone,
        String address,
        SupplierStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static SupplierResponse from(Supplier supplier) {
        return new SupplierResponse(
                supplier.getId(),
                supplier.getSupplierName(),
                supplier.getContactPerson(),
                supplier.getEmail(),
                supplier.getPhone(),
                supplier.getAddress(),
                supplier.getStatus(),
                supplier.getCreatedAt(),
                supplier.getUpdatedAt()
        );
    }
}
