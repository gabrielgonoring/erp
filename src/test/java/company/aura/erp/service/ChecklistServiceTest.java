package company.aura.erp.service;

import company.aura.erp.dto.checklist.*;
import company.aura.erp.entity.ChecklistInstanceEntity;
import company.aura.erp.entity.ChecklistInstanceItemEntity;
import company.aura.erp.entity.ChecklistInstanceStageEntity;
import company.aura.erp.enums.ChecklistInstanceStatus;
import company.aura.erp.enums.ChecklistItemStatus;
import company.aura.erp.enums.ChecklistTargetType;
import company.aura.erp.enums.ChecklistTemplateStatus;
import company.aura.erp.repository.ChecklistInstanceItemRepository;
import company.aura.erp.repository.ChecklistInstanceRepository;
import company.aura.erp.repository.ChecklistInstanceStageRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChecklistServiceTest {

    private static final Long COMPANY_ID = 1L;
    private static final Long TARGET_ID = 100L;
    private static final Long TEMPLATE_ID = 10L;
    private static final Long INSTANCE_ID = 20L;

    @Mock
    private ChecklistTemplateService checklistTemplateService;

    @Mock
    private ChecklistInstanceRepository instanceRepository;

    @Mock
    private ChecklistInstanceStageRepository stageRepository;

    @Mock
    private ChecklistInstanceItemRepository itemRepository;

    @InjectMocks
    private ChecklistService checklistService;

    @Test
    @DisplayName("Deve aplicar lista de templates deduplicando IDs repetidos")
    void applyTemplatesDeduplicatesIds() {
        ChecklistTemplateResponse templateResponse = ChecklistTemplateResponse.builder()
                .id(TEMPLATE_ID)
                .name("Checklist Notebook")
                .status(ChecklistTemplateStatus.ACTIVE)
                .stages(List.of(
                        ChecklistTemplateStageResponse.builder()
                                .id(1L)
                                .name("Entrada")
                                .displayOrder(1)
                                .items(List.of(
                                        ChecklistTemplateItemResponse.builder().id(1L).title("Carregador").displayOrder(1).build()
                                ))
                                .build()
                ))
                .build();

        when(instanceRepository.existsByCompanyIdAndTargetTypeAndTargetIdAndTemplateIdAndStatus(
                COMPANY_ID, ChecklistTargetType.SERVICE_ORDER, TARGET_ID, TEMPLATE_ID, ChecklistInstanceStatus.ACTIVE
        )).thenReturn(false);
        when(checklistTemplateService.findActiveTemplateWithStructure(TEMPLATE_ID, COMPANY_ID)).thenReturn(templateResponse);
        when(instanceRepository.save(any(ChecklistInstanceEntity.class))).thenAnswer(inv -> {
            ChecklistInstanceEntity entity = inv.getArgument(0);
            entity.setId(INSTANCE_ID);
            return entity;
        });
        when(stageRepository.save(any(ChecklistInstanceStageEntity.class))).thenAnswer(inv -> {
            ChecklistInstanceStageEntity stage = inv.getArgument(0);
            stage.setId(200L);
            return stage;
        });
        when(itemRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        List<ChecklistInstanceResponse> responses = checklistService.applyTemplates(
                ChecklistTargetType.SERVICE_ORDER,
                TARGET_ID,
                Arrays.asList(TEMPLATE_ID, TEMPLATE_ID, null),
                COMPANY_ID
        );

        assertEquals(1, responses.size());
        assertEquals(1, responses.get(0).getPendingItems());
        verify(instanceRepository, times(1)).save(any(ChecklistInstanceEntity.class));
    }

    @Test
    @DisplayName("Deve lançar UNPROCESSABLE_ENTITY ao tentar aplicar o mesmo template ativo duas vezes")
    void applyTemplateThrowsWhenAlreadyApplied() {
        when(instanceRepository.existsByCompanyIdAndTargetTypeAndTargetIdAndTemplateIdAndStatus(
                COMPANY_ID, ChecklistTargetType.SERVICE_ORDER, TARGET_ID, TEMPLATE_ID, ChecklistInstanceStatus.ACTIVE
        )).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> checklistService.applyTemplate(ChecklistTargetType.SERVICE_ORDER, TARGET_ID, TEMPLATE_ID, COMPANY_ID));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verify(instanceRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve atualizar status checked dos itens e recalcular contadores de progresso")
    void checkItemsUpdatesStatusAndCounts() {
        ChecklistInstanceEntity instance = ChecklistInstanceEntity.builder()
                .id(INSTANCE_ID)
                .companyId(COMPANY_ID)
                .templateId(TEMPLATE_ID)
                .templateName("Checklist")
                .targetType(ChecklistTargetType.SERVICE_ORDER)
                .targetId(TARGET_ID)
                .status(ChecklistInstanceStatus.ACTIVE)
                .build();

        ChecklistInstanceStageEntity stage = ChecklistInstanceStageEntity.builder()
                .id(200L)
                .instanceId(INSTANCE_ID)
                .name("Execução")
                .displayOrder(1)
                .build();

        ChecklistInstanceItemEntity item1 = ChecklistInstanceItemEntity.builder()
                .id(301L).stageId(200L).title("Item 1").displayOrder(1).checked(ChecklistItemStatus.PENDING).build();
        ChecklistInstanceItemEntity item2 = ChecklistInstanceItemEntity.builder()
                .id(302L).stageId(200L).title("Item 2").displayOrder(2).checked(ChecklistItemStatus.PENDING).build();
        ChecklistInstanceItemEntity item3 = ChecklistInstanceItemEntity.builder()
                .id(303L).stageId(200L).title("Item 3").displayOrder(3).checked(ChecklistItemStatus.PENDING).build();

        ChecklistItemsCheckRequest request = ChecklistItemsCheckRequest.builder()
                .items(List.of(
                        ChecklistItemCheckRequest.builder().itemId(301L).checked(ChecklistItemStatus.COMPLETED).build(),
                        ChecklistItemCheckRequest.builder().itemId(302L).checked(ChecklistItemStatus.FAILED).build(),
                        ChecklistItemCheckRequest.builder().itemId(303L).checked(ChecklistItemStatus.NOT_APPLICABLE).build()
                ))
                .build();

        when(instanceRepository.findByIdAndCompanyIdAndTargetTypeAndTargetIdAndStatus(
                INSTANCE_ID, COMPANY_ID, ChecklistTargetType.SERVICE_ORDER, TARGET_ID, ChecklistInstanceStatus.ACTIVE
        )).thenReturn(Optional.of(instance));
        when(stageRepository.findByInstanceIdInOrderByDisplayOrderAscIdAsc(List.of(INSTANCE_ID))).thenReturn(List.of(stage));
        when(itemRepository.findByStageIdInOrderByDisplayOrderAscIdAsc(List.of(200L))).thenReturn(List.of(item1, item2, item3));

        ChecklistInstanceResponse response = checklistService.checkItems(
                ChecklistTargetType.SERVICE_ORDER, TARGET_ID, INSTANCE_ID, request, COMPANY_ID
        );

        assertEquals(3, response.getTotalItems());
        assertEquals(1, response.getCompletedItems());
        assertEquals(1, response.getFailedItems());
        assertEquals(1, response.getNotApplicableItems());
        assertEquals(0, response.getPendingItems());
        verify(itemRepository).saveAll(anyList());
    }

    @Test
    @DisplayName("Deve lançar BAD_REQUEST quando requisição contiver itemId duplicado")
    void checkItemsThrowsWhenDuplicateItemId() {
        ChecklistInstanceEntity instance = ChecklistInstanceEntity.builder()
                .id(INSTANCE_ID).companyId(COMPANY_ID).targetType(ChecklistTargetType.SERVICE_ORDER)
                .targetId(TARGET_ID).status(ChecklistInstanceStatus.ACTIVE).build();
        ChecklistInstanceStageEntity stage = ChecklistInstanceStageEntity.builder()
                .id(200L).instanceId(INSTANCE_ID).name("Etapa").displayOrder(1).build();
        ChecklistInstanceItemEntity item1 = ChecklistInstanceItemEntity.builder()
                .id(301L).stageId(200L).title("Item 1").displayOrder(1).checked(ChecklistItemStatus.PENDING).build();

        ChecklistItemsCheckRequest request = ChecklistItemsCheckRequest.builder()
                .items(List.of(
                        ChecklistItemCheckRequest.builder().itemId(301L).checked(ChecklistItemStatus.COMPLETED).build(),
                        ChecklistItemCheckRequest.builder().itemId(301L).checked(ChecklistItemStatus.PENDING).build()
                ))
                .build();

        when(instanceRepository.findByIdAndCompanyIdAndTargetTypeAndTargetIdAndStatus(
                INSTANCE_ID, COMPANY_ID, ChecklistTargetType.SERVICE_ORDER, TARGET_ID, ChecklistInstanceStatus.ACTIVE
        )).thenReturn(Optional.of(instance));
        when(stageRepository.findByInstanceIdInOrderByDisplayOrderAscIdAsc(List.of(INSTANCE_ID))).thenReturn(List.of(stage));
        when(itemRepository.findByStageIdInOrderByDisplayOrderAscIdAsc(List.of(200L))).thenReturn(List.of(item1));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> checklistService.checkItems(ChecklistTargetType.SERVICE_ORDER, TARGET_ID, INSTANCE_ID, request, COMPANY_ID));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(itemRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("Deve cancelar instância de checklist mesmo com itens respondidos")
    void removeInstanceCancelsChecklist() {
        ChecklistInstanceEntity instance = ChecklistInstanceEntity.builder()
                .id(INSTANCE_ID)
                .companyId(COMPANY_ID)
                .targetType(ChecklistTargetType.SERVICE_ORDER)
                .targetId(TARGET_ID)
                .status(ChecklistInstanceStatus.ACTIVE)
                .build();

        when(instanceRepository.findByIdAndCompanyIdAndTargetTypeAndTargetIdAndStatus(
                INSTANCE_ID, COMPANY_ID, ChecklistTargetType.SERVICE_ORDER, TARGET_ID, ChecklistInstanceStatus.ACTIVE
        )).thenReturn(Optional.of(instance));

        checklistService.removeInstance(ChecklistTargetType.SERVICE_ORDER, TARGET_ID, INSTANCE_ID, COMPANY_ID);

        assertEquals(ChecklistInstanceStatus.CANCELED, instance.getStatus());
        verify(instanceRepository).save(instance);
    }
}
