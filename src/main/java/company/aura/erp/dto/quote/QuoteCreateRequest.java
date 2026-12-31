package company.aura.erp.dto.quote;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuoteCreateRequest {

    @NotNull(message = "O cliente é obrigatório.")
    private Long partnerId;

    private Long sellerId;

    private LocalDate validUntil;

    @DecimalMin(value = "0.00", message = "O valor do frete não pode ser negativo.")
    private BigDecimal freightAmount;

    @DecimalMin(value = "0.00", message = "O valor do desconto não pode ser negativo.")
    private BigDecimal discountAmount;

    private String notes;

    @Valid
    private List<QuoteItemRequest> items;
}
