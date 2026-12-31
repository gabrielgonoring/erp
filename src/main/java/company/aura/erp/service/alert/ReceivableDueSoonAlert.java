package company.aura.erp.service.alert;

import company.aura.erp.dto.dashboard.DueAlertSummary;
import company.aura.erp.dto.dashboard.SystemAlertResponse;
import company.aura.erp.enums.SystemAlertCode;
import company.aura.erp.repository.ReceivableRepository;
import company.aura.erp.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Alerta de contas a receber com vencimento nos próximos 3 dias para exibição no Dashboard.
 */
@Order(4)
@Service
@RequiredArgsConstructor
public class ReceivableDueSoonAlert implements AlertService {

    private final ReceivableRepository receivableRepository;

    @Override
    @Transactional(readOnly = true)
    public SystemAlertResponse getAlert(UserPrincipal userPrincipal) {
        if (!DueAlertSupport.hasValidCompany(userPrincipal)) {
            return null;
        }
        LocalDate today = LocalDate.now();
        LocalDate limitDate = today.plusDays(DueAlertSupport.DEFAULT_DAYS_AHEAD);
        DueAlertSummary summary = receivableRepository.summarizeDueBetweenByCompanyId(
                userPrincipal.getCompanyId(),
                today,
                limitDate,
                DueAlertSupport.OPEN_RECEIVABLE_STATUSES
        );
        return DueAlertSupport.buildAlert(
                summary,
                SystemAlertCode.RECEIVABLES_DUE_SOON,
                "conta a receber vencendo nos próximos 3 dias",
                "contas a receber vencendo nos próximos 3 dias"
        );
    }
}
