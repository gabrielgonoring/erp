package company.aura.erp.service;

import company.aura.erp.dto.checklist.*;
import company.aura.erp.entity.ChecklistTemplateEntity;
import company.aura.erp.entity.ChecklistTemplateItemEntity;
import company.aura.erp.entity.ChecklistTemplateStageEntity;
import company.aura.erp.enums.ChecklistTemplateStatus;
import company.aura.erp.mapper.ChecklistTemplateMapper;
import company.aura.erp.repository.ChecklistTemplateItemRepository;
import company.aura.erp.repository.ChecklistTemplateRepository;
import company.aura.erp.repository.ChecklistTemplateStageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChecklistTemplateService {

    private final ChecklistTemplateRepository checklistTemplateRepository;
    private final ChecklistTemplateStageRepository stageRepository;
    private final ChecklistTemplateItemRepository itemRepository;

    @Transactional(readOnly = true)
    public Page<ChecklistTemplateSummaryResponse> listSummarized(
            String search,
            List<ChecklistTemplateStatus> statuses,
            Long companyId,
            Pageable pageable
    ) {
        log.info("listSummarized() - START - companyId={}, search={}, statuses={}", companyId, search, statuses);

        String searchTerm = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
        List<ChecklistTemplateStatus> effectiveStatuses = resolveFilterStatuses(statuses);
        boolean hasStatuses = !effectiveStatuses.isEmpty();

        Page<ChecklistTemplateSummaryResponse> page = checklistTemplateRepository.searchSummarized(
                companyId,
                ChecklistTemplateStatus.DELETED,
                searchTerm,
                hasStatuses,
                effectiveStatuses,
                pageable
        );

        log.info("listSummarized() - END - companyId={}, totalElements={}, totalPages={}",
                companyId, page.getTotalElements(), page.getTotalPages());
        return page;
    }

    @Transactional(readOnly = true)
    public ChecklistTemplateResponse findById(Long templateId, Long companyId) {
        log.info("findById() - START - templateId={}, companyId={}", templateId, companyId);

        ChecklistTemplateEntity template = findNonDeletedTemplate(templateId, companyId);
        List<ChecklistTemplateStageEntity> stages = stageRepository.findByTemplateIdOrderByDisplayOrderAscIdAsc(template.getId());
        List<ChecklistTemplateItemEntity> items = findItemsByStages(stages);

        ChecklistTemplateResponse response = ChecklistTemplateMapper.fromEntity(template, stages, items);
        log.info("findById() - END - templateId={}, companyId={}", response.getId(), companyId);
        return response;
    }

    @Transactional
    public ChecklistTemplateResponse create(ChecklistTemplateCreateRequest request, Long companyId) {
        log.info("create() - START - companyId={}, name={}", companyId, request.getName());

        ChecklistTemplateEntity template = ChecklistTemplateMapper.toEntity(request, companyId);
        ChecklistTemplateEntity savedTemplate = checklistTemplateRepository.save(template);

        List<ChecklistTemplateStageEntity> savedStages = new ArrayList<>();
        List<ChecklistTemplateItemEntity> savedItems = new ArrayList<>();
        saveStagesAndItems(request.getStages(), savedTemplate.getId(), savedStages, savedItems);

        ChecklistTemplateResponse response = ChecklistTemplateMapper.fromEntity(savedTemplate, savedStages, savedItems);
        log.info("create() - END - templateId={}, companyId={}", response.getId(), companyId);
        return response;
    }

    @Transactional
    public ChecklistTemplateResponse update(Long templateId, ChecklistTemplateUpdateRequest request, Long companyId) {
        log.info("update() - START - templateId={}, companyId={}", templateId, companyId);

        ChecklistTemplateEntity template = findNonDeletedTemplate(templateId, companyId);
        validateStatusForUpdate(request.getStatus());

        template.setName(request.getName().trim());
        template.setDescription(normalizeOptionalText(request.getDescription()));
        if (request.getStatus() != null) {
            template.setStatus(request.getStatus());
        }

        ChecklistTemplateEntity savedTemplate = checklistTemplateRepository.save(template);
        deleteExistingStagesAndItems(savedTemplate.getId());

        List<ChecklistTemplateStageEntity> savedStages = new ArrayList<>();
        List<ChecklistTemplateItemEntity> savedItems = new ArrayList<>();
        saveStagesAndItems(request.getStages(), savedTemplate.getId(), savedStages, savedItems);

        ChecklistTemplateResponse response = ChecklistTemplateMapper.fromEntity(savedTemplate, savedStages, savedItems);
        log.info("update() - END - templateId={}, companyId={}", response.getId(), companyId);
        return response;
    }

    @Transactional
    public void delete(Long templateId, Long companyId) {
        log.info("delete() - START - templateId={}, companyId={}", templateId, companyId);

        ChecklistTemplateEntity template = findNonDeletedTemplate(templateId, companyId);
        template.setStatus(ChecklistTemplateStatus.DELETED);
        checklistTemplateRepository.save(template);

        log.info("delete() - END - templateId={}, companyId={}", templateId, companyId);
    }

    @Transactional(readOnly = true)
    public ChecklistTemplateResponse findActiveTemplateWithStructure(Long templateId, Long companyId) {
        ChecklistTemplateEntity template = findNonDeletedTemplate(templateId, companyId);
        if (template.getStatus() != ChecklistTemplateStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "O template de checklist '" + template.getName() + "' está inativo e não pode ser aplicado.");
        }

        List<ChecklistTemplateStageEntity> stages = stageRepository.findByTemplateIdOrderByDisplayOrderAscIdAsc(template.getId());
        List<ChecklistTemplateItemEntity> items = findItemsByStages(stages);
        return ChecklistTemplateMapper.fromEntity(template, stages, items);
    }

    private ChecklistTemplateEntity findNonDeletedTemplate(Long templateId, Long companyId) {
        return checklistTemplateRepository.findByIdAndCompanyIdAndStatusNot(templateId, companyId, ChecklistTemplateStatus.DELETED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Template de checklist não encontrado com ID: " + templateId));
    }

    private List<ChecklistTemplateStatus> resolveFilterStatuses(List<ChecklistTemplateStatus> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return List.of(ChecklistTemplateStatus.ACTIVE, ChecklistTemplateStatus.INACTIVE);
        }
        return statuses.stream()
                .filter(status -> status != ChecklistTemplateStatus.DELETED)
                .toList();
    }

    private void validateStatusForUpdate(ChecklistTemplateStatus status) {
        if (status == ChecklistTemplateStatus.DELETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Para excluir um template de checklist, utilize o endpoint de exclusão.");
        }
    }

    private List<ChecklistTemplateItemEntity> findItemsByStages(List<ChecklistTemplateStageEntity> stages) {
        if (stages.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> stageIds = stages.stream()
                .map(ChecklistTemplateStageEntity::getId)
                .toList();
        return itemRepository.findByStageIdInOrderByDisplayOrderAscIdAsc(stageIds);
    }

    private void deleteExistingStagesAndItems(Long templateId) {
        List<ChecklistTemplateStageEntity> existingStages = stageRepository.findByTemplateIdOrderByDisplayOrderAscIdAsc(templateId);
        if (!existingStages.isEmpty()) {
            List<Long> stageIds = existingStages.stream()
                    .map(ChecklistTemplateStageEntity::getId)
                    .toList();
            itemRepository.deleteByStageIdIn(stageIds);
            stageRepository.deleteByTemplateId(templateId);
        }
    }

    private void saveStagesAndItems(
            List<ChecklistTemplateStageRequest> stageRequests,
            Long templateId,
            List<ChecklistTemplateStageEntity> savedStages,
            List<ChecklistTemplateItemEntity> savedItems
    ) {
        for (int index = 0; index < stageRequests.size(); index++) {
            ChecklistTemplateStageRequest stageRequest = stageRequests.get(index);
            ChecklistTemplateStageEntity stage = ChecklistTemplateMapper.toStageEntity(stageRequest, templateId, index + 1);
            ChecklistTemplateStageEntity savedStage = stageRepository.save(stage);
            savedStages.add(savedStage);
            saveStageItems(stageRequest.getItems(), savedStage.getId(), savedItems);
        }
    }

    private void saveStageItems(
            List<ChecklistTemplateItemRequest> itemRequests,
            Long stageId,
            List<ChecklistTemplateItemEntity> savedItems
    ) {
        List<ChecklistTemplateItemEntity> toSave = new ArrayList<>();
        for (int index = 0; index < itemRequests.size(); index++) {
            toSave.add(ChecklistTemplateMapper.toItemEntity(itemRequests.get(index), stageId, index + 1));
        }
        savedItems.addAll(itemRepository.saveAll(toSave));
    }

    private String normalizeOptionalText(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }
}
