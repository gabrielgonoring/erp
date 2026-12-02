package company.aura.erp.dto.catalog;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CatalogPhysicalItemRequest {

    @NotBlank(message = "NCM é obrigatório.")
    @Pattern(regexp = "\\d{8}", message = "NCM deve conter exatamente 8 dígitos numéricos.")
    private String ncm;

    @NotBlank(message = "CFOP padrão é obrigatório.")
    @Pattern(regexp = "\\d{4}", message = "CFOP padrão deve conter exatamente 4 dígitos numéricos.")
    private String defaultCfop;

    @Size(max = 4, message = "CSOSN padrão deve ter no máximo 4 caracteres.")
    private String defaultCsosn;

    @Size(max = 14, message = "GTIN/EAN deve ter no máximo 14 caracteres.")
    private String gtinEan;

    @Size(max = 7, message = "CEST deve ter no máximo 7 caracteres.")
    @Pattern(regexp = "^$|\\d{7}", message = "CEST deve conter exatamente 7 dígitos numéricos quando informado.")
    private String cest;

    @Min(value = 0, message = "Origem deve ser entre 0 e 8.")
    @Max(value = 8, message = "Origem deve ser entre 0 e 8.")
    private Integer origin;

    @DecimalMin(value = "0.00", message = "Alíquota de crédito de ICMS não pode ser negativa.")
    @DecimalMax(value = "100.00", message = "Alíquota de crédito de ICMS não pode ultrapassar 100%.")
    @Digits(integer = 3, fraction = 2, message = "Alíquota de crédito de ICMS deve ter no máximo 3 inteiros e 2 decimais.")
    private BigDecimal defaultIcmsCreditRate;

    @DecimalMin(value = "0.00", message = "Alíquota de ICMS não pode ser negativa.")
    @DecimalMax(value = "100.00", message = "Alíquota de ICMS não pode ultrapassar 100%.")
    @Digits(integer = 3, fraction = 2, message = "Alíquota de ICMS deve ter no máximo 3 inteiros e 2 decimais.")
    private BigDecimal icmsRate;

    @DecimalMin(value = "0.00", message = "Alíquota de PIS não pode ser negativa.")
    @DecimalMax(value = "100.00", message = "Alíquota de PIS não pode ultrapassar 100%.")
    @Digits(integer = 3, fraction = 2, message = "Alíquota de PIS deve ter no máximo 3 inteiros e 2 decimais.")
    private BigDecimal pisRate;

    @DecimalMin(value = "0.00", message = "Alíquota de COFINS não pode ser negativa.")
    @DecimalMax(value = "100.00", message = "Alíquota de COFINS não pode ultrapassar 100%.")
    @Digits(integer = 3, fraction = 2, message = "Alíquota de COFINS deve ter no máximo 3 inteiros e 2 decimais.")
    private BigDecimal cofinsRate;
}
