package company.aura.erp.dto.checklist;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChecklistTemplateStageRequest {

    @NotBlank(message = "O nome da etapa do checklist é obrigatório.")
    @Size(max = 150, message = "O nome da etapa deve ter no máximo 150 caracteres.")
    private String name;

    @Positive(message = "A ordem de exibição da etapa deve ser maior que zero.")
    private Integer displayOrder;

    @NotEmpty(message = "A etapa deve possuir pelo menos um item.")
    private List<@Valid ChecklistTemplateItemRequest> items;
}
