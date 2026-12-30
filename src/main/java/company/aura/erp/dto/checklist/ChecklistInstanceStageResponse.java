package company.aura.erp.dto.checklist;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistInstanceStageResponse {

    private Long id;
    private String name;
    private Integer displayOrder;
    private List<ChecklistInstanceItemResponse> items;
}
