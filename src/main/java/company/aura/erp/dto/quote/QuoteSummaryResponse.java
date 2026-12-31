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

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuoteSummaryResponse {
    private Long id;
    private Long partnerId;
    private String customerName;
    private Long sellerId;
    private String sellerName;
    private QuoteStatus status;
    private LocalDate validUntil;
    private BigDecimal totalAmount;
    private QuoteTargetType convertedTargetType;
    private Long convertedTargetId;
    private LocalDateTime createdAt;
}
