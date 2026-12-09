package company.aura.erp.service;

import company.aura.erp.dto.catalog.CatalogCategoryResponse;
import company.aura.erp.dto.catalog.CatalogItemResponse;
import company.aura.erp.dto.collaborator.CollaboratorResponse;
import company.aura.erp.dto.commission.CommissionEntryCreateRequest;
import company.aura.erp.dto.commission.CommissionEntryResponse;
import company.aura.erp.entity.CommissionEntryEntity;
import company.aura.erp.entity.CommissionRuleEntity;
import company.aura.erp.enums.*;
import company.aura.erp.repository.CommissionEntryRepository;
import company.aura.erp.repository.CommissionRuleRepository;
import company.aura.erp.repository.CommissionStatementRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommissionServiceCreateEntryTest {

    @Mock
    private CommissionRuleRepository commissionRuleRepository;
    @Mock
    private CommissionStatementRepository commissionStatementRepository;
    @Mock
    private CommissionEntryRepository commissionEntryRepository;
    @Mock
    private CollaboratorService collaboratorService;
    @Mock
    private CatalogItemService catalogItemService;
    @Mock
    private CatalogCategoryService categoryService;
    @Mock
    private PayableService payableService;

    @InjectMocks
    private CommissionService commissionService;

    @Test
    @DisplayName("createEntry — Deve criar lançamento manual quando sourceType não for informado e calcular commissionAmount")
    void shouldCreateManualEntryWhenSourceTypeIsOmitted() {
        Long companyId = 10L;
        LocalDateTime occurredAt = LocalDateTime.of(2026, 12, 1, 15, 0);

        CollaboratorResponse collaborator = CollaboratorResponse.builder()
                .id(5L)
                .name("João")
                .build();

        CommissionEntryCreateRequest request = CommissionEntryCreateRequest.builder()
                .collaboratorId(5L)
                .itemDescription("  Comissão avulsa  ")
                .baseAmount(new BigDecimal("250.00"))
                .appliedPercentage(new BigDecimal("12.50"))
                .occurredAt(occurredAt)
                .build();

        when(collaboratorService.findById(5L, companyId)).thenReturn(collaborator);
        when(commissionEntryRepository.save(any(CommissionEntryEntity.class))).thenAnswer(inv -> {
            CommissionEntryEntity entity = inv.getArgument(0);
            entity.setId(100L);
            return entity;
        });

        CommissionEntryResponse response = commissionService.createEntry(request, companyId);

        assertEquals(100L, response.getId());
        assertEquals(companyId, response.getCompanyId());
        assertEquals(5L, response.getCollaboratorId());
        assertEquals("João", response.getCollaboratorName());
        assertEquals(CommissionSourceType.MANUAL, response.getSourceType());
        assertNull(response.getSourceDocumentId());
        assertNull(response.getSourceItemId());
        assertEquals("Comissão avulsa", response.getItemDescription());
        assertEquals(new BigDecimal("250.00"), response.getBaseAmount());
        assertEquals(new BigDecimal("12.50"), response.getAppliedPercentage());
        assertEquals(new BigDecimal("31.25"), response.getCommissionAmount());
        assertEquals(CommissionRuleSource.MANUAL, response.getRuleSource());
        assertEquals(CommissionEntryStatus.PENDING, response.getStatus());
        assertEquals(occurredAt, response.getOccurredAt());
    }

    @Test
    @DisplayName("createEntry — Deve criar lançamento vinculado a origem resolvendo categoria pelo item e ruleSource pela regra")
    void shouldCreateLinkedEntryResolvingCategoryAndRuleSource() {
        Long companyId = 10L;
        LocalDateTime occurredAt = LocalDateTime.of(2026, 12, 1, 16, 0);

        CollaboratorResponse collaborator = CollaboratorResponse.builder()
                .id(8L)
                .name("Maria")
                .build();
        CatalogItemResponse catalogItem = CatalogItemResponse.builder()
                .id(77L)
                .categoryId(3L)
                .build();
        CommissionRuleEntity rule = CommissionRuleEntity.builder()
                .id(2L)
                .companyId(companyId)
                .collaboratorId(8L)
                .categoryId(3L)
                .status(CommissionRuleStatus.ACTIVE)
                .build();

        CommissionEntryCreateRequest request = CommissionEntryCreateRequest.builder()
                .collaboratorId(8L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(200L)
                .sourceItemId(500L)
                .catalogItemId(77L)
                .itemDescription("Corte Premium")
                .baseAmount(new BigDecimal("300.00"))
                .appliedPercentage(new BigDecimal("15.00"))
                .commissionAmount(new BigDecimal("50.00"))
                .ruleId(2L)
                .occurredAt(occurredAt)
                .build();

        when(collaboratorService.findById(8L, companyId)).thenReturn(collaborator);
        when(commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemId(
                companyId, CommissionSourceType.ORDER_ITEM, 500L)).thenReturn(false);
        when(catalogItemService.findById(77L, companyId)).thenReturn(catalogItem);
        when(commissionRuleRepository.findByIdAndCompanyIdAndStatusNot(2L, companyId, CommissionRuleStatus.DELETED))
                .thenReturn(Optional.of(rule));
        when(commissionEntryRepository.save(any(CommissionEntryEntity.class))).thenAnswer(inv -> {
            CommissionEntryEntity entity = inv.getArgument(0);
            entity.setId(101L);
            return entity;
        });

        CommissionEntryResponse response = commissionService.createEntry(request, companyId);

        assertEquals(101L, response.getId());
        assertEquals(CommissionSourceType.ORDER_ITEM, response.getSourceType());
        assertEquals(200L, response.getSourceDocumentId());
        assertEquals(500L, response.getSourceItemId());
        assertEquals(77L, response.getCatalogItemId());
        assertEquals(3L, response.getCategoryId());
        assertEquals(new BigDecimal("50.00"), response.getCommissionAmount());
        assertEquals(2L, response.getRuleId());
        assertEquals(CommissionRuleSource.COLLABORATOR_CATEGORY, response.getRuleSource());
    }

    @Test
    @DisplayName("createEntry — Deve validar categoria informada explicitamente")
    void shouldValidateExplicitCategoryId() {
        Long companyId = 10L;
        CollaboratorResponse collaborator = CollaboratorResponse.builder().id(5L).name("João").build();

        CommissionEntryCreateRequest request = CommissionEntryCreateRequest.builder()
                .collaboratorId(5L)
                .categoryId(4L)
                .itemDescription("Serviço")
                .baseAmount(new BigDecimal("100.00"))
                .appliedPercentage(new BigDecimal("10.00"))
                .occurredAt(LocalDateTime.now())
                .build();

        when(collaboratorService.findById(5L, companyId)).thenReturn(collaborator);
        when(categoryService.findById(4L, companyId)).thenReturn(CatalogCategoryResponse.builder().id(4L).build());
        when(commissionEntryRepository.save(any(CommissionEntryEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CommissionEntryResponse response = commissionService.createEntry(request, companyId);

        assertEquals(4L, response.getCategoryId());
        verify(categoryService).findById(4L, companyId);
    }

    @Test
    @DisplayName("createEntry — Deve lançar 400 quando origem não for MANUAL e faltar sourceDocumentId ou sourceItemId")
    void shouldRejectNonManualEntryWithoutSourceIds() {
        Long companyId = 10L;
        CollaboratorResponse collaborator = CollaboratorResponse.builder().id(5L).name("João").build();

        CommissionEntryCreateRequest request = CommissionEntryCreateRequest.builder()
                .collaboratorId(5L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .itemDescription("Item")
                .baseAmount(new BigDecimal("100.00"))
                .appliedPercentage(new BigDecimal("10.00"))
                .occurredAt(LocalDateTime.now())
                .build();

        when(collaboratorService.findById(5L, companyId)).thenReturn(collaborator);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> commissionService.createEntry(request, companyId));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(commissionEntryRepository, never()).save(any());
    }

    @Test
    @DisplayName("createEntry — Deve lançar 409 quando origem já possuir lançamento cadastrado")
    void shouldRejectDuplicateSourceItem() {
        Long companyId = 10L;
        CollaboratorResponse collaborator = CollaboratorResponse.builder().id(5L).name("João").build();

        CommissionEntryCreateRequest request = CommissionEntryCreateRequest.builder()
                .collaboratorId(5L)
                .sourceType(CommissionSourceType.ORDER_ITEM)
                .sourceDocumentId(100L)
                .sourceItemId(500L)
                .itemDescription("Item")
                .baseAmount(new BigDecimal("100.00"))
                .appliedPercentage(new BigDecimal("10.00"))
                .occurredAt(LocalDateTime.now())
                .build();

        when(collaboratorService.findById(5L, companyId)).thenReturn(collaborator);
        when(commissionEntryRepository.existsByCompanyIdAndSourceTypeAndSourceItemId(
                companyId, CommissionSourceType.ORDER_ITEM, 500L)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> commissionService.createEntry(request, companyId));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(commissionEntryRepository, never()).save(any());
    }
}
