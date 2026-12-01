package company.aura.erp.dto.commission;

import company.aura.erp.enums.CommissionRuleSource;
import company.aura.erp.enums.CommissionSourceType;
import jakarta.validation.constraints.*;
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
public class CommissionEntryUpdateRequest {

    @NotNull(message = "O colaborador é obrigatório.")
    private Long collaboratorId;

    private CommissionSourceType sourceType;

    private Long sourceDocumentId;

    private Long sourceItemId;

    private Long catalogItemId;

    private Long categoryId;

    @NotBlank(message = "A descrição do item é obrigatória.")
    @Size(max = 255, message = "A descrição do item deve ter no máximo 255 caracteres.")
    private String itemDescription;

    @NotNull(message = "O valor base é obrigatório.")
    @DecimalMin(value = "0.00", message = "O valor base não pode ser negativo.")
    @Digits(integer = 10, fraction = 2, message = "O valor base deve ter no máximo 10 dígitos inteiros e 2 decimais.")
    private BigDecimal baseAmount;

    @NotNull(message = "O percentual aplicado é obrigatório.")
    @DecimalMin(value = "0.00", message = "O percentual aplicado não pode ser negativo.")
    @DecimalMax(value = "100.00", message = "O percentual aplicado não pode ultrapassar 100%.")
    @Digits(integer = 3, fraction = 2, message = "O percentual aplicado deve ter no máximo 3 dígitos inteiros e 2 decimais.")
    private BigDecimal appliedPercentage;

    @DecimalMin(value = "0.00", message = "O valor da comissão não pode ser negativo.")
    @Digits(integer = 10, fraction = 2, message = "O valor da comissão deve ter no máximo 10 dígitos inteiros e 2 decimais.")
    private BigDecimal commissionAmount;

    private Long ruleId;

    private CommissionRuleSource ruleSource;

    @NotNull(message = "A data de ocorrência é obrigatória.")
    private LocalDateTime occurredAt;
}
