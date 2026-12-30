package company.aura.erp.dto.checklist;

import company.aura.erp.enums.ChecklistTemplateStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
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
public class ChecklistTemplateUpdateRequest {

    @NotBlank(message = "O nome do template de checklist é obrigatório.")
    @Size(max = 150, message = "O nome do template deve ter no máximo 150 caracteres.")
    private String name;

    private String description;

    private ChecklistTemplateStatus status;

    @NotEmpty(message = "O template deve possuir pelo menos uma etapa.")
    private List<@Valid ChecklistTemplateStageRequest> stages;
}
