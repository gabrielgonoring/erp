package company.aura.erp.modules.email.domain.template;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class Payload {
    Long orderId;
    Integer installmentNumber;
    BigDecimal amount;
    LocalDate installmentDueDate;
    String paymentMethod;
    String resetPasswordUrl;
    String invoiceNumber;
    String documentType;
    Long quoteId;
    LocalDate quoteValidUntil;
    BigDecimal freightAmount;
    BigDecimal discountAmount;
    String quoteNotes;
    List<NotificationItem> items;
}
