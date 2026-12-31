package company.aura.erp.dto.dashboard;

import java.math.BigDecimal;

/**
 * Projeção JPQL agregada para contagem e soma de valores pendentes em alertas de vencimento.
 */
public record DueAlertSummary(
        Long count,
        BigDecimal totalPendingAmount
) {
}
