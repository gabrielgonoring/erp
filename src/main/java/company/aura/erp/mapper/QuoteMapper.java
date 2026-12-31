package company.aura.erp.mapper;

import company.aura.erp.dto.quote.QuoteItemResponse;
import company.aura.erp.dto.quote.QuoteResponse;
import company.aura.erp.entity.QuoteEntity;
import company.aura.erp.entity.QuoteItemEntity;

import java.util.List;

public final class QuoteMapper {

    private QuoteMapper() {
    }

    public static QuoteResponse fromEntity(
            QuoteEntity entity,
            String customerName,
            String sellerName,
            List<QuoteItemEntity> items
    ) {
        if (entity == null) {
            return null;
        }
        List<QuoteItemResponse> itemResponses = QuoteItemMapper.fromEntities(items);
        return QuoteResponse.builder()
                .id(entity.getId())
                .companyId(entity.getCompanyId())
                .partnerId(entity.getPartnerId())
                .customerName(customerName)
                .sellerId(entity.getSellerId())
                .sellerName(sellerName)
                .status(entity.getStatus())
                .validUntil(entity.getValidUntil())
                .servicesAmount(entity.getServicesAmount())
                .productsAmount(entity.getProductsAmount())
                .freightAmount(entity.getFreightAmount())
                .discountAmount(entity.getDiscountAmount())
                .totalAmount(entity.getTotalAmount())
                .notes(entity.getNotes())
                .rejectionReason(entity.getRejectionReason())
                .convertedTargetType(entity.getConvertedTargetType())
                .convertedTargetId(entity.getConvertedTargetId())
                .convertedAt(entity.getConvertedAt())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .items(itemResponses)
                .build();
    }
}
