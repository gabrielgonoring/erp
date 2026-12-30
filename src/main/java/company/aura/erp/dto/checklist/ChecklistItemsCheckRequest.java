package company.aura.erp.dto.checklist;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistItemsCheckRequest {

    @NotEmpty(message = "Informe pelo menos um item para atualizar.")
    private List<@Valid ChecklistItemCheckRequest> items;
}
