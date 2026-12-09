package company.aura.erp.dto.catalog;

import company.aura.erp.enums.CatalogItemType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CatalogItemSummaryResponse {

    private Long id;
    private Long categoryId;
    private String internalCode;
    private String name;
    private CatalogItemType type;
    private String description;
    private BigDecimal unitPrice;

    public CatalogItemSummaryResponse(Long id, String internalCode, String name, String description, BigDecimal unitPrice) {
        this(id, null, internalCode, name, null, description, unitPrice);
    }

    public CatalogItemSummaryResponse(Long id, String internalCode, String name, CatalogItemType type, String description, BigDecimal unitPrice) {
        this(id, null, internalCode, name, type, description, unitPrice);
    }
}
