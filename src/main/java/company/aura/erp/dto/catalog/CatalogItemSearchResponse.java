package company.aura.erp.dto.catalog;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CatalogItemSearchResponse {

    private Long id;
    private String internalCode;
    private BigDecimal unitPrice;
    private String description;
    private String unitOfMeasure;
}
