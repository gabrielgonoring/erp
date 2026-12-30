package company.aura.erp.dto.checklist;

import company.aura.erp.enums.ChecklistItemStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistItemCheckRequest {

    @NotNull(message = "O ID do item do checklist é obrigatório.")
    private Long itemId;

    @NotNull(message = "O status de marcação do item é obrigatório.")
    private ChecklistItemStatus checked;
}
