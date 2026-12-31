package company.aura.erp.service.alert;

import company.aura.erp.dto.dashboard.DueAlertSummary;
import company.aura.erp.dto.dashboard.SystemAlertResponse;
import company.aura.erp.enums.SystemAlertCode;
import company.aura.erp.repository.PayableRepository;
import company.aura.erp.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Alerta de contas a pagar vencidas para exibição no Dashboard.
 */
@Slf4j
@Order(1)
@Service
@RequiredArgsConstructor
public class PayableOverdueAlert implements AlertService {

    private final PayableRepository payableRepository;

    @Override
    @Transactional(readOnly = true)
    public SystemAlertResponse getAlert(UserPrincipal userPrincipal) {
        if (!DueAlertSupport.hasValidCompany(userPrincipal)) {
            log.debug("getAlert() - Skipping overdue payables alert because userPrincipal or companyId is null");
            return null;
        }
        DueAlertSummary summary = payableRepository.summarizeOverdueByCompanyId(
                userPrincipal.getCompanyId(),
                LocalDate.now(),
                DueAlertSupport.OPEN_PAYABLE_STATUSES
        );
        log.debug("getAlert() - Overdue payables summary - companyId={}, count={}, totalPendingAmount={}",
                userPrincipal.getCompanyId(),
                summary != null ? summary.count() : null,
                summary != null ? summary.totalPendingAmount() : null);
        return DueAlertSupport.buildAlert(
                summary,
                SystemAlertCode.PAYABLES_OVERDUE,
                "conta a pagar vencida",
                "contas a pagar vencidas"
        );
    }
}
