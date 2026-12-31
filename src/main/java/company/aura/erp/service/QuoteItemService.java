package company.aura.erp.service;

import company.aura.erp.dto.quote.QuoteItemRequest;
import company.aura.erp.entity.CatalogItemEntity;
import company.aura.erp.entity.QuoteEntity;
import company.aura.erp.entity.QuoteItemEntity;
import company.aura.erp.enums.CollaboratorStatus;
import company.aura.erp.repository.CatalogItemRepository;
import company.aura.erp.repository.CollaboratorRepository;
import company.aura.erp.repository.QuoteItemRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuoteItemService {

    private final QuoteItemRepository quoteItemRepository;
    private final CatalogItemRepository catalogItemRepository;
    private final CollaboratorRepository collaboratorRepository;

    public List<QuoteItemEntity> saveInitialItems(List<QuoteItemRequest> requests, QuoteEntity quote) {
        log.info("saveInitialItems() - START - quoteId={}, totalItems={}",
                quote.getId(), requests != null ? requests.size() : 0);

        if (requests == null || requests.isEmpty()) {
            return List.of();
        }

        List<QuoteItemEntity> savedItems = requests.stream()
                .map(req -> createItem(req, quote))
                .toList();

        log.info("saveInitialItems() - END - quoteId={}, savedCount={}", quote.getId(), savedItems.size());
        return savedItems;
    }

    public QuoteItemEntity createItem(QuoteItemRequest request, QuoteEntity quote) {
        log.info("createItem() - START - quoteId={}, catalogItemId={}", quote.getId(), request.getCatalogItemId());

        CatalogItemEntity catalogItem = findActiveCatalogItem(request.getCatalogItemId(), quote.getCompanyId());
        validateCollaboratorIfPresent(request.getProfessionalId(), quote.getCompanyId());

        BigDecimal unitPrice = request.getUnitPrice() != null ? request.getUnitPrice() : catalogItem.getUnitPrice();
        BigDecimal discount = request.getDiscountAmount() != null ? request.getDiscountAmount() : BigDecimal.ZERO;
        BigDecimal totalPrice = calculateItemTotal(request.getQuantity(), unitPrice, discount);

        QuoteItemEntity entity = QuoteItemEntity.builder()
                .quoteId(quote.getId())
                .catalogItemId(catalogItem.getId())
                .professionalId(request.getProfessionalId())
                .itemType(catalogItem.getType())
                .description(request.getDescription().trim())
                .quantity(request.getQuantity())
                .unitPrice(scaleCurrency(unitPrice))
                .discountAmount(scaleCurrency(discount))
                .totalPrice(totalPrice)
                .build();

        QuoteItemEntity saved = quoteItemRepository.save(entity);
        log.info("createItem() - END - quoteId={}, itemId={}", quote.getId(), saved.getId());
        return saved;
    }

    public QuoteItemEntity updateItem(QuoteEntity quote, Long itemId, QuoteItemRequest request) {
        log.info("updateItem() - START - quoteId={}, itemId={}", quote.getId(), itemId);

        QuoteItemEntity existing = quoteItemRepository.findByIdAndQuoteId(itemId, quote.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item do orçamento não encontrado com ID: " + itemId));

        CatalogItemEntity catalogItem = findActiveCatalogItem(request.getCatalogItemId(), quote.getCompanyId());
        validateCollaboratorIfPresent(request.getProfessionalId(), quote.getCompanyId());

        BigDecimal unitPrice = request.getUnitPrice() != null ? request.getUnitPrice() : catalogItem.getUnitPrice();
        BigDecimal discount = request.getDiscountAmount() != null ? request.getDiscountAmount() : BigDecimal.ZERO;
        BigDecimal totalPrice = calculateItemTotal(request.getQuantity(), unitPrice, discount);

        existing.setCatalogItemId(catalogItem.getId());
        existing.setProfessionalId(request.getProfessionalId());
        existing.setItemType(catalogItem.getType());
        existing.setDescription(request.getDescription().trim());
        existing.setQuantity(request.getQuantity());
        existing.setUnitPrice(scaleCurrency(unitPrice));
        existing.setDiscountAmount(scaleCurrency(discount));
        existing.setTotalPrice(totalPrice);

        QuoteItemEntity saved = quoteItemRepository.save(existing);
        log.info("updateItem() - END - quoteId={}, itemId={}", quote.getId(), saved.getId());
        return saved;
    }

    public void deleteItem(Long quoteId, Long itemId) {
        log.info("deleteItem() - START - quoteId={}, itemId={}", quoteId, itemId);
        QuoteItemEntity existing = quoteItemRepository.findByIdAndQuoteId(itemId, quoteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item do orçamento não encontrado com ID: " + itemId));
        quoteItemRepository.delete(existing);
        log.info("deleteItem() - END - quoteId={}, itemId={}", quoteId, itemId);
    }

    public List<QuoteItemEntity> findItemsByQuoteId(Long quoteId) {
        return quoteItemRepository.findByQuoteIdOrderByIdAsc(quoteId);
    }

    private CatalogItemEntity findActiveCatalogItem(Long catalogItemId, Long companyId) {
        return catalogItemRepository.findByIdAndCompanyIdAndStatusNot(catalogItemId, companyId, "DELETED")
                .filter(item -> item.getDeletedAt() == null)
                .orElseThrow(() -> {
                    log.warn("findActiveCatalogItem() - Catalog item not found - catalogItemId={}, companyId={}", catalogItemId, companyId);
                    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Item do catálogo não encontrado com ID: " + catalogItemId);
                });
    }

    private void validateCollaboratorIfPresent(Long collaboratorId, Long companyId) {
        if (collaboratorId == null) {
            return;
        }
        boolean isActive = collaboratorRepository.findByIdAndCompanyId(collaboratorId, companyId)
                .filter(c -> CollaboratorStatus.ACTIVE.name().equalsIgnoreCase(c.getStatus()))
                .isPresent();
        if (!isActive) {
            log.warn("validateCollaboratorIfPresent() - Collaborator not found or inactive - collaboratorId={}, companyId={}", collaboratorId, companyId);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Colaborador não encontrado ou inativo com ID: " + collaboratorId);
        }
    }

    private BigDecimal calculateItemTotal(BigDecimal quantity, BigDecimal unitPrice, BigDecimal discount) {
        BigDecimal total = quantity.multiply(unitPrice).subtract(discount);
        if (total.compareTo(BigDecimal.ZERO) < 0) {
            log.debug("calculateItemTotal() - Discount exceeded subtotal, applying zero floor - quantity={}, unitPrice={}, discount={}",
                    quantity, unitPrice, discount);
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal scaled = scaleCurrency(total);
        log.debug("calculateItemTotal() - quantity={}, unitPrice={}, discount={}, totalPrice={}",
                quantity, unitPrice, discount, scaled);
        return scaled;
    }

    private BigDecimal scaleCurrency(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
