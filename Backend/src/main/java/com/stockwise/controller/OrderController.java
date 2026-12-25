package com.stockwise.controller;

import com.stockwise.dto.OrderRequest;
import com.stockwise.dto.OrderResponse;
import com.stockwise.dto.OrderStatusRequest;
import com.stockwise.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public List<OrderResponse> getAll() {
        return orderService.getAll();
    }

    @GetMapping("/{id}")
    public OrderResponse getById(@PathVariable @Positive Long id) {
        return orderService.getById(id);
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(
            @Valid @RequestBody OrderRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.create(request, jwt.getSubject()));
    }

    @PutMapping("/{id}/status")
    public OrderResponse updateStatus(
            @PathVariable @Positive Long id,
            @Valid @RequestBody OrderStatusRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return orderService.updateStatus(id, request, jwt.getSubject());
    }

    @GetMapping("/customer/{customerEmail}")
    public List<OrderResponse> getCustomerHistory(@PathVariable @Email String customerEmail) {
        return orderService.getCustomerHistory(customerEmail);
    }
}
