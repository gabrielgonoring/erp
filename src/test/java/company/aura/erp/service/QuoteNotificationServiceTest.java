package company.aura.erp.service;

import company.aura.erp.entity.CompanyEntity;
import company.aura.erp.entity.PartnerEntity;
import company.aura.erp.entity.QuoteEntity;
import company.aura.erp.entity.QuoteItemEntity;
import company.aura.erp.enums.CatalogItemType;
import company.aura.erp.modules.email.domain.template.NotificationRequest;
import company.aura.erp.modules.email.enumerate.NotificationType;
import company.aura.erp.modules.email.service.EmailService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuoteNotificationServiceTest {

    @Mock
    private EmailService emailService;

    @InjectMocks
    private QuoteNotificationService quoteNotificationService;

    @Test
    @DisplayName("Deve montar NotificationRequest com dados puros dos itens sem HTML")
    void shouldBuildNotificationRequestWithPureItemData() {
        CompanyEntity company = CompanyEntity.builder()
                .id(10L)
                .corporateName("Empresa Razão")
                .tradeName("Empresa Fantasia")
                .build();

        PartnerEntity partner = PartnerEntity.builder()
                .id(2L)
                .name("Cliente A")
                .build();

        QuoteEntity quote = QuoteEntity.builder()
                .id(100L)
                .companyId(10L)
                .validUntil(LocalDate.of(2027, 1, 15))
                .freightAmount(new BigDecimal("25.00"))
                .discountAmount(new BigDecimal("10.00"))
                .totalAmount(new BigDecimal("115.00"))
                .notes("Entrega rápida & segura")
                .build();

        QuoteItemEntity item = QuoteItemEntity.builder()
                .id(1L)
                .itemType(CatalogItemType.PHYSICAL)
                .description("Cabo HDMI")
                .quantity(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("50.00"))
                .discountAmount(BigDecimal.ZERO)
                .totalPrice(new BigDecimal("100.00"))
                .build();

        NotificationRequest request = quoteNotificationService.buildNotificationRequest(
                company, partner, quote, List.of(item), "cliente@teste.com"
        );

        assertEquals("cliente@teste.com", request.getReceiveEmail());
        assertEquals("Empresa Fantasia", request.getCompany().getName());
        assertEquals("Cliente A", request.getCustomer().getName());
        assertEquals(100L, request.getPayload().getQuoteId());
        assertEquals("Entrega rápida & segura", request.getPayload().getQuoteNotes());
        assertNotNull(request.getPayload().getItems());
        assertEquals(1, request.getPayload().getItems().size());
        assertEquals("Cabo HDMI", request.getPayload().getItems().get(0).getDescription());
        assertEquals(new BigDecimal("100.00"), request.getPayload().getItems().get(0).getTotalPrice());
    }

    @Test
    @DisplayName("Deve disparar EmailService com QUOTE_SENT e capturar exceções sem propagar")
    void shouldSendQuoteNotificationAndHandleException() {
        NotificationRequest request = new NotificationRequest();
        request.setReceiveEmail("cliente@teste.com");

        quoteNotificationService.sendQuoteNotification(request, 100L, 10L);
        verify(emailService).sendNotification(NotificationType.QUOTE_SENT, request);

        doThrow(new RuntimeException("Erro SES")).when(emailService).sendNotification(NotificationType.QUOTE_SENT, request);
        assertDoesNotThrow(() -> quoteNotificationService.sendQuoteNotification(request, 100L, 10L));
    }
}
