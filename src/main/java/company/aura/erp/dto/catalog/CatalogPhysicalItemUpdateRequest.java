package company.aura.erp.dto.catalog;

import jakarta.validation.Valid;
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
public class CatalogPhysicalItemUpdateRequest {

    @Size(max = 50, message = "Código interno deve ter no máximo 50 caracteres.")
    private String internalCode;

    @NotBlank(message = "Descrição/Nome do item é obrigatória.")
    @Size(max = 255, message = "Descrição deve ter no máximo 255 caracteres.")
    private String description;

    @NotNull(message = "Valor unitário é obrigatório.")
    @DecimalMin(value = "0.01", message = "Valor unitário deve ser maior que zero.")
    @Digits(integer = 10, fraction = 2, message = "Valor unitário deve ter no máximo 10 dígitos inteiros e 2 decimais.")
    private BigDecimal unitPrice;

    @NotBlank(message = "Unidade de medida é obrigatória.")
    @Size(max = 10, message = "Unidade de medida deve ter no máximo 10 caracteres.")
    private String unitOfMeasure;

    private Long categoryId;

    @Valid
    private CatalogPhysicalItemRequest fiscalData;

    public CatalogPhysicalItemUpdateRequest(
            String internalCode,
            String description,
            BigDecimal unitPrice,
            String unitOfMeasure,
            CatalogPhysicalItemRequest fiscalData
    ) {
        this(internalCode, description, unitPrice, unitOfMeasure, null, fiscalData);
    }
}
