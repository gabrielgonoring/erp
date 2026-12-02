package company.aura.erp.mapper;

import company.aura.erp.dto.catalog.*;
import company.aura.erp.entity.CatalogItemEntity;
import company.aura.erp.entity.CatalogPhysicalItemEntity;
import company.aura.erp.entity.CatalogServiceItemEntity;
import company.aura.erp.enums.CatalogItemStatus;
import company.aura.erp.enums.CatalogItemType;
import company.aura.erp.enums.CatalogPhysicalItemStatus;
import company.aura.erp.enums.CatalogServiceItemStatus;
import company.aura.erp.modules.invoice.domain.InvoiceItemData;
import company.aura.erp.modules.invoice.domain.InvoiceItemTaxData;
import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

public class CatalogItemMapper {

    private static final String NO_GTIN = "SEM GTIN";
    private static final String DEFAULT_CSOSN = "102";
    private static final String DEFAULT_SERVICE_UNIT = "UN";
    private static final BigDecimal MIN_UNIT_PRICE = new BigDecimal("0.01");
    private static final BigDecimal MAX_TAX_RATE = new BigDecimal("100.00");

    public static CatalogItemEntity toEntity(CatalogPhysicalItemCreateRequest request, Long companyId) {
        if (request == null) {
            return null;
        }

        CatalogItemEntity item = CatalogItemEntity.builder()
                .companyId(companyId)
                .categoryId(request.getCategoryId())
                .type(CatalogItemType.PHYSICAL)
                .internalCode(request.getInternalCode())
                .description(request.getDescription())
                .unitPrice(request.getUnitPrice())
                .unitOfMeasure(request.getUnitOfMeasure())
                .status(CatalogItemStatus.ACTIVE.name())
                .build();

        if (request.getFiscalData() != null) {
            applyPhysicalFiscalData(item, request.getFiscalData());
        }

        return item;
    }

    public static CatalogItemEntity toEntity(CatalogServiceItemCreateRequest request, Long companyId) {
        if (request == null) {
            return null;
        }

        CatalogItemEntity item = CatalogItemEntity.builder()
                .companyId(companyId)
                .categoryId(request.getCategoryId())
                .type(CatalogItemType.SERVICE)
                .internalCode(request.getInternalCode())
                .description(request.getDescription())
                .unitPrice(request.getUnitPrice())
                .unitOfMeasure(request.getUnitOfMeasure())
                .status(CatalogItemStatus.ACTIVE.name())
                .build();

        if (request.getFiscalData() != null) {
            applyServiceFiscalData(item, request.getFiscalData());
        }

        return item;
    }

    public static void updatePhysicalEntity(CatalogItemEntity item, CatalogPhysicalItemUpdateRequest request) {
        if (item == null || request == null) {
            return;
        }

        item.setCategoryId(request.getCategoryId());
        item.setInternalCode(request.getInternalCode());
        item.setDescription(request.getDescription());
        item.setUnitPrice(request.getUnitPrice());
        item.setUnitOfMeasure(request.getUnitOfMeasure());

        if (request.getFiscalData() != null) {
            applyPhysicalFiscalData(item, request.getFiscalData());
        }
    }

    public static void updateServiceEntity(CatalogItemEntity item, CatalogServiceItemUpdateRequest request) {
        if (item == null || request == null) {
            return;
        }

        item.setCategoryId(request.getCategoryId());
        item.setInternalCode(request.getInternalCode());
        item.setDescription(request.getDescription());
        item.setUnitPrice(request.getUnitPrice());
        item.setUnitOfMeasure(request.getUnitOfMeasure());

        if (request.getFiscalData() != null) {
            applyServiceFiscalData(item, request.getFiscalData());
        }
    }

    private static void applyPhysicalFiscalData(CatalogItemEntity item, CatalogPhysicalItemRequest fiscalData) {
        if (fiscalData == null) {
            return;
        }

        CatalogPhysicalItemEntity physicalItem = item.getPhysicalItem();
        if (physicalItem == null) {
            physicalItem = CatalogPhysicalItemEntity.builder()
                    .catalogItem(item)
                    .status(CatalogPhysicalItemStatus.ACTIVE)
                    .build();
            item.setPhysicalItem(physicalItem);
        }

        physicalItem.setNcm(fiscalData.getNcm());
        physicalItem.setDefaultCfop(fiscalData.getDefaultCfop());
        physicalItem.setDefaultCsosn(fiscalData.getDefaultCsosn() != null && !fiscalData.getDefaultCsosn().isBlank()
                ? fiscalData.getDefaultCsosn() : DEFAULT_CSOSN);
        physicalItem.setGtinEan(fiscalData.getGtinEan() != null && !fiscalData.getGtinEan().isBlank()
                ? fiscalData.getGtinEan() : NO_GTIN);
        physicalItem.setCest(fiscalData.getCest());
        physicalItem.setOrigin(fiscalData.getOrigin() != null ? fiscalData.getOrigin() : 0);
        physicalItem.setDefaultIcmsCreditRate(fiscalData.getDefaultIcmsCreditRate() != null
                ? fiscalData.getDefaultIcmsCreditRate() : BigDecimal.ZERO);
        physicalItem.setIcmsRate(fiscalData.getIcmsRate());
        physicalItem.setPisRate(fiscalData.getPisRate());
        physicalItem.setCofinsRate(fiscalData.getCofinsRate());
    }

    private static void applyServiceFiscalData(CatalogItemEntity item, CatalogServiceItemRequest fiscalData) {
        if (fiscalData == null) {
            return;
        }

        CatalogServiceItemEntity serviceItem = item.getServiceItem();
        if (serviceItem == null) {
            serviceItem = CatalogServiceItemEntity.builder()
                    .catalogItem(item)
                    .status(CatalogServiceItemStatus.ACTIVE)
                    .build();
            item.setServiceItem(serviceItem);
        }

        serviceItem.setLc116ServiceCode(fiscalData.getLc116ServiceCode());
        serviceItem.setCityTaxCode(fiscalData.getCityTaxCode());
        serviceItem.setIssRate(fiscalData.getIssRate() != null ? fiscalData.getIssRate() : BigDecimal.ZERO);
        serviceItem.setIssWithheld(Boolean.TRUE.equals(fiscalData.getIssWithheld()));
    }

    public static CatalogItemResponse toResponse(CatalogItemEntity entity) {
        if (entity == null) {
            return null;
        }
        return CatalogItemResponse.builder()
                .id(entity.getId())
                .companyId(entity.getCompanyId())
                .categoryId(entity.getCategoryId())
                .type(entity.getType())
                .internalCode(entity.getInternalCode())
                .status(entity.getStatus())
                .description(entity.getDescription())
                .unitPrice(entity.getUnitPrice())
                .unitOfMeasure(entity.getUnitOfMeasure())
                .physicalFiscalData(toPhysicalResponse(entity.getPhysicalItem()))
                .serviceFiscalData(toServiceResponse(entity.getServiceItem()))
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    public static CatalogPhysicalItemResponse toPhysicalResponse(CatalogPhysicalItemEntity entity) {
        if (entity == null) {
            return null;
        }
        return CatalogPhysicalItemResponse.builder()
                .catalogItemId(entity.getCatalogItemId())
                .ncm(entity.getNcm())
                .defaultCfop(entity.getDefaultCfop())
                .defaultCsosn(entity.getDefaultCsosn())
                .gtinEan(entity.getGtinEan())
                .cest(entity.getCest())
                .origin(entity.getOrigin())
                .defaultIcmsCreditRate(entity.getDefaultIcmsCreditRate())
                .icmsRate(entity.getIcmsRate())
                .pisRate(entity.getPisRate())
                .cofinsRate(entity.getCofinsRate())
                .build();
    }

    public static CatalogServiceItemResponse toServiceResponse(CatalogServiceItemEntity entity) {
        if (entity == null) {
            return null;
        }
        return CatalogServiceItemResponse.builder()
                .catalogItemId(entity.getCatalogItemId())
                .lc116ServiceCode(entity.getLc116ServiceCode())
                .cityTaxCode(entity.getCityTaxCode())
                .issRate(entity.getIssRate())
                .issWithheld(entity.getIssWithheld())
                .build();
    }

    public static CatalogItemSummaryResponse toSummaryResponse(CatalogItemEntity entity) {
        if (entity == null) {
            return null;
        }
        return CatalogItemSummaryResponse.builder()
                .id(entity.getId())
                .categoryId(entity.getCategoryId())
                .internalCode(entity.getInternalCode())
                .name(entity.getDescription())
                .type(entity.getType())
                .description(entity.getDescription())
                .unitPrice(entity.getUnitPrice())
                .build();
    }

    public static boolean isValidGtinEan(String gtinEan) {
        if (StringUtils.isBlank(gtinEan) || NO_GTIN.equalsIgnoreCase(gtinEan.trim())) {
            return false;
        }
        String digits = digitsOnly(gtinEan);
        return digits != null && digits.length() >= 8 && digits.length() <= 14 && !digits.chars().allMatch(c -> c == '0');
    }

    public static String normalizeGtinEan(String gtinEan) {
        if (!isValidGtinEan(gtinEan)) {
            return NO_GTIN;
        }
        return digitsOnly(gtinEan);
    }

    public static String resolveIdentifyingCode(InvoiceItemData item) {
        if (item == null) {
            return null;
        }
        if (item.isServiceItem()) {
            return trimToNull(item.getInternalContributorCode());
        }
        if (StringUtils.isNotBlank(item.getProductCode())) {
            return item.getProductCode().trim();
        }
        return null;
    }

    public static boolean hasIdentifyingCode(InvoiceItemData item) {
        if (item == null) {
            return false;
        }
        if (item.isServiceItem()) {
            return StringUtils.isNotBlank(resolveIdentifyingCode(item));
        }
        return isValidGtinEan(item.getGtinEan()) || StringUtils.isNotBlank(resolveIdentifyingCode(item));
    }

    public static Optional<String> validateCatalogCreatable(InvoiceItemData item) {
        if (item == null) {
            return Optional.of("Dados do item ausentes no XML.");
        }
        if (item.isServiceItem()) {
            return validateServiceCatalogCreatable(item);
        }
        if (StringUtils.isBlank(item.getDescription())) {
            return Optional.of("Descrição do item (xProd) ausente no XML.");
        }
        if (StringUtils.isBlank(item.getUnitOfMeasure())) {
            return Optional.of("Unidade de medida (uCom) ausente no XML.");
        }
        String ncm = digitsOnly(item.getNcm());
        if (ncm == null || ncm.length() != 8) {
            return Optional.of("NCM inválido ou ausente no XML (deve conter 8 dígitos).");
        }
        String cfop = digitsOnly(item.getCfop());
        if (cfop == null || cfop.length() != 4) {
            return Optional.of("CFOP inválido ou ausente no XML (deve conter 4 dígitos).");
        }
        BigDecimal resolvedUnitPrice = resolveUnitPrice(item);
        if (resolvedUnitPrice == null || resolvedUnitPrice.compareTo(MIN_UNIT_PRICE) < 0) {
            return Optional.of("Valor unitário inválido ou zerado no XML.");
        }
        return Optional.empty();
    }

    private static Optional<String> validateServiceCatalogCreatable(InvoiceItemData item) {
        if (StringUtils.isBlank(item.getInternalContributorCode())) {
            return Optional.of("Código interno do contribuinte (cIntContrib) ausente no XML.");
        }
        if (StringUtils.isBlank(item.getDescription())) {
            return Optional.of("Descrição do serviço ausente no XML.");
        }
        if (StringUtils.isBlank(item.getLc116ServiceCode())) {
            return Optional.of("Código de serviço LC 116 ausente no XML.");
        }
        BigDecimal resolvedUnitPrice = resolveUnitPrice(item);
        if (resolvedUnitPrice == null || resolvedUnitPrice.compareTo(MIN_UNIT_PRICE) < 0) {
            return Optional.of("Valor unitário inválido ou zerado no XML.");
        }
        return Optional.empty();
    }

    public static CatalogPhysicalItemCreateRequest toPhysicalCreateRequest(InvoiceItemData item, Long categoryId) {
        if (item == null) {
            return null;
        }

        InvoiceItemTaxData taxes = item.getTaxes();
        String internalCode = truncate(trimToNull(item.getProductCode()), 50);
        String description = truncate(trimToNull(item.getDescription()), 255);
        BigDecimal unitPrice = resolveUnitPrice(item).setScale(2, RoundingMode.HALF_UP);
        String unitOfMeasure = truncate(trimToNull(item.getUnitOfMeasure()), 10);
        String ncm = digitsOnly(item.getNcm());
        String cfop = digitsOnly(item.getCfop());
        String csosn = resolveCsosn(taxes);
        String gtinEan = normalizeGtinEan(item.getGtinEan());
        String cest = resolveCest(item.getCest());
        Integer origin = resolveOrigin(taxes);

        BigDecimal defaultIcmsCreditRate = taxes != null ? normalizeRate(taxes.getIcmsCreditRate(), BigDecimal.ZERO) : BigDecimal.ZERO;
        BigDecimal icmsRate = taxes != null ? normalizeRate(taxes.getIcmsRate(), null) : null;
        BigDecimal pisRate = taxes != null ? normalizeRate(taxes.getPisRate(), null) : null;
        BigDecimal cofinsRate = taxes != null ? normalizeRate(taxes.getCofinsRate(), null) : null;

        CatalogPhysicalItemRequest fiscalData = CatalogPhysicalItemRequest.builder()
                .ncm(ncm)
                .defaultCfop(cfop)
                .defaultCsosn(csosn)
                .gtinEan(gtinEan)
                .cest(cest)
                .origin(origin)
                .defaultIcmsCreditRate(defaultIcmsCreditRate)
                .icmsRate(icmsRate)
                .pisRate(pisRate)
                .cofinsRate(cofinsRate)
                .build();

        return CatalogPhysicalItemCreateRequest.builder()
                .internalCode(internalCode)
                .description(description)
                .unitPrice(unitPrice)
                .unitOfMeasure(unitOfMeasure)
                .categoryId(categoryId)
                .fiscalData(fiscalData)
                .build();
    }

    public static CatalogServiceItemCreateRequest toServiceCreateRequest(InvoiceItemData item, Long categoryId) {
        if (item == null) {
            return null;
        }

        String internalCode = truncate(trimToNull(resolveIdentifyingCode(item)), 50);
        String description = truncate(trimToNull(item.getDescription()), 255);
        BigDecimal unitPrice = resolveUnitPrice(item).setScale(2, RoundingMode.HALF_UP);
        String unitOfMeasure = StringUtils.isNotBlank(item.getUnitOfMeasure())
                ? truncate(item.getUnitOfMeasure().trim(), 10)
                : DEFAULT_SERVICE_UNIT;
        String lc116ServiceCode = truncate(trimToNull(item.getLc116ServiceCode()), 10);
        String cityTaxCode = truncate(trimToNull(item.getCityTaxCode()), 20);
        BigDecimal issRate = normalizeRate(item.getIssRate(), BigDecimal.ZERO);
        Boolean issWithheld = Boolean.TRUE.equals(item.getIssWithheld());

        CatalogServiceItemRequest fiscalData = CatalogServiceItemRequest.builder()
                .lc116ServiceCode(lc116ServiceCode)
                .cityTaxCode(cityTaxCode)
                .issRate(issRate)
                .issWithheld(issWithheld)
                .build();

        return CatalogServiceItemCreateRequest.builder()
                .internalCode(internalCode)
                .description(description)
                .unitPrice(unitPrice)
                .unitOfMeasure(unitOfMeasure)
                .categoryId(categoryId)
                .fiscalData(fiscalData)
                .build();
    }

    private static BigDecimal resolveUnitPrice(InvoiceItemData item) {
        if (item.getUnitPrice() != null && item.getUnitPrice().compareTo(MIN_UNIT_PRICE) >= 0) {
            return item.getUnitPrice();
        }
        if (item.getTotalPrice() != null
                && item.getTotalPrice().compareTo(BigDecimal.ZERO) > 0
                && item.getQuantity() != null
                && item.getQuantity().compareTo(BigDecimal.ZERO) > 0) {
            return item.getTotalPrice().divide(item.getQuantity(), 2, RoundingMode.HALF_UP);
        }
        return null;
    }

    private static String resolveCsosn(InvoiceItemTaxData taxes) {
        if (taxes == null || StringUtils.isBlank(taxes.getIcmsCstOrCsosn())) {
            return DEFAULT_CSOSN;
        }
        return truncate(taxes.getIcmsCstOrCsosn().trim(), 4);
    }

    private static String resolveCest(String rawCest) {
        String digits = digitsOnly(rawCest);
        return (digits != null && digits.length() == 7) ? digits : null;
    }

    private static Integer resolveOrigin(InvoiceItemTaxData taxes) {
        if (taxes == null || taxes.getOrigin() == null) {
            return 0;
        }
        int origin = taxes.getOrigin();
        return (origin >= 0 && origin <= 8) ? origin : 0;
    }

    private static BigDecimal normalizeRate(BigDecimal rate, BigDecimal fallback) {
        if (rate == null) {
            return fallback;
        }
        BigDecimal clamped = rate.compareTo(BigDecimal.ZERO) < 0
                ? BigDecimal.ZERO
                : (rate.compareTo(MAX_TAX_RATE) > 0 ? MAX_TAX_RATE : rate);
        return clamped.setScale(2, RoundingMode.HALF_UP);
    }

    private static String digitsOnly(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String digits = value.replaceAll("\\D", "");
        return digits.isEmpty() ? null : digits;
    }

    private static String trimToNull(String value) {
        return StringUtils.isNotBlank(value) ? value.trim() : null;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
