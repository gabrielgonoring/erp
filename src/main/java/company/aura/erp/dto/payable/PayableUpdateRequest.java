package company.aura.erp.dto.payable;

import company.aura.erp.enums.PaymentMethod;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PayableUpdateRequest {

    private Long partnerId;

    private Long collaboratorId;

    @NotBlank(message = "A descrição da conta a pagar é obrigatória.")
    @Size(max = 255, message = "A descrição deve ter no máximo 255 caracteres.")
    private String description;

    @NotNull(message = "O número da parcela precisa ser informado.")
    @Min(value = 1, message = "O número da parcela deve ser maior que zero.")
    private Integer installmentNumber;

    @NotNull(message = "A data de vencimento da parcela é obrigatória.")
    private LocalDate dueDate;

    private PaymentMethod paymentMethod;

    @Size(max = 255, message = "As observações devem ter no máximo 255 caracteres.")
    private String notes;
}
