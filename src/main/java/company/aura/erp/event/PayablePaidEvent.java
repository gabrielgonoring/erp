package company.aura.erp.event;

import company.aura.erp.enums.PayableOriginType;

import java.time.LocalDateTime;

public record PayablePaidEvent(
        Long companyId,
        Long payableId,
        PayableOriginType originType,
        Long originId,
        LocalDateTime paidAt
) {
}
