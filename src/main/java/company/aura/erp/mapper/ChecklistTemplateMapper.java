package company.aura.erp.mapper;

import company.aura.erp.dto.checklist.*;
import company.aura.erp.entity.ChecklistTemplateEntity;
import company.aura.erp.entity.ChecklistTemplateItemEntity;
import company.aura.erp.entity.ChecklistTemplateStageEntity;
import company.aura.erp.enums.ChecklistTemplateStatus;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ChecklistTemplateMapper {

    public static ChecklistTemplateEntity toEntity(ChecklistTemplateCreateRequest request, Long companyId) {
        return ChecklistTemplateEntity.builder()
                .companyId(companyId)
                .name(request.getName().trim())
                .description(normalizeOptionalText(request.getDescription()))
                .status(ChecklistTemplateStatus.ACTIVE)
                .build();
    }

    public static ChecklistTemplateStageEntity toStageEntity(
            ChecklistTemplateStageRequest request,
            Long templateId,
            int defaultOrder
    ) {
        int displayOrder = request.getDisplayOrder() != null ? request.getDisplayOrder() : defaultOrder;
        return ChecklistTemplateStageEntity.builder()
                .templateId(templateId)
                .name(request.getName().trim())
                .displayOrder(displayOrder)
                .build();
    }

    public static ChecklistTemplateItemEntity toItemEntity(
            ChecklistTemplateItemRequest request,
            Long stageId,
            int defaultOrder
    ) {
        int displayOrder = request.getDisplayOrder() != null ? request.getDisplayOrder() : defaultOrder;
        return ChecklistTemplateItemEntity.builder()
                .stageId(stageId)
                .title(request.getTitle().trim())
                .description(normalizeOptionalText(request.getDescription()))
                .displayOrder(displayOrder)
                .build();
    }

    public static ChecklistTemplateResponse fromEntity(
            ChecklistTemplateEntity template,
            List<ChecklistTemplateStageEntity> stages,
            List<ChecklistTemplateItemEntity> items
    ) {
        Map<Long, List<ChecklistTemplateItemResponse>> itemsByStageId = items.stream()
                .collect(Collectors.groupingBy(
                        ChecklistTemplateItemEntity::getStageId,
                        Collectors.mapping(ChecklistTemplateMapper::toItemResponse, Collectors.toList())
                ));

        List<ChecklistTemplateStageResponse> stageResponses = stages.stream()
                .map(stage -> toStageResponse(stage, itemsByStageId.getOrDefault(stage.getId(), Collections.emptyList())))
                .toList();

        return ChecklistTemplateResponse.builder()
                .id(template.getId())
                .name(template.getName())
                .description(template.getDescription())
                .status(template.getStatus())
                .stages(stageResponses)
                .createdAt(template.getCreatedAt())
                .updatedAt(template.getUpdatedAt())
                .build();
    }

    private static ChecklistTemplateStageResponse toStageResponse(
            ChecklistTemplateStageEntity stage,
            List<ChecklistTemplateItemResponse> items
    ) {
        return ChecklistTemplateStageResponse.builder()
                .id(stage.getId())
                .name(stage.getName())
                .displayOrder(stage.getDisplayOrder())
                .items(items)
                .build();
    }

    private static ChecklistTemplateItemResponse toItemResponse(ChecklistTemplateItemEntity item) {
        return ChecklistTemplateItemResponse.builder()
                .id(item.getId())
                .title(item.getTitle())
                .description(item.getDescription())
                .displayOrder(item.getDisplayOrder())
                .build();
    }

    private static String normalizeOptionalText(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }
}
