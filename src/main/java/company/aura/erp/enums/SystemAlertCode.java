package company.aura.erp.enums;


import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum SystemAlertCode {

    NEED_CHANGE_PASSWORD("0001"),
    PAYABLES_OVERDUE("0002"),
    PAYABLES_DUE_SOON("0003"),
    RECEIVABLES_OVERDUE("0004"),
    RECEIVABLES_DUE_SOON("0005");

    private String code;
}
