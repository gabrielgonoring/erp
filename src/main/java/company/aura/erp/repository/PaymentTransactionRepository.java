package company.aura.erp.repository;

import company.aura.erp.dto.dashboard.RealizedRevenueSummary;
import company.aura.erp.dto.payment.CardBrandPaymentSummary;
import company.aura.erp.dto.report.CashFlowDateAmountSummary;
import company.aura.erp.entity.PaymentTransactionEntity;
import company.aura.erp.enums.PaymentMethod;
import company.aura.erp.enums.PaymentTransactionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransactionEntity, Long> {

    @Query("""
        SELECT pt FROM PaymentTransactionEntity pt
        WHERE pt.receivableId = :receivableId
          AND pt.status NOT IN (company.aura.erp.enums.PaymentTransactionStatus.DELETED, company.aura.erp.enums.PaymentTransactionStatus.CANCELED)
    """)
    List<PaymentTransactionEntity> findByReceivableId(@Param("receivableId") Long receivableId);

    List<PaymentTransactionEntity> findByReceivableIdAndStatusNotIn(
            Long receivableId,
            Collection<PaymentTransactionStatus> statuses
    );

    @Query("""
        SELECT pt FROM PaymentTransactionEntity pt
        WHERE pt.id = :id
          AND pt.companyId = :companyId
          AND pt.status NOT IN (company.aura.erp.enums.PaymentTransactionStatus.DELETED, company.aura.erp.enums.PaymentTransactionStatus.CANCELED)
    """)
    Optional<PaymentTransactionEntity> findByIdAndCompanyId(@Param("id") Long id, @Param("companyId") Long companyId);

    @Query("""
        SELECT pt FROM PaymentTransactionEntity pt
        WHERE pt.id = :id
          AND pt.receivableId = :receivableId
          AND pt.companyId = :companyId
          AND pt.status NOT IN (company.aura.erp.enums.PaymentTransactionStatus.DELETED, company.aura.erp.enums.PaymentTransactionStatus.CANCELED)
    """)
    Optional<PaymentTransactionEntity> findByIdAndReceivableIdAndCompanyId(
            @Param("id") Long id,
            @Param("receivableId") Long receivableId,
            @Param("companyId") Long companyId
    );

    Optional<PaymentTransactionEntity> findByIdAndReceivableIdAndCompanyIdAndStatusNotIn(
            Long id,
            Long receivableId,
            Long companyId,
            Collection<PaymentTransactionStatus> statuses
    );

    @Query("""
        SELECT pt FROM PaymentTransactionEntity pt
        WHERE pt.companyId = :companyId
          AND pt.status NOT IN (company.aura.erp.enums.PaymentTransactionStatus.DELETED, company.aura.erp.enums.PaymentTransactionStatus.CANCELED)
    """)
    List<PaymentTransactionEntity> findByCompanyId(@Param("companyId") Long companyId);

    @Query("""
        SELECT new company.aura.erp.dto.dashboard.RealizedRevenueSummary(
            COALESCE(SUM(
                CASE
                    WHEN pt.paidAt >= :startDate AND pt.paidAt <= :endDate AND pt.transactionType = company.aura.erp.enums.PaymentTransactionType.PAYMENT THEN pt.amountPaid
                    WHEN pt.paidAt >= :startDate AND pt.paidAt <= :endDate AND pt.transactionType = company.aura.erp.enums.PaymentTransactionType.REFUND THEN -pt.amountPaid
                END
            ), 0),
            COUNT(
                CASE WHEN pt.paidAt >= :startDate AND pt.paidAt <= :endDate AND pt.transactionType = company.aura.erp.enums.PaymentTransactionType.PAYMENT THEN 1 END
            ),
            COALESCE(SUM(
                CASE
                    WHEN pt.paidAt >= :prevStartDate AND pt.paidAt < :startDate AND pt.transactionType = company.aura.erp.enums.PaymentTransactionType.PAYMENT THEN pt.amountPaid
                    WHEN pt.paidAt >= :prevStartDate AND pt.paidAt < :startDate AND pt.transactionType = company.aura.erp.enums.PaymentTransactionType.REFUND THEN -pt.amountPaid
                END
            ), 0)
        )
        FROM PaymentTransactionEntity pt
        WHERE pt.companyId = :companyId
          AND pt.status NOT IN (company.aura.erp.enums.PaymentTransactionStatus.DELETED, company.aura.erp.enums.PaymentTransactionStatus.CANCELED)
          AND pt.paidAt >= :prevStartDate
          AND pt.paidAt <= :endDate
    """)
    RealizedRevenueSummary getRealizedRevenueSummary(
            @Param("companyId") Long companyId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("prevStartDate") LocalDateTime prevStartDate
    );

    @Query("""
        SELECT new company.aura.erp.dto.payment.CardBrandPaymentSummary(
            COALESCE(NULLIF(TRIM(pt.cardBrand), ''), 'Não informada'),
            COUNT(CASE WHEN pt.transactionType = company.aura.erp.enums.PaymentTransactionType.PAYMENT THEN 1 END),
            COALESCE(SUM(
                CASE
                    WHEN pt.transactionType = company.aura.erp.enums.PaymentTransactionType.PAYMENT THEN pt.amountPaid
                    WHEN pt.transactionType = company.aura.erp.enums.PaymentTransactionType.REFUND THEN -pt.amountPaid
                    ELSE 0
                END
            ), 0)
        )
        FROM PaymentTransactionEntity pt
        WHERE pt.companyId = :companyId
          AND pt.status NOT IN (company.aura.erp.enums.PaymentTransactionStatus.DELETED, company.aura.erp.enums.PaymentTransactionStatus.CANCELED)
          AND pt.paymentMethod IN (:cardMethods)
          AND (:hasStartDate = false OR pt.paidAt >= :startDate)
          AND (:hasEndDate = false OR pt.paidAt <= :endDate)
        GROUP BY COALESCE(NULLIF(TRIM(pt.cardBrand), ''), 'Não informada')
        ORDER BY COALESCE(SUM(
            CASE
                WHEN pt.transactionType = company.aura.erp.enums.PaymentTransactionType.PAYMENT THEN pt.amountPaid
                WHEN pt.transactionType = company.aura.erp.enums.PaymentTransactionType.REFUND THEN -pt.amountPaid
                ELSE 0
            END
        ), 0) DESC
    """)
    List<CardBrandPaymentSummary> summarizeCardPaymentsByBrand(
            @Param("companyId") Long companyId,
            @Param("cardMethods") List<PaymentMethod> cardMethods,
            @Param("hasStartDate") boolean hasStartDate,
            @Param("startDate") LocalDateTime startDate,
            @Param("hasEndDate") boolean hasEndDate,
            @Param("endDate") LocalDateTime endDate
    );

    @Query("""
        SELECT new company.aura.erp.dto.report.CashFlowDateAmountSummary(
            CAST(pt.paidAt AS LocalDate),
            COALESCE(SUM(
                CASE
                    WHEN pt.transactionType = company.aura.erp.enums.PaymentTransactionType.PAYMENT THEN pt.amountPaid
                    WHEN pt.transactionType = company.aura.erp.enums.PaymentTransactionType.REFUND THEN -pt.amountPaid
                    ELSE 0
                END
            ), 0)
        )
        FROM PaymentTransactionEntity pt
        WHERE pt.companyId = :companyId
          AND pt.status NOT IN (company.aura.erp.enums.PaymentTransactionStatus.DELETED, company.aura.erp.enums.PaymentTransactionStatus.CANCELED)
          AND pt.paidAt BETWEEN :startDate AND :endDate
        GROUP BY CAST(pt.paidAt AS LocalDate)
        ORDER BY CAST(pt.paidAt AS LocalDate) ASC
    """)
    List<CashFlowDateAmountSummary> summarizeDailyCashInflows(
            @Param("companyId") Long companyId,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate
    );

}
