package company.aura.erp.dto.checklist;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistTemplateItemResponse {

    private Long id;
    private String title;
    private String description;
    private Integer displayOrder;
}
