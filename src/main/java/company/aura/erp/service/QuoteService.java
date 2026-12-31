package company.aura.erp.service;

import company.aura.erp.dto.order.OrderCreateRequest;
import company.aura.erp.dto.order.OrderItemCreateRequest;
import company.aura.erp.dto.order.OrderResponse;
import company.aura.erp.dto.order.OrderShippingRequest;
import company.aura.erp.dto.quote.*;
import company.aura.erp.entity.CollaboratorEntity;
import company.aura.erp.entity.CompanyEntity;
import company.aura.erp.entity.PartnerEntity;
import company.aura.erp.entity.QuoteEntity;
import company.aura.erp.entity.QuoteItemEntity;
import company.aura.erp.enums.CatalogItemType;
import company.aura.erp.enums.CollaboratorStatus;
import company.aura.erp.enums.QuoteStatus;
import company.aura.erp.enums.QuoteTargetType;
import company.aura.erp.mapper.QuoteItemMapper;
import company.aura.erp.mapper.QuoteMapper;
import company.aura.erp.modules.email.domain.template.NotificationRequest;
import company.aura.erp.modules.email.enumerate.NotificationType;
import company.aura.erp.repository.CollaboratorRepository;
import company.aura.erp.repository.CompanyRepository;
import company.aura.erp.repository.PartnerRepository;
import company.aura.erp.repository.QuoteRepository;
import company.aura.erp.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuoteService {

    private static final int DEFAULT_VALIDITY_DAYS = 15;

    private final QuoteRepository quoteRepository;
    private final PartnerRepository partnerRepository;
    private final CollaboratorRepository collaboratorRepository;
    private final CompanyRepository companyRepository;
    private final QuoteItemService quoteItemService;
    private final OrderService orderService;
    private final CompanyEmailService companyEmailService;
    private final QuoteNotificationService quoteNotificationService;

    @Transactional
    public QuoteResponse createQuote(QuoteCreateRequest request, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("createQuote() - START - companyId={}, partnerId={}", companyId, request.getPartnerId());

        PartnerEntity partner = findPartner(request.getPartnerId(), companyId);
        CollaboratorEntity seller = findActiveSellerIfPresent(request.getSellerId(), companyId);

        QuoteEntity quote = QuoteEntity.builder()
                .companyId(companyId)
                .partnerId(partner.getId())
                .sellerId(seller != null ? seller.getId() : null)
                .status(QuoteStatus.DRAFT)
                .validUntil(resolveValidUntil(request.getValidUntil()))
                .freightAmount(scaleOrZero(request.getFreightAmount()))
                .discountAmount(scaleOrZero(request.getDiscountAmount()))
                .notes(request.getNotes())
                .build();

        QuoteEntity savedQuote = quoteRepository.save(quote);
        List<QuoteItemEntity> items = quoteItemService.saveInitialItems(request.getItems(), savedQuote);

        recalculateTotals(savedQuote, items);
        savedQuote = quoteRepository.save(savedQuote);

        log.info("createQuote() - END - quoteId={}, companyId={}, status={}",
                savedQuote.getId(), companyId, savedQuote.getStatus());
        return QuoteMapper.fromEntity(savedQuote, partner.getName(), seller != null ? seller.getName() : null, items);
    }

    @Transactional(readOnly = true)
    public QuoteResponse findById(Long id, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("findById() - START - quoteId={}, companyId={}", id, companyId);

        QuoteEntity quote = findActiveQuote(id, companyId);
        List<QuoteItemEntity> items = quoteItemService.findItemsByQuoteId(quote.getId());
        QuoteResponse response = buildQuoteResponse(quote, items);

        log.info("findById() - END - quoteId={}, companyId={}", id, companyId);
        return response;
    }

    @Transactional(readOnly = true)
    public Page<QuoteSummaryResponse> listSummarized(
            String search,
            List<QuoteStatus> statuses,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable,
            UserPrincipal userPrincipal
    ) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("listSummarized() - START - companyId={}, search={}, statuses={}", companyId, search, statuses);

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data inicial não pode ser posterior à data final.");
        }

        String normalizedSearch = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
        boolean hasDateRange = startDate != null && endDate != null;
        boolean hasStartDateOnly = startDate != null && endDate == null;
        boolean hasEndDateOnly = startDate == null && endDate != null;
        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(LocalTime.MAX) : null;
        boolean hasStatuses = statuses != null && !statuses.isEmpty();

        Page<QuoteSummaryResponse> page = quoteRepository.searchSummarized(
                companyId,
                normalizedSearch,
                hasDateRange,
                hasStartDateOnly,
                hasEndDateOnly,
                startDateTime,
                endDateTime,
                hasStatuses,
                hasStatuses ? statuses : List.of(QuoteStatus.DRAFT),
                pageable
        );

        log.info("listSummarized() - END - companyId={}, totalElements={}, totalPages={}",
                companyId, page.getTotalElements(), page.getTotalPages());
        return page;
    }

    @Transactional
    public QuoteResponse updateQuote(Long id, QuoteUpdateRequest request, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("updateQuote() - START - quoteId={}, companyId={}", id, companyId);

        QuoteEntity quote = findActiveQuote(id, companyId);
        validateEditable(quote);

        if (request.getPartnerId() != null) {
            PartnerEntity partner = findPartner(request.getPartnerId(), companyId);
            quote.setPartnerId(partner.getId());
        }
        if (request.getSellerId() != null) {
            CollaboratorEntity seller = findActiveSellerIfPresent(request.getSellerId(), companyId);
            quote.setSellerId(seller != null ? seller.getId() : null);
        }
        if (request.getValidUntil() != null) {
            quote.setValidUntil(request.getValidUntil());
        }
        if (request.getFreightAmount() != null) {
            quote.setFreightAmount(scaleOrZero(request.getFreightAmount()));
        }
        if (request.getDiscountAmount() != null) {
            quote.setDiscountAmount(scaleOrZero(request.getDiscountAmount()));
        }
        if (request.getNotes() != null) {
            quote.setNotes(request.getNotes());
        }

        List<QuoteItemEntity> items = quoteItemService.findItemsByQuoteId(quote.getId());
        recalculateTotals(quote, items);
        QuoteEntity saved = quoteRepository.save(quote);

        log.info("updateQuote() - END - quoteId={}, companyId={}", id, companyId);
        return buildQuoteResponse(saved, items);
    }

    @Transactional
    public void deleteQuote(Long id, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("deleteQuote() - START - quoteId={}, companyId={}", id, companyId);

        QuoteEntity quote = findActiveQuote(id, companyId);
        if (!quote.getStatus().isDeletable()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Orçamento já convertido não pode ser excluído.");
        }

        quote.setStatus(QuoteStatus.DELETED);
        quoteRepository.save(quote);
        log.info("deleteQuote() - END - quoteId={}, companyId={}", id, companyId);
    }

    @Transactional
    public QuoteItemResponse addItem(Long quoteId, QuoteItemRequest request, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("addItem() - START - quoteId={}, companyId={}", quoteId, companyId);

        QuoteEntity quote = findActiveQuote(quoteId, companyId);
        validateEditable(quote);

        QuoteItemEntity savedItem = quoteItemService.createItem(request, quote);
        recalculateAndSave(quote);

        log.info("addItem() - END - quoteId={}, itemId={}", quoteId, savedItem.getId());
        return QuoteItemMapper.fromEntity(savedItem);
    }

    @Transactional
    public QuoteItemResponse updateItem(Long quoteId, Long itemId, QuoteItemRequest request, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("updateItem() - START - quoteId={}, itemId={}, companyId={}", quoteId, itemId, companyId);

        QuoteEntity quote = findActiveQuote(quoteId, companyId);
        validateEditable(quote);

        QuoteItemEntity savedItem = quoteItemService.updateItem(quote, itemId, request);
        recalculateAndSave(quote);

        log.info("updateItem() - END - quoteId={}, itemId={}", quoteId, itemId);
        return QuoteItemMapper.fromEntity(savedItem);
    }

    @Transactional
    public void removeItem(Long quoteId, Long itemId, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("removeItem() - START - quoteId={}, itemId={}, companyId={}", quoteId, itemId, companyId);

        QuoteEntity quote = findActiveQuote(quoteId, companyId);
        validateEditable(quote);

        quoteItemService.deleteItem(quote.getId(), itemId);
        recalculateAndSave(quote);

        log.info("removeItem() - END - quoteId={}, itemId={}", quoteId, itemId);
    }

    @Transactional
    public QuoteResponse sendQuote(Long id, QuoteSendRequest request, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        boolean shouldSendEmail = request != null && Boolean.TRUE.equals(request.getSendEmail());
        log.info("sendQuote() - START - quoteId={}, companyId={}, sendEmail={}", id, companyId, shouldSendEmail);

        QuoteEntity quote = findActiveQuote(id, companyId);
        validateSendable(quote, shouldSendEmail);

        List<QuoteItemEntity> items = quoteItemService.findItemsByQuoteId(quote.getId());
        if (items.isEmpty()) {
            log.warn("sendQuote() - Quote has no items - quoteId={}, companyId={}", id, companyId);
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Adicione ao menos um item antes de enviar o orçamento.");
        }

        if (!shouldSendEmail) {
            quote.setStatus(QuoteStatus.SENT);
            QuoteEntity saved = quoteRepository.save(quote);
            log.info("sendQuote() - END - quoteId={}, status={} (without email)", id, saved.getStatus());
            return buildQuoteResponse(saved, items);
        }

        return sendQuoteWithEmail(quote, items, request, companyId);
    }

    private QuoteResponse sendQuoteWithEmail(
            QuoteEntity quote,
            List<QuoteItemEntity> items,
            QuoteSendRequest request,
            Long companyId
    ) {
        log.debug("sendQuoteWithEmail() - START - quoteId={}, companyId={}, itemsCount={}",
                quote.getId(), companyId, items != null ? items.size() : 0);
        validateCompanyEmailConfig(companyId);
        PartnerEntity partner = findPartner(quote.getPartnerId(), companyId);
        String recipientEmail = resolveRecipientEmail(request, partner, quote.getId(), companyId);

        if (quote.getStatus() == QuoteStatus.DRAFT) {
            quote.setStatus(QuoteStatus.SENT);
        }
        QuoteEntity saved = quoteRepository.save(quote);

        CompanyEntity company = companyRepository.findById(companyId).orElse(null);
        NotificationRequest notificationRequest = quoteNotificationService.buildNotificationRequest(
                company, partner, saved, items, recipientEmail
        );
        quoteNotificationService.sendQuoteNotification(notificationRequest, saved.getId(), companyId);

        log.info("sendQuote() - END - quoteId={}, status={}, recipientEmail={}", quote.getId(), saved.getStatus(), recipientEmail);
        return buildQuoteResponse(saved, items);
    }

    @Transactional
    public QuoteResponse rejectQuote(Long id, QuoteRejectRequest request, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("rejectQuote() - START - quoteId={}, companyId={}", id, companyId);

        QuoteEntity quote = findActiveQuote(id, companyId);
        validateEditable(quote);

        quote.setStatus(QuoteStatus.REJECTED);
        if (request != null && request.getRejectionReason() != null) {
            quote.setRejectionReason(request.getRejectionReason().trim());
        }
        QuoteEntity saved = quoteRepository.save(quote);
        List<QuoteItemEntity> items = quoteItemService.findItemsByQuoteId(saved.getId());

        log.info("rejectQuote() - END - quoteId={}, status={}", id, saved.getStatus());
        return buildQuoteResponse(saved, items);
    }

    @Transactional
    public QuoteResponse cancelQuote(Long id, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("cancelQuote() - START - quoteId={}, companyId={}", id, companyId);

        QuoteEntity quote = findActiveQuote(id, companyId);
        validateEditable(quote);

        quote.setStatus(QuoteStatus.CANCELED);
        QuoteEntity saved = quoteRepository.save(quote);
        List<QuoteItemEntity> items = quoteItemService.findItemsByQuoteId(saved.getId());

        log.info("cancelQuote() - END - quoteId={}, status={}", id, saved.getStatus());
        return buildQuoteResponse(saved, items);
    }

    @Transactional
    public QuoteResponse convertQuote(Long id, QuoteConvertRequest request, UserPrincipal userPrincipal) {
        Long companyId = userPrincipal.getCompanyId();
        log.info("convertQuote() - START - quoteId={}, companyId={}", id, companyId);

        QuoteEntity quote = findActiveQuote(id, companyId);
        validateConvertible(quote);

        List<QuoteItemEntity> items = quoteItemService.findItemsByQuoteId(quote.getId());
        if (items.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "O orçamento precisa possuir ao menos um item para ser convertido.");
        }

        QuoteTargetType targetType = (request != null && request.getTargetType() != null)
                ? request.getTargetType()
                : QuoteTargetType.ORDER;

        if (targetType != QuoteTargetType.ORDER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de conversão não suportado no momento: " + targetType);
        }

        OrderCreateRequest orderRequest = buildOrderCreateRequest(quote, items, request);
        OrderResponse createdOrder = orderService.openOrder(orderRequest, companyId);

        quote.setStatus(QuoteStatus.CONVERTED);
        quote.setConvertedTargetType(QuoteTargetType.ORDER);
        quote.setConvertedTargetId(createdOrder.getId());
        quote.setConvertedAt(LocalDateTime.now());
        QuoteEntity saved = quoteRepository.save(quote);

        log.info("convertQuote() - END - quoteId={}, orderId={}", id, createdOrder.getId());
        return buildQuoteResponse(saved, items);
    }

    private OrderCreateRequest buildOrderCreateRequest(
            QuoteEntity quote,
            List<QuoteItemEntity> items,
            QuoteConvertRequest convertRequest
    ) {
        List<OrderItemCreateRequest> orderItems = items.stream()
                .map(item -> OrderItemCreateRequest.builder()
                        .catalogItemId(item.getCatalogItemId())
                        .description(item.getDescription())
                        .unitPrice(item.getUnitPrice())
                        .quantity(item.getQuantity())
                        .discountAmount(item.getDiscountAmount())
                        .professionalId(item.getProfessionalId())
                        .build())
                .toList();

        OrderShippingRequest shipping = resolveShippingForOrder(quote, convertRequest);
        log.debug("buildOrderCreateRequest() - quoteId={}, partnerId={}, itemsCount={}, freightAmount={}",
                quote.getId(), quote.getPartnerId(), orderItems.size(),
                shipping != null ? shipping.getFreightAmount() : null);

        return OrderCreateRequest.builder()
                .partnerId(quote.getPartnerId())
                .notes(quote.getNotes())
                .shipping(shipping)
                .items(orderItems)
                .build();
    }

    private OrderShippingRequest resolveShippingForOrder(QuoteEntity quote, QuoteConvertRequest convertRequest) {
        OrderShippingRequest provided = convertRequest != null ? convertRequest.getShipping() : null;
        if (provided != null) {
            if (provided.getFreightAmount() == null && quote.getFreightAmount().compareTo(BigDecimal.ZERO) > 0) {
                provided.setFreightAmount(quote.getFreightAmount());
            }
            return provided;
        }
        if (quote.getFreightAmount() != null && quote.getFreightAmount().compareTo(BigDecimal.ZERO) > 0) {
            return OrderShippingRequest.builder()
                    .freightAmount(quote.getFreightAmount())
                    .build();
        }
        return null;
    }

    private void recalculateAndSave(QuoteEntity quote) {
        List<QuoteItemEntity> items = quoteItemService.findItemsByQuoteId(quote.getId());
        recalculateTotals(quote, items);
        quoteRepository.save(quote);
    }

    private void recalculateTotals(QuoteEntity quote, List<QuoteItemEntity> items) {
        BigDecimal servicesAmount = BigDecimal.ZERO;
        BigDecimal productsAmount = BigDecimal.ZERO;

        for (QuoteItemEntity item : items) {
            BigDecimal itemTotal = item.getTotalPrice() != null ? item.getTotalPrice() : BigDecimal.ZERO;
            if (item.getItemType() == CatalogItemType.SERVICE) {
                servicesAmount = servicesAmount.add(itemTotal);
            } else {
                productsAmount = productsAmount.add(itemTotal);
            }
        }

        BigDecimal freight = scaleOrZero(quote.getFreightAmount());
        BigDecimal discount = scaleOrZero(quote.getDiscountAmount());
        BigDecimal total = servicesAmount.add(productsAmount).add(freight).subtract(discount);
        if (total.compareTo(BigDecimal.ZERO) < 0) {
            total = BigDecimal.ZERO;
        }

        quote.setServicesAmount(scaleOrZero(servicesAmount));
        quote.setProductsAmount(scaleOrZero(productsAmount));
        quote.setFreightAmount(freight);
        quote.setDiscountAmount(discount);
        quote.setTotalAmount(scaleOrZero(total));
        log.debug("recalculateTotals() - quoteId={}, servicesAmount={}, productsAmount={}, freightAmount={}, discountAmount={}, totalAmount={}",
                quote.getId(), quote.getServicesAmount(), quote.getProductsAmount(),
                quote.getFreightAmount(), quote.getDiscountAmount(), quote.getTotalAmount());
    }

    private QuoteEntity findActiveQuote(Long id, Long companyId) {
        return quoteRepository.findByIdAndCompanyId(id, companyId)
                .filter(quote -> quote.getStatus() != QuoteStatus.DELETED)
                .orElseThrow(() -> {
                    log.warn("findActiveQuote() - Quote not found - quoteId={}, companyId={}", id, companyId);
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Orçamento não encontrado com ID: " + id);
                });
    }

    private PartnerEntity findPartner(Long partnerId, Long companyId) {
        return partnerRepository.findByIdAndCompanyId(partnerId, companyId)
                .orElseThrow(() -> {
                    log.warn("findPartner() - Partner not found - partnerId={}, companyId={}", partnerId, companyId);
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente não encontrado com ID: " + partnerId);
                });
    }

    private CollaboratorEntity findActiveSellerIfPresent(Long sellerId, Long companyId) {
        if (sellerId == null) {
            return null;
        }
        return collaboratorRepository.findByIdAndCompanyId(sellerId, companyId)
                .filter(c -> CollaboratorStatus.ACTIVE.name().equalsIgnoreCase(c.getStatus()))
                .orElseThrow(() -> {
                    log.warn("findActiveSellerIfPresent() - Seller not found or inactive - sellerId={}, companyId={}", sellerId, companyId);
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Vendedor não encontrado ou inativo com ID: " + sellerId);
                });
    }

    private void validateEditable(QuoteEntity quote) {
        if (!quote.getStatus().isEditable()) {
            log.warn("validateEditable() - Quote not editable - quoteId={}, status={}", quote.getId(), quote.getStatus());
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Orçamento no status " + quote.getStatus() + " não pode ser alterado."
            );
        }
    }

    private void validateConvertible(QuoteEntity quote) {
        if (!quote.getStatus().isConvertible()) {
            log.warn("validateConvertible() - Quote status not convertible - quoteId={}, status={}", quote.getId(), quote.getStatus());
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Orçamento no status " + quote.getStatus() + " não pode ser convertido."
            );
        }
        if (quote.getValidUntil() != null && quote.getValidUntil().isBefore(LocalDate.now())) {
            log.warn("validateConvertible() - Quote expired - quoteId={}, validUntil={}", quote.getId(), quote.getValidUntil());
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Orçamento expirado. Atualize a data de validade antes de converter."
            );
        }
    }

    private void validateSendable(QuoteEntity quote, boolean shouldSendEmail) {
        if (quote.getValidUntil() != null && quote.getValidUntil().isBefore(LocalDate.now())) {
            log.warn("validateSendable() - Quote expired - quoteId={}, validUntil={}", quote.getId(), quote.getValidUntil());
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Orçamento expirado. Atualize a data de validade antes de enviar."
            );
        }
        if (shouldSendEmail && quote.getStatus().isConvertible()) {
            return;
        }
        if (!shouldSendEmail && quote.getStatus() == QuoteStatus.DRAFT) {
            return;
        }
        log.warn("validateSendable() - Invalid quote status for send - quoteId={}, status={}, sendEmail={}",
                quote.getId(), quote.getStatus(), shouldSendEmail);
        String message = shouldSendEmail
                ? "Orçamento no status " + quote.getStatus() + " não pode ser enviado por e-mail."
                : "Apenas orçamentos em rascunho podem ser marcados como enviados.";
        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, message);
    }

    private void validateCompanyEmailConfig(Long companyId) {
        boolean hasActiveConfig = companyEmailService.resolveActiveConfig(companyId, NotificationType.QUOTE_SENT).isPresent();
        if (!hasActiveConfig) {
            log.warn("validateCompanyEmailConfig() - Active QUOTE_SENT email config not found - companyId={}", companyId);
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "A empresa não possui configuração ativa de e-mail para envio de orçamentos."
            );
        }
    }

    private String resolveRecipientEmail(QuoteSendRequest request, PartnerEntity partner, Long quoteId, Long companyId) {
        String overrideEmail = request != null && StringUtils.isNotBlank(request.getEmail())
                ? request.getEmail().trim()
                : null;
        String partnerEmail = StringUtils.defaultIfBlank(partner.getEmail(), partner.getBillingEmail());
        String resolved = StringUtils.defaultIfBlank(overrideEmail, partnerEmail);
        if (StringUtils.isBlank(resolved)) {
            log.warn("resolveRecipientEmail() - Missing recipient email - quoteId={}, partnerId={}, companyId={}",
                    quoteId, partner.getId(), companyId);
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "O cliente não possui e-mail cadastrado. Informe um e-mail para envio do orçamento."
            );
        }
        log.debug("resolveRecipientEmail() - quoteId={}, recipientEmail={}", quoteId, resolved.trim());
        return resolved.trim();
    }

    private QuoteResponse buildQuoteResponse(QuoteEntity quote, List<QuoteItemEntity> items) {
        String customerName = partnerRepository.findByIdAndCompanyId(quote.getPartnerId(), quote.getCompanyId())
                .map(PartnerEntity::getName)
                .orElse(null);

        String sellerName = quote.getSellerId() != null
                ? collaboratorRepository.findByIdAndCompanyId(quote.getSellerId(), quote.getCompanyId())
                        .map(CollaboratorEntity::getName)
                        .orElse(null)
                : null;

        return QuoteMapper.fromEntity(quote, customerName, sellerName, items);
    }

    private LocalDate resolveValidUntil(LocalDate validUntil) {
        return validUntil != null ? validUntil : LocalDate.now().plusDays(DEFAULT_VALIDITY_DAYS);
    }

    private BigDecimal scaleOrZero(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
