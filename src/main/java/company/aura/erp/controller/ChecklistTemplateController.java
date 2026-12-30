package company.aura.erp.controller;

import company.aura.erp.dto.checklist.ChecklistTemplateCreateRequest;
import company.aura.erp.dto.checklist.ChecklistTemplateResponse;
import company.aura.erp.dto.checklist.ChecklistTemplateSummaryResponse;
import company.aura.erp.dto.checklist.ChecklistTemplateUpdateRequest;
import company.aura.erp.enums.ChecklistTemplateStatus;
import company.aura.erp.security.UserPrincipal;
import company.aura.erp.service.ChecklistTemplateService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/checklist-templates")
@RequiredArgsConstructor
public class ChecklistTemplateController {

    private final ChecklistTemplateService checklistTemplateService;

    @GetMapping
    public ResponseEntity<Page<ChecklistTemplateSummaryResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) List<ChecklistTemplateStatus> status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        Page<ChecklistTemplateSummaryResponse> page = checklistTemplateService.listSummarized(
                search,
                status,
                userPrincipal.getCompanyId(),
                pageable
        );
        return ResponseEntity.ok(page);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ChecklistTemplateResponse> findById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        ChecklistTemplateResponse response = checklistTemplateService.findById(id, userPrincipal.getCompanyId());
        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<ChecklistTemplateResponse> create(
            @RequestBody @Valid ChecklistTemplateCreateRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        ChecklistTemplateResponse response = checklistTemplateService.create(request, userPrincipal.getCompanyId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ChecklistTemplateResponse> update(
            @PathVariable Long id,
            @RequestBody @Valid ChecklistTemplateUpdateRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        ChecklistTemplateResponse response = checklistTemplateService.update(id, request, userPrincipal.getCompanyId());
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        checklistTemplateService.delete(id, userPrincipal.getCompanyId());
        return ResponseEntity.noContent().build();
    }
}
