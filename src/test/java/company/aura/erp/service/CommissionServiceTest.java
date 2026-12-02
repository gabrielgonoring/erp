package company.aura.erp.service;

import company.aura.erp.dto.commission.*;
import company.aura.erp.dto.payable.*;
import company.aura.erp.entity.*;
import company.aura.erp.enums.*;
import company.aura.erp.event.PayablePaidEvent;
import company.aura.erp.repository.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommissionServiceTest {

    @Mock
    private CommissionRuleRepository commissionRuleRepository;
    @Mock
    private CommissionStatementRepository commissionStatementRepository;
    @Mock
    private CommissionEntryRepository commissionEntryRepository;
    @Mock
    private CollaboratorRepository collaboratorRepository;
    @Mock
    private CatalogItemRepository catalogItemRepository;
    @Mock
    private CatalogCategoryRepository catalogCategoryRepository;
    @Mock
    private PayableRepository payableRepository;
    @Mock
    private PayableService payableService;

    @InjectMocks
    private CommissionService commissionService;

    @Test
    @DisplayName("Deve gerar lançamento aplicando hierarquia de regras (colaborador + categoria vence regra geral)")
    void shouldGenerateEntriesUsingSpecificityHierarchy() {
        OrderEntity order = OrderEntity.builder()
                .id(100L)
                .companyId(10L)
                .status(OrderStatus.COMPLETED)
                .completedAt(LocalDateTime.of(2026, 11, 20, 14, 0))
                .build();
        OrderItemEntity item = OrderItemEntity.builder()
                .id(500L)
                .orderId(100L)
                .catalogItemId(77L)
                .description("Corte Premium")
                .totalPrice(new BigDecimal("200.00"))
                .professionalId(5L)
                .status(OrderItemStatus.ACTIVE)
                .build();

        CollaboratorEntity collaborator = CollaboratorEntity.builder()
                .id(5L)
                .companyId(10L)
                .name("João")
                .build();

        CatalogItemEntity catalogItem = new CatalogItemEntity();
        catalogItem.setId(77L);
        catalogItem.setCompanyId(10L);
        catalogItem.setCategoryId(3L);

        CommissionRuleEntity companyDefaultRule = CommissionRuleEntity.builder()
                .id(1L)
                .companyId(10L)
                .commissionPercentage(new BigDecimal("8.00"))
                .status(CommissionRuleStatus.ACTIVE)
                .build();
        CommissionRuleEntity collabCategoryRule = CommissionRuleEntity.builder()
                .id(2L)
                .companyId(10L)
                .collaboratorId(5L)
                .categoryId(3L)
                .commissionPercentage(new BigDecimal("15.00"))
                .status(CommissionRuleStatus.ACTIVE)
                .build();

        when(commissionRuleRepository.findByCompanyIdAndStatus(10L, CommissionRuleStatus.ACTIVE))
                .thenReturn(List.of(companyDefaultRule, collabCategoryRule));
        when(commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemId(10L, CommissionSourceType.ORDER_ITEM, 500L))
                .thenReturn(false);
        when(collaboratorRepository.findByIdAndCompanyId(5L, 10L)).thenReturn(Optional.of(collaborator));
        when(catalogItemRepository.findByIdAndCompanyId(77L, 10L)).thenReturn(Optional.of(catalogItem));
        when(commissionEntryRepository.save(any(CommissionEntryEntity.class))).thenAnswer(inv -> {
            CommissionEntryEntity e = inv.getArgument(0);
            e.setId(900L);
            return e;
        });

        List<CommissionEntryResponse> result = commissionService.generateEntriesForOrder(order, List.of(item));

        assertEquals(1, result.size());
        CommissionEntryResponse entry = result.get(0);
        assertEquals(new BigDecimal("15.00"), entry.getAppliedPercentage());
        assertEquals(new BigDecimal("30.00"), entry.getCommissionAmount());
        assertEquals(CommissionRuleSource.COLLABORATOR_CATEGORY, entry.getRuleSource());
        assertEquals(2L, entry.getRuleId());
        assertEquals(3L, entry.getCategoryId());
    }

    @Test
    @DisplayName("Não deve gerar lançamento quando nenhuma regra de comissão estiver ativa")
    void shouldNotGenerateEntryWhenNoRuleApplies() {
        OrderEntity order = OrderEntity.builder()
                .id(200L)
                .companyId(10L)
                .status(OrderStatus.COMPLETED)
                .completedAt(LocalDateTime.of(2026, 11, 20, 16, 0))
                .build();
        OrderItemEntity item = OrderItemEntity.builder()
                .id(600L)
                .orderId(200L)
                .description("Reparo")
                .totalPrice(new BigDecimal("100.00"))
                .professionalId(5L)
                .status(OrderItemStatus.ACTIVE)
                .build();

        CollaboratorEntity collaborator = CollaboratorEntity.builder()
                .id(5L)
                .companyId(10L)
                .name("João")
                .build();

        when(commissionRuleRepository.findByCompanyIdAndStatus(10L, CommissionRuleStatus.ACTIVE))
                .thenReturn(List.of());
        when(commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemId(10L, CommissionSourceType.ORDER_ITEM, 600L))
                .thenReturn(false);
        when(collaboratorRepository.findByIdAndCompanyId(5L, 10L)).thenReturn(Optional.of(collaborator));

        List<CommissionEntryResponse> result = commissionService.generateEntriesForOrder(order, List.of(item));

        assertTrue(result.isEmpty());
        verify(commissionEntryRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateEntry — Deve editar por completo lançamento PENDING recalculando comissão quando commissionAmount for nulo")
    void shouldUpdatePendingEntryCompletely() {
        CommissionEntryEntity existing = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .collaboratorId(5L)
                .collaboratorName("João")
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(100L)
                .sourceItemId(500L)
                .catalogItemId(77L)
                .categoryId(3L)
                .itemDescription("Corte")
                .baseAmount(new BigDecimal("200.00"))
                .appliedPercentage(new BigDecimal("10.00"))
                .commissionAmount(new BigDecimal("20.00"))
                .ruleId(1L)
                .ruleSource(CommissionRuleSource.COMPANY_DEFAULT)
                .status(CommissionEntryStatus.PENDING)
                .occurredAt(LocalDateTime.of(2026, 11, 20, 14, 0))
                .build();

        CollaboratorEntity newCollaborator = CollaboratorEntity.builder()
                .id(8L)
                .companyId(10L)
                .name("Maria")
                .status(CollaboratorStatus.ACTIVE.name())
                .build();

        CatalogItemEntity newCatalogItem = new CatalogItemEntity();
        newCatalogItem.setId(88L);
        newCatalogItem.setCompanyId(10L);
        newCatalogItem.setCategoryId(4L);

        CatalogCategoryEntity category = CatalogCategoryEntity.builder()
                .id(4L)
                .companyId(10L)
                .name("Estética")
                .status(CatalogCategoryStatus.ACTIVE)
                .build();

        CommissionRuleEntity rule = CommissionRuleEntity.builder()
                .id(2L)
                .companyId(10L)
                .commissionPercentage(new BigDecimal("12.50"))
                .status(CommissionRuleStatus.ACTIVE)
                .build();

        LocalDateTime newOccurredAt = LocalDateTime.of(2026, 11, 25, 16, 30);
        CommissionEntryUpdateRequest request = CommissionEntryUpdateRequest.builder()
                .collaboratorId(8L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(101L)
                .sourceItemId(501L)
                .catalogItemId(88L)
                .itemDescription("Coloração Premium")
                .baseAmount(new BigDecimal("300.00"))
                .appliedPercentage(new BigDecimal("12.50"))
                .commissionAmount(null)
                .ruleId(2L)
                .ruleSource(CommissionRuleSource.COLLABORATOR_CATEGORY)
                .occurredAt(newOccurredAt)
                .build();

        when(commissionEntryRepository.findByIdAndCompanyId(900L, 10L)).thenReturn(Optional.of(existing));
        when(collaboratorRepository.findByIdAndCompanyIdAndStatusNot(8L, 10L, CollaboratorStatus.DELETED.name()))
                .thenReturn(Optional.of(newCollaborator));
        when(commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemIdAndIdNot(
                10L, CommissionSourceType.ORDER_ITEM, 501L, 900L)).thenReturn(false);
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(88L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(newCatalogItem));
        when(catalogCategoryRepository.findByIdAndCompanyIdAndStatusNot(4L, 10L, CatalogCategoryStatus.DELETED))
                .thenReturn(Optional.of(category));
        when(commissionRuleRepository.findByIdAndCompanyIdAndStatusNot(2L, 10L, CommissionRuleStatus.DELETED))
                .thenReturn(Optional.of(rule));
        when(commissionEntryRepository.save(any(CommissionEntryEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CommissionEntryResponse response = commissionService.updateEntry(900L, request, 10L);

        assertEquals(8L, response.getCollaboratorId());
        assertEquals("Maria", response.getCollaboratorName());
        assertEquals(101L, response.getSourceDocumentId());
        assertEquals(501L, response.getSourceItemId());
        assertEquals(88L, response.getCatalogItemId());
        assertEquals(4L, response.getCategoryId());
        assertEquals("Coloração Premium", response.getItemDescription());
        assertEquals(new BigDecimal("300.00"), response.getBaseAmount());
        assertEquals(new BigDecimal("12.50"), response.getAppliedPercentage());
        assertEquals(new BigDecimal("37.50"), response.getCommissionAmount());
        assertEquals(2L, response.getRuleId());
        assertEquals(CommissionRuleSource.COLLABORATOR_CATEGORY, response.getRuleSource());
        assertEquals(newOccurredAt, response.getOccurredAt());
    }

    @Test
    @DisplayName("updateEntry — Deve manter commissionAmount informado manualmente e definir ruleSource MANUAL sem ruleId")
    void shouldUpdatePendingEntryWithExplicitCommissionAmount() {
        CommissionEntryEntity existing = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .collaboratorId(5L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(100L)
                .sourceItemId(500L)
                .status(CommissionEntryStatus.PENDING)
                .build();
        CollaboratorEntity collaborator = CollaboratorEntity.builder()
                .id(5L)
                .companyId(10L)
                .name("João")
                .build();

        CommissionEntryUpdateRequest request = CommissionEntryUpdateRequest.builder()
                .collaboratorId(5L)
                .itemDescription("Ajuste manual")
                .baseAmount(new BigDecimal("200.00"))
                .appliedPercentage(new BigDecimal("10.00"))
                .commissionAmount(new BigDecimal("45.00"))
                .occurredAt(LocalDateTime.of(2026, 11, 21, 10, 0))
                .build();

        when(commissionEntryRepository.findByIdAndCompanyId(900L, 10L)).thenReturn(Optional.of(existing));
        when(collaboratorRepository.findByIdAndCompanyIdAndStatusNot(5L, 10L, CollaboratorStatus.DELETED.name()))
                .thenReturn(Optional.of(collaborator));
        when(commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemIdAndIdNot(
                10L, CommissionSourceType.ORDER_ITEM, 500L, 900L)).thenReturn(false);
        when(commissionEntryRepository.save(any(CommissionEntryEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CommissionEntryResponse response = commissionService.updateEntry(900L, request, 10L);

        assertEquals(new BigDecimal("45.00"), response.getCommissionAmount());
        assertEquals(CommissionRuleSource.MANUAL, response.getRuleSource());
        assertNull(response.getRuleId());
    }

    @Test
    @DisplayName("updateEntry — Deve rejeitar edição quando lançamento não estiver PENDING")
    void shouldRejectEditingNonPendingEntry() {
        CommissionEntryEntity existing = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .status(CommissionEntryStatus.IN_STATEMENT)
                .statementId(50L)
                .build();
        CommissionEntryUpdateRequest request = CommissionEntryUpdateRequest.builder()
                .collaboratorId(5L)
                .itemDescription("Item")
                .baseAmount(new BigDecimal("100.00"))
                .appliedPercentage(new BigDecimal("10.00"))
                .occurredAt(LocalDateTime.now())
                .build();

        when(commissionEntryRepository.findByIdAndCompanyId(900L, 10L)).thenReturn(Optional.of(existing));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> commissionService.updateEntry(900L, request, 10L));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verify(commissionEntryRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateEntry — Deve rejeitar edição quando origem já possuir outro lançamento cadastrado")
    void shouldRejectEditingWhenDuplicateSourceItemExists() {
        CommissionEntryEntity existing = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(100L)
                .sourceItemId(500L)
                .status(CommissionEntryStatus.PENDING)
                .build();
        CollaboratorEntity collaborator = CollaboratorEntity.builder()
                .id(5L)
                .companyId(10L)
                .name("João")
                .build();

        CommissionEntryUpdateRequest request = CommissionEntryUpdateRequest.builder()
                .collaboratorId(5L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceItemId(999L)
                .itemDescription("Item")
                .baseAmount(new BigDecimal("100.00"))
                .appliedPercentage(new BigDecimal("10.00"))
                .occurredAt(LocalDateTime.now())
                .build();

        when(commissionEntryRepository.findByIdAndCompanyId(900L, 10L)).thenReturn(Optional.of(existing));
        when(collaboratorRepository.findByIdAndCompanyIdAndStatusNot(5L, 10L, CollaboratorStatus.DELETED.name()))
                .thenReturn(Optional.of(collaborator));
        when(commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemIdAndIdNot(
                10L, CommissionSourceType.ORDER_ITEM, 999L, 900L)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> commissionService.updateEntry(900L, request, 10L));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(commissionEntryRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve criar fechamento, aprovar gerando conta a pagar e permitir pagamento")
    void shouldCreateApproveAndPayStatement() {
        CollaboratorEntity collaborator = CollaboratorEntity.builder()
                .id(5L)
                .companyId(10L)
                .name("João")
                .build();
        CommissionEntryEntity entry = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .collaboratorId(5L)
                .collaboratorName("João")
                .baseAmount(new BigDecimal("200.00"))
                .appliedPercentage(new BigDecimal("15.00"))
                .commissionAmount(new BigDecimal("30.00"))
                .status(CommissionEntryStatus.PENDING)
                .occurredAt(LocalDateTime.of(2026, 11, 20, 14, 0))
                .build();

        CommissionStatementCreateRequest createRequest = CommissionStatementCreateRequest.builder()
                .collaboratorId(5L)
                .periodStart(LocalDate.of(2026, 11, 1))
                .periodEnd(LocalDate.of(2026, 11, 30))
                .dueDate(LocalDate.of(2026, 12, 5))
                .build();

        when(collaboratorRepository.findByIdAndCompanyIdAndStatusNot(5L, 10L, CollaboratorStatus.DELETED.name()))
                .thenReturn(Optional.of(collaborator));
        when(commissionEntryRepository.findByCompanyIdAndCollaboratorIdAndStatusAndStatementIdIsNullAndOccurredAtBetweenOrderByOccurredAtAscIdAsc(
                eq(10L), eq(5L), eq(CommissionEntryStatus.PENDING), any(), any()))
                .thenReturn(List.of(entry));
        when(commissionStatementRepository.save(any(CommissionStatementEntity.class))).thenAnswer(inv -> {
            CommissionStatementEntity st = inv.getArgument(0);
            if (st.getId() == null) {
                st.setId(50L);
            }
            return st;
        });
        when(commissionEntryRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        CommissionStatementResponse created = commissionService.createStatement(createRequest, 10L);

        assertEquals(50L, created.getId());
        assertEquals(CommissionStatementStatus.OPEN, created.getStatus());
        assertEquals(new BigDecimal("30.00"), created.getTotalCommissionAmount());
        assertEquals(CommissionEntryStatus.IN_STATEMENT, entry.getStatus());

        // Approve
        CommissionStatementEntity savedStatement = CommissionStatementEntity.builder()
                .id(50L)
                .companyId(10L)
                .collaboratorId(5L)
                .collaboratorName("João")
                .periodStart(LocalDate.of(2026, 11, 1))
                .periodEnd(LocalDate.of(2026, 11, 30))
                .dueDate(LocalDate.of(2026, 12, 5))
                .totalSalesAmount(new BigDecimal("200.00"))
                .totalCommissionAmount(new BigDecimal("30.00"))
                .status(CommissionStatementStatus.OPEN)
                .build();

        when(commissionStatementRepository.findByIdAndCompanyId(50L, 10L)).thenReturn(Optional.of(savedStatement));
        when(payableService.createPayable(eq(10L), any(PayableRequest.class)))
                .thenReturn(PayableResponse.builder().id(777L).build());
        when(commissionEntryRepository.findByStatementIdAndCompanyIdOrderByOccurredAtDescIdDesc(50L, 10L))
                .thenReturn(List.of(entry));

        CommissionStatementResponse approved = commissionService.approveStatement(50L, 10L);

        assertEquals(CommissionStatementStatus.APPROVED, approved.getStatus());
        assertEquals(777L, approved.getPayableId());
        assertEquals(CommissionEntryStatus.APPROVED, entry.getStatus());

        // Pay
        PayableTransactionRequest payRequest = new PayableTransactionRequest(
                new BigDecimal("30.00"), PaymentMethod.PIX, null, null, "Pgto"
        );
        commissionService.payStatement(50L, payRequest, 10L);
        verify(payableService).payPayable(10L, 777L, payRequest);
    }

    @Test
    @DisplayName("syncCommissionStatementAsPaid — Deve atualizar fechamento e lançamentos para PAID ao receber PayablePaidEvent de comissão")
    void shouldSyncCommissionStatementAsPaidOnPayablePaidEvent() {
        LocalDateTime paidAt = LocalDateTime.of(2026, 12, 2, 11, 30);
        PayablePaidEvent event = new PayablePaidEvent(10L, 777L, PayableOriginType.COMMISSION_STATEMENT, 50L, paidAt);

        CommissionStatementEntity statement = CommissionStatementEntity.builder()
                .id(50L)
                .companyId(10L)
                .payableId(777L)
                .status(CommissionStatementStatus.APPROVED)
                .build();
        CommissionEntryEntity entry = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .statementId(50L)
                .status(CommissionEntryStatus.APPROVED)
                .build();

        when(commissionStatementRepository.findByPayableIdAndCompanyId(777L, 10L)).thenReturn(Optional.of(statement));
        when(commissionEntryRepository.findByStatementIdAndCompanyIdOrderByOccurredAtDescIdDesc(50L, 10L))
                .thenReturn(List.of(entry));

        commissionService.syncCommissionStatementAsPaid(event);

        assertEquals(CommissionStatementStatus.PAID, statement.getStatus());
        assertEquals(paidAt, statement.getPaidAt());
        assertEquals(CommissionEntryStatus.PAID, entry.getStatus());
        verify(commissionStatementRepository).save(statement);
        verify(commissionEntryRepository).saveAll(List.of(entry));
    }

    @Test
    @DisplayName("syncCommissionStatementAsPaid — Deve ignorar evento quando origem não for COMMISSION_STATEMENT")
    void shouldIgnorePayablePaidEventWhenOriginIsNotCommissionStatement() {
        PayablePaidEvent event = new PayablePaidEvent(10L, 777L, PayableOriginType.MANUAL, null, LocalDateTime.now());

        commissionService.syncCommissionStatementAsPaid(event);

        verifyNoInteractions(commissionStatementRepository, commissionEntryRepository);
    }

    @Test
    @DisplayName("syncCommissionStatementAsPaid — Não deve salvar nada quando fechamento não for encontrado")
    void shouldDoNothingWhenStatementNotFoundForPayablePaidEvent() {
        PayablePaidEvent event = new PayablePaidEvent(10L, 777L, PayableOriginType.COMMISSION_STATEMENT, 50L, LocalDateTime.now());
        when(commissionStatementRepository.findByPayableIdAndCompanyId(777L, 10L)).thenReturn(Optional.empty());

        commissionService.syncCommissionStatementAsPaid(event);

        verify(commissionStatementRepository, never()).save(any());
        verifyNoInteractions(commissionEntryRepository);
    }

    @Test
    @DisplayName("Deve cancelar fechamento e liberar lançamentos de volta para PENDING")
    void shouldCancelStatementAndReleaseEntries() {
        CommissionStatementEntity statement = CommissionStatementEntity.builder()
                .id(50L)
                .companyId(10L)
                .payableId(777L)
                .status(CommissionStatementStatus.APPROVED)
                .build();
        CommissionEntryEntity entry = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .statementId(50L)
                .status(CommissionEntryStatus.APPROVED)
                .build();

        when(commissionStatementRepository.findByIdAndCompanyId(50L, 10L)).thenReturn(Optional.of(statement));
        when(commissionEntryRepository.findByStatementIdAndCompanyIdOrderByOccurredAtDescIdDesc(50L, 10L))
                .thenReturn(List.of(entry));

        commissionService.cancelStatement(50L, 10L);

        verify(payableService).deletePayable(10L, 777L);
        assertNull(entry.getStatementId());
        assertEquals(CommissionEntryStatus.PENDING, entry.getStatus());
        assertEquals(CommissionStatementStatus.CANCELED, statement.getStatus());
    }

    @Test
    @DisplayName("Deve impedir cancelamento de lançamento que já está em um fechamento")
    void shouldRejectCancelingNonPendingEntry() {
        CommissionEntryEntity entry = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .status(CommissionEntryStatus.IN_STATEMENT)
                .build();

        when(commissionEntryRepository.findByIdAndCompanyId(900L, 10L)).thenReturn(Optional.of(entry));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> commissionService.cancelEntry(900L, 10L));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
    }

    @Test
    @DisplayName("hasNonPendingEntriesForOrder — Deve verificar via exists se há comissão não pendente vinculada ao pedido")
    void shouldCheckHasNonPendingEntriesForOrder() {
        when(commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceDocumentIdAndStatusNot(
                10L, CommissionSourceType.ORDER_ITEM, 100L, CommissionEntryStatus.PENDING))
                .thenReturn(true);

        assertTrue(commissionService.hasNonPendingEntriesForOrder(100L, 10L));

        when(commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceDocumentIdAndStatusNot(
                10L, CommissionSourceType.ORDER_ITEM, 101L, CommissionEntryStatus.PENDING))
                .thenReturn(false);

        assertFalse(commissionService.hasNonPendingEntriesForOrder(101L, 10L));
        verify(commissionEntryRepository).existsByCompanyIdAndSourceTypeAndSourceDocumentIdAndStatusNot(
                10L, CommissionSourceType.ORDER_ITEM, 100L, CommissionEntryStatus.PENDING);
    }

    @Test
    @DisplayName("deleteEntriesForOrder — Deve excluir (DELETED) lançamentos pendentes do pedido com sucesso")
    void shouldDeletePendingEntriesForOrder() {
        CommissionEntryEntity entry1 = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(100L)
                .status(CommissionEntryStatus.PENDING)
                .build();
        CommissionEntryEntity entry2 = CommissionEntryEntity.builder()
                .id(901L)
                .companyId(10L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(100L)
                .status(CommissionEntryStatus.CANCELED)
                .build();

        when(commissionEntryRepository.findByCompanyIdAndSourceTypeAndSourceDocumentId(10L, CommissionSourceType.ORDER_ITEM, 100L))
                .thenReturn(List.of(entry1, entry2));

        commissionService.deleteEntriesForOrder(100L, 10L);

        assertEquals(CommissionEntryStatus.DELETED, entry1.getStatus());
        verify(commissionEntryRepository).saveAll(List.of(entry1));
    }

    @Test
    @DisplayName("deleteEntriesForOrder — Deve permitir exclusão quando pedido não possui lançamentos de comissão")
    void shouldAllowDeletingOrderWithNoCommissionEntries() {
        when(commissionEntryRepository.findByCompanyIdAndSourceTypeAndSourceDocumentId(10L, CommissionSourceType.ORDER_ITEM, 100L))
                .thenReturn(Collections.emptyList());

        commissionService.deleteEntriesForOrder(100L, 10L);

        verify(commissionEntryRepository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("deleteEntriesForOrder — Deve lançar 422 quando existir comissão em fechamento, aprovada ou paga")
    void shouldThrow422WhenDeletingOrderWithNonPendingOrStatementCommission() {
        CommissionEntryEntity pendingEntry = CommissionEntryEntity.builder()
                .id(900L)
                .companyId(10L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(100L)
                .status(CommissionEntryStatus.PENDING)
                .build();
        CommissionEntryEntity inStatementEntry = CommissionEntryEntity.builder()
                .id(901L)
                .companyId(10L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(100L)
                .statementId(50L)
                .status(CommissionEntryStatus.IN_STATEMENT)
                .build();

        when(commissionEntryRepository.findByCompanyIdAndSourceTypeAndSourceDocumentId(10L, CommissionSourceType.ORDER_ITEM, 100L))
                .thenReturn(List.of(pendingEntry, inStatementEntry));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> commissionService.deleteEntriesForOrder(100L, 10L));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        assertEquals(CommissionEntryStatus.PENDING, pendingEntry.getStatus());
        verify(commissionEntryRepository, never()).saveAll(anyList());
    }
}
