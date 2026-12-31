package company.aura.erp.dto.quote;

import company.aura.erp.enums.CatalogItemType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuoteItemResponse {
    private Long id;
    private Long quoteId;
    private Long catalogItemId;
    private Long professionalId;
    private CatalogItemType itemType;
    private String description;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private BigDecimal discountAmount;
    private BigDecimal totalPrice;
    private LocalDateTime createdAt;
}
