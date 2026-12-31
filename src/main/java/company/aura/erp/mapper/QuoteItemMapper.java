package company.aura.erp.mapper;

import company.aura.erp.dto.quote.QuoteItemResponse;
import company.aura.erp.entity.QuoteItemEntity;

import java.util.Collections;
import java.util.List;

public final class QuoteItemMapper {

    private QuoteItemMapper() {
    }

    public static QuoteItemResponse fromEntity(QuoteItemEntity entity) {
        if (entity == null) {
            return null;
        }
        return QuoteItemResponse.builder()
                .id(entity.getId())
                .quoteId(entity.getQuoteId())
                .catalogItemId(entity.getCatalogItemId())
                .professionalId(entity.getProfessionalId())
                .itemType(entity.getItemType())
                .description(entity.getDescription())
                .quantity(entity.getQuantity())
                .unitPrice(entity.getUnitPrice())
                .discountAmount(entity.getDiscountAmount())
                .totalPrice(entity.getTotalPrice())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    public static List<QuoteItemResponse> fromEntities(List<QuoteItemEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        return entities.stream()
                .map(QuoteItemMapper::fromEntity)
                .toList();
    }
}
