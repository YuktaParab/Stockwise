package com.stockwise.service;

import com.stockwise.dto.ProductRequest;
import com.stockwise.dto.ProductResponse;
import com.stockwise.entity.Product;
import com.stockwise.exception.DuplicateSkuException;
import com.stockwise.exception.InvalidRequestException;
import com.stockwise.exception.ProductNotFoundException;
import com.stockwise.exception.ProductHasMovementsException;
import com.stockwise.repository.InventoryMovementRepository;
import com.stockwise.repository.ProductRepository;
import com.stockwise.repository.StockWiseSettingsRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final InventoryMovementRepository movementRepository;
    private final StockWiseSettingsRepository settingsRepository;

    public ProductService(
            ProductRepository productRepository,
            InventoryMovementRepository movementRepository,
            StockWiseSettingsRepository settingsRepository
    ) {
        this.productRepository = productRepository;
        this.movementRepository = movementRepository;
        this.settingsRepository = settingsRepository;
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        requireStockManagedByInventory(request.currentStock());
        String sku = normalizeSku(request.sku());
        if (productRepository.existsBySku(sku)) {
            throw new DuplicateSkuException();
        }

        Product product = new Product(
                request.productName().trim(),
                sku,
                normalizeOptionalText(request.description()),
                request.category().trim(),
                request.unitPrice(),
                0,
                request.minimumStockLevel() == null
                        ? settingsRepository.findById((byte) 1)
                                .orElseThrow(() -> new IllegalStateException(
                                        "Inventory settings have not been initialized."
                                ))
                                .getDefaultLowStockThreshold()
                        : request.minimumStockLevel(),
                normalizeOptionalText(request.supplierName())
        );
        return save(product);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getAll() {
        return productRepository.findAllByOrderByProductNameAsc().stream()
                .map(ProductResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        return ProductResponse.from(findProduct(id));
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        requireStockManagedByInventory(request.currentStock());
        Product product = findProduct(id);
        String sku = normalizeSku(request.sku());
        if (productRepository.existsBySkuAndIdNot(sku, id)) {
            throw new DuplicateSkuException();
        }

        product.setProductName(request.productName().trim());
        product.setSku(sku);
        product.setDescription(normalizeOptionalText(request.description()));
        product.setCategory(request.category().trim());
        product.setUnitPrice(request.unitPrice());
        if (request.minimumStockLevel() != null) {
            product.setMinimumStockLevel(request.minimumStockLevel());
        }
        product.setSupplierName(normalizeOptionalText(request.supplierName()));
        return save(product);
    }

    @Transactional
    public void delete(Long id) {
        Product product = findProduct(id);
        if (movementRepository.existsByProductId(id)) {
            throw new ProductHasMovementsException();
        }

        try {
            productRepository.delete(product);
            productRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new ProductHasMovementsException();
        }
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> search(String keyword) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (normalizedKeyword.isEmpty()) {
            throw new InvalidRequestException("Search keyword must not be blank.");
        }

        return productRepository
                .findByProductNameContainingIgnoreCaseOrSkuContainingIgnoreCaseOrderByProductNameAsc(
                        normalizedKeyword,
                        normalizedKeyword
                )
                .stream()
                .map(ProductResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getByCategory(String category) {
        return productRepository.findByCategoryIgnoreCaseOrderByProductNameAsc(category.trim()).stream()
                .map(ProductResponse::from)
                .toList();
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
    }

    private ProductResponse save(Product product) {
        try {
            return ProductResponse.from(productRepository.saveAndFlush(product));
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateSkuException();
        }
    }

    private String normalizeSku(String sku) {
        return sku.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void requireStockManagedByInventory(Integer currentStock) {
        if (currentStock != null && currentStock != 0) {
            throw new InvalidRequestException("Use inventory stock-in and stock-out operations to change current stock.");
        }
    }
}
