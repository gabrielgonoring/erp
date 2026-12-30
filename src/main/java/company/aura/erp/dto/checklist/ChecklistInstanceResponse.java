package company.aura.erp.dto.checklist;

import company.aura.erp.enums.ChecklistInstanceStatus;
import company.aura.erp.enums.ChecklistTargetType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistInstanceResponse {

    private Long id;
    private Long templateId;
    private String templateName;
    private ChecklistTargetType targetType;
    private Long targetId;
    private ChecklistInstanceStatus status;
    private int totalItems;
    private int completedItems;
    private int failedItems;
    private int notApplicableItems;
    private int pendingItems;
    private List<ChecklistInstanceStageResponse> stages;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
