package company.aura.erp.dto.catalog;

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
public class CatalogItemResponse {

    private Long id;
    private Long companyId;
    private Long categoryId;
    private CatalogItemType type;
    private String internalCode;
    private String status;
    private String description;
    private BigDecimal unitPrice;
    private String unitOfMeasure;
    private CatalogPhysicalItemResponse physicalFiscalData;
    private CatalogServiceItemResponse serviceFiscalData;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public CatalogItemResponse(
            Long id,
            Long companyId,
            CatalogItemType type,
            String internalCode,
            String status,
            String description,
            BigDecimal unitPrice,
            String unitOfMeasure,
            CatalogPhysicalItemResponse physicalFiscalData,
            CatalogServiceItemResponse serviceFiscalData,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this(id, companyId, null, type, internalCode, status, description, unitPrice, unitOfMeasure,
                physicalFiscalData, serviceFiscalData, createdAt, updatedAt);
    }
}
