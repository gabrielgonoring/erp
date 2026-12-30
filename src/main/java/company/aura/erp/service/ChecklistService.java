package company.aura.erp.service;

import company.aura.erp.dto.checklist.*;
import company.aura.erp.entity.ChecklistInstanceEntity;
import company.aura.erp.entity.ChecklistInstanceItemEntity;
import company.aura.erp.entity.ChecklistInstanceStageEntity;
import company.aura.erp.enums.ChecklistInstanceStatus;
import company.aura.erp.enums.ChecklistItemStatus;
import company.aura.erp.enums.ChecklistTargetType;
import company.aura.erp.mapper.ChecklistInstanceMapper;
import company.aura.erp.repository.ChecklistInstanceItemRepository;
import company.aura.erp.repository.ChecklistInstanceRepository;
import company.aura.erp.repository.ChecklistInstanceStageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChecklistService {

    private final ChecklistTemplateService checklistTemplateService;
    private final ChecklistInstanceRepository instanceRepository;
    private final ChecklistInstanceStageRepository stageRepository;
    private final ChecklistInstanceItemRepository itemRepository;

    @Transactional
    public List<ChecklistInstanceResponse> applyTemplates(
            ChecklistTargetType targetType,
            Long targetId,
            List<Long> templateIds,
            Long companyId
    ) {
        if (templateIds == null || templateIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> uniqueIds = templateIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<ChecklistInstanceResponse> responses = new ArrayList<>();
        for (Long templateId : uniqueIds) {
            responses.add(applyTemplate(targetType, targetId, templateId, companyId));
        }
        return responses;
    }

    @Transactional
    public ChecklistInstanceResponse applyTemplate(
            ChecklistTargetType targetType,
            Long targetId,
            Long templateId,
            Long companyId
    ) {
        log.info("applyTemplate() - START - companyId={}, targetType={}, targetId={}, templateId={}",
                companyId, targetType, targetId, templateId);

        validateTemplateNotAlreadyApplied(targetType, targetId, templateId, companyId);
        ChecklistTemplateResponse template = checklistTemplateService.findActiveTemplateWithStructure(templateId, companyId);

        ChecklistInstanceEntity instance = ChecklistInstanceEntity.builder()
                .companyId(companyId)
                .templateId(template.getId())
                .templateName(template.getName())
                .targetType(targetType)
                .targetId(targetId)
                .status(ChecklistInstanceStatus.ACTIVE)
                .build();
        ChecklistInstanceEntity savedInstance = instanceRepository.save(instance);

        List<ChecklistInstanceStageEntity> savedStages = new ArrayList<>();
        List<ChecklistInstanceItemEntity> savedItems = new ArrayList<>();
        copyTemplateStructure(template.getStages(), savedInstance.getId(), savedStages, savedItems);

        ChecklistInstanceResponse response = ChecklistInstanceMapper.fromEntity(savedInstance, savedStages, savedItems);
        log.info("applyTemplate() - END - instanceId={}, companyId={}", response.getId(), companyId);
        return response;
    }

    @Transactional(readOnly = true)
    public List<ChecklistInstanceResponse> listByTarget(
            ChecklistTargetType targetType,
            Long targetId,
            Long companyId
    ) {
        log.info("listByTarget() - START - companyId={}, targetType={}, targetId={}", companyId, targetType, targetId);

        List<ChecklistInstanceEntity> instances = instanceRepository
                .findByCompanyIdAndTargetTypeAndTargetIdAndStatusOrderByCreatedAtAscIdAsc(
                        companyId, targetType, targetId, ChecklistInstanceStatus.ACTIVE
                );
        if (instances.isEmpty()) {
            log.info("listByTarget() - END - companyId={}, count=0", companyId);
            return Collections.emptyList();
        }

        List<ChecklistInstanceStageEntity> allStages = findStagesForInstances(instances);
        List<ChecklistInstanceItemEntity> allItems = findItemsForStages(allStages);

        Map<Long, List<ChecklistInstanceStageEntity>> stagesByInstanceId = allStages.stream()
                .collect(Collectors.groupingBy(ChecklistInstanceStageEntity::getInstanceId));
        Map<Long, List<ChecklistInstanceItemEntity>> itemsByStageId = allItems.stream()
                .collect(Collectors.groupingBy(ChecklistInstanceItemEntity::getStageId));

        List<ChecklistInstanceResponse> responses = instances.stream()
                .map(instance -> buildInstanceResponse(instance, stagesByInstanceId, itemsByStageId))
                .toList();

        log.info("listByTarget() - END - companyId={}, count={}", companyId, responses.size());
        return responses;
    }

    @Transactional
    public ChecklistInstanceResponse checkItems(
            ChecklistTargetType targetType,
            Long targetId,
            Long instanceId,
            ChecklistItemsCheckRequest request,
            Long companyId
    ) {
        log.info("checkItems() - START - companyId={}, targetType={}, targetId={}, instanceId={}",
                companyId, targetType, targetId, instanceId);

        ChecklistInstanceEntity instance = findActiveInstance(instanceId, targetType, targetId, companyId);
        List<ChecklistInstanceStageEntity> stages = stageRepository
                .findByInstanceIdInOrderByDisplayOrderAscIdAsc(List.of(instance.getId()));
        List<ChecklistInstanceItemEntity> items = findItemsForStages(stages);

        applyItemUpdates(items, request.getItems());
        itemRepository.saveAll(items);

        ChecklistInstanceResponse response = ChecklistInstanceMapper.fromEntity(instance, stages, items);
        log.info("checkItems() - END - instanceId={}, companyId={}", response.getId(), companyId);
        return response;
    }

    @Transactional
    public void removeInstance(
            ChecklistTargetType targetType,
            Long targetId,
            Long instanceId,
            Long companyId
    ) {
        log.info("removeInstance() - START - companyId={}, targetType={}, targetId={}, instanceId={}",
                companyId, targetType, targetId, instanceId);

        ChecklistInstanceEntity instance = findActiveInstance(instanceId, targetType, targetId, companyId);
        instance.setStatus(ChecklistInstanceStatus.CANCELED);
        instanceRepository.save(instance);

        log.info("removeInstance() - END - instanceId={}, companyId={}", instanceId, companyId);
    }

    private void validateTemplateNotAlreadyApplied(
            ChecklistTargetType targetType,
            Long targetId,
            Long templateId,
            Long companyId
    ) {
        boolean exists = instanceRepository.existsByCompanyIdAndTargetTypeAndTargetIdAndTemplateIdAndStatus(
                companyId, targetType, targetId, templateId, ChecklistInstanceStatus.ACTIVE
        );
        if (exists) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Este template de checklist já foi aplicado a este registro.");
        }
    }

    private ChecklistInstanceEntity findActiveInstance(
            Long instanceId,
            ChecklistTargetType targetType,
            Long targetId,
            Long companyId
    ) {
        return instanceRepository
                .findByIdAndCompanyIdAndTargetTypeAndTargetIdAndStatus(
                        instanceId, companyId, targetType, targetId, ChecklistInstanceStatus.ACTIVE
                )
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Checklist não encontrado com ID: " + instanceId));
    }

    private void copyTemplateStructure(
            List<ChecklistTemplateStageResponse> templateStages,
            Long instanceId,
            List<ChecklistInstanceStageEntity> savedStages,
            List<ChecklistInstanceItemEntity> savedItems
    ) {
        for (ChecklistTemplateStageResponse templateStage : templateStages) {
            ChecklistInstanceStageEntity stage = ChecklistInstanceStageEntity.builder()
                    .instanceId(instanceId)
                    .name(templateStage.getName())
                    .displayOrder(templateStage.getDisplayOrder())
                    .build();
            ChecklistInstanceStageEntity savedStage = stageRepository.save(stage);
            savedStages.add(savedStage);
            copyStageItems(templateStage.getItems(), savedStage.getId(), savedItems);
        }
    }

    private void copyStageItems(
            List<ChecklistTemplateItemResponse> templateItems,
            Long instanceStageId,
            List<ChecklistInstanceItemEntity> savedItems
    ) {
        List<ChecklistInstanceItemEntity> toSave = templateItems.stream()
                .map(templateItem -> ChecklistInstanceItemEntity.builder()
                        .stageId(instanceStageId)
                        .title(templateItem.getTitle())
                        .description(templateItem.getDescription())
                        .displayOrder(templateItem.getDisplayOrder())
                        .checked(ChecklistItemStatus.PENDING)
                        .build())
                .toList();
        savedItems.addAll(itemRepository.saveAll(toSave));
    }

    private List<ChecklistInstanceStageEntity> findStagesForInstances(List<ChecklistInstanceEntity> instances) {
        List<Long> instanceIds = instances.stream()
                .map(ChecklistInstanceEntity::getId)
                .toList();
        return stageRepository.findByInstanceIdInOrderByDisplayOrderAscIdAsc(instanceIds);
    }

    private List<ChecklistInstanceItemEntity> findItemsForStages(List<ChecklistInstanceStageEntity> stages) {
        if (stages.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> stageIds = stages.stream()
                .map(ChecklistInstanceStageEntity::getId)
                .toList();
        return itemRepository.findByStageIdInOrderByDisplayOrderAscIdAsc(stageIds);
    }

    private ChecklistInstanceResponse buildInstanceResponse(
            ChecklistInstanceEntity instance,
            Map<Long, List<ChecklistInstanceStageEntity>> stagesByInstanceId,
            Map<Long, List<ChecklistInstanceItemEntity>> itemsByStageId
    ) {
        List<ChecklistInstanceStageEntity> stages = stagesByInstanceId.getOrDefault(instance.getId(), Collections.emptyList());
        List<ChecklistInstanceItemEntity> items = stages.stream()
                .flatMap(stage -> itemsByStageId.getOrDefault(stage.getId(), Collections.emptyList()).stream())
                .toList();
        return ChecklistInstanceMapper.fromEntity(instance, stages, items);
    }

    private void applyItemUpdates(
            List<ChecklistInstanceItemEntity> items,
            List<ChecklistItemCheckRequest> updates
    ) {
        Map<Long, ChecklistInstanceItemEntity> itemMap = items.stream()
                .collect(Collectors.toMap(ChecklistInstanceItemEntity::getId, Function.identity()));

        Set<Long> seenIds = new HashSet<>();
        for (ChecklistItemCheckRequest update : updates) {
            if (!seenIds.add(update.getItemId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Item duplicado na requisição: " + update.getItemId());
            }
            ChecklistInstanceItemEntity entity = itemMap.get(update.getItemId());
            if (entity == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Item de checklist não encontrado com ID: " + update.getItemId());
            }
            entity.setChecked(update.getChecked());
        }
    }
}
