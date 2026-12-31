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
 * Alerta de contas a pagar com vencimento nos próximos 3 dias para exibição no Dashboard.
 */
@Slf4j
@Order(2)
@Service
@RequiredArgsConstructor
public class PayableDueSoonAlert implements AlertService {

    private final PayableRepository payableRepository;

    @Override
    @Transactional(readOnly = true)
    public SystemAlertResponse getAlert(UserPrincipal userPrincipal) {
        if (!DueAlertSupport.hasValidCompany(userPrincipal)) {
            log.debug("getAlert() - Skipping due soon payables alert because userPrincipal or companyId is null");
            return null;
        }
        LocalDate today = LocalDate.now();
        LocalDate limitDate = today.plusDays(DueAlertSupport.DEFAULT_DAYS_AHEAD);
        DueAlertSummary summary = payableRepository.summarizeDueBetweenByCompanyId(
                userPrincipal.getCompanyId(),
                today,
                limitDate,
                DueAlertSupport.OPEN_PAYABLE_STATUSES
        );
        log.debug("getAlert() - Due soon payables summary - companyId={}, startDate={}, endDate={}, count={}, totalPendingAmount={}",
                userPrincipal.getCompanyId(), today, limitDate,
                summary != null ? summary.count() : null,
                summary != null ? summary.totalPendingAmount() : null);
        return DueAlertSupport.buildAlert(
                summary,
                SystemAlertCode.PAYABLES_DUE_SOON,
                "conta a pagar vencendo nos próximos 3 dias",
                "contas a pagar vencendo nos próximos 3 dias"
        );
    }
}
