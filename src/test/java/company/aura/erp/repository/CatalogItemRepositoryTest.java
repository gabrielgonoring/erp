package company.aura.erp.repository;

import company.aura.erp.dto.catalog.CatalogItemSearchResponse;
import company.aura.erp.entity.CatalogItemEntity;
import company.aura.erp.entity.CatalogPhysicalItemEntity;
import company.aura.erp.enums.CatalogItemStatus;
import company.aura.erp.enums.CatalogItemType;
import company.aura.erp.enums.CatalogPhysicalItemStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class CatalogItemRepositoryTest {

    @Autowired
    private CatalogItemRepository catalogItemRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("findActiveSimplifiedByCompanyId e searchSimplified — Devem retornar itens ACTIVE paginados filtrando por descrição, id e internalCode")
    void shouldListAndFilterActiveCatalogItemsPaginated() {
        Long companyId = 10L;
        Long otherCompanyId = 20L;

        CatalogItemEntity monitor = saveItem(companyId, "EXT-MON-01", "Monitor Gamer 27", new BigDecimal("1500.00"), "UN", CatalogItemStatus.ACTIVE.name(), null);
        CatalogItemEntity service = saveItem(companyId, "SRV-CONS", "Consultoria Técnica", new BigDecimal("250.00"), "HR", CatalogItemStatus.ACTIVE.name(), null);
        CatalogItemEntity noCode = saveItem(companyId, null, "Cabo HDMI 2m", new BigDecimal("45.90"), "UN", CatalogItemStatus.ACTIVE.name(), null);

        // Devem ser ignorados
        saveItem(companyId, "DEL-01", "Monitor Antigo", new BigDecimal("500.00"), "UN", CatalogItemStatus.DELETED.name(), null);
        saveItem(companyId, "DEL-02", "Monitor Deletado", new BigDecimal("600.00"), "UN", CatalogItemStatus.ACTIVE.name(), LocalDateTime.now());
        saveItem(companyId, "INA-01", "Monitor Inativo", new BigDecimal("700.00"), "UN", "INACTIVE", null);
        saveItem(otherCompanyId, "EXT-MON-99", "Monitor Outra Empresa", new BigDecimal("999.00"), "UN", CatalogItemStatus.ACTIVE.name(), null);

        entityManager.flush();
        entityManager.clear();

        // Sem filtro: query dedicada findActiveSimplifiedByCompanyId
        Page<CatalogItemSearchResponse> allPage = catalogItemRepository.findActiveSimplifiedByCompanyId(
                companyId, PageRequest.of(0, 2, Sort.by("description"))
        );
        assertEquals(3, allPage.getTotalElements());
        assertEquals(2, allPage.getTotalPages());
        assertEquals(2, allPage.getContent().size());
        assertEquals(noCode.getId(), allPage.getContent().get(0).getId());
        assertNull(allPage.getContent().get(0).getInternalCode());
        assertEquals(new BigDecimal("45.90"), allPage.getContent().get(0).getUnitPrice());
        assertEquals("Cabo HDMI 2m", allPage.getContent().get(0).getDescription());
        assertEquals("UN", allPage.getContent().get(0).getUnitOfMeasure());

        // Filtro por descrição (case-insensitive)
        Page<CatalogItemSearchResponse> byDescription = catalogItemRepository.searchSimplified(
                companyId, "monitor", PageRequest.of(0, 20)
        );
        assertEquals(1, byDescription.getTotalElements());
        assertEquals(monitor.getId(), byDescription.getContent().get(0).getId());
        assertEquals("EXT-MON-01", byDescription.getContent().get(0).getInternalCode());
        assertEquals(new BigDecimal("1500.00"), byDescription.getContent().get(0).getUnitPrice());
        assertEquals("Monitor Gamer 27", byDescription.getContent().get(0).getDescription());
        assertEquals("UN", byDescription.getContent().get(0).getUnitOfMeasure());

        // Filtro por internalCode / id externo (case-insensitive)
        Page<CatalogItemSearchResponse> byExternalId = catalogItemRepository.searchSimplified(
                companyId, "srv-cons", PageRequest.of(0, 20)
        );
        assertEquals(1, byExternalId.getTotalElements());
        assertEquals(service.getId(), byExternalId.getContent().get(0).getId());
        assertEquals("HR", byExternalId.getContent().get(0).getUnitOfMeasure());

        // Filtro por id interno
        Page<CatalogItemSearchResponse> byId = catalogItemRepository.searchSimplified(
                companyId, String.valueOf(noCode.getId()), PageRequest.of(0, 20)
        );
        assertEquals(1, byId.getTotalElements());
        assertEquals(noCode.getId(), byId.getContent().get(0).getId());
    }

    @Test
    @DisplayName("findActiveByCompanyIdAndInternalCode e findActiveByCompanyIdAndGtinEan — Devem buscar apenas itens não excluídos da empresa")
    void shouldFindActiveItemsByInternalCodeAndGtinEan() {
        Long companyId = 10L;
        Long otherCompanyId = 20L;

        CatalogItemEntity active = savePhysicalItem(companyId, "SKU-100", "7891234567890", "Teclado", CatalogItemStatus.ACTIVE.name(), null);
        savePhysicalItem(companyId, "SKU-DEL", "7899999999999", "Teclado Deletado", CatalogItemStatus.DELETED.name(), null);
        savePhysicalItem(companyId, "SKU-DEL2", "7898888888888", "Teclado DeletedAt", CatalogItemStatus.ACTIVE.name(), LocalDateTime.now());
        savePhysicalItem(otherCompanyId, "SKU-100", "7891234567890", "Teclado Outra Empresa", CatalogItemStatus.ACTIVE.name(), null);

        entityManager.flush();
        entityManager.clear();

        List<CatalogItemEntity> byCode = catalogItemRepository.findActiveByCompanyIdAndInternalCode(companyId, " sku-100 ");
        assertEquals(1, byCode.size());
        assertEquals(active.getId(), byCode.get(0).getId());

        List<CatalogItemEntity> byGtin = catalogItemRepository.findActiveByCompanyIdAndGtinEan(companyId, "7891234567890");
        assertEquals(1, byGtin.size());
        assertEquals(active.getId(), byGtin.get(0).getId());

        assertTrue(catalogItemRepository.findActiveByCompanyIdAndInternalCode(companyId, "SKU-DEL").isEmpty());
        assertTrue(catalogItemRepository.findActiveByCompanyIdAndGtinEan(companyId, "7898888888888").isEmpty());
    }

    private CatalogItemEntity saveItem(
            Long companyId,
            String internalCode,
            String description,
            BigDecimal unitPrice,
            String unitOfMeasure,
            String status,
            LocalDateTime deletedAt
    ) {
        return catalogItemRepository.saveAndFlush(
                CatalogItemEntity.builder()
                        .companyId(companyId)
                        .type(CatalogItemType.PHYSICAL)
                        .internalCode(internalCode)
                        .description(description)
                        .unitPrice(unitPrice)
                        .unitOfMeasure(unitOfMeasure)
                        .status(status)
                        .deletedAt(deletedAt)
                        .build()
        );
    }

    private CatalogItemEntity savePhysicalItem(
            Long companyId,
            String internalCode,
            String gtinEan,
            String description,
            String status,
            LocalDateTime deletedAt
    ) {
        CatalogItemEntity item = CatalogItemEntity.builder()
                .companyId(companyId)
                .type(CatalogItemType.PHYSICAL)
                .internalCode(internalCode)
                .description(description)
                .unitPrice(new BigDecimal("100.00"))
                .unitOfMeasure("UN")
                .status(status)
                .deletedAt(deletedAt)
                .build();

        CatalogPhysicalItemEntity physical = CatalogPhysicalItemEntity.builder()
                .catalogItem(item)
                .ncm("84716052")
                .defaultCfop("5102")
                .gtinEan(gtinEan)
                .status(CatalogPhysicalItemStatus.ACTIVE)
                .build();

        item.setPhysicalItem(physical);
        return catalogItemRepository.saveAndFlush(item);
    }
}
