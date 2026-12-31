package company.aura.erp.dto.quote;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuoteRejectRequest {

    @Size(max = 255, message = "O motivo de recusa deve ter no máximo 255 caracteres.")
    private String rejectionReason;
}
