package company.aura.erp.service;

import company.aura.erp.dto.order.OrderCreateRequest;
import company.aura.erp.dto.order.OrderResponse;
import company.aura.erp.dto.quote.*;
import company.aura.erp.entity.CompanyEmailConfigEntity;
import company.aura.erp.entity.CompanyEntity;
import company.aura.erp.entity.PartnerEntity;
import company.aura.erp.entity.QuoteEntity;
import company.aura.erp.entity.QuoteItemEntity;
import company.aura.erp.enums.CatalogItemType;
import company.aura.erp.enums.QuoteStatus;
import company.aura.erp.enums.QuoteTargetType;
import company.aura.erp.modules.email.domain.template.NotificationRequest;
import company.aura.erp.modules.email.enumerate.NotificationType;
import company.aura.erp.repository.CollaboratorRepository;
import company.aura.erp.repository.CompanyRepository;
import company.aura.erp.repository.PartnerRepository;
import company.aura.erp.repository.QuoteRepository;
import company.aura.erp.security.UserPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuoteServiceTest {

    @Mock
    private QuoteRepository quoteRepository;

    @Mock
    private PartnerRepository partnerRepository;

    @Mock
    private CollaboratorRepository collaboratorRepository;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private QuoteItemService quoteItemService;

    @Mock
    private OrderService orderService;

    @Mock
    private CompanyEmailService companyEmailService;

    @Mock
    private QuoteNotificationService quoteNotificationService;

    @InjectMocks
    private QuoteService quoteService;

    private final UserPrincipal userPrincipal = UserPrincipal.builder().id(1L).companyId(10L).build();

    @Test
    @DisplayName("Deve criar orçamento em DRAFT com validade padrão de 15 dias e totais calculados")
    void shouldCreateQuoteWithDefaultValidityAndTotals() {
        PartnerEntity partner = PartnerEntity.builder().id(2L).companyId(10L).name("Cliente A").build();
        QuoteCreateRequest request = QuoteCreateRequest.builder()
                .partnerId(2L)
                .freightAmount(new BigDecimal("25.00"))
                .discountAmount(new BigDecimal("10.00"))
                .notes("Entrega em 5 dias úteis")
                .items(List.of(QuoteItemRequest.builder()
                        .catalogItemId(5L)
                        .description("Serviço X")
                        .quantity(BigDecimal.ONE)
                        .unitPrice(new BigDecimal("100.00"))
                        .build()))
                .build();

        QuoteItemEntity savedItem = QuoteItemEntity.builder()
                .id(11L)
                .quoteId(100L)
                .catalogItemId(5L)
                .itemType(CatalogItemType.SERVICE)
                .description("Serviço X")
                .quantity(BigDecimal.ONE)
                .unitPrice(new BigDecimal("100.00"))
                .discountAmount(BigDecimal.ZERO)
                .totalPrice(new BigDecimal("100.00"))
                .build();

        when(partnerRepository.findByIdAndCompanyId(2L, 10L)).thenReturn(Optional.of(partner));
        when(quoteRepository.save(any(QuoteEntity.class))).thenAnswer(inv -> {
            QuoteEntity q = inv.getArgument(0);
            if (q.getId() == null) {
                q.setId(100L);
            }
            return q;
        });
        when(quoteItemService.saveInitialItems(any(), any())).thenReturn(List.of(savedItem));

        QuoteResponse response = quoteService.createQuote(request, userPrincipal);

        assertEquals(QuoteStatus.DRAFT, response.getStatus());
        assertEquals(LocalDate.now().plusDays(15), response.getValidUntil());
        assertEquals(new BigDecimal("100.00"), response.getServicesAmount());
        assertEquals(new BigDecimal("115.00"), response.getTotalAmount());
        assertEquals("Entrega em 5 dias úteis", response.getNotes());
    }

    @Test
    @DisplayName("Deve converter orçamento válido para Pedido em aberto e repassar frete")
    void shouldConvertQuoteToOpenOrderWithFreight() {
        QuoteEntity quote = QuoteEntity.builder()
                .id(100L)
                .companyId(10L)
                .partnerId(2L)
                .status(QuoteStatus.SENT)
                .validUntil(LocalDate.now().plusDays(5))
                .freightAmount(new BigDecimal("30.00"))
                .discountAmount(new BigDecimal("5.00"))
                .notes("Condição 30 dias")
                .build();

        QuoteItemEntity item = QuoteItemEntity.builder()
                .id(11L)
                .quoteId(100L)
                .catalogItemId(5L)
                .itemType(CatalogItemType.PHYSICAL)
                .description("Produto A")
                .quantity(new BigDecimal("2"))
                .unitPrice(new BigDecimal("50.00"))
                .discountAmount(BigDecimal.ZERO)
                .totalPrice(new BigDecimal("100.00"))
                .build();

        when(quoteRepository.findByIdAndCompanyId(100L, 10L)).thenReturn(Optional.of(quote));
        when(quoteItemService.findItemsByQuoteId(100L)).thenReturn(List.of(item));
        when(orderService.openOrder(any(OrderCreateRequest.class), eq(10L)))
                .thenReturn(OrderResponse.builder().id(500L).build());
        when(quoteRepository.save(any(QuoteEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(partnerRepository.findByIdAndCompanyId(2L, 10L))
                .thenReturn(Optional.of(PartnerEntity.builder().id(2L).name("Cliente A").build()));

        QuoteResponse response = quoteService.convertQuote(100L, null, userPrincipal);

        ArgumentCaptor<OrderCreateRequest> orderCaptor = ArgumentCaptor.forClass(OrderCreateRequest.class);
        verify(orderService).openOrder(orderCaptor.capture(), eq(10L));
        OrderCreateRequest sentOrder = orderCaptor.getValue();

        assertNotNull(sentOrder.getShipping());
        assertEquals(new BigDecimal("30.00"), sentOrder.getShipping().getFreightAmount());
        assertEquals(QuoteStatus.CONVERTED, response.getStatus());
        assertEquals(QuoteTargetType.ORDER, response.getConvertedTargetType());
        assertEquals(500L, response.getConvertedTargetId());
    }

    @Test
    @DisplayName("Deve bloquear conversão quando orçamento estiver expirado")
    void shouldRejectConversionWhenQuoteIsExpired() {
        QuoteEntity quote = QuoteEntity.builder()
                .id(100L)
                .companyId(10L)
                .partnerId(2L)
                .status(QuoteStatus.SENT)
                .validUntil(LocalDate.now().minusDays(1))
                .build();

        when(quoteRepository.findByIdAndCompanyId(100L, 10L)).thenReturn(Optional.of(quote));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quoteService.convertQuote(100L, null, userPrincipal));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verifyNoInteractions(orderService);
    }

    @Test
    @DisplayName("Deve registrar motivo de recusa ao rejeitar orçamento")
    void shouldRejectQuoteWithReason() {
        QuoteEntity quote = QuoteEntity.builder()
                .id(100L)
                .companyId(10L)
                .partnerId(2L)
                .status(QuoteStatus.SENT)
                .validUntil(LocalDate.now().plusDays(5))
                .build();

        when(quoteRepository.findByIdAndCompanyId(100L, 10L)).thenReturn(Optional.of(quote));
        when(quoteRepository.save(any(QuoteEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(quoteItemService.findItemsByQuoteId(100L)).thenReturn(List.of());
        when(partnerRepository.findByIdAndCompanyId(2L, 10L))
                .thenReturn(Optional.of(PartnerEntity.builder().id(2L).name("Cliente A").build()));

        QuoteResponse response = quoteService.rejectQuote(
                100L,
                QuoteRejectRequest.builder().rejectionReason("Preço acima do concorrente").build(),
                userPrincipal
        );

        assertEquals(QuoteStatus.REJECTED, response.getStatus());
        assertEquals("Preço acima do concorrente", response.getRejectionReason());
    }

    @Test
    @DisplayName("Deve bloquear exclusão de orçamento já convertido")
    void shouldBlockDeleteWhenQuoteIsConverted() {
        QuoteEntity quote = QuoteEntity.builder()
                .id(100L)
                .companyId(10L)
                .status(QuoteStatus.CONVERTED)
                .build();

        when(quoteRepository.findByIdAndCompanyId(100L, 10L)).thenReturn(Optional.of(quote));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quoteService.deleteQuote(100L, userPrincipal));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verify(quoteRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve marcar orçamento como SENT sem disparar e-mail quando sendEmail for false ou omitido")
    void shouldMarkQuoteAsSentWithoutEmailWhenSendEmailIsFalse() {
        QuoteEntity quote = QuoteEntity.builder()
                .id(100L)
                .companyId(10L)
                .partnerId(2L)
                .status(QuoteStatus.DRAFT)
                .validUntil(LocalDate.now().plusDays(5))
                .build();
        QuoteItemEntity item = QuoteItemEntity.builder().id(1L).quoteId(100L).build();

        when(quoteRepository.findByIdAndCompanyId(100L, 10L)).thenReturn(Optional.of(quote));
        when(quoteItemService.findItemsByQuoteId(100L)).thenReturn(List.of(item));
        when(quoteRepository.save(any(QuoteEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(partnerRepository.findByIdAndCompanyId(2L, 10L))
                .thenReturn(Optional.of(PartnerEntity.builder().id(2L).name("Cliente A").build()));

        QuoteResponse response = quoteService.sendQuote(100L, null, userPrincipal);

        assertEquals(QuoteStatus.SENT, response.getStatus());
        verifyNoInteractions(companyEmailService, quoteNotificationService);
    }

    @Test
    @DisplayName("Deve lançar 422 quando sendEmail for true e empresa não tiver QUOTE_SENT configurado")
    void shouldThrowUnprocessableEntityWhenCompanyHasNoActiveQuoteEmailConfig() {
        QuoteEntity quote = QuoteEntity.builder()
                .id(100L)
                .companyId(10L)
                .partnerId(2L)
                .status(QuoteStatus.DRAFT)
                .validUntil(LocalDate.now().plusDays(5))
                .build();
        QuoteItemEntity item = QuoteItemEntity.builder().id(1L).quoteId(100L).build();

        when(quoteRepository.findByIdAndCompanyId(100L, 10L)).thenReturn(Optional.of(quote));
        when(quoteItemService.findItemsByQuoteId(100L)).thenReturn(List.of(item));
        when(companyEmailService.resolveActiveConfig(10L, NotificationType.QUOTE_SENT)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quoteService.sendQuote(100L, QuoteSendRequest.builder().sendEmail(true).build(), userPrincipal));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verify(quoteRepository, never()).save(any());
        verifyNoInteractions(quoteNotificationService);
    }

    @Test
    @DisplayName("Deve lançar 422 quando sendEmail for true e cliente não tiver e-mail cadastrado nem informado")
    void shouldThrowUnprocessableEntityWhenRecipientEmailIsMissing() {
        QuoteEntity quote = QuoteEntity.builder()
                .id(100L)
                .companyId(10L)
                .partnerId(2L)
                .status(QuoteStatus.DRAFT)
                .validUntil(LocalDate.now().plusDays(5))
                .build();
        QuoteItemEntity item = QuoteItemEntity.builder().id(1L).quoteId(100L).build();
        PartnerEntity partner = PartnerEntity.builder().id(2L).companyId(10L).name("Cliente A").build();

        when(quoteRepository.findByIdAndCompanyId(100L, 10L)).thenReturn(Optional.of(quote));
        when(quoteItemService.findItemsByQuoteId(100L)).thenReturn(List.of(item));
        when(companyEmailService.resolveActiveConfig(10L, NotificationType.QUOTE_SENT))
                .thenReturn(Optional.of(CompanyEmailConfigEntity.builder().id(1L).build()));
        when(partnerRepository.findByIdAndCompanyId(2L, 10L)).thenReturn(Optional.of(partner));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> quoteService.sendQuote(100L, QuoteSendRequest.builder().sendEmail(true).build(), userPrincipal));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verify(quoteRepository, never()).save(any());
        verifyNoInteractions(quoteNotificationService);
    }

    @Test
    @DisplayName("Deve reenviar orçamento em SENT quando sendEmail for true usando e-mail informado")
    void shouldResendQuoteEmailWhenAlreadySent() {
        QuoteEntity quote = QuoteEntity.builder()
                .id(100L)
                .companyId(10L)
                .partnerId(2L)
                .status(QuoteStatus.SENT)
                .validUntil(LocalDate.now().plusDays(5))
                .build();
        QuoteItemEntity item = QuoteItemEntity.builder().id(1L).quoteId(100L).build();
        PartnerEntity partner = PartnerEntity.builder().id(2L).companyId(10L).name("Cliente A").email("cad@teste.com").build();
        NotificationRequest notificationRequest = new NotificationRequest();
        notificationRequest.setReceiveEmail("outro@teste.com");

        when(quoteRepository.findByIdAndCompanyId(100L, 10L)).thenReturn(Optional.of(quote));
        when(quoteItemService.findItemsByQuoteId(100L)).thenReturn(List.of(item));
        when(companyEmailService.resolveActiveConfig(10L, NotificationType.QUOTE_SENT))
                .thenReturn(Optional.of(CompanyEmailConfigEntity.builder().id(1L).build()));
        when(partnerRepository.findByIdAndCompanyId(2L, 10L)).thenReturn(Optional.of(partner));
        when(quoteRepository.save(any(QuoteEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(companyRepository.findById(10L)).thenReturn(Optional.of(CompanyEntity.builder().id(10L).corporateName("Aura").build()));
        when(quoteNotificationService.buildNotificationRequest(any(), eq(partner), eq(quote), eq(List.of(item)), eq("outro@teste.com")))
                .thenReturn(notificationRequest);

        QuoteResponse response = quoteService.sendQuote(
                100L,
                QuoteSendRequest.builder().sendEmail(true).email("outro@teste.com").build(),
                userPrincipal
        );

        assertEquals(QuoteStatus.SENT, response.getStatus());
        verify(quoteNotificationService).sendQuoteNotification(notificationRequest, 100L, 10L);
    }
}
