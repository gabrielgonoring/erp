package company.aura.erp.mapper;

import company.aura.erp.dto.partner.PartnerResponse;
import company.aura.erp.dto.payable.PayableRequest;
import company.aura.erp.dto.payable.PayableResponse;
import company.aura.erp.dto.payable.PayableTransactionResponse;
import company.aura.erp.dto.payable.PayableUpdateRequest;
import company.aura.erp.entity.InvoiceEntity;
import company.aura.erp.entity.PayableEntity;
import company.aura.erp.entity.PayableTransactionEntity;
import company.aura.erp.enums.DocumentType;
import company.aura.erp.enums.PayableOriginType;
import company.aura.erp.enums.PayableStatus;
import company.aura.erp.enums.PaymentMethod;
import company.aura.erp.modules.invoice.domain.InvoiceBillingData;
import company.aura.erp.modules.invoice.domain.InvoiceInstallmentData;
import company.aura.erp.modules.invoice.domain.InvoicePaymentData;
import company.aura.erp.modules.invoice.domain.ParsedInvoiceXml;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class PayableMapper {

    private static final int MAX_TEXT_LENGTH = 255;

    public static void updateEntity(PayableEntity entity, PayableUpdateRequest request) {
        if (entity == null || request == null) {
            return;
        }
        entity.setPartnerId(request.getPartnerId());
        entity.setCollaboratorId(request.getCollaboratorId());
        entity.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        entity.setInstallmentNumber(request.getInstallmentNumber());
        entity.setDueDate(request.getDueDate());
        entity.setPaymentMethod(request.getPaymentMethod());
        entity.setNotes(request.getNotes());
    }

    public static List<PayableRequest> toPayableRequests(
            Long invoiceId,
            PartnerResponse partner,
            InvoiceEntity invoice,
            ParsedInvoiceXml parsedXml
    ) {
        InvoiceBillingData billing = parsedXml != null ? parsedXml.getBilling() : null;
        List<InvoiceInstallmentData> installments = billing != null && billing.getInstallments() != null
                ? billing.getInstallments()
                : Collections.emptyList();

        if (!installments.isEmpty()) {
            return buildFromInstallments(invoiceId, partner, invoice, parsedXml, billing, installments);
        }

        List<InvoicePaymentData> payments = billing != null && billing.getPayments() != null
                ? billing.getPayments().stream().filter(p -> p != null && isPositive(p.getAmount())).toList()
                : Collections.emptyList();

        if (!payments.isEmpty()) {
            return buildFromPayments(invoiceId, partner, invoice, parsedXml, billing, payments);
        }

        BigDecimal summaryAmount = resolveSummaryAmount(billing);
        if (isPositive(summaryAmount)) {
            LocalDate dueDate = requireInvoiceDueDate(invoice, 1);
            PaymentMethod paymentMethod = resolveFallbackPaymentMethod(billing, invoice);
            String description = resolveDescription(parsedXml, billing, invoice, partner, 1, 1);
            String notes = resolveNotes(parsedXml, billing, invoice, null);

            return List.of(buildPayableRequest(
                    partner.id(),
                    invoiceId,
                    description,
                    1,
                    dueDate,
                    summaryAmount,
                    paymentMethod,
                    notes
            ));
        }

        throw new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Não foi possível criar as contas a pagar: nenhuma cobrança ou pagamento oficial encontrado na nota fiscal."
        );
    }

    public static PayableEntity toEntity(Long companyId, PayableRequest request) {
        boolean isPaid = Boolean.TRUE.equals(request.getPaid());
        BigDecimal amount = request.getAmount() != null
                ? request.getAmount().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal pendingAmount = isPaid
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : amount;

        return PayableEntity.builder()
                .companyId(companyId)
                .partnerId(request.getPartnerId())
                .collaboratorId(request.getCollaboratorId())
                .originType(request.getOriginType() != null ? request.getOriginType() : PayableOriginType.MANUAL)
                .originId(request.getOriginId())
                .description(request.getDescription().trim())
                .installmentNumber(request.getInstallmentNumber() != null ? request.getInstallmentNumber() : 1)
                .dueDate(request.getDueDate())
                .amount(amount)
                .pendingAmount(pendingAmount)
                .paymentMethod(request.getPaymentMethod())
                .status(isPaid ? PayableStatus.PAID : PayableStatus.PENDING)
                .notes(request.getNotes())
                .build();
    }

    public static PayableResponse fromEntity(PayableEntity entity) {
        if (entity == null) {
            return null;
        }
        return fromEntity(entity, Collections.emptyList());
    }

    public static PayableResponse fromEntity(
            PayableEntity entity,
            List<PayableTransactionEntity> existingTransactions,
            PayableTransactionEntity newTransaction
    ) {
        List<PayableTransactionEntity> allTransactions = new ArrayList<>(
                existingTransactions != null ? existingTransactions : Collections.emptyList()
        );
        if (newTransaction != null) {
            allTransactions.add(newTransaction);
        }
        return fromEntity(entity, allTransactions);
    }

    public static PayableResponse fromEntity(
            PayableEntity entity,
            List<PayableTransactionEntity> transactions
    ) {
        if (entity == null) {
            return null;
        }

        List<PayableTransactionResponse> txResponses = transactions != null
                ? transactions.stream().map(PayableTransactionMapper::fromEntity).toList()
                : Collections.emptyList();

        BigDecimal totalAmount = entity.getAmount() != null ? entity.getAmount() : BigDecimal.ZERO;

        BigDecimal paid;
        if (entity.getStatus() == PayableStatus.PAID) {
            paid = totalAmount;
        } else if (entity.getPendingAmount() != null) {
            paid = totalAmount.subtract(entity.getPendingAmount());
            if (paid.compareTo(BigDecimal.ZERO) < 0) {
                paid = BigDecimal.ZERO;
            }
        } else {
            paid = BigDecimal.ZERO;
        }

        BigDecimal remaining;
        if (entity.getPendingAmount() != null) {
            remaining = entity.getPendingAmount();
        } else {
            remaining = totalAmount.subtract(paid);
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                remaining = BigDecimal.ZERO;
            }
        }

        return PayableResponse.builder()
                .id(entity.getId())
                .companyId(entity.getCompanyId())
                .partnerId(entity.getPartnerId())
                .collaboratorId(entity.getCollaboratorId())
                .originType(entity.getOriginType())
                .originId(entity.getOriginId())
                .description(entity.getDescription())
                .installmentNumber(entity.getInstallmentNumber())
                .dueDate(entity.getDueDate())
                .amount(entity.getAmount())
                .paymentMethod(entity.getPaymentMethod())
                .status(entity.getStatus())
                .notes(entity.getNotes())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .paidAmount(paid)
                .remainingAmount(remaining)
                .pendingAmount(remaining)
                .transactions(txResponses)
                .build();
    }

    private static List<PayableRequest> buildFromInstallments(
            Long invoiceId,
            PartnerResponse partner,
            InvoiceEntity invoice,
            ParsedInvoiceXml parsedXml,
            InvoiceBillingData billing,
            List<InvoiceInstallmentData> installments
    ) {
        int totalInstallments = installments.size();
        List<InvoicePaymentData> payments = billing.getPayments() != null ? billing.getPayments() : Collections.emptyList();
        List<PayableRequest> requests = new ArrayList<>(totalInstallments);

        for (int i = 0; i < totalInstallments; i++) {
            InvoiceInstallmentData installment = installments.get(i);
            int fallbackNumber = i + 1;
            Integer installmentNumber = resolveInstallmentNumber(installment, fallbackNumber);

            BigDecimal amount = installment != null ? installment.getAmount() : null;
            if (!isPositive(amount)) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Não foi possível criar as contas a pagar: valor inválido ou ausente na cobrança/parcela " + installmentNumber + "."
                );
            }

            LocalDate dueDate = installment.getDueDate();
            if (dueDate == null && totalInstallments == 1 && invoice != null) {
                dueDate = invoice.getDueDate();
            }
            if (dueDate == null) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Não foi possível criar as contas a pagar: data de vencimento (dVenc) ausente na cobrança/parcela " + installmentNumber + "."
                );
            }

            InvoicePaymentData matchingPayment = payments.size() == totalInstallments ? payments.get(i) : null;
            PaymentMethod paymentMethod = matchingPayment != null && matchingPayment.getPaymentMethod() != null
                    ? matchingPayment.getPaymentMethod()
                    : resolveFallbackPaymentMethod(billing, invoice);
            String paymentDescription = matchingPayment != null ? matchingPayment.getDescription() : null;

            String description = resolveDescription(parsedXml, billing, invoice, partner, installmentNumber, totalInstallments);
            String notes = resolveNotes(parsedXml, billing, invoice, paymentDescription);

            requests.add(buildPayableRequest(
                    partner.id(),
                    invoiceId,
                    description,
                    installmentNumber,
                    dueDate,
                    amount,
                    paymentMethod,
                    notes
            ));
        }

        return requests;
    }

    private static List<PayableRequest> buildFromPayments(
            Long invoiceId,
            PartnerResponse partner,
            InvoiceEntity invoice,
            ParsedInvoiceXml parsedXml,
            InvoiceBillingData billing,
            List<InvoicePaymentData> payments
    ) {
        int totalPayments = payments.size();
        BigDecimal changeAmount = billing.getChangeAmount() != null && billing.getChangeAmount().compareTo(BigDecimal.ZERO) > 0
                ? billing.getChangeAmount()
                : BigDecimal.ZERO;

        List<PayableRequest> requests = new ArrayList<>(totalPayments);

        for (int i = 0; i < totalPayments; i++) {
            InvoicePaymentData payment = payments.get(i);
            int installmentNumber = i + 1;
            LocalDate dueDate = requireInvoiceDueDate(invoice, installmentNumber);

            BigDecimal amount = payment.getAmount();
            if (totalPayments == 1 && changeAmount.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal netAmount = amount.subtract(changeAmount);
                if (isPositive(netAmount)) {
                    amount = netAmount;
                }
            }

            PaymentMethod paymentMethod = payment.getPaymentMethod() != null
                    ? payment.getPaymentMethod()
                    : parseInvoicePaymentMethod(invoice);

            String description = resolveDescription(parsedXml, billing, invoice, partner, installmentNumber, totalPayments);
            String notes = resolveNotes(parsedXml, billing, invoice, payment.getDescription());

            requests.add(buildPayableRequest(
                    partner.id(),
                    invoiceId,
                    description,
                    installmentNumber,
                    dueDate,
                    amount,
                    paymentMethod,
                    notes
            ));
        }

        return requests;
    }

    private static PayableRequest buildPayableRequest(
            Long partnerId,
            Long invoiceId,
            String description,
            Integer installmentNumber,
            LocalDate dueDate,
            BigDecimal amount,
            PaymentMethod paymentMethod,
            String notes
    ) {
        return PayableRequest.builder()
                .partnerId(partnerId)
                .originType(PayableOriginType.PURCHASE)
                .originId(invoiceId)
                .description(description)
                .installmentNumber(installmentNumber)
                .dueDate(dueDate)
                .amount(amount)
                .paymentMethod(paymentMethod)
                .paid(Boolean.FALSE)
                .notes(notes)
                .build();
    }

    private static BigDecimal resolveSummaryAmount(InvoiceBillingData billing) {
        if (billing == null || billing.getInvoiceSummary() == null) {
            return null;
        }
        if (isPositive(billing.getInvoiceSummary().getNetAmount())) {
            return billing.getInvoiceSummary().getNetAmount();
        }
        if (isPositive(billing.getInvoiceSummary().getOriginalAmount())) {
            return billing.getInvoiceSummary().getOriginalAmount();
        }
        return null;
    }

    private static LocalDate requireInvoiceDueDate(InvoiceEntity invoice, int installmentNumber) {
        if (invoice != null && invoice.getDueDate() != null) {
            return invoice.getDueDate();
        }
        throw new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Não foi possível criar as contas a pagar: data de vencimento não encontrada nos campos oficiais de cobrança da nota fiscal (parcela " + installmentNumber + ")."
        );
    }

    private static Integer resolveInstallmentNumber(InvoiceInstallmentData installment, int fallbackNumber) {
        if (installment == null || StringUtils.isBlank(installment.getInstallmentNumber())) {
            return fallbackNumber;
        }
        Integer parsed = parsePositiveInteger(installment.getInstallmentNumber().trim());
        return parsed != null ? parsed : fallbackNumber;
    }

    private static Integer parsePositiveInteger(String value) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static PaymentMethod resolveFallbackPaymentMethod(InvoiceBillingData billing, InvoiceEntity invoice) {
        if (billing != null && billing.getPayments() != null) {
            Optional<PaymentMethod> xmlPaymentMethod = billing.getPayments().stream()
                    .filter(Objects::nonNull)
                    .map(InvoicePaymentData::getPaymentMethod)
                    .filter(Objects::nonNull)
                    .findFirst();
            if (xmlPaymentMethod.isPresent()) {
                return xmlPaymentMethod.get();
            }
        }
        return parseInvoicePaymentMethod(invoice);
    }

    private static PaymentMethod parseInvoicePaymentMethod(InvoiceEntity invoice) {
        if (invoice != null && StringUtils.isNotBlank(invoice.getPaymentMethod())) {
            try {
                return PaymentMethod.valueOf(invoice.getPaymentMethod().trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String resolveDescription(
            ParsedInvoiceXml parsedXml,
            InvoiceBillingData billing,
            InvoiceEntity invoice,
            PartnerResponse partner,
            int installmentNumber,
            int totalInstallments
    ) {
        Integer invoiceNumber = resolveInvoiceNumber(parsedXml, invoice);
        DocumentType documentType = resolveDocumentType(parsedXml, invoice);
        String billingNumber = billing != null && billing.getInvoiceSummary() != null
                ? StringUtils.trimToNull(billing.getInvoiceSummary().getInvoiceNumber())
                : null;

        StringBuilder sb = new StringBuilder();
        if (invoiceNumber != null) {
            sb.append(formatDocumentLabel(documentType)).append(" nº ").append(invoiceNumber);
        } else if (billingNumber != null) {
            sb.append("Fatura ").append(billingNumber);
        } else {
            sb.append(formatDocumentLabel(documentType));
        }

        if (totalInstallments > 1) {
            sb.append(" (").append(installmentNumber).append("/").append(totalInstallments).append(")");
        }

        if (partner != null && StringUtils.isNotBlank(partner.name())) {
            sb.append(" - ").append(partner.name().trim());
        }
        return truncate(sb.toString(), MAX_TEXT_LENGTH);
    }

    private static String resolveNotes(
            ParsedInvoiceXml parsedXml,
            InvoiceBillingData billing,
            InvoiceEntity invoice,
            String specificPaymentDescription
    ) {
        if (StringUtils.isNotBlank(specificPaymentDescription)) {
            return truncate(specificPaymentDescription.trim(), MAX_TEXT_LENGTH);
        }
        if (billing != null && billing.getPayments() != null) {
            Optional<String> paymentDescription = billing.getPayments().stream()
                    .filter(Objects::nonNull)
                    .map(InvoicePaymentData::getDescription)
                    .filter(StringUtils::isNotBlank)
                    .map(String::trim)
                    .findFirst();
            if (paymentDescription.isPresent()) {
                return truncate(paymentDescription.get(), MAX_TEXT_LENGTH);
            }
        }
        Integer invoiceNumber = resolveInvoiceNumber(parsedXml, invoice);
        if (invoiceNumber != null) {
            return truncate("Conta a pagar gerada a partir da nota fiscal nº " + invoiceNumber, MAX_TEXT_LENGTH);
        }
        return null;
    }

    private static Integer resolveInvoiceNumber(ParsedInvoiceXml parsedXml, InvoiceEntity invoice) {
        if (parsedXml != null && parsedXml.getIdentification() != null && parsedXml.getIdentification().getInvoiceNumber() != null) {
            return parsedXml.getIdentification().getInvoiceNumber();
        }
        return invoice != null ? invoice.getInvoiceNumber() : null;
    }

    private static DocumentType resolveDocumentType(ParsedInvoiceXml parsedXml, InvoiceEntity invoice) {
        if (parsedXml != null && parsedXml.getIdentification() != null && parsedXml.getIdentification().getDocumentType() != null) {
            return parsedXml.getIdentification().getDocumentType();
        }
        return invoice != null ? invoice.getDocumentType() : null;
    }

    private static String formatDocumentLabel(DocumentType documentType) {
        if (documentType == null) {
            return "Nota fiscal";
        }
        return switch (documentType) {
            case NFE -> "NF-e";
            case NFCE -> "NFC-e";
            case NFSE -> "NFS-e";
        };
    }

    private static boolean isPositive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
