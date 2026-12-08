package company.aura.erp.controller;

import company.aura.erp.dto.invoice.InvoiceCatalogItemsImportResponse;
import company.aura.erp.dto.invoice.InvoiceCreateOrderRequest;
import company.aura.erp.dto.invoice.InvoiceCreatePayableRequest;
import company.aura.erp.dto.invoice.InvoiceImportCarrierRequest;
import company.aura.erp.dto.invoice.InvoiceImportCatalogItemsRequest;
import company.aura.erp.dto.invoice.InvoiceResponse;
import company.aura.erp.dto.invoice.InvoiceUrlResponse;
import company.aura.erp.dto.order.OrderResponse;
import company.aura.erp.dto.partner.PartnerResponse;
import company.aura.erp.dto.payable.PayableResponse;
import company.aura.erp.enums.DocumentType;
import company.aura.erp.enums.EnvironmentType;
import company.aura.erp.enums.OrderStatus;
import company.aura.erp.enums.PayableOriginType;
import company.aura.erp.enums.PayableStatus;
import company.aura.erp.enums.PaymentMethod;
import company.aura.erp.enums.PersonType;
import company.aura.erp.security.UserPrincipal;
import company.aura.erp.service.InvoiceService;
import company.aura.erp.service.InvoiceXmlImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceControllerTest {

    @Mock
    private InvoiceService invoiceService;

    @Mock
    private InvoiceXmlImportService invoiceXmlImportService;

    @InjectMocks
    private InvoiceController invoiceController;

    private UserPrincipal userPrincipal;

    @BeforeEach
    void setUp() {
        userPrincipal = UserPrincipal.builder()
                .id(1L)
                .companyId(10L)
                .email("user@company.com")
                .authorities(Collections.emptyList())
                .build();
    }

    @Test
    @DisplayName("Deve criar nota fiscal via controller retornando 201 CREATED")
    void createInvoiceSuccess() {
        MockMultipartFile xmlFile = new MockMultipartFile("xmlFile", "nfe.xml", "application/xml", "<xml/>".getBytes());
        MockMultipartFile danfePdf = new MockMultipartFile("danfePdf", "danfe.pdf", "application/pdf", "%PDF".getBytes());

        InvoiceResponse responseDto = new InvoiceResponse(
                1L, 10L, 5L, null, 1, DocumentType.NFE, EnvironmentType.PRD,
                "ISSUED", 101, 1, "35261100000000000000550010000001011000000001",
                "135260000000001", "PIX", null, 9, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"),
                "Obs", "https://r2/danfe.pdf", "https://r2/nfe.xml",
                LocalDateTime.now(), LocalDateTime.now(), LocalDateTime.now()
        );

        when(invoiceService.createExternalInvoice(eq(xmlFile), eq(danfePdf), eq(userPrincipal)))
                .thenReturn(responseDto);

        ResponseEntity<InvoiceResponse> response = invoiceController.createInvoice(
                xmlFile, danfePdf, userPrincipal
        );

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1L, response.getBody().getId());
        assertEquals(5L, response.getBody().getPartnerId());
        assertEquals("https://r2/danfe.pdf", response.getBody().getPdfUrl());
        assertEquals("https://r2/nfe.xml", response.getBody().getXmlUrl());

        verify(invoiceService, times(1)).createExternalInvoice(eq(xmlFile), eq(danfePdf), eq(userPrincipal));
    }

    @Test
    @DisplayName("Deve importar itens do XML para o catálogo via controller retornando 200 OK")
    void importCatalogItemsFromXmlSuccess() {
        InvoiceImportCatalogItemsRequest request = InvoiceImportCatalogItemsRequest.builder()
                .invoiceId(1L)
                .categoryId(2L)
                .build();

        InvoiceCatalogItemsImportResponse importResponse = InvoiceCatalogItemsImportResponse.builder()
                .invoiceId(1L)
                .totalItemsInXml(2)
                .createdCount(1)
                .existingCount(1)
                .skippedCount(0)
                .build();

        when(invoiceXmlImportService.importCatalogItemsFromInvoice(request, userPrincipal))
                .thenReturn(importResponse);

        ResponseEntity<InvoiceCatalogItemsImportResponse> response = invoiceController.importCatalogItemsFromXml(
                request, userPrincipal
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1L, response.getBody().getInvoiceId());
        assertEquals(1, response.getBody().getCreatedCount());
        verify(invoiceXmlImportService, times(1)).importCatalogItemsFromInvoice(request, userPrincipal);
    }

    @Test
    @DisplayName("Deve criar transportadora a partir do XML via controller retornando 201 CREATED")
    void createCarrierFromXmlSuccess() {
        InvoiceImportCarrierRequest request = InvoiceImportCarrierRequest.builder()
                .invoiceId(1L)
                .build();

        PartnerResponse carrierResponse = new PartnerResponse(
                30L, 10L, false, false, true, PersonType.PJ, "98765432000188",
                "Transportadora XML SA", 1, "87654321", null, null,
                "ACTIVE", "Rodovia BR", null, null, null, null, "Campinas", "SP", null,
                "1058", "Brasil", LocalDateTime.now(), LocalDateTime.now()
        );

        when(invoiceXmlImportService.createCarrierFromInvoice(request, userPrincipal))
                .thenReturn(carrierResponse);

        ResponseEntity<PartnerResponse> response = invoiceController.createCarrierFromXml(request, userPrincipal);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(30L, response.getBody().id());
        assertEquals(true, response.getBody().isCarrier());
        verify(invoiceXmlImportService, times(1)).createCarrierFromInvoice(request, userPrincipal);
    }

    @Test
    @DisplayName("Deve criar pedido a partir do XML via controller retornando 201 CREATED")
    void createOrderFromXmlSuccess() {
        InvoiceCreateOrderRequest request = InvoiceCreateOrderRequest.builder()
                .invoiceId(1L)
                .notes("Obs")
                .build();

        OrderResponse orderResponse = OrderResponse.builder()
                .id(100L)
                .companyId(10L)
                .partnerId(20L)
                .status(OrderStatus.OPEN)
                .totalAmount(new BigDecimal("500.00"))
                .build();

        when(invoiceXmlImportService.createOrderFromInvoice(request, userPrincipal))
                .thenReturn(orderResponse);

        ResponseEntity<OrderResponse> response = invoiceController.createOrderFromXml(request, userPrincipal);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(100L, response.getBody().getId());
        verify(invoiceXmlImportService, times(1)).createOrderFromInvoice(request, userPrincipal);
    }

    @Test
    @DisplayName("Deve criar lista de contas a pagar a partir do XML via controller retornando 201 CREATED")
    void createPayableFromXmlSuccess() {
        InvoiceCreatePayableRequest request = InvoiceCreatePayableRequest.builder()
                .invoiceId(1L)
                .build();

        PayableResponse firstPayable = PayableResponse.builder()
                .id(200L)
                .companyId(10L)
                .partnerId(20L)
                .originType(PayableOriginType.PURCHASE)
                .originId(1L)
                .description("NF-e nº 101 (1/2) - Fornecedor")
                .installmentNumber(1)
                .dueDate(LocalDate.of(2026, 12, 20))
                .amount(new BigDecimal("250.00"))
                .pendingAmount(new BigDecimal("250.00"))
                .paymentMethod(PaymentMethod.BOLETO)
                .status(PayableStatus.PENDING)
                .build();

        PayableResponse secondPayable = PayableResponse.builder()
                .id(201L)
                .companyId(10L)
                .partnerId(20L)
                .originType(PayableOriginType.PURCHASE)
                .originId(1L)
                .description("NF-e nº 101 (2/2) - Fornecedor")
                .installmentNumber(2)
                .dueDate(LocalDate.of(2027, 1, 20))
                .amount(new BigDecimal("250.00"))
                .pendingAmount(new BigDecimal("250.00"))
                .paymentMethod(PaymentMethod.BOLETO)
                .status(PayableStatus.PENDING)
                .build();

        when(invoiceXmlImportService.createPayablesFromInvoice(request, userPrincipal))
                .thenReturn(List.of(firstPayable, secondPayable));

        ResponseEntity<List<PayableResponse>> response = invoiceController.createPayableFromXml(request, userPrincipal);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(2, response.getBody().size());
        assertEquals(200L, response.getBody().get(0).getId());
        assertEquals(201L, response.getBody().get(1).getId());
        assertEquals(PayableOriginType.PURCHASE, response.getBody().get(0).getOriginType());
        assertEquals(1L, response.getBody().get(0).getOriginId());
        verify(invoiceXmlImportService, times(1)).createPayablesFromInvoice(request, userPrincipal);
    }

    @Test
    @DisplayName("Deve buscar nota fiscal por ID via controller")
    void findByIdSuccess() {
        InvoiceResponse responseDto = new InvoiceResponse(
                1L, 10L, 5L, null, 1, DocumentType.NFE, EnvironmentType.STG,
                "ISSUED", 10, 1, null, null, null, null, 9,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("500.00"),
                null, "https://r2/danfe.pdf", "https://r2/nfe.xml",
                LocalDateTime.now(), LocalDateTime.now(), LocalDateTime.now()
        );

        when(invoiceService.findById(1L, 10L)).thenReturn(responseDto);

        ResponseEntity<InvoiceResponse> response = invoiceController.findById(1L, userPrincipal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1L, response.getBody().getId());
        verify(invoiceService, times(1)).findById(1L, 10L);
    }

    @Test
    @DisplayName("Deve listar notas fiscais via controller")
    void listSuccess() {
        InvoiceResponse responseDto = new InvoiceResponse(
                1L, 10L, 5L, "EXT-1", 1, DocumentType.NFE, EnvironmentType.PRD,
                "AUTHORIZED", 101, 1, "35261100000000000000550010000001011000000001",
                "135260000000001", "PIX", null, 9, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"),
                "Obs", "https://r2/danfe.pdf", "https://r2/nfe.xml",
                LocalDateTime.now(), LocalDateTime.now(), LocalDateTime.now()
        );

        Pageable pageable = PageRequest.of(0, 20);
        Page<InvoiceResponse> pageResult = new PageImpl<>(List.of(responseDto));

        when(invoiceService.list(10L, List.of(5L), "EXT-1", 1, DocumentType.NFE, "AUTHORIZED", pageable))
                .thenReturn(pageResult);

        ResponseEntity<Page<InvoiceResponse>> response = invoiceController.list(
                List.of(5L),
                "EXT-1",
                1,
                DocumentType.NFE,
                "AUTHORIZED",
                pageable,
                userPrincipal
        );

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1, response.getBody().getTotalElements());
        assertEquals(1L, response.getBody().getContent().get(0).getId());
        verify(invoiceService, times(1)).list(10L, List.of(5L), "EXT-1", 1, DocumentType.NFE, "AUTHORIZED", pageable);
    }

    @Test
    @DisplayName("Deve retornar 200 OK com a URL do PDF em JSON")
    void getPdfSuccess() {
        String temporaryUrl = "https://r2.aura.company/signed/danfe.pdf?token=xyz";
        when(invoiceService.getPdfUrl(1L, userPrincipal)).thenReturn(temporaryUrl);

        ResponseEntity<InvoiceUrlResponse> response = invoiceController.getPdf(1L, userPrincipal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(temporaryUrl, response.getBody().url());
        verify(invoiceService, times(1)).getPdfUrl(1L, userPrincipal);
    }

    @Test
    @DisplayName("Deve retornar 200 OK com a URL do XML em JSON")
    void getXmlSuccess() {
        String temporaryUrl = "https://r2.aura.company/signed/nota.xml?token=xyz";
        when(invoiceService.getXmlUrl(1L, userPrincipal)).thenReturn(temporaryUrl);

        ResponseEntity<InvoiceUrlResponse> response = invoiceController.getXml(1L, userPrincipal);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(temporaryUrl, response.getBody().url());
        verify(invoiceService, times(1)).getXmlUrl(1L, userPrincipal);
    }
}
