package com.stockwise.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank(message = "Product name is required.")
        @Size(max = 120, message = "Product name must be 120 characters or fewer.")
        String productName,

        @NotBlank(message = "SKU is required.")
        @Size(max = 64, message = "SKU must be 64 characters or fewer.")
        String sku,

        @Size(max = 1000, message = "Description must be 1000 characters or fewer.")
        String description,

        @NotBlank(message = "Category is required.")
        @Size(max = 80, message = "Category must be 80 characters or fewer.")
        String category,

        @NotNull(message = "Unit price is required.")
        @DecimalMin(value = "0.00", message = "Unit price cannot be negative.")
        @Digits(integer = 10, fraction = 2, message = "Unit price must have at most 10 integer and 2 decimal digits.")
        BigDecimal unitPrice,

        @Min(value = 0, message = "Current stock cannot be negative.")
        Integer currentStock,

        @Min(value = 0, message = "Minimum stock level cannot be negative.")
        Integer minimumStockLevel,

        @Size(max = 120, message = "Supplier name must be 120 characters or fewer.")
        String supplierName
) {
    public ProductRequest {
        if (currentStock == null) {
            currentStock = 0;
        }
    }
}
