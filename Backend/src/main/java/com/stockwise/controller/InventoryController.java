package com.stockwise.controller;

import com.stockwise.dto.InventoryHealthResponse;
import com.stockwise.dto.InventoryLowStockResponse;
import com.stockwise.dto.InventoryMovementResponse;
import com.stockwise.dto.StockMovementRequest;
import com.stockwise.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping("/stock-in")
    public ResponseEntity<InventoryMovementResponse> stockIn(
            @Valid @RequestBody StockMovementRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(inventoryService.stockIn(request, jwt.getSubject()));
    }

    @PostMapping("/stock-out")
    public ResponseEntity<InventoryMovementResponse> stockOut(
            @Valid @RequestBody StockMovementRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(inventoryService.stockOut(request, jwt.getSubject()));
    }

    @GetMapping
    public List<InventoryMovementResponse> getAllMovements() {
        return inventoryService.getAllMovements();
    }

    @GetMapping("/my-recent-movements")
    public List<InventoryMovementResponse> getMyRecentMovements(@AuthenticationPrincipal Jwt jwt) {
        return inventoryService.getRecentMovements(jwt.getSubject());
    }

    @GetMapping("/product/{productId}")
    public List<InventoryMovementResponse> getProductMovements(@PathVariable Long productId) {
        return inventoryService.getProductMovements(productId);
    }

    @GetMapping("/low-stock")
    public InventoryLowStockResponse getLowStock() {
        return inventoryService.getLowStock();
    }

    @GetMapping("/health")
    public InventoryHealthResponse getHealth() {
        return inventoryService.getHealth();
    }
}
