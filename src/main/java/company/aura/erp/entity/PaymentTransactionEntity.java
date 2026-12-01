package company.aura.erp.entity;

import company.aura.erp.enums.PaymentMethod;
import company.aura.erp.enums.PaymentTransactionStatus;
import company.aura.erp.enums.PaymentTransactionType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payment_transactions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(of = "id")
public class PaymentTransactionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "receivable_id", nullable = false)
    private Long receivableId;

    @Column(name = "refunded_transaction_id")
    private Long refundedTransactionId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 15)
    private PaymentTransactionType transactionType;

    @CreationTimestamp
    @Column(name = "paid_at", nullable = false)
    private LocalDateTime paidAt;

    @Column(name = "amount_paid", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountPaid;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    @Column(name = "card_brand", length = 50)
    private String cardBrand;

    @Column(name = "nsu_authorization", length = 50)
    private String nsuAuthorization;

    @Column(name = "notes", length = 255)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 45)
    private PaymentTransactionStatus status;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
