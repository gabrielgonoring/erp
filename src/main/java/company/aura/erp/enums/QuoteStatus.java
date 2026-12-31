package company.aura.erp.enums;

public enum QuoteStatus {
    DRAFT,
    SENT,
    CONVERTED,
    REJECTED,
    EXPIRED,
    CANCELED,
    DELETED;

    public boolean isEditable() {
        return this == DRAFT || this == SENT;
    }

    public boolean isConvertible() {
        return this == DRAFT || this == SENT;
    }

    public boolean isDeletable() {
        return this != CONVERTED && this != DELETED;
    }
}
