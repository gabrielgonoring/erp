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
 * Alerta de contas a receber vencidas para exibição no Dashboard.
 */
@Order(3)
@Service
@RequiredArgsConstructor
public class ReceivableOverdueAlert implements AlertService {

    private final ReceivableRepository receivableRepository;

    @Override
    @Transactional(readOnly = true)
    public SystemAlertResponse getAlert(UserPrincipal userPrincipal) {
        if (!DueAlertSupport.hasValidCompany(userPrincipal)) {
            return null;
        }
        DueAlertSummary summary = receivableRepository.summarizeOverdueByCompanyId(
                userPrincipal.getCompanyId(),
                LocalDate.now(),
                DueAlertSupport.OPEN_RECEIVABLE_STATUSES
        );
        return DueAlertSupport.buildAlert(
                summary,
                SystemAlertCode.RECEIVABLES_OVERDUE,
                "conta a receber vencida",
                "contas a receber vencidas"
        );
    }
}
