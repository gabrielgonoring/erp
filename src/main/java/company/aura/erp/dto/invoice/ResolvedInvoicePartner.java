package company.aura.erp.dto.invoice;

import company.aura.erp.modules.invoice.domain.InvoicePartnerData;

public record ResolvedInvoicePartner(InvoicePartnerData partnerData, boolean inbound) {
}