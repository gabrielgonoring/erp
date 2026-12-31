package company.aura.erp.repository;

import company.aura.erp.dto.quote.QuoteSummaryResponse;
import company.aura.erp.entity.QuoteEntity;
import company.aura.erp.enums.QuoteStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface QuoteRepository extends JpaRepository<QuoteEntity, Long> {

    Optional<QuoteEntity> findByIdAndCompanyId(Long id, Long companyId);

    @Query(
            value = """
                SELECT new company.aura.erp.dto.quote.QuoteSummaryResponse(
                    q.id,
                    q.partnerId,
                    p.name,
                    q.sellerId,
                    c.name,
                    q.status,
                    q.validUntil,
                    q.totalAmount,
                    q.convertedTargetType,
                    q.convertedTargetId,
                    q.createdAt
                )
                FROM QuoteEntity q
                LEFT JOIN PartnerEntity p ON q.partnerId = p.id
                LEFT JOIN CollaboratorEntity c ON q.sellerId = c.id
                WHERE q.companyId = :companyId
                  AND q.status <> company.aura.erp.enums.QuoteStatus.DELETED
                  AND (:search IS NULL OR :search = '' OR
                       LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                       (p.document IS NOT NULL AND LOWER(p.document) LIKE LOWER(CONCAT('%', :search, '%'))) OR
                       (c.name IS NOT NULL AND LOWER(c.name) LIKE LOWER(CONCAT('%', :search, '%'))))
                  AND (:hasDateRange = false OR q.createdAt BETWEEN :startDate AND :endDate)
                  AND (:hasStartDateOnly = false OR q.createdAt >= :startDate)
                  AND (:hasEndDateOnly = false OR q.createdAt <= :endDate)
                  AND (:hasStatuses = false OR q.status IN (:statuses))
            """,
            countQuery = """
                SELECT count(q)
                FROM QuoteEntity q
                LEFT JOIN PartnerEntity p ON q.partnerId = p.id
                LEFT JOIN CollaboratorEntity c ON q.sellerId = c.id
                WHERE q.companyId = :companyId
                  AND q.status <> company.aura.erp.enums.QuoteStatus.DELETED
                  AND (:search IS NULL OR :search = '' OR
                       LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                       (p.document IS NOT NULL AND LOWER(p.document) LIKE LOWER(CONCAT('%', :search, '%'))) OR
                       (c.name IS NOT NULL AND LOWER(c.name) LIKE LOWER(CONCAT('%', :search, '%'))))
                  AND (:hasDateRange = false OR q.createdAt BETWEEN :startDate AND :endDate)
                  AND (:hasStartDateOnly = false OR q.createdAt >= :startDate)
                  AND (:hasEndDateOnly = false OR q.createdAt <= :endDate)
                  AND (:hasStatuses = false OR q.status IN (:statuses))
            """
    )
    Page<QuoteSummaryResponse> searchSummarized(
            @Param("companyId") Long companyId,
            @Param("search") String search,
            @Param("hasDateRange") boolean hasDateRange,
            @Param("hasStartDateOnly") boolean hasStartDateOnly,
            @Param("hasEndDateOnly") boolean hasEndDateOnly,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("hasStatuses") boolean hasStatuses,
            @Param("statuses") List<QuoteStatus> statuses,
            Pageable pageable
    );
}
