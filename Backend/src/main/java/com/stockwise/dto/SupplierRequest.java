package com.stockwise.dto;

import com.stockwise.entity.SupplierStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SupplierRequest(
        @NotBlank(message = "Supplier name is required.")
        @Size(max = 120, message = "Supplier name must be 120 characters or fewer.")
        String supplierName,

        @NotBlank(message = "Contact person is required.")
        @Size(max = 120, message = "Contact person must be 120 characters or fewer.")
        String contactPerson,

        @NotBlank(message = "Email is required.")
        @Email(message = "Enter a valid email address.")
        @Size(max = 254, message = "Email must be 254 characters or fewer.")
        String email,

        @NotBlank(message = "Phone is required.")
        @Pattern(regexp = "^[+]?[0-9][0-9\\s().-]{5,22}[0-9]$", message = "Enter a valid phone number.")
        String phone,

        @NotBlank(message = "Address is required.")
        @Size(max = 1000, message = "Address must be 1000 characters or fewer.")
        String address,

        @NotNull(message = "Supplier status is required.")
        SupplierStatus status
) {
}
