package company.aura.erp.service;

import company.aura.erp.entity.CompanyEntity;
import company.aura.erp.entity.PartnerEntity;
import company.aura.erp.entity.QuoteEntity;
import company.aura.erp.entity.QuoteItemEntity;
import company.aura.erp.modules.email.domain.template.Company;
import company.aura.erp.modules.email.domain.template.Customer;
import company.aura.erp.modules.email.domain.template.NotificationItem;
import company.aura.erp.modules.email.domain.template.NotificationRequest;
import company.aura.erp.modules.email.domain.template.Payload;
import company.aura.erp.modules.email.enumerate.NotificationType;
import company.aura.erp.modules.email.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuoteNotificationService {

    private final EmailService emailService;

    public NotificationRequest buildNotificationRequest(
            CompanyEntity companyEntity,
            PartnerEntity partnerEntity,
            QuoteEntity quote,
            List<QuoteItemEntity> items,
            String recipientEmail
    ) {
        log.debug("buildNotificationRequest() - quoteId={}, companyId={}, itemsCount={}",
                quote.getId(), quote.getCompanyId(), items != null ? items.size() : 0);

        NotificationRequest request = new NotificationRequest();
        request.setReceiveEmail(recipientEmail);
        request.setCompany(buildCompany(companyEntity, quote.getCompanyId()));
        request.setCustomer(buildCustomer(partnerEntity));
        request.setPayload(buildPayload(quote, items));
        return request;
    }

    @Async
    public void sendQuoteNotification(NotificationRequest request, Long quoteId, Long companyId) {
        log.info("sendQuoteNotification() - START - companyId={}, quoteId={}, recipientEmail={}",
                companyId, quoteId, request != null ? request.getReceiveEmail() : null);

        if (request == null || StringUtils.isBlank(request.getReceiveEmail())) {
            log.warn("sendQuoteNotification() - Invalid request or recipientEmail - companyId={}, quoteId={}", companyId, quoteId);
            return;
        }

        try {
            emailService.sendNotification(NotificationType.QUOTE_SENT, request);
            log.info("sendQuoteNotification() - END - companyId={}, quoteId={}, recipientEmail={}",
                    companyId, quoteId, request.getReceiveEmail());
        } catch (Exception ex) {
            log.error("sendQuoteNotification() - ERROR - Failed to send quote email - companyId={}, quoteId={}, error={}",
                    companyId, quoteId, ex.getMessage(), ex);
        }
    }

    private Company buildCompany(CompanyEntity companyEntity, Long companyId) {
        Company company = new Company();
        company.setId(companyId);
        if (companyEntity != null) {
            company.setName(StringUtils.defaultIfBlank(companyEntity.getTradeName(), companyEntity.getCorporateName()));
        }
        return company;
    }

    private Customer buildCustomer(PartnerEntity partnerEntity) {
        Customer customer = new Customer();
        if (partnerEntity != null) {
            customer.setName(partnerEntity.getName());
        }
        return customer;
    }

    private Payload buildPayload(QuoteEntity quote, List<QuoteItemEntity> items) {
        Payload payload = new Payload();
        payload.setQuoteId(quote.getId());
        payload.setQuoteValidUntil(quote.getValidUntil());
        payload.setFreightAmount(quote.getFreightAmount());
        payload.setDiscountAmount(quote.getDiscountAmount());
        payload.setAmount(quote.getTotalAmount());
        payload.setQuoteNotes(StringUtils.isNotBlank(quote.getNotes()) ? quote.getNotes().trim() : null);
        payload.setItems(items != null ? items.stream().map(this::toNotificationItem).toList() : List.of());
        return payload;
    }

    private NotificationItem toNotificationItem(QuoteItemEntity item) {
        return NotificationItem.builder()
                .description(item.getDescription())
                .quantity(item.getQuantity())
                .unitPrice(item.getUnitPrice())
                .discountAmount(item.getDiscountAmount())
                .totalPrice(item.getTotalPrice())
                .build();
    }
}
