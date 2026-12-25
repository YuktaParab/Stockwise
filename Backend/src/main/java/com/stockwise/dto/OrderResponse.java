package com.stockwise.dto;

import com.stockwise.entity.CustomerOrder;
import com.stockwise.entity.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long id,
        String orderNumber,
        String customerName,
        String customerEmail,
        String customerPhone,
        Instant orderDate,
        OrderStatus status,
        BigDecimal totalAmount,
        String notes,
        String createdBy,
        Long supplierId,
        String supplierName,
        List<OrderItemResponse> items,
        Instant createdAt,
        Instant updatedAt
) {
    public static OrderResponse from(CustomerOrder order) {
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomerName(),
                order.getCustomerEmail(),
                order.getCustomerPhone(),
                order.getOrderDate(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getNotes(),
                order.getCreatedBy(),
                order.getSupplier() == null ? null : order.getSupplier().getId(),
                order.getSupplier() == null ? null : order.getSupplier().getSupplierName(),
                order.getItems().stream().map(OrderItemResponse::from).toList(),
                order.getCreatedAt(),
                order.getUpdatedAt()
        );
    }
}
