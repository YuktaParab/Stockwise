package com.stockwise.service;

import com.stockwise.dto.InventoryHealthResponse;
import com.stockwise.dto.InventoryLowStockResponse;
import com.stockwise.dto.InventoryMovementResponse;
import com.stockwise.dto.InventoryProductHealthResponse;
import com.stockwise.dto.StockMovementRequest;
import com.stockwise.entity.InventoryMovement;
import com.stockwise.entity.MovementReason;
import com.stockwise.entity.MovementType;
import com.stockwise.entity.Product;
import com.stockwise.entity.ProductHealthStatus;
import com.stockwise.entity.User;
import com.stockwise.exception.InsufficientStockException;
import com.stockwise.exception.InvalidCredentialsException;
import com.stockwise.exception.InvalidRequestException;
import com.stockwise.exception.ProductNotFoundException;
import com.stockwise.repository.InventoryMovementRepository;
import com.stockwise.repository.ProductRepository;
import com.stockwise.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;

@Service
public class InventoryService {

    private final ProductRepository productRepository;
    private final InventoryMovementRepository movementRepository;
    private final UserRepository userRepository;

    public InventoryService(
            ProductRepository productRepository,
            InventoryMovementRepository movementRepository,
            UserRepository userRepository
    ) {
        this.productRepository = productRepository;
        this.movementRepository = movementRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public InventoryMovementResponse stockIn(StockMovementRequest request, String performerEmail) {
        requireReason(request.reason(), EnumSet.of(
                MovementReason.PURCHASE,
                MovementReason.RETURN,
                MovementReason.CORRECTION
        ));
        return moveStock(request, performerEmail, MovementType.IN);
    }

    @Transactional
    public InventoryMovementResponse stockOut(StockMovementRequest request, String performerEmail) {
        requireReason(request.reason(), EnumSet.of(
                MovementReason.SALE,
                MovementReason.DAMAGE,
                MovementReason.EXPIRED,
                MovementReason.CORRECTION
        ));
        return moveStock(request, performerEmail, MovementType.OUT);
    }

    @Transactional(readOnly = true)
    public List<InventoryMovementResponse> getAllMovements() {
        return movementRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(InventoryMovementResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InventoryMovementResponse> getRecentMovements(String performerEmail) {
        return movementRepository.findTop10ByPerformedBy_EmailOrderByCreatedAtDescIdDesc(performerEmail).stream()
                .map(InventoryMovementResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InventoryMovementResponse> getProductMovements(Long productId) {
        if (!productRepository.existsById(productId)) {
            throw new ProductNotFoundException(productId);
        }
        return movementRepository.findByProductIdOrderByCreatedAtDescIdDesc(productId).stream()
                .map(InventoryMovementResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public InventoryLowStockResponse getLowStock() {
        List<InventoryProductHealthResponse> products = productRepository.findAllLowStock().stream()
                .map(InventoryProductHealthResponse::from)
                .toList();
        String message = products.isEmpty()
                ? "No products are at or below their minimum stock levels."
                : "Warning: these products are at or below their minimum stock levels.";
        return new InventoryLowStockResponse(message, products.size(), products);
    }

    @Transactional(readOnly = true)
    public InventoryHealthResponse getHealth() {
        List<InventoryProductHealthResponse> products = productRepository.findAllByOrderByProductNameAsc().stream()
                .map(InventoryProductHealthResponse::from)
                .toList();
        long healthy = countStatus(products, ProductHealthStatus.HEALTHY);
        long warning = countStatus(products, ProductHealthStatus.WARNING);
        long critical = countStatus(products, ProductHealthStatus.CRITICAL);
        long lowStock = products.stream()
                .filter(product -> product.currentStock() <= product.minimumStockLevel())
                .count();

        return new InventoryHealthResponse(
                products.size(),
                healthy,
                warning,
                critical,
                lowStock,
                products
        );
    }

    private InventoryMovementResponse moveStock(
            StockMovementRequest request,
            String performerEmail,
            MovementType movementType
    ) {
        Product product = productRepository.findByIdForUpdate(request.productId())
                .orElseThrow(() -> new ProductNotFoundException(request.productId()));
        User performer = userRepository.findByEmail(performerEmail)
                .orElseThrow(() -> new InvalidCredentialsException());

        int stockBefore = product.getCurrentStock();
        int stockAfter;
        if (movementType == MovementType.IN) {
            try {
                stockAfter = Math.addExact(stockBefore, request.quantity());
            } catch (ArithmeticException exception) {
                throw new InvalidRequestException("The resulting stock exceeds the supported quantity range.");
            }
        } else {
            if (request.quantity() > stockBefore) {
                throw new InsufficientStockException(
                        "Cannot remove " + request.quantity() + " units; only " + stockBefore + " are available."
                );
            }
            stockAfter = stockBefore - request.quantity();
        }

        product.setCurrentStock(stockAfter);
        InventoryMovement movement = new InventoryMovement(
                product,
                movementType,
                request.quantity(),
                request.reason(),
                normalizeNotes(request.notes()),
                stockBefore,
                stockAfter,
                performer
        );
        return InventoryMovementResponse.from(movementRepository.saveAndFlush(movement));
    }

    private void requireReason(MovementReason reason, EnumSet<MovementReason> allowedReasons) {
        if (!allowedReasons.contains(reason)) {
            throw new InvalidRequestException(
                    "Reason " + reason + " is not valid for this stock movement."
            );
        }
    }

    private long countStatus(
            List<InventoryProductHealthResponse> products,
            ProductHealthStatus status
    ) {
        return products.stream().filter(product -> product.healthStatus() == status).count();
    }

    private String normalizeNotes(String notes) {
        return notes == null || notes.isBlank() ? null : notes.trim();
    }
}
