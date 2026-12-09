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
public class CatalogServiceItemResponse {

    private Long catalogItemId;
    private String lc116ServiceCode;
    private String cityTaxCode;
    private BigDecimal issRate;
    private Boolean issWithheld;
}
