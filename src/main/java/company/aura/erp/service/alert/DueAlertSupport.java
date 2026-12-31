package company.aura.erp.service.alert;

import company.aura.erp.dto.dashboard.DueAlertSummary;
import company.aura.erp.dto.dashboard.SystemAlertResponse;
import company.aura.erp.enums.PayableStatus;
import company.aura.erp.enums.ReceivableStatus;
import company.aura.erp.enums.SystemAlertCode;
import company.aura.erp.security.UserPrincipal;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

/**
 * Apoio compartilhado para construção de alertas financeiros de vencimento no Dashboard.
 */
final class DueAlertSupport {

    static final int DEFAULT_DAYS_AHEAD = 3;

    static final List<PayableStatus> OPEN_PAYABLE_STATUSES = List.of(
            PayableStatus.PENDING,
            PayableStatus.PARTIALLY_PAID,
            PayableStatus.OVERDUE
    );

    static final List<ReceivableStatus> OPEN_RECEIVABLE_STATUSES = List.of(
            ReceivableStatus.PENDING,
            ReceivableStatus.PARTIALLY_PAID,
            ReceivableStatus.OVERDUE
    );

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private DueAlertSupport() {
    }

    static boolean hasValidCompany(UserPrincipal userPrincipal) {
        return userPrincipal != null && userPrincipal.getCompanyId() != null;
    }

    static SystemAlertResponse buildAlert(
            DueAlertSummary summary,
            SystemAlertCode code,
            String singularDescription,
            String pluralDescription
    ) {
        if (summary == null || summary.count() == null || summary.count() <= 0) {
            return null;
        }
        BigDecimal totalAmount = summary.totalPendingAmount() != null ? summary.totalPendingAmount() : BigDecimal.ZERO;
        if (totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        String description = summary.count() == 1 ? singularDescription : pluralDescription;
        String formattedAmount = NumberFormat.getCurrencyInstance(PT_BR).format(totalAmount);
        String message = String.format("Você possui %d %s, totalizando %s.", summary.count(), description, formattedAmount);
        return SystemAlertResponse.builder()
                .code(code.getCode())
                .message(message)
                .build();
    }
}
