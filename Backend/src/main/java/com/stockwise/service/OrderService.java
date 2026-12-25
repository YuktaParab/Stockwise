package com.stockwise.service;

import com.stockwise.dto.OrderItemRequest;
import com.stockwise.dto.OrderRequest;
import com.stockwise.dto.OrderResponse;
import com.stockwise.dto.OrderStatusRequest;
import com.stockwise.entity.CustomerOrder;
import com.stockwise.entity.InventoryMovement;
import com.stockwise.entity.MovementReason;
import com.stockwise.entity.MovementType;
import com.stockwise.entity.OrderItem;
import com.stockwise.entity.OrderStatus;
import com.stockwise.entity.Product;
import com.stockwise.entity.Supplier;
import com.stockwise.entity.SupplierStatus;
import com.stockwise.entity.User;
import com.stockwise.exception.InsufficientStockException;
import com.stockwise.exception.InvalidCredentialsException;
import com.stockwise.exception.InvalidOrderStateException;
import com.stockwise.exception.InvalidRequestException;
import com.stockwise.exception.OrderNotFoundException;
import com.stockwise.exception.ProductNotFoundException;
import com.stockwise.exception.SupplierNotFoundException;
import com.stockwise.repository.InventoryMovementRepository;
import com.stockwise.repository.OrderRepository;
import com.stockwise.repository.ProductRepository;
import com.stockwise.repository.SupplierRepository;
import com.stockwise.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class OrderService {

    private static final int MAX_MONEY_INTEGER_DIGITS = 12;

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final SupplierRepository supplierRepository;
    private final InventoryMovementRepository movementRepository;
    private final UserRepository userRepository;

    public OrderService(
            OrderRepository orderRepository,
            ProductRepository productRepository,
            SupplierRepository supplierRepository,
            InventoryMovementRepository movementRepository,
            UserRepository userRepository
    ) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.supplierRepository = supplierRepository;
        this.movementRepository = movementRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getAll() {
        return orderRepository.findAllByOrderByOrderDateDescIdDesc().stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getById(Long id) {
        return OrderResponse.from(findWithItems(id));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getCustomerHistory(String customerEmail) {
        return orderRepository.findByCustomerEmailIgnoreCaseOrderByOrderDateDescIdDesc(customerEmail.trim())
                .stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional
    public OrderResponse create(OrderRequest request, String creatorEmail) {
        Map<Long, Integer> requestedQuantities = aggregateQuantities(request.items());
        Map<Long, Product> lockedProducts = new TreeMap<>();
        for (Long productId : requestedQuantities.keySet()) {
            Product product = productRepository.findByIdForUpdate(productId)
                    .orElseThrow(() -> new ProductNotFoundException(productId));
            int requestedQuantity = requestedQuantities.get(productId);
            if (product.getCurrentStock() < requestedQuantity) {
                throw new InsufficientStockException(
                        product.getProductName() + " has only " + product.getCurrentStock()
                                + " units available; " + requestedQuantity + " requested."
                );
            }
            lockedProducts.put(productId, product);
        }

        Supplier supplier = null;
        if (request.supplierId() != null) {
            supplier = supplierRepository.findById(request.supplierId())
                    .orElseThrow(() -> new SupplierNotFoundException(request.supplierId()));
            if (supplier.getStatus() != SupplierStatus.ACTIVE) {
                throw new InvalidRequestException("Orders cannot be associated with an inactive supplier.");
            }
        }
        User creator = userRepository.findByEmail(creatorEmail)
                .orElseThrow(InvalidCredentialsException::new);

        String orderNumber = "SW-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20)
                .toUpperCase();
        BigDecimal total = BigDecimal.ZERO;
        for (OrderItemRequest itemRequest : request.items()) {
            Product product = lockedProducts.get(itemRequest.productId());
            BigDecimal subtotal = product.getUnitPrice()
                    .multiply(BigDecimal.valueOf(itemRequest.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            requireMoneyFits(subtotal, "An order item total exceeds the supported amount.");
            total = total.add(subtotal);
            requireMoneyFits(total, "The order total exceeds the supported amount.");
        }
        CustomerOrder completedOrder = new CustomerOrder(
                orderNumber,
                request.customerName().trim(),
                request.customerEmail().trim().toLowerCase(Locale.ROOT),
                request.customerPhone().trim(),
                OrderStatus.PENDING,
                total.setScale(2, RoundingMode.HALF_UP),
                normalizeOptionalText(request.notes()),
                creator.getEmail(),
                supplier
        );
        for (OrderItemRequest itemRequest : request.items()) {
            Product product = lockedProducts.get(itemRequest.productId());
            BigDecimal subtotal = product.getUnitPrice()
                    .multiply(BigDecimal.valueOf(itemRequest.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            completedOrder.addItem(new OrderItem(product, itemRequest.quantity(), product.getUnitPrice(), subtotal));
        }

        CustomerOrder savedOrder = orderRepository.saveAndFlush(completedOrder);
        List<InventoryMovement> movements = new ArrayList<>();
        for (OrderItemRequest itemRequest : request.items()) {
            Product product = lockedProducts.get(itemRequest.productId());
            int stockBefore = product.getCurrentStock();
            int stockAfter = stockBefore - itemRequest.quantity();
            product.setCurrentStock(stockAfter);
            movements.add(new InventoryMovement(
                    product,
                    MovementType.OUT,
                    itemRequest.quantity(),
                    MovementReason.SALE,
                    "Order " + orderNumber,
                    stockBefore,
                    stockAfter,
                    creator
            ));
        }
        movementRepository.saveAllAndFlush(movements);
        return OrderResponse.from(orderRepository.findWithItemsById(savedOrder.getId())
                .orElseThrow(() -> new OrderNotFoundException(savedOrder.getId())));
    }

    @Transactional
    public OrderResponse updateStatus(Long id, OrderStatusRequest request, String performerEmail) {
        CustomerOrder order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new OrderNotFoundException(id));
        OrderStatus currentStatus = order.getStatus();
        OrderStatus newStatus = request.status();

        if (newStatus == OrderStatus.CANCELLED) {
            cancel(order, performerEmail);
        } else if (!isAllowedTransition(currentStatus, newStatus)) {
            throw new InvalidOrderStateException(
                    "Order cannot be changed from " + currentStatus + " to " + newStatus + "."
            );
        } else {
            order.setStatus(newStatus);
        }

        return OrderResponse.from(orderRepository.findWithItemsById(id)
                .orElseThrow(() -> new OrderNotFoundException(id)));
    }

    private void cancel(CustomerOrder order, String performerEmail) {
        if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new InvalidOrderStateException(
                    "Only PENDING or CONFIRMED orders can be cancelled."
            );
        }

        Map<Long, Integer> quantitiesByProduct = new TreeMap<>();
        for (OrderItem item : order.getItems()) {
            addQuantity(quantitiesByProduct, item.getProduct().getId(), item.getQuantity());
        }
        Map<Long, Product> lockedProducts = new TreeMap<>();
        for (Long productId : quantitiesByProduct.keySet()) {
            Product product = productRepository.findByIdForUpdate(productId)
                    .orElseThrow(() -> new ProductNotFoundException(productId));
            try {
                Math.addExact(product.getCurrentStock(), quantitiesByProduct.get(productId));
            } catch (ArithmeticException exception) {
                throw new InvalidRequestException("Restoring this order would exceed the supported stock quantity.");
            }
            lockedProducts.put(productId, product);
        }

        User performer = userRepository.findByEmail(performerEmail)
                .orElseThrow(InvalidCredentialsException::new);
        List<InventoryMovement> movements = new ArrayList<>();
        for (OrderItem item : order.getItems()) {
            Product product = lockedProducts.get(item.getProduct().getId());
            int stockBefore = product.getCurrentStock();
            int stockAfter = stockBefore + item.getQuantity();
            product.setCurrentStock(stockAfter);
            movements.add(new InventoryMovement(
                    product,
                    MovementType.IN,
                    item.getQuantity(),
                    MovementReason.ORDER_CANCELLED,
                    "Cancellation of order " + order.getOrderNumber(),
                    stockBefore,
                    stockAfter,
                    performer
            ));
        }
        movementRepository.saveAllAndFlush(movements);
        order.setStatus(OrderStatus.CANCELLED);
    }

    private boolean isAllowedTransition(OrderStatus current, OrderStatus next) {
        return (current == OrderStatus.PENDING && next == OrderStatus.CONFIRMED)
                || (current == OrderStatus.CONFIRMED && next == OrderStatus.SHIPPED)
                || (current == OrderStatus.SHIPPED && next == OrderStatus.DELIVERED);
    }

    private Map<Long, Integer> aggregateQuantities(List<OrderItemRequest> items) {
        if (items == null || items.isEmpty()) {
            throw new InvalidRequestException("An order must contain at least one item.");
        }
        Map<Long, Integer> quantities = new TreeMap<>();
        for (OrderItemRequest item : items) {
            if (item.productId() == null || item.productId() <= 0
                    || item.quantity() == null || item.quantity() <= 0) {
                throw new InvalidRequestException("Each order item must have a valid product ID and positive quantity.");
            }
            addQuantity(quantities, item.productId(), item.quantity());
        }
        return quantities;
    }

    private void addQuantity(Map<Long, Integer> quantities, Long productId, int quantity) {
        try {
            quantities.merge(productId, quantity, Math::addExact);
        } catch (ArithmeticException exception) {
            throw new InvalidRequestException("The requested quantity exceeds the supported quantity range.");
        }
    }

    private void requireMoneyFits(BigDecimal amount, String message) {
        if (amount.precision() - amount.scale() > MAX_MONEY_INTEGER_DIGITS) {
            throw new InvalidRequestException(message);
        }
    }

    private CustomerOrder findWithItems(Long id) {
        return orderRepository.findWithItemsById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    private String normalizeOptionalText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
