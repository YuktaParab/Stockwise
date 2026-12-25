package com.stockwise.repository;

import com.stockwise.dto.CompletedOrderDemand;
import com.stockwise.dto.DeliveredDemandRow;
import com.stockwise.dto.OpenOrderQuantity;
import com.stockwise.dto.OrderReportRow;
import com.stockwise.dto.SupplierOrderTotals;
import com.stockwise.entity.CustomerOrder;
import com.stockwise.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {

    @EntityGraph(attributePaths = {"items", "items.product", "supplier"})
    List<CustomerOrder> findAllByOrderByOrderDateDescIdDesc();

    @EntityGraph(attributePaths = {"items", "items.product", "supplier"})
    Optional<CustomerOrder> findWithItemsById(Long id);

    @EntityGraph(attributePaths = {"items", "items.product", "supplier"})
    List<CustomerOrder> findByCustomerEmailIgnoreCaseOrderByOrderDateDescIdDesc(String customerEmail);

    boolean existsBySupplierId(Long supplierId);

    @Query("""
            select new com.stockwise.dto.OrderReportRow(
                customerOrder.id,
                customerOrder.orderNumber,
                customerOrder.customerName,
                customerOrder.orderDate,
                customerOrder.totalAmount,
                customerOrder.status
            )
            from CustomerOrder customerOrder
            where (:start is null or customerOrder.orderDate >= :start)
              and (:end is null or customerOrder.orderDate < :end)
            order by customerOrder.orderDate desc, customerOrder.id desc
            """)
    List<OrderReportRow> findReportRows(
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Query("""
            select new com.stockwise.dto.SupplierOrderTotals(
                customerOrder.supplier.id,
                count(customerOrder.id),
                sum(case when customerOrder.status = :delivered then customerOrder.totalAmount else null end)
            )
            from CustomerOrder customerOrder
            where customerOrder.supplier is not null
              and (:start is null or customerOrder.orderDate >= :start)
              and (:end is null or customerOrder.orderDate < :end)
            group by customerOrder.supplier.id
            """)
    List<SupplierOrderTotals> findSupplierOrderTotals(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("delivered") OrderStatus delivered
    );

    @Query("""
            select new com.stockwise.dto.CompletedOrderDemand(
                customerOrder.orderNumber,
                customerOrder.orderDate,
                item.product.id,
                sum(item.quantity)
            )
            from CustomerOrder customerOrder
            join customerOrder.items item
            where customerOrder.status = :status and customerOrder.orderDate >= :start
            group by customerOrder.orderNumber, customerOrder.orderDate, item.product.id
            """)
    List<CompletedOrderDemand> findCompletedDemandAfter(
            @Param("status") OrderStatus status,
            @Param("start") Instant start
    );

    @Query("""
            select new com.stockwise.dto.DeliveredDemandRow(
                item.product.id,
                customerOrder.orderDate,
                sum(item.quantity)
            )
            from CustomerOrder customerOrder
            join customerOrder.items item
            where customerOrder.status = :status
            group by item.product.id, customerOrder.orderDate
            order by customerOrder.orderDate asc, item.product.id asc
            """)
    List<DeliveredDemandRow> findDeliveredDemand(@Param("status") OrderStatus status);

    @Query("select customerOrder.orderNumber from CustomerOrder customerOrder where customerOrder.status = :status")
    List<String> findOrderNumbersByStatus(@Param("status") OrderStatus status);

    @Query("""
            select new com.stockwise.dto.OpenOrderQuantity(item.product.id, sum(item.quantity))
            from OrderItem item
            where item.order.status in :statuses
            group by item.product.id
            """)
    List<OpenOrderQuantity> sumQuantitiesByOpenOrderStatuses(
            @Param("statuses") List<OrderStatus> statuses
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select customerOrder from CustomerOrder customerOrder where customerOrder.id = :id")
    Optional<CustomerOrder> findByIdForUpdate(@Param("id") Long id);
}
