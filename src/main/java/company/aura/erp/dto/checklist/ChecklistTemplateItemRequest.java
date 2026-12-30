package company.aura.erp.dto.checklist;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistTemplateItemRequest {

    @NotBlank(message = "O título do item do checklist é obrigatório.")
    @Size(max = 255, message = "O título do item deve ter no máximo 255 caracteres.")
    private String title;

    private String description;

    @Positive(message = "A ordem de exibição do item deve ser maior que zero.")
    private Integer displayOrder;
}
