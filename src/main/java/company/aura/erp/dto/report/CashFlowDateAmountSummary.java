package company.aura.erp.dto.report;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Projeção JPQL agregada por data para movimentações e previsões de fluxo de caixa.
 */
public record CashFlowDateAmountSummary(
        LocalDate date,
        BigDecimal totalAmount
) {
}
