package company.aura.erp.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum OperationType {
    INBOUND(0),
    OUTBOUND(1);

    private final int code;
}
