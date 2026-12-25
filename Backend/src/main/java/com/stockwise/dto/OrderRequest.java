package com.stockwise.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record OrderRequest(
        @NotBlank(message = "Customer name is required.")
        @Size(max = 120, message = "Customer name must be 120 characters or fewer.")
        String customerName,

        @NotBlank(message = "Customer email is required.")
        @Email(message = "Enter a valid customer email address.")
        @Size(max = 254, message = "Customer email must be 254 characters or fewer.")
        String customerEmail,

        @NotBlank(message = "Customer phone is required.")
        @Pattern(regexp = "^[+]?[0-9][0-9\\s().-]{5,22}[0-9]$", message = "Enter a valid customer phone number.")
        String customerPhone,

        @Positive(message = "Supplier ID must be positive.")
        Long supplierId,

        @Size(max = 1000, message = "Notes must be 1000 characters or fewer.")
        String notes,

        @NotEmpty(message = "An order must contain at least one item.")
        @Valid
        List<OrderItemRequest> items
) {
}
