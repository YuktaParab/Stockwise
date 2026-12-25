package com.stockwise.repository;

import com.stockwise.dto.DemoForecastProductOption;
import com.stockwise.entity.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, Long id);

    List<Product> findAllByOrderByProductNameAsc();

    @Query("select new com.stockwise.dto.DemoForecastProductOption("
            + "product.id, product.productName, product.sku, product.category) "
            + "from Product product order by product.productName asc")
    List<DemoForecastProductOption> findDemoForecastProducts();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select product from Product product where product.id = :id")
    Optional<Product> findByIdForUpdate(@Param("id") Long id);

    @Query("select product from Product product where product.currentStock <= product.minimumStockLevel order by product.productName asc")
    List<Product> findAllLowStock();

    List<Product> findByProductNameContainingIgnoreCaseOrSkuContainingIgnoreCaseOrderByProductNameAsc(
            String productName,
            String sku
    );

    List<Product> findByCategoryIgnoreCaseOrderByProductNameAsc(String category);
}
