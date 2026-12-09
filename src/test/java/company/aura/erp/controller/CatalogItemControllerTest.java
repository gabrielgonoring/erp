package company.aura.erp.controller;

import company.aura.erp.dto.catalog.*;
import company.aura.erp.enums.CatalogItemType;
import company.aura.erp.security.UserPrincipal;
import company.aura.erp.service.CatalogItemService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogItemControllerTest {

    @Mock
    private CatalogItemService catalogItemService;

    @InjectMocks
    private CatalogItemController catalogItemController;

    private UserPrincipal userPrincipal;
    private Validator validator;

    @BeforeEach
    void setUp() {
        userPrincipal = UserPrincipal.builder()
                .id(1L)
                .companyId(10L)
                .email("user@company.com")
                .authorities(Collections.emptyList())
                .build();
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void shouldCreatePhysicalCatalogItemAndReturnCreated() {
        CatalogPhysicalItemRequest fiscalData = CatalogPhysicalItemRequest.builder()
                .ncm("85285200")
                .defaultCfop("5102")
                .defaultCsosn("102")
                .gtinEan("SEM GTIN")
                .origin(0)
                .defaultIcmsCreditRate(BigDecimal.ZERO)
                .build();
        CatalogPhysicalItemCreateRequest request = CatalogPhysicalItemCreateRequest.builder()
                .internalCode("PROD-001")
                .description("Monitor")
                .unitPrice(new BigDecimal("1200.00"))
                .unitOfMeasure("UN")
                .fiscalData(fiscalData)
                .build();

        CatalogItemResponse expectedResponse = CatalogItemResponse.builder()
                .id(1L)
                .companyId(10L)
                .type(CatalogItemType.PHYSICAL)
                .internalCode("PROD-001")
                .status("ACTIVE")
                .description("Monitor")
                .unitPrice(new BigDecimal("1200.00"))
                .unitOfMeasure("UN")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(catalogItemService.savePhysical(request, 10L)).thenReturn(expectedResponse);

        ResponseEntity<CatalogItemResponse> response = catalogItemController.createPhysical(request, userPrincipal);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1L, response.getBody().getId());
        verify(catalogItemService).savePhysical(request, 10L);
    }

    @Test
    void shouldCreateServiceCatalogItemAndReturnCreated() {
        CatalogServiceItemRequest fiscalData = CatalogServiceItemRequest.builder()
                .lc116ServiceCode("01.07")
                .cityTaxCode("123")
                .issRate(new BigDecimal("5.00"))
                .issWithheld(false)
                .build();
        CatalogServiceItemCreateRequest request = CatalogServiceItemCreateRequest.builder()
                .internalCode("SRV-001")
                .description("Consultoria")
                .unitPrice(new BigDecimal("200.00"))
                .unitOfMeasure("HR")
                .fiscalData(fiscalData)
                .build();

        CatalogItemResponse expectedResponse = CatalogItemResponse.builder()
                .id(2L)
                .companyId(10L)
                .type(CatalogItemType.SERVICE)
                .internalCode("SRV-001")
                .status("ACTIVE")
                .description("Consultoria")
                .unitPrice(new BigDecimal("200.00"))
                .unitOfMeasure("HR")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(catalogItemService.saveService(request, 10L)).thenReturn(expectedResponse);

        ResponseEntity<CatalogItemResponse> response = catalogItemController.createService(request, userPrincipal);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(2L, response.getBody().getId());
        verify(catalogItemService).saveService(request, 10L);
    }

    @Test
    void shouldUpdatePhysicalCatalogItemAndReturnOk() {
        CatalogPhysicalItemRequest fiscalData = CatalogPhysicalItemRequest.builder()
                .ncm("85285200")
                .defaultCfop("5102")
                .defaultCsosn("102")
                .gtinEan("SEM GTIN")
                .origin(0)
                .defaultIcmsCreditRate(BigDecimal.ZERO)
                .build();
        CatalogPhysicalItemUpdateRequest request = CatalogPhysicalItemUpdateRequest.builder()
                .internalCode("PROD-001-ALT")
                .description("Monitor Alterado")
                .unitPrice(new BigDecimal("1300.00"))
                .unitOfMeasure("UN")
                .fiscalData(fiscalData)
                .build();

        CatalogItemResponse expectedResponse = CatalogItemResponse.builder()
                .id(1L)
                .companyId(10L)
                .type(CatalogItemType.PHYSICAL)
                .internalCode("PROD-001-ALT")
                .status("ACTIVE")
                .description("Monitor Alterado")
                .unitPrice(new BigDecimal("1300.00"))
                .unitOfMeasure("UN")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(catalogItemService.updatePhysical(1L, request, 10L)).thenReturn(expectedResponse);

        ResponseEntity<CatalogItemResponse> response = catalogItemController.updatePhysical(1L, request, userPrincipal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Monitor Alterado", response.getBody().getDescription());
        verify(catalogItemService).updatePhysical(1L, request, 10L);
    }

    @Test
    void shouldUpdateServiceCatalogItemAndReturnOk() {
        CatalogServiceItemRequest fiscalData = CatalogServiceItemRequest.builder()
                .lc116ServiceCode("01.07")
                .cityTaxCode("123")
                .issRate(new BigDecimal("5.00"))
                .issWithheld(true)
                .build();
        CatalogServiceItemUpdateRequest request = CatalogServiceItemUpdateRequest.builder()
                .internalCode("SRV-001-ALT")
                .description("Consultoria Avançada")
                .unitPrice(new BigDecimal("350.00"))
                .unitOfMeasure("HR")
                .fiscalData(fiscalData)
                .build();

        CatalogItemResponse expectedResponse = CatalogItemResponse.builder()
                .id(2L)
                .companyId(10L)
                .type(CatalogItemType.SERVICE)
                .internalCode("SRV-001-ALT")
                .status("ACTIVE")
                .description("Consultoria Avançada")
                .unitPrice(new BigDecimal("350.00"))
                .unitOfMeasure("HR")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(catalogItemService.updateService(2L, request, 10L)).thenReturn(expectedResponse);

        ResponseEntity<CatalogItemResponse> response = catalogItemController.updateService(2L, request, userPrincipal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Consultoria Avançada", response.getBody().getDescription());
        verify(catalogItemService).updateService(2L, request, 10L);
    }

    @Test
    void shouldAllowNullFiscalDataAndRequireAllMandatoryFiscalFieldsWhenInformed() {
        // Sem fiscalData -> válido
        assertTrue(validator.validate(new CatalogPhysicalItemCreateRequest(
                "PROD-001", "Monitor", new BigDecimal("1200.00"), "UN", null
        )).isEmpty());
        assertTrue(validator.validate(new CatalogPhysicalItemUpdateRequest(
                "PROD-001", "Monitor", new BigDecimal("1200.00"), "UN", null
        )).isEmpty());
        assertTrue(validator.validate(new CatalogServiceItemCreateRequest(
                "SRV-001", "Consultoria", new BigDecimal("200.00"), "HR", null
        )).isEmpty());
        assertTrue(validator.validate(new CatalogServiceItemUpdateRequest(
                "SRV-001", "Consultoria", new BigDecimal("200.00"), "HR", null
        )).isEmpty());

        // Com fiscalData informado porém faltando obrigatórios (ncm e defaultCfop) -> inválido
        CatalogPhysicalItemRequest incompletePhysical = CatalogPhysicalItemRequest.builder()
                .defaultCsosn("102")
                .origin(0)
                .build();
        Set<ConstraintViolation<CatalogPhysicalItemCreateRequest>> physicalCreateViolations = validator.validate(
                new CatalogPhysicalItemCreateRequest("PROD-001", "Monitor", new BigDecimal("1200.00"), "UN", incompletePhysical)
        );
        assertEquals(2, physicalCreateViolations.size());

        Set<ConstraintViolation<CatalogPhysicalItemUpdateRequest>> physicalUpdateViolations = validator.validate(
                new CatalogPhysicalItemUpdateRequest("PROD-001", "Monitor", new BigDecimal("1200.00"), "UN", incompletePhysical)
        );
        assertEquals(2, physicalUpdateViolations.size());

        // Com fiscalData informado porém faltando obrigatórios (lc116ServiceCode e issRate) -> inválido
        CatalogServiceItemRequest incompleteService = CatalogServiceItemRequest.builder()
                .cityTaxCode("123")
                .issWithheld(false)
                .build();
        Set<ConstraintViolation<CatalogServiceItemCreateRequest>> serviceCreateViolations = validator.validate(
                new CatalogServiceItemCreateRequest("SRV-001", "Consultoria", new BigDecimal("200.00"), "HR", incompleteService)
        );
        assertEquals(2, serviceCreateViolations.size());

        Set<ConstraintViolation<CatalogServiceItemUpdateRequest>> serviceUpdateViolations = validator.validate(
                new CatalogServiceItemUpdateRequest("SRV-001", "Consultoria", new BigDecimal("200.00"), "HR", incompleteService)
        );
        assertEquals(2, serviceUpdateViolations.size());
    }

    @Test
    void shouldSearchCatalogItemsAndReturnOk() {
        Pageable pageable = PageRequest.of(0, 20);
        CatalogItemSearchResponse item = new CatalogItemSearchResponse(
                1L, "PROD-001", new BigDecimal("1200.00"), "Monitor", "UN"
        );
        Page<CatalogItemSearchResponse> page = new PageImpl<>(List.of(item), pageable, 1);

        when(catalogItemService.search("Monitor", 10L, pageable)).thenReturn(page);

        ResponseEntity<Page<CatalogItemSearchResponse>> response = catalogItemController.search(
                "Monitor", pageable, userPrincipal
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1, response.getBody().getTotalElements());
        assertEquals(item, response.getBody().getContent().get(0));
        verify(catalogItemService).search("Monitor", 10L, pageable);
    }

    @Test
    void shouldFindByIdAndReturnOk() {
        CatalogItemResponse expectedResponse = CatalogItemResponse.builder()
                .id(1L)
                .companyId(10L)
                .type(CatalogItemType.PHYSICAL)
                .internalCode("PROD-001")
                .status("ACTIVE")
                .description("Monitor")
                .unitPrice(new BigDecimal("1200.00"))
                .unitOfMeasure("UN")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(catalogItemService.findById(1L, 10L)).thenReturn(expectedResponse);

        ResponseEntity<CatalogItemResponse> response = catalogItemController.findById(1L, userPrincipal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1L, response.getBody().getId());
        verify(catalogItemService).findById(1L, 10L);
    }

    @Test
    void shouldListSummarizedAndReturnOk() {
        Pageable pageable = PageRequest.of(0, 20);
        CatalogItemSummaryResponse summary = new CatalogItemSummaryResponse(
                1L, 5L, "PROD-001", "Monitor", CatalogItemType.PHYSICAL, "Monitor", new BigDecimal("1200.00")
        );
        Page<CatalogItemSummaryResponse> page = new PageImpl<>(List.of(summary));

        when(catalogItemService.listSummarized("Monitor", 5L, CatalogItemType.PHYSICAL, 10L, pageable)).thenReturn(page);

        ResponseEntity<Page<CatalogItemSummaryResponse>> response = catalogItemController.list(
                "Monitor", 5L, CatalogItemType.PHYSICAL, pageable, userPrincipal
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1, response.getBody().getTotalElements());
        verify(catalogItemService).listSummarized("Monitor", 5L, CatalogItemType.PHYSICAL, 10L, pageable);
    }

    @Test
    void shouldDeleteAndReturnNoContent() {
        ResponseEntity<Void> response = catalogItemController.delete(1L, userPrincipal);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(catalogItemService).delete(1L, 10L);
    }
}
