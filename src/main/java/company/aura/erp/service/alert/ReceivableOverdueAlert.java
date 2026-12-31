package company.aura.erp.service.alert;

import company.aura.erp.dto.dashboard.DueAlertSummary;
import company.aura.erp.dto.dashboard.SystemAlertResponse;
import company.aura.erp.enums.SystemAlertCode;
import company.aura.erp.repository.ReceivableRepository;
import company.aura.erp.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Alerta de contas a receber vencidas para exibição no Dashboard.
 */
@Slf4j
@Order(3)
@Service
@RequiredArgsConstructor
public class ReceivableOverdueAlert implements AlertService {

    private final ReceivableRepository receivableRepository;

    @Override
    @Transactional(readOnly = true)
    public SystemAlertResponse getAlert(UserPrincipal userPrincipal) {
        if (!DueAlertSupport.hasValidCompany(userPrincipal)) {
            log.debug("getAlert() - Skipping overdue receivables alert because userPrincipal or companyId is null");
            return null;
        }
        DueAlertSummary summary = receivableRepository.summarizeOverdueByCompanyId(
                userPrincipal.getCompanyId(),
                LocalDate.now(),
                DueAlertSupport.OPEN_RECEIVABLE_STATUSES
        );
        log.debug("getAlert() - Overdue receivables summary - companyId={}, count={}, totalPendingAmount={}",
                userPrincipal.getCompanyId(),
                summary != null ? summary.count() : null,
                summary != null ? summary.totalPendingAmount() : null);
        return DueAlertSupport.buildAlert(
                summary,
                SystemAlertCode.RECEIVABLES_OVERDUE,
                "conta a receber vencida",
                "contas a receber vencidas"
        );
    }
}
