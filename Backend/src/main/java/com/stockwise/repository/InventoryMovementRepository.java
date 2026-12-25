package com.stockwise.repository;

import com.stockwise.dto.SalesMovementDemand;
import com.stockwise.dto.MovementReportRow;
import com.stockwise.entity.InventoryMovement;
import com.stockwise.entity.MovementReason;
import com.stockwise.entity.MovementType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {

    @EntityGraph(attributePaths = {"product", "performedBy"})
    List<InventoryMovement> findAllByOrderByCreatedAtDescIdDesc();

    @EntityGraph(attributePaths = {"product", "performedBy"})
    List<InventoryMovement> findTop10ByPerformedBy_EmailOrderByCreatedAtDescIdDesc(String email);

    @EntityGraph(attributePaths = {"product", "performedBy"})
    List<InventoryMovement> findByProductIdOrderByCreatedAtDescIdDesc(Long productId);

    boolean existsByProductId(Long productId);

    @Query("""
            select new com.stockwise.dto.MovementReportRow(
                movement.id,
                product.id,
                product.productName,
                product.sku,
                movement.movementType,
                movement.quantity,
                movement.reason,
                movement.createdAt,
                movement.notes
            )
            from InventoryMovement movement
            join movement.product product
            where (:start is null or movement.createdAt >= :start)
              and (:end is null or movement.createdAt < :end)
              and (:productId is null or product.id = :productId)
              and (:movementType is null or movement.movementType = :movementType)
            order by movement.createdAt desc, movement.id desc
            """)
    List<MovementReportRow> findReportRows(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("productId") Long productId,
            @Param("movementType") MovementType movementType
    );

    @Query("""
            select new com.stockwise.dto.SalesMovementDemand(
                movement.product.id, movement.quantity, movement.createdAt, movement.notes
            )
            from InventoryMovement movement
            where movement.movementType = :movementType
              and movement.reason = :reason
              and movement.createdAt >= :start
            """)
    List<SalesMovementDemand> findSalesDemandAfter(
            @Param("movementType") MovementType movementType,
            @Param("reason") MovementReason reason,
            @Param("start") Instant start
    );
}
