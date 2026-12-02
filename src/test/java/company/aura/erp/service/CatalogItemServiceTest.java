package company.aura.erp.service;

import company.aura.erp.dto.catalog.*;
import company.aura.erp.entity.CatalogCategoryEntity;
import company.aura.erp.entity.CatalogItemEntity;
import company.aura.erp.entity.CatalogPhysicalItemEntity;
import company.aura.erp.entity.CatalogServiceItemEntity;
import company.aura.erp.enums.CatalogCategoryStatus;
import company.aura.erp.enums.CatalogItemStatus;
import company.aura.erp.enums.CatalogItemType;
import company.aura.erp.enums.CatalogPhysicalItemStatus;
import company.aura.erp.enums.CatalogServiceItemStatus;
import company.aura.erp.repository.CatalogCategoryRepository;
import company.aura.erp.repository.CatalogItemRepository;
import company.aura.erp.repository.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogItemServiceTest {

    @Mock
    private CatalogItemRepository catalogItemRepository;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private CatalogCategoryRepository catalogCategoryRepository;

    @InjectMocks
    private CatalogItemService catalogItemService;

    private CatalogItemEntity activePhysicalItem;
    private CatalogItemEntity activeServiceItem;

    @BeforeEach
    void setUp() {
        activePhysicalItem = CatalogItemEntity.builder()
                .id(1L)
                .companyId(10L)
                .type(CatalogItemType.PHYSICAL)
                .internalCode("PROD-001")
                .description("Monitor Gamer 27")
                .unitPrice(new BigDecimal("1500.00"))
                .unitOfMeasure("UN")
                .status(CatalogItemStatus.ACTIVE.name())
                .build();

        CatalogPhysicalItemEntity physicalEntity = CatalogPhysicalItemEntity.builder()
                .catalogItemId(1L)
                .catalogItem(activePhysicalItem)
                .ncm("85285200")
                .defaultCfop("5102")
                .defaultCsosn("102")
                .gtinEan("7891234567890")
                .origin(0)
                .status(CatalogPhysicalItemStatus.ACTIVE)
                .build();
        activePhysicalItem.setPhysicalItem(physicalEntity);

        activeServiceItem = CatalogItemEntity.builder()
                .id(2L)
                .companyId(10L)
                .type(CatalogItemType.SERVICE)
                .internalCode("SRV-001")
                .description("Desenvolvimento de Software")
                .unitPrice(new BigDecimal("250.00"))
                .unitOfMeasure("HR")
                .status(CatalogItemStatus.ACTIVE.name())
                .build();

        CatalogServiceItemEntity serviceEntity = CatalogServiceItemEntity.builder()
                .catalogItemId(2L)
                .catalogItem(activeServiceItem)
                .lc116ServiceCode("01.07")
                .issRate(new BigDecimal("5.00"))
                .issWithheld(false)
                .status(CatalogServiceItemStatus.ACTIVE)
                .build();
        activeServiceItem.setServiceItem(serviceEntity);
    }

    @Test
    void shouldSavePhysicalDirectly() {
        when(companyRepository.existsById(10L)).thenReturn(true);
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> {
                    CatalogItemEntity saved = invocation.getArgument(0);
                    saved.setId(1L);
                    return saved;
                });

        CatalogPhysicalItemRequest fiscalData = CatalogPhysicalItemRequest.builder()
                .ncm("85285200")
                .defaultCfop("5102")
                .defaultCsosn("102")
                .gtinEan("7891234567890")
                .origin(0)
                .defaultIcmsCreditRate(BigDecimal.ZERO)
                .build();
        CatalogPhysicalItemCreateRequest request = new CatalogPhysicalItemCreateRequest(
                "PROD-001", "Monitor Gamer 27", new BigDecimal("1500.00"), "UN",
                fiscalData
        );

        CatalogItemResponse response = catalogItemService.savePhysical(request, 10L);

        assertNotNull(response);
        assertEquals(CatalogItemType.PHYSICAL, response.getType());
        assertEquals("ACTIVE", response.getStatus());
        assertNotNull(response.getPhysicalFiscalData());
        assertEquals("85285200", response.getPhysicalFiscalData().getNcm());
        verify(catalogItemRepository).save(any(CatalogItemEntity.class));
    }

    @Test
    void shouldSavePhysicalWithoutFiscalData() {
        when(companyRepository.existsById(10L)).thenReturn(true);
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> {
                    CatalogItemEntity saved = invocation.getArgument(0);
                    saved.setId(1L);
                    return saved;
                });

        CatalogPhysicalItemCreateRequest request = new CatalogPhysicalItemCreateRequest(
                "PROD-002", "Mouse Sem Fio", new BigDecimal("120.00"), "UN",
                null
        );

        CatalogItemResponse response = catalogItemService.savePhysical(request, 10L);

        ArgumentCaptor<CatalogItemEntity> captor = ArgumentCaptor.forClass(CatalogItemEntity.class);
        verify(catalogItemRepository).save(captor.capture());
        assertNull(captor.getValue().getPhysicalItem());

        assertNotNull(response);
        assertEquals(CatalogItemType.PHYSICAL, response.getType());
        assertEquals("Mouse Sem Fio", response.getDescription());
        assertNull(response.getPhysicalFiscalData());
    }

    @Test
    void shouldSaveServiceDirectly() {
        when(companyRepository.existsById(10L)).thenReturn(true);
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> {
                    CatalogItemEntity saved = invocation.getArgument(0);
                    saved.setId(2L);
                    return saved;
                });

        CatalogServiceItemRequest fiscalData = CatalogServiceItemRequest.builder()
                .lc116ServiceCode("01.07")
                .cityTaxCode("12345")
                .issRate(new BigDecimal("5.00"))
                .issWithheld(false)
                .build();
        CatalogServiceItemCreateRequest request = new CatalogServiceItemCreateRequest(
                "SRV-001", "Desenvolvimento de Software", new BigDecimal("250.00"), "HR",
                fiscalData
        );

        CatalogItemResponse response = catalogItemService.saveService(request, 10L);

        assertNotNull(response);
        assertEquals(CatalogItemType.SERVICE, response.getType());
        assertEquals("ACTIVE", response.getStatus());
        assertNotNull(response.getServiceFiscalData());
        assertEquals("01.07", response.getServiceFiscalData().getLc116ServiceCode());
        verify(catalogItemRepository).save(any(CatalogItemEntity.class));
    }

    @Test
    void shouldSaveServiceWithoutFiscalData() {
        when(companyRepository.existsById(10L)).thenReturn(true);
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> {
                    CatalogItemEntity saved = invocation.getArgument(0);
                    saved.setId(2L);
                    return saved;
                });

        CatalogServiceItemCreateRequest request = new CatalogServiceItemCreateRequest(
                "SRV-002", "Corte de Cabelo", new BigDecimal("80.00"), "UN",
                null
        );

        CatalogItemResponse response = catalogItemService.saveService(request, 10L);

        ArgumentCaptor<CatalogItemEntity> captor = ArgumentCaptor.forClass(CatalogItemEntity.class);
        verify(catalogItemRepository).save(captor.capture());
        assertNull(captor.getValue().getServiceItem());

        assertNotNull(response);
        assertEquals(CatalogItemType.SERVICE, response.getType());
        assertEquals("Corte de Cabelo", response.getDescription());
        assertNull(response.getServiceFiscalData());
    }

    @Test
    void shouldUpdatePhysicalDirectly() {
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(activePhysicalItem));
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CatalogPhysicalItemRequest fiscalData = CatalogPhysicalItemRequest.builder()
                .ncm("85285200")
                .defaultCfop("5102")
                .defaultCsosn("102")
                .gtinEan("SEM GTIN")
                .origin(0)
                .defaultIcmsCreditRate(BigDecimal.ZERO)
                .build();
        CatalogPhysicalItemUpdateRequest request = new CatalogPhysicalItemUpdateRequest(
                "PROD-001-ALT", "Monitor Gamer 27 Atualizado", new BigDecimal("1600.00"), "UN",
                fiscalData
        );

        CatalogItemResponse response = catalogItemService.updatePhysical(1L, request, 10L);

        assertNotNull(response);
        assertEquals("Monitor Gamer 27 Atualizado", response.getDescription());
        assertEquals(new BigDecimal("1600.00"), response.getUnitPrice());
        assertEquals("SEM GTIN", response.getPhysicalFiscalData().getGtinEan());
        verify(catalogItemRepository).save(activePhysicalItem);
    }

    @Test
    void shouldUpdatePhysicalWithoutCreatingOrModifyingFiscalDataWhenOmitted() {
        CatalogItemEntity itemWithoutFiscal = CatalogItemEntity.builder()
                .id(10L)
                .companyId(10L)
                .type(CatalogItemType.PHYSICAL)
                .internalCode("PROD-010")
                .description("Teclado")
                .unitPrice(new BigDecimal("100.00"))
                .unitOfMeasure("UN")
                .status(CatalogItemStatus.ACTIVE.name())
                .build();

        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(10L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(itemWithoutFiscal));
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CatalogPhysicalItemUpdateRequest request = new CatalogPhysicalItemUpdateRequest(
                "PROD-010", "Teclado Mecânico", new BigDecimal("250.00"), "UN",
                null
        );

        CatalogItemResponse response = catalogItemService.updatePhysical(10L, request, 10L);

        assertEquals("Teclado Mecânico", response.getDescription());
        assertEquals(new BigDecimal("250.00"), response.getUnitPrice());
        assertNull(itemWithoutFiscal.getPhysicalItem());
        assertNull(response.getPhysicalFiscalData());

        // Também deve preservar physicalItem já existente quando fiscalData no payload for null
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(activePhysicalItem));
        CatalogItemResponse preservedResponse = catalogItemService.updatePhysical(1L, request, 10L);
        assertNotNull(preservedResponse.getPhysicalFiscalData());
        assertEquals("85285200", preservedResponse.getPhysicalFiscalData().getNcm());
    }

    @Test
    void shouldCreateFiscalDataOnUpdatePhysicalWhenPreviouslyAbsent() {
        CatalogItemEntity itemWithoutFiscal = CatalogItemEntity.builder()
                .id(10L)
                .companyId(10L)
                .type(CatalogItemType.PHYSICAL)
                .internalCode("PROD-010")
                .description("Teclado")
                .unitPrice(new BigDecimal("100.00"))
                .unitOfMeasure("UN")
                .status(CatalogItemStatus.ACTIVE.name())
                .build();

        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(10L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(itemWithoutFiscal));
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CatalogPhysicalItemRequest fiscalData = CatalogPhysicalItemRequest.builder()
                .ncm("84716052")
                .defaultCfop("5102")
                .build();
        CatalogPhysicalItemUpdateRequest request = new CatalogPhysicalItemUpdateRequest(
                "PROD-010", "Teclado Mecânico", new BigDecimal("250.00"), "UN",
                fiscalData
        );

        CatalogItemResponse response = catalogItemService.updatePhysical(10L, request, 10L);

        assertNotNull(response.getPhysicalFiscalData());
        assertEquals("84716052", response.getPhysicalFiscalData().getNcm());
        assertEquals("102", response.getPhysicalFiscalData().getDefaultCsosn());
        assertEquals("SEM GTIN", response.getPhysicalFiscalData().getGtinEan());
    }

    @Test
    void shouldThrowBadRequestWhenUpdatingServiceItemWithPhysicalUpdate() {
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(2L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(activeServiceItem));

        CatalogPhysicalItemUpdateRequest request = new CatalogPhysicalItemUpdateRequest(
                "SRV-001", "Monitor", new BigDecimal("100.00"), "UN",
                null
        );

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                catalogItemService.updatePhysical(2L, request, 10L)
        );
        assertTrue(ex.getMessage().contains("é do tipo SERVIÇO e não pode ser atualizado como produto físico"));
        verify(catalogItemRepository, never()).save(any());
    }

    @Test
    void shouldUpdateServiceDirectly() {
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(2L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(activeServiceItem));
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CatalogServiceItemRequest fiscalData = CatalogServiceItemRequest.builder()
                .lc116ServiceCode("01.08")
                .cityTaxCode("54321")
                .issRate(new BigDecimal("4.00"))
                .issWithheld(true)
                .build();
        CatalogServiceItemUpdateRequest request = new CatalogServiceItemUpdateRequest(
                "SRV-001-ALT", "Desenvolvimento Web", new BigDecimal("300.00"), "HR",
                fiscalData
        );

        CatalogItemResponse response = catalogItemService.updateService(2L, request, 10L);

        assertNotNull(response);
        assertEquals("Desenvolvimento Web", response.getDescription());
        assertEquals("01.08", response.getServiceFiscalData().getLc116ServiceCode());
        verify(catalogItemRepository).save(activeServiceItem);
    }

    @Test
    void shouldUpdateServiceWithoutCreatingOrModifyingFiscalDataWhenOmitted() {
        CatalogItemEntity itemWithoutFiscal = CatalogItemEntity.builder()
                .id(20L)
                .companyId(10L)
                .type(CatalogItemType.SERVICE)
                .internalCode("SRV-020")
                .description("Manutenção")
                .unitPrice(new BigDecimal("150.00"))
                .unitOfMeasure("UN")
                .status(CatalogItemStatus.ACTIVE.name())
                .build();

        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(20L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(itemWithoutFiscal));
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CatalogServiceItemUpdateRequest request = new CatalogServiceItemUpdateRequest(
                "SRV-020", "Manutenção Preventiva", new BigDecimal("180.00"), "UN",
                null
        );

        CatalogItemResponse response = catalogItemService.updateService(20L, request, 10L);

        assertEquals("Manutenção Preventiva", response.getDescription());
        assertNull(itemWithoutFiscal.getServiceItem());
        assertNull(response.getServiceFiscalData());

        // Também deve preservar serviceItem já existente quando fiscalData no payload for null
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(2L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(activeServiceItem));
        CatalogItemResponse preservedResponse = catalogItemService.updateService(2L, request, 10L);
        assertNotNull(preservedResponse.getServiceFiscalData());
        assertEquals("01.07", preservedResponse.getServiceFiscalData().getLc116ServiceCode());
    }

    @Test
    void shouldThrowBadRequestWhenUpdatingPhysicalItemWithServiceUpdate() {
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(activePhysicalItem));

        CatalogServiceItemUpdateRequest request = new CatalogServiceItemUpdateRequest(
                "PROD-001", "Serviço", new BigDecimal("100.00"), "HR",
                null
        );

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                catalogItemService.updateService(1L, request, 10L)
        );
        assertTrue(ex.getMessage().contains("é do tipo FÍSICO e não pode ser atualizado como serviço"));
        verify(catalogItemRepository, never()).save(any());
    }

    @Test
    void shouldThrowNotFoundWhenCompanyDoesNotExistOnCreate() {
        when(companyRepository.existsById(99L)).thenReturn(false);

        CatalogPhysicalItemCreateRequest request = new CatalogPhysicalItemCreateRequest(
                "PROD-001", "Monitor", new BigDecimal("100.00"), "UN",
                null
        );

        assertThrows(ResponseStatusException.class, () ->
                catalogItemService.savePhysical(request, 99L)
        );
    }

    @Test
    void shouldFindCatalogItemById() {
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(activePhysicalItem));

        CatalogItemResponse response = catalogItemService.findById(1L, 10L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals("Monitor Gamer 27", response.getDescription());
        assertNotNull(response.getPhysicalFiscalData());
    }

    @Test
    void shouldThrowNotFoundWhenItemDoesNotExistOrIsDeleted() {
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(99L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () ->
                catalogItemService.findById(99L, 10L)
        );
    }

    @Test
    void shouldDeleteCatalogItemByChangingStatusToDeleted() {
        when(catalogItemRepository.findByIdAndCompanyIdAndStatusNot(1L, 10L, CatalogItemStatus.DELETED.name()))
                .thenReturn(Optional.of(activePhysicalItem));
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        catalogItemService.delete(1L, 10L);

        assertEquals(CatalogItemStatus.DELETED.name(), activePhysicalItem.getStatus());
        verify(catalogItemRepository).save(activePhysicalItem);
        verify(catalogItemRepository, never()).delete(any());
        verify(catalogItemRepository, never()).deleteById(any());
    }

    @Test
    void shouldListSummarizedCatalogItemsCallingRepository() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<CatalogItemEntity> page = new PageImpl<>(List.of(activePhysicalItem));

        when(catalogItemRepository.searchByCompanyIdAndTerm(eq(10L), eq("Monitor"), isNull(), isNull(), eq(pageable)))
                .thenReturn(page);

        Page<CatalogItemSummaryResponse> result = catalogItemService.listSummarized("Monitor", 10L, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        assertEquals("Monitor Gamer 27", result.getContent().get(0).getName());
        assertEquals("Monitor Gamer 27", result.getContent().get(0).getDescription());
        assertEquals("PROD-001", result.getContent().get(0).getInternalCode());
    }

    @Test
    void shouldListSummarizedCatalogItemsFilteredByCategoryAndType() {
        Pageable pageable = PageRequest.of(0, 10);
        activeServiceItem.setCategoryId(7L);
        Page<CatalogItemEntity> page = new PageImpl<>(List.of(activeServiceItem));

        when(catalogItemRepository.searchByCompanyIdAndTerm(eq(10L), isNull(), eq(7L), eq(CatalogItemType.SERVICE), eq(pageable)))
                .thenReturn(page);

        Page<CatalogItemSummaryResponse> result = catalogItemService.listSummarized(null, 7L, CatalogItemType.SERVICE, 10L, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        assertEquals(7L, result.getContent().get(0).getCategoryId());
        assertEquals(CatalogItemType.SERVICE, result.getContent().get(0).getType());
    }

    @Test
    void shouldSearchCatalogItemsTrimmingSearchTerm() {
        Pageable pageable = PageRequest.of(0, 20);
        CatalogItemSearchResponse item = new CatalogItemSearchResponse(
                1L, "PROD-001", new BigDecimal("1500.00"), "Monitor Gamer 27", "UN"
        );
        Page<CatalogItemSearchResponse> page = new PageImpl<>(List.of(item), pageable, 1);

        when(catalogItemRepository.searchSimplified(10L, "Monitor", pageable)).thenReturn(page);

        Page<CatalogItemSearchResponse> result = catalogItemService.search("  Monitor  ", 10L, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        assertEquals(item, result.getContent().get(0));
        verify(catalogItemRepository).searchSimplified(10L, "Monitor", pageable);
        verify(catalogItemRepository, never()).findActiveSimplifiedByCompanyId(any(), any());
    }

    @Test
    void shouldSearchCatalogItemsCallingUnfilteredQueryWhenSearchIsBlank() {
        Pageable pageable = PageRequest.of(0, 20);
        CatalogItemSearchResponse item = new CatalogItemSearchResponse(
                1L, "PROD-001", new BigDecimal("1500.00"), "Monitor Gamer 27", "UN"
        );
        Page<CatalogItemSearchResponse> page = new PageImpl<>(List.of(item), pageable, 1);

        when(catalogItemRepository.findActiveSimplifiedByCompanyId(10L, pageable)).thenReturn(page);

        Page<CatalogItemSearchResponse> result = catalogItemService.search("   ", 10L, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        verify(catalogItemRepository).findActiveSimplifiedByCompanyId(10L, pageable);
        verify(catalogItemRepository, never()).searchSimplified(any(), any(), any());
    }

    @Test
    void shouldSavePhysicalWithCategoryId() {
        when(companyRepository.existsById(10L)).thenReturn(true);
        when(catalogCategoryRepository.findByIdAndCompanyIdAndStatusNot(5L, 10L, CatalogCategoryStatus.DELETED))
                .thenReturn(Optional.of(CatalogCategoryEntity.builder().id(5L).companyId(10L).name("Periféricos").build()));
        when(catalogItemRepository.save(any(CatalogItemEntity.class)))
                .thenAnswer(invocation -> {
                    CatalogItemEntity saved = invocation.getArgument(0);
                    saved.setId(1L);
                    return saved;
                });

        CatalogPhysicalItemRequest fiscalData = CatalogPhysicalItemRequest.builder()
                .ncm("85285200")
                .defaultCfop("5102")
                .defaultCsosn("102")
                .gtinEan("7891234567890")
                .origin(0)
                .defaultIcmsCreditRate(BigDecimal.ZERO)
                .build();
        CatalogPhysicalItemCreateRequest request = new CatalogPhysicalItemCreateRequest(
                "PROD-001", "Monitor Gamer 27", new BigDecimal("1500.00"), "UN",
                5L, fiscalData
        );

        CatalogItemResponse response = catalogItemService.savePhysical(request, 10L);

        assertNotNull(response);
        assertEquals(5L, response.getCategoryId());
    }
}
