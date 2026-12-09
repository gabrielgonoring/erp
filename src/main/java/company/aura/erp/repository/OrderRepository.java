package company.aura.erp.repository;

import company.aura.erp.dto.dashboard.OrderStatusTotalSummary;
import company.aura.erp.dto.dashboard.SalesAggregationSummary;
import company.aura.erp.dto.order.OrderSummaryResponse;
import company.aura.erp.entity.OrderEntity;
import company.aura.erp.enums.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    Optional<OrderEntity> findByIdAndCompanyId(Long id, Long companyId);

    boolean existsByIdAndCompanyId(Long id, Long companyId);

    @Query(
            value = "SELECT new company.aura.erp.dto.order.OrderSummaryResponse(" +
                    "o.id, p.document, p.name, o.totalAmount, o.status, o.createdAt) " +
                    "FROM OrderEntity o JOIN PartnerEntity p ON o.partnerId = p.id " +
                    "WHERE o.companyId = :companyId AND " +
                    "o.status <> company.aura.erp.enums.OrderStatus.DELETED AND " +
                    "(:search IS NULL OR :search = '' OR " +
                    "CAST(o.id AS string) LIKE CONCAT('%', :search, '%') OR " +
                    "LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
                    "(p.partnerIdentifier IS NOT NULL AND LOWER(p.partnerIdentifier) LIKE LOWER(CONCAT('%', :search, '%'))) OR " +
                    "(p.document IS NOT NULL AND LOWER(p.document) LIKE LOWER(CONCAT('%', :search, '%'))) OR " +
                    "LOWER(CAST(o.status AS string)) LIKE LOWER(CONCAT('%', :search, '%'))) AND " +
                    "(:hasDateRange = false OR o.createdAt BETWEEN :startDateTime AND :endDateTime) AND " +
                    "(:hasStartDateOnly = false OR o.createdAt >= :startDateTime) AND " +
                    "(:hasEndDateOnly = false OR o.createdAt <= :endDateTime) AND " +
                    "(:hasStatuses = false OR o.status IN (:statuses))",
            countQuery = "SELECT count(o) " +
                    "FROM OrderEntity o JOIN PartnerEntity p ON o.partnerId = p.id " +
                    "WHERE o.companyId = :companyId AND " +
                    "o.status <> company.aura.erp.enums.OrderStatus.DELETED AND " +
                    "(:search IS NULL OR :search = '' OR " +
                    "CAST(o.id AS string) LIKE CONCAT('%', :search, '%') OR " +
                    "LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
                    "(p.partnerIdentifier IS NOT NULL AND LOWER(p.partnerIdentifier) LIKE LOWER(CONCAT('%', :search, '%'))) OR " +
                    "(p.document IS NOT NULL AND LOWER(p.document) LIKE LOWER(CONCAT('%', :search, '%'))) OR " +
                    "LOWER(CAST(o.status AS string)) LIKE LOWER(CONCAT('%', :search, '%'))) AND " +
                    "(:hasDateRange = false OR o.createdAt BETWEEN :startDateTime AND :endDateTime) AND " +
                    "(:hasStartDateOnly = false OR o.createdAt >= :startDateTime) AND " +
                    "(:hasEndDateOnly = false OR o.createdAt <= :endDateTime) AND " +
                    "(:hasStatuses = false OR o.status IN (:statuses))"
    )
    Page<OrderSummaryResponse> searchSummarized(
            @Param("companyId") Long companyId,
            @Param("search") String search,
            @Param("hasDateRange") boolean hasDateRange,
            @Param("hasStartDateOnly") boolean hasStartDateOnly,
            @Param("hasEndDateOnly") boolean hasEndDateOnly,
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endDateTime") LocalDateTime endDateTime,
            @Param("hasStatuses") boolean hasStatuses,
            @Param("statuses") List<OrderStatus> statuses,
            Pageable pageable
    );

    @Query("""
        SELECT new company.aura.erp.dto.dashboard.OrderStatusTotalSummary(
            o.status,
            COUNT(o),
            COALESCE(SUM(o.totalAmount), 0)
        )
        FROM OrderEntity o
        WHERE o.companyId = :companyId
          AND COALESCE(o.completedAt, o.createdAt) >= :startDate
          AND COALESCE(o.completedAt, o.createdAt) <= :endDate
        GROUP BY o.status
    """)
    List<OrderStatusTotalSummary> summarizeWithTotalsByStatusesAndDateRange(
            @Param("companyId") Long companyId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate
    );

    @Query("""
        SELECT new company.aura.erp.dto.dashboard.SalesAggregationSummary(
            COALESCE(SUM(o.totalAmount), 0),
            COUNT(o)
        )
        FROM OrderEntity o
        WHERE o.companyId = :companyId
          AND o.status <> :canceledStatus
          AND o.createdAt >= :startDate
          AND o.createdAt <= :endDate
          AND NOT EXISTS (
              SELECT 1 FROM ServiceOrderEntity so WHERE so.orderId = o.id
          )
    """)
    SalesAggregationSummary getStandaloneOrdersSalesSummary(
            @Param("companyId") Long companyId,
            @Param("canceledStatus") OrderStatus canceledStatus,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate
    );

    @Query("""
        SELECT new company.aura.erp.dto.order.OrderSummaryResponse(
            o.id,
            p.document,
            p.name,
            o.totalAmount,
            o.status,
            COALESCE(o.completedAt, o.createdAt)
        )
        FROM OrderEntity o
        JOIN PartnerEntity p ON o.partnerId = p.id
        WHERE o.companyId = :companyId
          AND o.id <> :orderId
          AND o.partnerId = :partnerId
          AND o.status <> :canceledStatus
          AND o.totalAmount = :totalAmount
          AND COALESCE(o.completedAt, o.createdAt) >= :startDateTime
          AND COALESCE(o.completedAt, o.createdAt) < :endDateTimeExclusive
        ORDER BY COALESCE(o.completedAt, o.createdAt) DESC, o.id DESC
    """)
    List<OrderSummaryResponse> findSimilarOrders(
            @Param("companyId") Long companyId,
            @Param("orderId") Long orderId,
            @Param("partnerId") Long partnerId,
            @Param("canceledStatus") OrderStatus canceledStatus,
            @Param("totalAmount") BigDecimal totalAmount,
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endDateTimeExclusive") LocalDateTime endDateTimeExclusive
    );

}
