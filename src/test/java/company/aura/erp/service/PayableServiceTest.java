package company.aura.erp.service;

import company.aura.erp.dto.payable.PayableRequest;
import company.aura.erp.dto.payable.PayableResponse;
import company.aura.erp.dto.payable.PayableSummaryResponse;
import company.aura.erp.dto.payable.PayableTransactionRequest;
import company.aura.erp.dto.payable.PayableUpdateRequest;
import company.aura.erp.entity.*;
import company.aura.erp.enums.*;
import company.aura.erp.event.PayablePaidEvent;
import company.aura.erp.modules.bucket.service.CloudflareR2Service;
import company.aura.erp.repository.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PayableServiceTest {

    @Mock
    private PayableRepository payableRepository;
    @Mock
    private PayableTransactionRepository payableTransactionRepository;
    @Mock
    private PartnerRepository partnerRepository;
    @Mock
    private CollaboratorRepository collaboratorRepository;
    @Mock
    private CloudflareR2Service r2Service;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @InjectMocks
    private PayableService payableService;

    @Test
    @DisplayName("Deve criar conta a pagar pendente para parceiro")
    void shouldCreatePendingPayable() {
        PayableRequest request = PayableRequest.builder()
                .partnerId(5L)
                .description("Aluguel")
                .dueDate(LocalDate.of(2026, 12, 10))
                .amount(new BigDecimal("1000.00"))
                .paid(false)
                .build();

        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(5L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.of(PartnerEntity.builder().id(5L).companyId(10L).name("Imobiliária").build()));
        when(payableRepository.save(any(PayableEntity.class))).thenAnswer(inv -> {
            PayableEntity entity = inv.getArgument(0);
            entity.setId(1L);
            return entity;
        });

        PayableResponse response = payableService.createPayable(10L, request);

        assertEquals(1L, response.getId());
        assertEquals(PayableStatus.PENDING, response.getStatus());
        assertEquals(new BigDecimal("1000.00"), response.getPendingAmount());
        assertTrue(response.getTransactions().isEmpty());
    }

    @Test
    @DisplayName("Deve criar conta a pagar já paga com transação inicial")
    void shouldCreatePaidPayableWithTransaction() {
        PayableRequest request = PayableRequest.builder()
                .partnerId(5L)
                .description("Internet")
                .dueDate(LocalDate.of(2026, 12, 10))
                .amount(new BigDecimal("150.00"))
                .paymentMethod(PaymentMethod.PIX)
                .paid(true)
                .notes("Pago no ato")
                .build();

        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(5L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.of(PartnerEntity.builder().id(5L).companyId(10L).name("Provedor").build()));
        when(payableRepository.save(any(PayableEntity.class))).thenAnswer(inv -> {
            PayableEntity entity = inv.getArgument(0);
            entity.setId(2L);
            return entity;
        });
        when(payableTransactionRepository.save(any(PayableTransactionEntity.class))).thenAnswer(inv -> {
            PayableTransactionEntity tx = inv.getArgument(0);
            tx.setId(10L);
            return tx;
        });

        PayableResponse response = payableService.createPayable(10L, request);

        assertEquals(2L, response.getId());
        assertEquals(PayableStatus.PAID, response.getStatus());
        assertEquals(BigDecimal.ZERO.setScale(2), response.getPendingAmount());
        assertEquals(new BigDecimal("150.00"), response.getPaidAmount());
        assertEquals(1, response.getTransactions().size());
        assertEquals(10L, response.getTransactions().get(0).getId());
        assertEquals(PayableTransactionStatus.ACTIVE, response.getTransactions().get(0).getStatus());
    }

    @Test
    @DisplayName("Deve exigir partnerId ou collaboratorId ao criar conta a pagar")
    void shouldRejectPayableWithoutBeneficiary() {
        PayableRequest request = PayableRequest.builder()
                .description("Sem beneficiário")
                .dueDate(LocalDate.now())
                .amount(new BigDecimal("50.00"))
                .paid(false)
                .build();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> payableService.createPayable(10L, request));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    @DisplayName("updatePayable — Deve atualizar as informações da conta a pagar preservando valor e status")
    void shouldUpdatePayableInformationWithoutChangingAmountAndStatus() {
        BigDecimal originalAmount = new BigDecimal("250.00");
        BigDecimal originalPendingAmount = new BigDecimal("150.00");
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .partnerId(5L)
                .originType(PayableOriginType.MANUAL)
                .description("Aluguel antigo")
                .installmentNumber(1)
                .dueDate(LocalDate.of(2026, 11, 10))
                .amount(originalAmount)
                .pendingAmount(originalPendingAmount)
                .paymentMethod(PaymentMethod.PIX)
                .status(PayableStatus.PARTIALLY_PAID)
                .notes("Obs antiga")
                .build();

        PayableUpdateRequest request = PayableUpdateRequest.builder()
                .partnerId(8L)
                .description("  Aluguel atualizado  ")
                .installmentNumber(3)
                .dueDate(LocalDate.of(2026, 12, 20))
                .paymentMethod(PaymentMethod.BOLETO)
                .notes("Obs atualizada")
                .build();

        PayableTransactionEntity tx = PayableTransactionEntity.builder()
                .id(10L)
                .payableId(1L)
                .companyId(10L)
                .transactionType(PayableTransactionType.PAYMENT)
                .amountPaid(new BigDecimal("100.00"))
                .paymentMethod(PaymentMethod.PIX)
                .paidAt(LocalDateTime.now())
                .status(PayableTransactionStatus.ACTIVE)
                .build();

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(8L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.of(PartnerEntity.builder().id(8L).companyId(10L).build()));
        when(payableRepository.save(any(PayableEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(payableTransactionRepository.findByPayableIdAndStatusNot(1L, PayableTransactionStatus.DELETED))
                .thenReturn(List.of(tx));

        PayableResponse response = payableService.updatePayable(10L, 1L, request);

        assertNotNull(response);
        assertEquals(8L, response.getPartnerId());
        assertNull(response.getCollaboratorId());
        assertEquals("Aluguel atualizado", response.getDescription());
        assertEquals(3, response.getInstallmentNumber());
        assertEquals(LocalDate.of(2026, 12, 20), response.getDueDate());
        assertEquals(PaymentMethod.BOLETO, response.getPaymentMethod());
        assertEquals("Obs atualizada", response.getNotes());
        assertEquals(originalAmount, response.getAmount());
        assertEquals(originalPendingAmount, response.getPendingAmount());
        assertEquals(PayableStatus.PARTIALLY_PAID, response.getStatus());
        assertEquals(1, response.getTransactions().size());
        verify(payableRepository).save(payable);
    }

    @Test
    @DisplayName("updatePayable — Deve lançar NOT_FOUND quando conta a pagar não existir")
    void shouldThrowNotFoundWhenPayableDoesNotExistOnUpdate() {
        PayableUpdateRequest request = PayableUpdateRequest.builder()
                .partnerId(5L)
                .description("Teste")
                .installmentNumber(1)
                .dueDate(LocalDate.of(2026, 12, 1))
                .build();

        when(payableRepository.findByIdAndCompanyId(999L, 10L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> payableService.updatePayable(10L, 999L, request));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(payableRepository, never()).save(any());
    }

    @Test
    @DisplayName("updatePayable — Deve lançar UNPROCESSABLE_CONTENT quando conta a pagar estiver cancelada ou excluída")
    void shouldThrowUnprocessableWhenUpdatingCanceledPayable() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .status(PayableStatus.CANCELED)
                .build();

        PayableUpdateRequest request = PayableUpdateRequest.builder()
                .partnerId(5L)
                .description("Teste")
                .installmentNumber(1)
                .dueDate(LocalDate.of(2026, 12, 1))
                .build();

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> payableService.updatePayable(10L, 1L, request));

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, ex.getStatusCode());
        verify(payableRepository, never()).save(any());
    }

    @Test
    @DisplayName("updatePayable — Deve lançar BAD_REQUEST quando não informar parceiro nem colaborador")
    void shouldThrowBadRequestWhenUpdatingPayableWithoutBeneficiary() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .status(PayableStatus.PENDING)
                .build();

        PayableUpdateRequest request = PayableUpdateRequest.builder()
                .description("Sem beneficiário")
                .installmentNumber(1)
                .dueDate(LocalDate.of(2026, 12, 1))
                .build();

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> payableService.updatePayable(10L, 1L, request));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(payableRepository, never()).save(any());
    }

    @Test
    @DisplayName("updatePayable — Deve lançar NOT_FOUND quando parceiro não existir ou estiver deletado")
    void shouldThrowNotFoundWhenPartnerDoesNotExistOnPayableUpdate() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .status(PayableStatus.PENDING)
                .build();

        PayableUpdateRequest request = PayableUpdateRequest.builder()
                .partnerId(999L)
                .description("Teste")
                .installmentNumber(1)
                .dueDate(LocalDate.of(2026, 12, 1))
                .build();

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(partnerRepository.findByIdAndCompanyIdAndStatusNot(999L, 10L, PartnerStatus.DELETED.name()))
                .thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> payableService.updatePayable(10L, 1L, request));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(payableRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve registrar pagamento total e publicar evento PayablePaidEvent")
    void shouldPayCommissionPayableAndSyncStatement() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .collaboratorId(5L)
                .originType(PayableOriginType.COMMISSION_STATEMENT)
                .originId(20L)
                .description("Comissão João")
                .amount(new BigDecimal("200.00"))
                .pendingAmount(new BigDecimal("200.00"))
                .status(PayableStatus.PENDING)
                .build();

        PayableTransactionRequest txRequest = new PayableTransactionRequest(
                new BigDecimal("200.00"), PaymentMethod.PIX, null, null, "Pgto total"
        );

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(payableTransactionRepository.findByPayableIdAndStatusNot(1L, PayableTransactionStatus.DELETED)).thenReturn(Collections.emptyList());
        when(payableRepository.save(any(PayableEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(payableTransactionRepository.save(any(PayableTransactionEntity.class))).thenAnswer(inv -> {
            PayableTransactionEntity tx = inv.getArgument(0);
            tx.setId(50L);
            return tx;
        });

        PayableResponse response = payableService.payPayable(10L, 1L, txRequest);

        assertEquals(PayableStatus.PAID, response.getStatus());
        assertEquals(BigDecimal.ZERO.setScale(2), response.getPendingAmount());

        ArgumentCaptor<PayablePaidEvent> eventCaptor = ArgumentCaptor.forClass(PayablePaidEvent.class);
        verify(applicationEventPublisher).publishEvent(eventCaptor.capture());
        PayablePaidEvent event = eventCaptor.getValue();
        assertEquals(10L, event.companyId());
        assertEquals(1L, event.payableId());
        assertEquals(PayableOriginType.COMMISSION_STATEMENT, event.originType());
        assertEquals(20L, event.originId());
        assertNotNull(event.paidAt());
    }

    @Test
    @DisplayName("Não deve publicar evento PayablePaidEvent quando o pagamento for parcial")
    void shouldNotPublishPayablePaidEventOnPartialPayment() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .collaboratorId(5L)
                .originType(PayableOriginType.COMMISSION_STATEMENT)
                .originId(20L)
                .description("Comissão João")
                .amount(new BigDecimal("200.00"))
                .pendingAmount(new BigDecimal("200.00"))
                .status(PayableStatus.PENDING)
                .build();

        PayableTransactionRequest txRequest = new PayableTransactionRequest(
                new BigDecimal("100.00"), PaymentMethod.PIX, null, null, "Pgto parcial"
        );

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(payableTransactionRepository.findByPayableIdAndStatusNot(1L, PayableTransactionStatus.DELETED)).thenReturn(Collections.emptyList());
        when(payableRepository.save(any(PayableEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(payableTransactionRepository.save(any(PayableTransactionEntity.class))).thenAnswer(inv -> {
            PayableTransactionEntity tx = inv.getArgument(0);
            tx.setId(50L);
            return tx;
        });

        PayableResponse response = payableService.payPayable(10L, 1L, txRequest);

        assertEquals(PayableStatus.PARTIALLY_PAID, response.getStatus());
        verify(applicationEventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("deletePayableTransaction — Deve marcar única transação como DELETED e voltar conta a pagar para PENDING")
    void shouldDeleteOnlyPayableTransactionAndRevertToPending() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .amount(new BigDecimal("100.00"))
                .pendingAmount(BigDecimal.ZERO)
                .status(PayableStatus.PAID)
                .build();

        PayableTransactionEntity tx = PayableTransactionEntity.builder()
                .id(20L)
                .payableId(1L)
                .companyId(10L)
                .transactionType(PayableTransactionType.PAYMENT)
                .amountPaid(new BigDecimal("100.00"))
                .paymentMethod(PaymentMethod.PIX)
                .status(PayableTransactionStatus.ACTIVE)
                .build();

        when(payableTransactionRepository.findByIdAndCompanyIdAndStatusNot(20L, 10L, PayableTransactionStatus.DELETED))
                .thenReturn(Optional.of(tx));
        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(payableTransactionRepository.save(any(PayableTransactionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(payableTransactionRepository.findByPayableIdAndStatusNot(1L, PayableTransactionStatus.DELETED))
                .thenReturn(Collections.emptyList());
        when(payableRepository.save(any(PayableEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        PayableResponse response = payableService.deletePayableTransaction(10L, 20L);

        assertEquals(PayableTransactionStatus.DELETED, tx.getStatus());
        assertEquals(PayableStatus.PENDING, response.getStatus());
        assertEquals(0, new BigDecimal("100.00").compareTo(response.getPendingAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(response.getPaidAmount()));
        assertTrue(response.getTransactions().isEmpty());
        verify(payableTransactionRepository).save(tx);
        verify(payableRepository).save(payable);
    }

    @Test
    @DisplayName("deletePayableTransaction — Deve recalcular conta a pagar para PARTIALLY_PAID quando restarem outras transações")
    void shouldDeleteOneOfMultiplePayableTransactionsAndSetPartiallyPaid() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .amount(new BigDecimal("100.00"))
                .pendingAmount(BigDecimal.ZERO)
                .status(PayableStatus.PAID)
                .build();

        PayableTransactionEntity remainingTx = PayableTransactionEntity.builder()
                .id(10L)
                .payableId(1L)
                .companyId(10L)
                .transactionType(PayableTransactionType.PAYMENT)
                .amountPaid(new BigDecimal("40.00"))
                .paymentMethod(PaymentMethod.PIX)
                .status(PayableTransactionStatus.ACTIVE)
                .build();

        PayableTransactionEntity txToDelete = PayableTransactionEntity.builder()
                .id(20L)
                .payableId(1L)
                .companyId(10L)
                .transactionType(PayableTransactionType.PAYMENT)
                .amountPaid(new BigDecimal("60.00"))
                .paymentMethod(PaymentMethod.BOLETO)
                .status(PayableTransactionStatus.ACTIVE)
                .build();

        when(payableTransactionRepository.findByIdAndCompanyIdAndStatusNot(20L, 10L, PayableTransactionStatus.DELETED))
                .thenReturn(Optional.of(txToDelete));
        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(payableTransactionRepository.save(any(PayableTransactionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(payableTransactionRepository.findByPayableIdAndStatusNot(1L, PayableTransactionStatus.DELETED))
                .thenReturn(List.of(remainingTx));
        when(payableRepository.save(any(PayableEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        PayableResponse response = payableService.deletePayableTransaction(10L, 20L);

        assertEquals(PayableTransactionStatus.DELETED, txToDelete.getStatus());
        assertEquals(PayableStatus.PARTIALLY_PAID, response.getStatus());
        assertEquals(0, new BigDecimal("60.00").compareTo(response.getPendingAmount()));
        assertEquals(0, new BigDecimal("40.00").compareTo(response.getPaidAmount()));
        assertEquals(1, response.getTransactions().size());
        assertEquals(10L, response.getTransactions().get(0).getId());
    }

    @Test
    @DisplayName("deletePayableTransaction — Deve lançar NOT_FOUND quando transação não existir")
    void shouldThrowNotFoundWhenDeletingMissingPayableTransaction() {
        when(payableTransactionRepository.findByIdAndCompanyIdAndStatusNot(999L, 10L, PayableTransactionStatus.DELETED))
                .thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> payableService.deletePayableTransaction(10L, 999L));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(payableTransactionRepository, never()).save(any());
        verify(payableRepository, never()).save(any());
    }

    @Test
    @DisplayName("deletePayableTransaction — Deve lançar UNPROCESSABLE_CONTENT quando conta a pagar estiver cancelada ou excluída")
    void shouldThrowUnprocessableWhenDeletingTransactionOfCanceledPayable() {
        PayableTransactionEntity tx = PayableTransactionEntity.builder()
                .id(20L)
                .payableId(1L)
                .companyId(10L)
                .status(PayableTransactionStatus.ACTIVE)
                .build();
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .status(PayableStatus.CANCELED)
                .build();

        when(payableTransactionRepository.findByIdAndCompanyIdAndStatusNot(20L, 10L, PayableTransactionStatus.DELETED))
                .thenReturn(Optional.of(tx));
        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> payableService.deletePayableTransaction(10L, 20L));

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, ex.getStatusCode());
        verify(payableTransactionRepository, never()).save(any());
        verify(payableRepository, never()).save(any());
    }

    @Test
    @DisplayName("cancelPayable — Deve cancelar conta a pagar não paga sem transações")
    void shouldCancelUnpaidPayable() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .status(PayableStatus.PENDING)
                .amount(new BigDecimal("100.00"))
                .pendingAmount(new BigDecimal("100.00"))
                .build();

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(payableTransactionRepository.findByPayableIdAndStatusNot(1L, PayableTransactionStatus.DELETED))
                .thenReturn(Collections.emptyList());
        when(payableRepository.save(any(PayableEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        PayableResponse response = payableService.cancelPayable(10L, 1L);

        assertEquals(PayableStatus.CANCELED, response.getStatus());
        assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), response.getPendingAmount());
        verify(payableRepository).save(payable);
    }

    @Test
    @DisplayName("cancelPayable — Deve lançar UNPROCESSABLE_CONTENT se conta a pagar já estiver paga")
    void shouldThrow422WhenCancelingPaidPayable() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .status(PayableStatus.PAID)
                .pendingAmount(BigDecimal.ZERO)
                .build();

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> payableService.cancelPayable(10L, 1L));

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, ex.getStatusCode());
        verify(payableRepository, never()).save(any());
    }

    @Test
    @DisplayName("cancelPayable — Deve lançar UNPROCESSABLE_CONTENT se conta a pagar possuir transações ativas")
    void shouldThrow422WhenCancelingPayableWithTransactions() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .status(PayableStatus.PENDING)
                .amount(new BigDecimal("100.00"))
                .pendingAmount(new BigDecimal("100.00"))
                .build();
        PayableTransactionEntity tx = PayableTransactionEntity.builder()
                .id(50L)
                .payableId(1L)
                .companyId(10L)
                .status(PayableTransactionStatus.ACTIVE)
                .build();

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(payableTransactionRepository.findByPayableIdAndStatusNot(1L, PayableTransactionStatus.DELETED))
                .thenReturn(List.of(tx));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> payableService.cancelPayable(10L, 1L));

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, ex.getStatusCode());
        verify(payableRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve excluir conta a pagar sem transações")
    void shouldDeletePayableWithoutTransactions() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .status(PayableStatus.PENDING)
                .amount(new BigDecimal("100.00"))
                .pendingAmount(new BigDecimal("100.00"))
                .build();

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(payableTransactionRepository.findByPayableIdAndStatusNot(1L, PayableTransactionStatus.DELETED)).thenReturn(Collections.emptyList());
        when(payableRepository.save(payable)).thenReturn(payable);

        PayableResponse response = payableService.deletePayable(10L, 1L);

        assertEquals(PayableStatus.DELETED, response.getStatus());
        verify(payableTransactionRepository, never()).deleteAll(anyList());
        verify(payableTransactionRepository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("Deve excluir conta a pagar marcando suas transações como DELETED em vez de apagar fisicamente")
    void shouldDeletePayableMarkingTransactionsAsDeleted() {
        PayableEntity payable = PayableEntity.builder()
                .id(1L)
                .companyId(10L)
                .status(PayableStatus.PAID)
                .amount(new BigDecimal("100.00"))
                .pendingAmount(BigDecimal.ZERO)
                .build();
        PayableTransactionEntity tx = PayableTransactionEntity.builder()
                .id(50L)
                .payableId(1L)
                .companyId(10L)
                .transactionType(PayableTransactionType.PAYMENT)
                .amountPaid(new BigDecimal("100.00"))
                .paymentMethod(PaymentMethod.PIX)
                .status(PayableTransactionStatus.ACTIVE)
                .build();

        when(payableRepository.findByIdAndCompanyId(1L, 10L)).thenReturn(Optional.of(payable));
        when(payableTransactionRepository.findByPayableIdAndStatusNot(1L, PayableTransactionStatus.DELETED)).thenReturn(List.of(tx));
        when(payableRepository.save(payable)).thenReturn(payable);

        PayableResponse response = payableService.deletePayable(10L, 1L);

        assertEquals(PayableStatus.DELETED, response.getStatus());
        assertEquals(PayableTransactionStatus.DELETED, tx.getStatus());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PayableTransactionEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(payableTransactionRepository).saveAll(captor.capture());
        assertEquals(1, captor.getValue().size());
        assertEquals(PayableTransactionStatus.DELETED, captor.getValue().get(0).getStatus());
        verify(payableTransactionRepository, never()).deleteAll(anyList());
    }

    @Test
    @DisplayName("Deve fazer upload, consultar URL temporária e remover comprovante")
    void shouldManageReceiptFile() {
        PayableEntity payable = PayableEntity.builder()
                .id(2L)
                .companyId(10L)
                .status(PayableStatus.PAID)
                .amount(new BigDecimal("100.00"))
                .pendingAmount(BigDecimal.ZERO)
                .build();
        PayableTransactionEntity tx = PayableTransactionEntity.builder()
                .id(99L)
                .payableId(2L)
                .companyId(10L)
                .transactionType(PayableTransactionType.PAYMENT)
                .amountPaid(new BigDecimal("100.00"))
                .paymentMethod(PaymentMethod.PIX)
                .status(PayableTransactionStatus.ACTIVE)
                .build();

        MockMultipartFile file = new MockMultipartFile("file", "recibo.pdf", "application/pdf", "pdf".getBytes());

        when(payableRepository.findByIdAndCompanyId(2L, 10L)).thenReturn(Optional.of(payable));
        when(payableTransactionRepository.findTopByPayableIdAndCompanyIdAndStatusNotOrderByPaidAtDescIdDesc(2L, 10L, PayableTransactionStatus.DELETED))
                .thenReturn(Optional.of(tx));
        when(r2Service.upload(file, "payable-files/10/2")).thenReturn("payable-files/10/2/recibo.pdf");
        when(r2Service.getFileUrl("payable-files/10/2/recibo.pdf")).thenReturn("https://cdn/recibo.pdf");
        when(payableTransactionRepository.findByPayableIdAndStatusNot(2L, PayableTransactionStatus.DELETED)).thenReturn(List.of(tx));
        when(r2Service.generateTemporaryUrl("https://cdn/recibo.pdf", Duration.ofMinutes(5))).thenReturn("https://tmp/recibo.pdf");
        when(r2Service.extractKeyFromUrl("https://cdn/recibo.pdf")).thenReturn("payable-files/10/2/recibo.pdf");

        payableService.uploadPaymentFile(10L, 2L, file, null);
        assertEquals("https://cdn/recibo.pdf", tx.getReceiptUrl());

        String tempUrl = payableService.getPaymentFileUrl(10L, 2L, null);
        assertEquals("https://tmp/recibo.pdf", tempUrl);

        payableService.deletePaymentFile(10L, 2L, null);
        assertNull(tx.getReceiptUrl());
        verify(r2Service).delete("payable-files/10/2/recibo.pdf");
    }

    @Test
    @DisplayName("Deve listar contas a pagar com filtro padrão PENDING quando status não informado")
    void shouldListPayables() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<PayableSummaryResponse> expected = new PageImpl<>(Collections.emptyList(), pageable, 0);

        when(payableRepository.searchSummarized(eq(10L), isNull(), eq(false), eq(false), eq(false),
                isNull(), isNull(), eq(false), eq(List.of(PayableStatus.PENDING)), eq(false), isNull(), eq(pageable)))
                .thenReturn(expected);

        Page<PayableSummaryResponse> result = payableService.listPayables(null, null, null, null, null, 10L, pageable);

        assertEquals(0, result.getTotalElements());
    }
}
