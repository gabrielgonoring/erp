package company.aura.erp.repository;

import company.aura.erp.dto.report.CashFlowDateAmountSummary;
import company.aura.erp.entity.PayableTransactionEntity;
import company.aura.erp.enums.PayableTransactionStatus;
import company.aura.erp.enums.PayableTransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PayableTransactionRepository extends JpaRepository<PayableTransactionEntity, Long> {

    List<PayableTransactionEntity> findByPayableId(Long payableId);

    List<PayableTransactionEntity> findByPayableIdAndStatusNot(Long payableId, PayableTransactionStatus status);

    Optional<PayableTransactionEntity> findByIdAndCompanyIdAndStatusNot(
            Long id,
            Long companyId,
            PayableTransactionStatus status
    );

    Optional<PayableTransactionEntity> findByIdAndPayableIdAndCompanyId(Long id, Long payableId, Long companyId);

    Optional<PayableTransactionEntity> findByIdAndPayableIdAndCompanyIdAndStatusNot(
            Long id,
            Long payableId,
            Long companyId,
            PayableTransactionStatus status
    );

    Optional<PayableTransactionEntity> findTopByPayableIdAndCompanyIdAndTransactionTypeOrderByPaidAtDescIdDesc(
            Long payableId,
            Long companyId,
            PayableTransactionType transactionType
    );

    Optional<PayableTransactionEntity> findTopByPayableIdAndCompanyIdOrderByPaidAtDescIdDesc(
            Long payableId,
            Long companyId
    );

    Optional<PayableTransactionEntity> findTopByPayableIdAndCompanyIdAndStatusNotOrderByPaidAtDescIdDesc(
            Long payableId,
            Long companyId,
            PayableTransactionStatus status
    );

    @Query("""
        SELECT new company.aura.erp.dto.report.CashFlowDateAmountSummary(
            CAST(pt.paidAt AS LocalDate),
            COALESCE(SUM(
                CASE
                    WHEN pt.transactionType = company.aura.erp.enums.PayableTransactionType.PAYMENT THEN pt.amountPaid
                    WHEN pt.transactionType = company.aura.erp.enums.PayableTransactionType.REVERSAL THEN -pt.amountPaid
                    ELSE 0
                END
            ), 0)
        )
        FROM PayableTransactionEntity pt
        WHERE pt.companyId = :companyId
          AND pt.status = company.aura.erp.enums.PayableTransactionStatus.ACTIVE
          AND pt.paidAt BETWEEN :startDate AND :endDate
        GROUP BY CAST(pt.paidAt AS LocalDate)
        ORDER BY CAST(pt.paidAt AS LocalDate) ASC
    """)
    List<CashFlowDateAmountSummary> summarizeDailyCashOutflows(
            @Param("companyId") Long companyId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate
    );
}
