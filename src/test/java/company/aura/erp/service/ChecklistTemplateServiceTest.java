package company.aura.erp.service;

import company.aura.erp.dto.checklist.*;
import company.aura.erp.entity.ChecklistTemplateEntity;
import company.aura.erp.entity.ChecklistTemplateItemEntity;
import company.aura.erp.entity.ChecklistTemplateStageEntity;
import company.aura.erp.enums.ChecklistTemplateStatus;
import company.aura.erp.repository.ChecklistTemplateItemRepository;
import company.aura.erp.repository.ChecklistTemplateRepository;
import company.aura.erp.repository.ChecklistTemplateStageRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChecklistTemplateServiceTest {

    private static final Long COMPANY_ID = 1L;
    private static final Long TEMPLATE_ID = 10L;

    @Mock
    private ChecklistTemplateRepository checklistTemplateRepository;

    @Mock
    private ChecklistTemplateStageRepository stageRepository;

    @Mock
    private ChecklistTemplateItemRepository itemRepository;

    @InjectMocks
    private ChecklistTemplateService checklistTemplateService;

    @Test
    @DisplayName("Deve criar template de checklist com etapas e itens usando ordem automática quando não informada")
    void createSuccessWithDefaultDisplayOrder() {
        ChecklistTemplateCreateRequest request = ChecklistTemplateCreateRequest.builder()
                .name("Checklist Celular")
                .description("Conferência padrão")
                .stages(List.of(
                        ChecklistTemplateStageRequest.builder()
                                .name("Antes da execução")
                                .items(List.of(
                                        ChecklistTemplateItemRequest.builder().title("Tela sem trincos").build(),
                                        ChecklistTemplateItemRequest.builder().title("Liga normalmente").build()
                                ))
                                .build()
                ))
                .build();

        when(checklistTemplateRepository.save(any(ChecklistTemplateEntity.class))).thenAnswer(inv -> {
            ChecklistTemplateEntity entity = inv.getArgument(0);
            entity.setId(TEMPLATE_ID);
            return entity;
        });
        when(stageRepository.save(any(ChecklistTemplateStageEntity.class))).thenAnswer(inv -> {
            ChecklistTemplateStageEntity stage = inv.getArgument(0);
            stage.setId(100L);
            return stage;
        });
        when(itemRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<ChecklistTemplateItemEntity> items = inv.getArgument(0);
            for (int i = 0; i < items.size(); i++) {
                items.get(i).setId(1000L + i);
            }
            return items;
        });

        ChecklistTemplateResponse response = checklistTemplateService.create(request, COMPANY_ID);

        assertNotNull(response);
        assertEquals(TEMPLATE_ID, response.getId());
        assertEquals(ChecklistTemplateStatus.ACTIVE, response.getStatus());
        assertEquals(1, response.getStages().size());
        assertEquals(1, response.getStages().get(0).getDisplayOrder());
        assertEquals(2, response.getStages().get(0).getItems().size());
        assertEquals(1, response.getStages().get(0).getItems().get(0).getDisplayOrder());
        assertEquals(2, response.getStages().get(0).getItems().get(1).getDisplayOrder());
    }

    @Test
    @DisplayName("Deve atualizar template permitindo alternar status para INACTIVE")
    void updateSuccessToInactive() {
        ChecklistTemplateEntity existing = ChecklistTemplateEntity.builder()
                .id(TEMPLATE_ID)
                .companyId(COMPANY_ID)
                .name("Antigo")
                .status(ChecklistTemplateStatus.ACTIVE)
                .build();

        ChecklistTemplateUpdateRequest request = ChecklistTemplateUpdateRequest.builder()
                .name("Atualizado")
                .status(ChecklistTemplateStatus.INACTIVE)
                .stages(List.of(
                        ChecklistTemplateStageRequest.builder()
                                .name("Entrega")
                                .displayOrder(1)
                                .items(List.of(
                                        ChecklistTemplateItemRequest.builder().title("Teste final").displayOrder(1).build()
                                ))
                                .build()
                ))
                .build();

        when(checklistTemplateRepository.findByIdAndCompanyIdAndStatusNot(TEMPLATE_ID, COMPANY_ID, ChecklistTemplateStatus.DELETED))
                .thenReturn(Optional.of(existing));
        when(checklistTemplateRepository.save(any(ChecklistTemplateEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stageRepository.findByTemplateIdOrderByDisplayOrderAscIdAsc(TEMPLATE_ID)).thenReturn(List.of(
                ChecklistTemplateStageEntity.builder().id(50L).templateId(TEMPLATE_ID).name("Antiga").displayOrder(1).build()
        ));
        when(stageRepository.save(any(ChecklistTemplateStageEntity.class))).thenAnswer(inv -> {
            ChecklistTemplateStageEntity stage = inv.getArgument(0);
            stage.setId(51L);
            return stage;
        });
        when(itemRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        ChecklistTemplateResponse response = checklistTemplateService.update(TEMPLATE_ID, request, COMPANY_ID);

        assertEquals("Atualizado", response.getName());
        assertEquals(ChecklistTemplateStatus.INACTIVE, response.getStatus());
        verify(itemRepository).deleteByStageIdIn(List.of(50L));
        verify(stageRepository).deleteByTemplateId(TEMPLATE_ID);
    }

    @Test
    @DisplayName("Deve lançar BAD_REQUEST ao tentar definir status DELETED via atualização")
    void updateThrowsBadRequestWhenStatusIsDeleted() {
        ChecklistTemplateEntity existing = ChecklistTemplateEntity.builder()
                .id(TEMPLATE_ID)
                .companyId(COMPANY_ID)
                .name("Template")
                .status(ChecklistTemplateStatus.ACTIVE)
                .build();

        ChecklistTemplateUpdateRequest request = ChecklistTemplateUpdateRequest.builder()
                .name("Template")
                .status(ChecklistTemplateStatus.DELETED)
                .stages(List.of(
                        ChecklistTemplateStageRequest.builder()
                                .name("Etapa")
                                .items(List.of(ChecklistTemplateItemRequest.builder().title("Item").build()))
                                .build()
                ))
                .build();

        when(checklistTemplateRepository.findByIdAndCompanyIdAndStatusNot(TEMPLATE_ID, COMPANY_ID, ChecklistTemplateStatus.DELETED))
                .thenReturn(Optional.of(existing));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> checklistTemplateService.update(TEMPLATE_ID, request, COMPANY_ID));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(checklistTemplateRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar BAD_REQUEST ao buscar estrutura ativa de template inativo")
    void findActiveTemplateThrowsWhenInactive() {
        ChecklistTemplateEntity inactive = ChecklistTemplateEntity.builder()
                .id(TEMPLATE_ID)
                .companyId(COMPANY_ID)
                .name("Inativo")
                .status(ChecklistTemplateStatus.INACTIVE)
                .build();

        when(checklistTemplateRepository.findByIdAndCompanyIdAndStatusNot(TEMPLATE_ID, COMPANY_ID, ChecklistTemplateStatus.DELETED))
                .thenReturn(Optional.of(inactive));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> checklistTemplateService.findActiveTemplateWithStructure(TEMPLATE_ID, COMPANY_ID));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    @DisplayName("Deve realizar soft delete marcando template como DELETED")
    void deleteSuccessSoftDelete() {
        ChecklistTemplateEntity existing = ChecklistTemplateEntity.builder()
                .id(TEMPLATE_ID)
                .companyId(COMPANY_ID)
                .name("Template")
                .status(ChecklistTemplateStatus.ACTIVE)
                .build();

        when(checklistTemplateRepository.findByIdAndCompanyIdAndStatusNot(TEMPLATE_ID, COMPANY_ID, ChecklistTemplateStatus.DELETED))
                .thenReturn(Optional.of(existing));

        checklistTemplateService.delete(TEMPLATE_ID, COMPANY_ID);

        assertEquals(ChecklistTemplateStatus.DELETED, existing.getStatus());
        verify(checklistTemplateRepository).save(existing);
    }

    @Test
    @DisplayName("Deve listar templates paginados filtrando por padrão ACTIVE e INACTIVE")
    void listSummarizedDefaultsToActiveAndInactive() {
        PageRequest pageable = PageRequest.of(0, 20);
        ChecklistTemplateSummaryResponse summary = ChecklistTemplateSummaryResponse.builder()
                .id(TEMPLATE_ID)
                .name("Checklist")
                .status(ChecklistTemplateStatus.ACTIVE)
                .stagesCount(1L)
                .itemsCount(2L)
                .build();
        Page<ChecklistTemplateSummaryResponse> expectedPage = new PageImpl<>(List.of(summary), pageable, 1);

        when(checklistTemplateRepository.searchSummarized(
                COMPANY_ID,
                ChecklistTemplateStatus.DELETED,
                "Check",
                true,
                List.of(ChecklistTemplateStatus.ACTIVE, ChecklistTemplateStatus.INACTIVE),
                pageable
        )).thenReturn(expectedPage);

        Page<ChecklistTemplateSummaryResponse> result = checklistTemplateService.listSummarized(" Check ", null, COMPANY_ID, pageable);

        assertEquals(1, result.getTotalElements());
    }
}
