package company.aura.erp.modules.email.enumerate;

import company.aura.erp.modules.email.domain.template.Company;
import company.aura.erp.modules.email.domain.template.Customer;
import company.aura.erp.modules.email.domain.template.NotificationItem;
import company.aura.erp.modules.email.domain.template.NotificationRequest;
import company.aura.erp.modules.email.domain.template.Payload;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;


@Getter
@AllArgsConstructor
public enum Field {
    CUSTOMER_NAME("customerName", request -> Field.getStringInCustomer(request, Customer::getName, "Cliente")),
    COMPANY_NAME("companyName", request -> Field.getStringInCompany(request, Company::getName, "Ajeite")),
    ORDER_ID("orderId", request -> Field.getNumberInPayload(request, Payload::getOrderId)),
    AMOUNT("amount", request -> Field.getAmountInPayload(request, Payload::getAmount)),
    INSTALLMENT_NUMBER("installmentNumber", request -> Field.getNumberInPayload(request, Payload::getInstallmentNumber)),
    INSTALLMENT_DUE_DATE("installmentDueDate", request -> Field.getDateInPayload(request, Payload::getInstallmentDueDate)),
    PAYMENT_METHOD("paymentMethod", request -> getStringInPayload(request, Payload::getPaymentMethod, "Não informado")),
    RESET_PASSWORD_URL("changePasswordUrl", request -> getSafeUrlInPayload(request, Payload::getResetPasswordUrl)),
    INVOICE_NUMBER("invoiceNumber", request -> getStringInPayload(request, Payload::getInvoiceNumber, "Não informado")),
    DOCUMENT_TYPE("documentType", request -> getStringInPayload(request, Payload::getDocumentType, "Nota Fiscal")),
    QUOTE_ID("quoteId", request -> Field.getNumberInPayload(request, Payload::getQuoteId)),
    QUOTE_VALID_UNTIL("quoteValidUntil", request -> Field.getDateInPayload(request, Payload::getQuoteValidUntil)),
    FREIGHT_AMOUNT("freightAmount", request -> Field.getAmountInPayload(request, Payload::getFreightAmount)),
    DISCOUNT_AMOUNT("discountAmount", request -> Field.getAmountInPayload(request, Payload::getDiscountAmount)),
    QUOTE_NOTES("quoteNotes", request -> getStringInPayload(request, Payload::getQuoteNotes, "Nenhuma observação")),
    ITEMS_HTML("itemsHtml", Field::buildItemsHtmlInPayload),
    ITEMS_TEXT("itemsText", Field::buildItemsTextInPayload);

    private final String replaceCode;
    private final Function<NotificationRequest, String> retriveValue;

    public String retrieveValueInRequest(NotificationRequest notificationRequest) {
        return retriveValue.apply(notificationRequest);
    }

    public String retrieveHtmlValueInRequest(NotificationRequest notificationRequest) {
        String raw = retrieveValueInRequest(notificationRequest);
        if (this == ITEMS_HTML) {
            return raw;
        }
        return StringEscapeUtils.escapeHtml4(raw);
    }

    private static String getSafeUrlInPayload(NotificationRequest notificationRequest, Function<Payload, String> getValueFunction) {
        String url = getStringInPayload(notificationRequest, getValueFunction, "");
        if (url.isBlank()) {
            return "";
        }
        String lower = url.trim().toLowerCase(Locale.ROOT);
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return url.trim();
        }
        return "";
    }

    private static String getAmountInPayload(NotificationRequest notificationRequest, Function<Payload, BigDecimal> getValueFunction) {
        if (notificationRequest == null || notificationRequest.getPayload() == null) {
            return "Não informado";
        }

        BigDecimal retrievedValue = getValueFunction.apply(notificationRequest.getPayload());

        if (retrievedValue == null) {
            return "Não informado";
        }

        return formatNumber(retrievedValue);
    }

    private static String getNumberInPayload(NotificationRequest notificationRequest, Function<Payload, Number> getValueFunction) {
        if (notificationRequest == null || notificationRequest.getPayload() == null) {
            return "Não informado";
        }

        Number retrievedValue = getValueFunction.apply(notificationRequest.getPayload());

        if (retrievedValue == null) {
            return "Não informado";
        }

        return retrievedValue.toString();
    }

    private static String getDateInPayload(NotificationRequest notificationRequest, Function<Payload, LocalDate> getValueFunction) {
        if (notificationRequest == null || notificationRequest.getPayload() == null) {
            return "Não informado";
        }

        LocalDate retrievedValue = getValueFunction.apply(notificationRequest.getPayload());

        if (retrievedValue == null) {
            return "Não informado";
        }

        return formatDate(retrievedValue);
    }

    private static String getStringInPayload(NotificationRequest notificationRequest, Function<Payload, String> getValueFunction, String defaultValue) {
        if (notificationRequest == null || notificationRequest.getPayload() == null) {
            return defaultValue;
        }

        String retrievedValue = getValueFunction.apply(notificationRequest.getPayload());

        return StringUtils.defaultIfBlank(retrievedValue, defaultValue);
    }

    private static String getStringInCustomer(NotificationRequest notificationRequest, Function<Customer, String> getValueFunction, String defaultValue) {
        if (notificationRequest == null || notificationRequest.getCustomer() == null) {
            return defaultValue;
        }

        String retrievedValue = getValueFunction.apply(notificationRequest.getCustomer());

        return StringUtils.defaultIfBlank(retrievedValue, defaultValue);
    }

    private static String getStringInCompany(NotificationRequest notificationRequest, Function<Company, String> getValueFunction, String defaultValue) {
        if (notificationRequest == null || notificationRequest.getCompany() == null) {
            return defaultValue;
        }

        String retrievedValue = getValueFunction.apply(notificationRequest.getCompany());

        return StringUtils.defaultIfBlank(retrievedValue, defaultValue);
    }

    private static String buildItemsHtmlInPayload(NotificationRequest notificationRequest) {
        if (notificationRequest == null
                || notificationRequest.getPayload() == null
                || notificationRequest.getPayload().getItems() == null
                || notificationRequest.getPayload().getItems().isEmpty()) {
            return "";
        }

        return notificationRequest.getPayload().getItems().stream()
                .map(Field::formatItemHtmlRow)
                .collect(Collectors.joining("\n"));
    }

    private static String formatItemHtmlRow(NotificationItem item) {
        String safeDescription = StringEscapeUtils.escapeHtml4(StringUtils.defaultString(item.getDescription()));
        String quantity = formatQuantity(item.getQuantity());
        String unitPrice = formatNumber(item.getUnitPrice() != null ? item.getUnitPrice() : BigDecimal.ZERO);
        String totalPrice = formatNumber(item.getTotalPrice() != null ? item.getTotalPrice() : BigDecimal.ZERO);

        return String.format(
                "<tr><td style=\"padding: 8px; border: 1px solid #ddd;\">%s</td>"
                        + "<td style=\"padding: 8px; border: 1px solid #ddd;\">%s</td>"
                        + "<td style=\"padding: 8px; border: 1px solid #ddd;\">R$ %s</td>"
                        + "<td style=\"padding: 8px; border: 1px solid #ddd;\">R$ %s</td></tr>",
                safeDescription, quantity, unitPrice, totalPrice
        );
    }

    private static String buildItemsTextInPayload(NotificationRequest notificationRequest) {
        if (notificationRequest == null
                || notificationRequest.getPayload() == null
                || notificationRequest.getPayload().getItems() == null
                || notificationRequest.getPayload().getItems().isEmpty()) {
            return "";
        }

        return notificationRequest.getPayload().getItems().stream()
                .map(Field::formatItemTextLine)
                .collect(Collectors.joining("\n"));
    }

    private static String formatItemTextLine(NotificationItem item) {
        String description = StringUtils.defaultString(item.getDescription());
        String quantity = formatQuantity(item.getQuantity());
        String unitPrice = formatNumber(item.getUnitPrice() != null ? item.getUnitPrice() : BigDecimal.ZERO);
        String totalPrice = formatNumber(item.getTotalPrice() != null ? item.getTotalPrice() : BigDecimal.ZERO);

        return String.format("- %s | Qtd: %s | Unit: R$ %s | Total: R$ %s",
                description, quantity, unitPrice, totalPrice);
    }

    private static String formatQuantity(BigDecimal quantity) {
        return quantity != null ? quantity.stripTrailingZeros().toPlainString() : "0";
    }

    private static String formatNumber(BigDecimal decimal) {
        return String.format(Locale.GERMAN, "%.2f", decimal);
    }

    private static String formatDate(LocalDate date) {
        return date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }
}
