package company.aura.erp.dto.quote;

import company.aura.erp.enums.QuoteStatus;
import company.aura.erp.enums.QuoteTargetType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuoteResponse {
    private Long id;
    private Long companyId;
    private Long partnerId;
    private String customerName;
    private Long sellerId;
    private String sellerName;
    private QuoteStatus status;
    private LocalDate validUntil;
    private BigDecimal servicesAmount;
    private BigDecimal productsAmount;
    private BigDecimal freightAmount;
    private BigDecimal discountAmount;
    private BigDecimal totalAmount;
    private String notes;
    private String rejectionReason;
    private QuoteTargetType convertedTargetType;
    private Long convertedTargetId;
    private LocalDateTime convertedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<QuoteItemResponse> items;
}
