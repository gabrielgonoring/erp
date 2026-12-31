package company.aura.erp.entity;

import company.aura.erp.enums.QuoteStatus;
import company.aura.erp.enums.QuoteTargetType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "quotes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(of = "id")
public class QuoteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "partner_id", nullable = false)
    private Long partnerId;

    @Column(name = "seller_id")
    private Long sellerId;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private QuoteStatus status = QuoteStatus.DRAFT;

    @Column(name = "valid_until", nullable = false)
    private LocalDate validUntil;

    @Builder.Default
    @Column(name = "services_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal servicesAmount = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "products_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal productsAmount = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "freight_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal freightAmount = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "rejection_reason", length = 255)
    private String rejectionReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "converted_target_type", length = 30)
    private QuoteTargetType convertedTargetType;

    @Column(name = "converted_target_id")
    private Long convertedTargetId;

    @Column(name = "converted_at")
    private LocalDateTime convertedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
