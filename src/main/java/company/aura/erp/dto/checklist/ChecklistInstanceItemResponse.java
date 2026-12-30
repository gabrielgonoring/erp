package company.aura.erp.dto.checklist;

import company.aura.erp.enums.ChecklistItemStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistInstanceItemResponse {

    private Long id;
    private String title;
    private String description;
    private Integer displayOrder;
    private ChecklistItemStatus checked;
}
