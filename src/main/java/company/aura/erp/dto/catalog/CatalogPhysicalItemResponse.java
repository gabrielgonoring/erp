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
public class CatalogPhysicalItemResponse {

    private Long catalogItemId;
    private String ncm;
    private String defaultCfop;
    private String defaultCsosn;
    private String gtinEan;
    private String cest;
    private Integer origin;
    private BigDecimal defaultIcmsCreditRate;
    private BigDecimal icmsRate;
    private BigDecimal pisRate;
    private BigDecimal cofinsRate;
}
