package company.aura.erp.repository;

import company.aura.erp.dto.payment.CardBrandPaymentSummary;
import company.aura.erp.entity.PaymentTransactionEntity;
import company.aura.erp.enums.PaymentMethod;
import company.aura.erp.enums.PaymentTransactionStatus;
import company.aura.erp.enums.PaymentTransactionType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class PaymentTransactionRepositoryTest {

    @Autowired
    private PaymentTransactionRepository paymentTransactionRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("summarizeCardPaymentsByBrand — Deve agrupar crédito e débito por bandeira, abater estornos e respeitar empresa, status e datas")
    void shouldSummarizeCardPaymentsByBrandWithDateFilter() {
        Long companyId = 1L;
        LocalDateTime start = LocalDateTime.of(2026, 11, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 11, 25, 23, 59, 59, 999999999);

        // Visa (crédito + débito - estorno)
        saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.CREDIT_CARD, "Visa", new BigDecimal("300.00"), LocalDateTime.of(2026, 11, 5, 10, 0), PaymentTransactionStatus.ACTIVE);
        saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.DEBIT_CARD, "Visa", new BigDecimal("150.00"), LocalDateTime.of(2026, 11, 10, 14, 0), PaymentTransactionStatus.ACTIVE);
        saveTransaction(companyId, PaymentTransactionType.REFUND, PaymentMethod.CREDIT_CARD, "Visa", new BigDecimal("50.00"), LocalDateTime.of(2026, 11, 12, 16, 0), PaymentTransactionStatus.ACTIVE);

        // Mastercard
        saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.CREDIT_CARD, "Mastercard", new BigDecimal("200.00"), LocalDateTime.of(2026, 11, 15, 11, 0), PaymentTransactionStatus.ACTIVE);

        // Cartão sem bandeira informada
        saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.DEBIT_CARD, "   ", new BigDecimal("80.00"), LocalDateTime.of(2026, 11, 18, 9, 0), PaymentTransactionStatus.ACTIVE);

        // Devem ser ignorados: DELETED, CANCELED, PIX, fora do período e outra empresa
        saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.CREDIT_CARD, "Visa", new BigDecimal("1000.00"), LocalDateTime.of(2026, 11, 18, 9, 0), PaymentTransactionStatus.DELETED);
        saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.CREDIT_CARD, "Visa", new BigDecimal("1100.00"), LocalDateTime.of(2026, 11, 18, 9, 30), PaymentTransactionStatus.CANCELED);
        saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.PIX, null, new BigDecimal("999.00"), LocalDateTime.of(2026, 11, 18, 9, 0), PaymentTransactionStatus.ACTIVE);
        saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.CREDIT_CARD, "Elo", new BigDecimal("500.00"), LocalDateTime.of(2026, 10, 20, 9, 0), PaymentTransactionStatus.ACTIVE);
        saveTransaction(2L, PaymentTransactionType.PAYMENT, PaymentMethod.CREDIT_CARD, "Visa", new BigDecimal("700.00"), LocalDateTime.of(2026, 11, 18, 9, 0), PaymentTransactionStatus.ACTIVE);

        entityManager.flush();
        entityManager.clear();

        List<CardBrandPaymentSummary> filtered = paymentTransactionRepository.summarizeCardPaymentsByBrand(
                companyId,
                List.of(PaymentMethod.CREDIT_CARD, PaymentMethod.DEBIT_CARD),
                true,
                start,
                true,
                end
        );

        assertEquals(3, filtered.size());
        assertEquals("Visa", filtered.get(0).cardBrand());
        assertEquals(2L, filtered.get(0).count());
        assertEquals(0, new BigDecimal("400.00").compareTo(filtered.get(0).totalAmount()));

        assertEquals("Mastercard", filtered.get(1).cardBrand());
        assertEquals(1L, filtered.get(1).count());
        assertEquals(0, new BigDecimal("200.00").compareTo(filtered.get(1).totalAmount()));

        assertEquals("Não informada", filtered.get(2).cardBrand());
        assertEquals(1L, filtered.get(2).count());
        assertEquals(0, new BigDecimal("80.00").compareTo(filtered.get(2).totalAmount()));

        // Sem filtro de datas deve incluir Elo de outubro também
        List<CardBrandPaymentSummary> unfiltered = paymentTransactionRepository.summarizeCardPaymentsByBrand(
                companyId,
                List.of(PaymentMethod.CREDIT_CARD, PaymentMethod.DEBIT_CARD),
                false,
                null,
                false,
                null
        );
        assertEquals(4, unfiltered.size());
        assertEquals("Elo", unfiltered.get(0).cardBrand());
        assertEquals(0, new BigDecimal("500.00").compareTo(unfiltered.get(0).totalAmount()));
    }

    @Test
    @DisplayName("Queries e finders devem ignorar transações com status DELETED ou CANCELED")
    void shouldIgnoreDeletedAndCanceledTransactionsInFinderQueries() {
        Long companyId = 1L;
        LocalDateTime now = LocalDateTime.of(2026, 11, 20, 10, 0);
        List<PaymentTransactionStatus> ignoredStatuses = List.of(
                PaymentTransactionStatus.DELETED,
                PaymentTransactionStatus.CANCELED
        );

        PaymentTransactionEntity activeTx = saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.PIX, null, new BigDecimal("100.00"), now, PaymentTransactionStatus.ACTIVE);
        PaymentTransactionEntity deletedTx = saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.PIX, null, new BigDecimal("200.00"), now, PaymentTransactionStatus.DELETED);
        PaymentTransactionEntity canceledTx = saveTransaction(companyId, PaymentTransactionType.PAYMENT, PaymentMethod.PIX, null, new BigDecimal("300.00"), now, PaymentTransactionStatus.CANCELED);

        entityManager.flush();
        entityManager.clear();

        List<PaymentTransactionEntity> byReceivable = paymentTransactionRepository.findByReceivableId(1L);
        assertEquals(1, byReceivable.size());
        assertEquals(activeTx.getId(), byReceivable.get(0).getId());

        List<PaymentTransactionEntity> byReceivableNotIn = paymentTransactionRepository.findByReceivableIdAndStatusNotIn(1L, ignoredStatuses);
        assertEquals(1, byReceivableNotIn.size());
        assertEquals(activeTx.getId(), byReceivableNotIn.get(0).getId());

        List<PaymentTransactionEntity> byCompany = paymentTransactionRepository.findByCompanyId(companyId);
        assertEquals(1, byCompany.size());
        assertEquals(activeTx.getId(), byCompany.get(0).getId());

        assertTrue(paymentTransactionRepository.findByIdAndCompanyId(activeTx.getId(), companyId).isPresent());
        assertTrue(paymentTransactionRepository.findByIdAndCompanyId(deletedTx.getId(), companyId).isEmpty());
        assertTrue(paymentTransactionRepository.findByIdAndCompanyId(canceledTx.getId(), companyId).isEmpty());

        assertTrue(paymentTransactionRepository.findByIdAndReceivableIdAndCompanyId(activeTx.getId(), 1L, companyId).isPresent());
        assertTrue(paymentTransactionRepository.findByIdAndReceivableIdAndCompanyId(deletedTx.getId(), 1L, companyId).isEmpty());
        assertTrue(paymentTransactionRepository.findByIdAndReceivableIdAndCompanyId(canceledTx.getId(), 1L, companyId).isEmpty());

        Optional<PaymentTransactionEntity> activeNotIn = paymentTransactionRepository.findByIdAndReceivableIdAndCompanyIdAndStatusNotIn(activeTx.getId(), 1L, companyId, ignoredStatuses);
        Optional<PaymentTransactionEntity> deletedNotIn = paymentTransactionRepository.findByIdAndReceivableIdAndCompanyIdAndStatusNotIn(deletedTx.getId(), 1L, companyId, ignoredStatuses);
        Optional<PaymentTransactionEntity> canceledNotIn = paymentTransactionRepository.findByIdAndReceivableIdAndCompanyIdAndStatusNotIn(canceledTx.getId(), 1L, companyId, ignoredStatuses);
        assertTrue(activeNotIn.isPresent());
        assertTrue(deletedNotIn.isEmpty());
        assertTrue(canceledNotIn.isEmpty());
    }

    private PaymentTransactionEntity saveTransaction(
            Long companyId,
            PaymentTransactionType type,
            PaymentMethod method,
            String cardBrand,
            BigDecimal amount,
            LocalDateTime paidAt,
            PaymentTransactionStatus status
    ) {
        PaymentTransactionEntity entity = paymentTransactionRepository.saveAndFlush(
                PaymentTransactionEntity.builder()
                        .receivableId(1L)
                        .companyId(companyId)
                        .transactionType(type)
                        .amountPaid(amount)
                        .paymentMethod(method)
                        .cardBrand(cardBrand)
                        .status(status)
                        .build()
        );
        entityManager.createNativeQuery("UPDATE payment_transactions SET paid_at = :paidAt WHERE id = :id")
                .setParameter("paidAt", paidAt)
                .setParameter("id", entity.getId())
                .executeUpdate();
        return entity;
    }
}
