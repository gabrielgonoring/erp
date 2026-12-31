package company.aura.erp.controller;

import company.aura.erp.dto.quote.*;
import company.aura.erp.enums.QuoteStatus;
import company.aura.erp.security.UserPrincipal;
import company.aura.erp.service.QuoteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/quotes")
@RequiredArgsConstructor
public class QuoteController {

    private final QuoteService quoteService;

    @PostMapping
    public ResponseEntity<QuoteResponse> createQuote(
            @RequestBody @Valid QuoteCreateRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        QuoteResponse response = quoteService.createQuote(request, userPrincipal);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<QuoteResponse> findById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        QuoteResponse response = quoteService.findById(id, userPrincipal);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<Page<QuoteSummaryResponse>> listSummarized(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) List<QuoteStatus> statuses,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        Page<QuoteSummaryResponse> response = quoteService.listSummarized(
                search, statuses, startDate, endDate, pageable, userPrincipal
        );
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<QuoteResponse> updateQuote(
            @PathVariable Long id,
            @RequestBody @Valid QuoteUpdateRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        QuoteResponse response = quoteService.updateQuote(id, request, userPrincipal);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteQuote(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        quoteService.deleteQuote(id, userPrincipal);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/items")
    public ResponseEntity<QuoteItemResponse> addItem(
            @PathVariable Long id,
            @RequestBody @Valid QuoteItemRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        QuoteItemResponse response = quoteService.addItem(id, request, userPrincipal);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}/items/{itemId}")
    public ResponseEntity<QuoteItemResponse> updateItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @RequestBody @Valid QuoteItemRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        QuoteItemResponse response = quoteService.updateItem(id, itemId, request, userPrincipal);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    public ResponseEntity<Void> removeItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        quoteService.removeItem(id, itemId, userPrincipal);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/send")
    public ResponseEntity<QuoteResponse> sendQuote(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid QuoteSendRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        QuoteResponse response = quoteService.sendQuote(id, request, userPrincipal);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<QuoteResponse> rejectQuote(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid QuoteRejectRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        QuoteResponse response = quoteService.rejectQuote(id, request, userPrincipal);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<QuoteResponse> cancelQuote(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        QuoteResponse response = quoteService.cancelQuote(id, userPrincipal);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/convert")
    public ResponseEntity<QuoteResponse> convertQuote(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid QuoteConvertRequest request,
            @AuthenticationPrincipal UserPrincipal userPrincipal
    ) {
        QuoteResponse response = quoteService.convertQuote(id, request, userPrincipal);
        return ResponseEntity.ok(response);
    }
}
