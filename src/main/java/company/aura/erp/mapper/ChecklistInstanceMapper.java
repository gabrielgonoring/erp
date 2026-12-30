package company.aura.erp.mapper;

import company.aura.erp.dto.checklist.ChecklistInstanceItemResponse;
import company.aura.erp.dto.checklist.ChecklistInstanceResponse;
import company.aura.erp.dto.checklist.ChecklistInstanceStageResponse;
import company.aura.erp.entity.ChecklistInstanceEntity;
import company.aura.erp.entity.ChecklistInstanceItemEntity;
import company.aura.erp.entity.ChecklistInstanceStageEntity;
import company.aura.erp.enums.ChecklistItemStatus;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ChecklistInstanceMapper {

    public static ChecklistInstanceResponse fromEntity(
            ChecklistInstanceEntity instance,
            List<ChecklistInstanceStageEntity> stages,
            List<ChecklistInstanceItemEntity> items
    ) {
        Map<Long, List<ChecklistInstanceItemEntity>> itemsByStageId = items.stream()
                .collect(Collectors.groupingBy(ChecklistInstanceItemEntity::getStageId));

        List<ChecklistInstanceStageResponse> stageResponses = stages.stream()
                .map(stage -> toStageResponse(stage, itemsByStageId.getOrDefault(stage.getId(), Collections.emptyList())))
                .toList();

        int completedItems = (int) items.stream()
                .filter(item -> item.getChecked() == ChecklistItemStatus.COMPLETED)
                .count();
        int failedItems = (int) items.stream()
                .filter(item -> item.getChecked() == ChecklistItemStatus.FAILED)
                .count();
        int notApplicableItems = (int) items.stream()
                .filter(item -> item.getChecked() == ChecklistItemStatus.NOT_APPLICABLE)
                .count();
        int pendingItems = (int) items.stream()
                .filter(item -> item.getChecked() == ChecklistItemStatus.PENDING)
                .count();

        return ChecklistInstanceResponse.builder()
                .id(instance.getId())
                .templateId(instance.getTemplateId())
                .templateName(instance.getTemplateName())
                .targetType(instance.getTargetType())
                .targetId(instance.getTargetId())
                .status(instance.getStatus())
                .totalItems(items.size())
                .completedItems(completedItems)
                .failedItems(failedItems)
                .notApplicableItems(notApplicableItems)
                .pendingItems(pendingItems)
                .stages(stageResponses)
                .createdAt(instance.getCreatedAt())
                .updatedAt(instance.getUpdatedAt())
                .build();
    }

    private static ChecklistInstanceStageResponse toStageResponse(
            ChecklistInstanceStageEntity stage,
            List<ChecklistInstanceItemEntity> items
    ) {
        List<ChecklistInstanceItemResponse> itemResponses = items.stream()
                .map(ChecklistInstanceMapper::toItemResponse)
                .toList();

        return ChecklistInstanceStageResponse.builder()
                .id(stage.getId())
                .name(stage.getName())
                .displayOrder(stage.getDisplayOrder())
                .items(itemResponses)
                .build();
    }

    private static ChecklistInstanceItemResponse toItemResponse(ChecklistInstanceItemEntity item) {
        return ChecklistInstanceItemResponse.builder()
                .id(item.getId())
                .title(item.getTitle())
                .description(item.getDescription())
                .displayOrder(item.getDisplayOrder())
                .checked(item.getChecked())
                .build();
    }
}
