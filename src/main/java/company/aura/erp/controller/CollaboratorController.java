package company.aura.erp.controller;

import company.aura.erp.dto.collaborator.*;
import company.aura.erp.security.UserPrincipal;
import company.aura.erp.service.CollaboratorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

@RestController
@RequestMapping("/api/collaborators")
@RequiredArgsConstructor
public class CollaboratorController {

    private final CollaboratorService collaboratorService;

    @PostMapping
    public ResponseEntity<CollaboratorResponse> create(
            @RequestBody @Valid CollaboratorCreateRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        CollaboratorResponse response = collaboratorService.create(request, userPrincipal.getCompanyId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<CollaboratorResponse> update(
            @PathVariable Long id,
            @RequestBody @Valid CollaboratorUpdateRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        CollaboratorResponse response = collaboratorService.update(id, request, userPrincipal.getCompanyId());
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        collaboratorService.delete(id, userPrincipal.getCompanyId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<Page<CollaboratorSummaryResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        var page = collaboratorService.listPaginated(search, status, userPrincipal.getCompanyId(), pageable);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CollaboratorResponse> findById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        CollaboratorResponse response = collaboratorService.findById(id, userPrincipal.getCompanyId());
        return ResponseEntity.ok(response);
    }

}
