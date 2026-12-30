package company.aura.erp.dto.checklist;

import company.aura.erp.enums.ChecklistTemplateStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistTemplateSummaryResponse {

    private Long id;
    private String name;
    private String description;
    private ChecklistTemplateStatus status;
    private Long stagesCount;
    private Long itemsCount;
    private LocalDateTime createdAt;
}
