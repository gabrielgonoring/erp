package company.aura.erp.dto.checklist;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistApplyRequest {

    @NotNull(message = "O template do checklist é obrigatório.")
    private Long templateId;
}
