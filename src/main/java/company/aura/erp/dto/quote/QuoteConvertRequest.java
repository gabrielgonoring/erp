package company.aura.erp.dto.quote;

import company.aura.erp.dto.order.OrderShippingRequest;
import company.aura.erp.enums.QuoteTargetType;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuoteConvertRequest {

    private QuoteTargetType targetType;

    @Valid
    private OrderShippingRequest shipping;
}
