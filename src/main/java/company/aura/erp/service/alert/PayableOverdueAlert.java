package company.aura.erp.service.alert;

import company.aura.erp.dto.dashboard.DueAlertSummary;
import company.aura.erp.dto.dashboard.SystemAlertResponse;
import company.aura.erp.enums.SystemAlertCode;
import company.aura.erp.repository.PayableRepository;
import company.aura.erp.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Alerta de contas a pagar vencidas para exibição no Dashboard.
 */
@Order(1)
@Service
@RequiredArgsConstructor
public class PayableOverdueAlert implements AlertService {

    private final PayableRepository payableRepository;

    @Override
    @Transactional(readOnly = true)
    public SystemAlertResponse getAlert(UserPrincipal userPrincipal) {
        if (!DueAlertSupport.hasValidCompany(userPrincipal)) {
            return null;
        }
        DueAlertSummary summary = payableRepository.summarizeOverdueByCompanyId(
                userPrincipal.getCompanyId(),
                LocalDate.now(),
                DueAlertSupport.OPEN_PAYABLE_STATUSES
        );
        return DueAlertSupport.buildAlert(
                summary,
                SystemAlertCode.PAYABLES_OVERDUE,
                "conta a pagar vencida",
                "contas a pagar vencidas"
        );
    }
}
