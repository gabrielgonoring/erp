package company.aura.erp.dto.checklist;

import company.aura.erp.enums.ChecklistTemplateStatus;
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
public class ChecklistTemplateResponse {

    private Long id;
    private String name;
    private String description;
    private ChecklistTemplateStatus status;
    private List<ChecklistTemplateStageResponse> stages;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
