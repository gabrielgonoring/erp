package company.aura.erp.service;

import company.aura.erp.dto.catalog.CatalogItemResponse;
import company.aura.erp.dto.catalog.CatalogPhysicalItemCreateRequest;
import company.aura.erp.dto.catalog.CatalogPhysicalItemResponse;
import company.aura.erp.dto.catalog.CatalogServiceItemCreateRequest;
import company.aura.erp.dto.catalog.CatalogServiceItemResponse;
import company.aura.erp.dto.company.CompanyResponse;
import company.aura.erp.dto.invoice.InvoiceCatalogItemsImportResponse;
import company.aura.erp.dto.invoice.InvoiceCreateOrderRequest;
import company.aura.erp.dto.invoice.InvoiceCreatePayableRequest;
import company.aura.erp.dto.invoice.InvoiceImportCarrierRequest;
import company.aura.erp.dto.invoice.InvoiceImportCatalogItemsRequest;
import company.aura.erp.dto.order.OrderCreateRequest;
import company.aura.erp.dto.order.OrderResponse;
import company.aura.erp.dto.partner.PartnerCreateRequest;
import company.aura.erp.dto.partner.PartnerResponse;
import company.aura.erp.dto.payable.PayableRequest;
import company.aura.erp.dto.payable.PayableResponse;
import company.aura.erp.entity.InvoiceEntity;
import company.aura.erp.enums.CatalogItemType;
import company.aura.erp.enums.DocumentType;
import company.aura.erp.enums.OrderStatus;
import company.aura.erp.enums.PayableOriginType;
import company.aura.erp.enums.PayableStatus;
import company.aura.erp.enums.PaymentMethod;
import company.aura.erp.enums.PersonType;
import company.aura.erp.modules.invoice.domain.InvoiceBillingData;
import company.aura.erp.modules.invoice.domain.InvoiceBillingSummaryData;
import company.aura.erp.modules.invoice.domain.InvoiceCarrierData;
import company.aura.erp.modules.invoice.domain.InvoiceFreightData;
import company.aura.erp.modules.invoice.domain.InvoiceIdentificationData;
import company.aura.erp.modules.invoice.domain.InvoiceInstallmentData;
import company.aura.erp.modules.invoice.domain.InvoiceItemData;
import company.aura.erp.modules.invoice.domain.InvoiceItemTaxData;
import company.aura.erp.modules.invoice.domain.InvoicePartnerData;
import company.aura.erp.modules.invoice.domain.InvoicePaymentData;
import company.aura.erp.modules.invoice.domain.InvoiceTotalsData;
import company.aura.erp.modules.invoice.domain.InvoiceVolumeData;
import company.aura.erp.modules.invoice.domain.ParsedInvoiceXml;
import company.aura.erp.modules.invoice.enumerate.FreightMode;
import company.aura.erp.modules.invoice.service.InvoiceXmlReaderService;
import company.aura.erp.security.UserPrincipal;
import company.aura.erp.service.InvoiceService.LoadedInvoiceXml;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceXmlImportServiceTest {

    @Mock
    private InvoiceService invoiceService;

    @Mock
    private InvoiceXmlReaderService invoiceXmlReaderService;

    @Mock
    private CatalogItemService catalogItemService;

    @Mock
    private PartnerService partnerService;

    @Mock
    private OrderService orderService;

    @Mock
    private CompanyService companyService;

    @Mock
    private OrderInvoiceService orderInvoiceService;

    @Mock
    private PayableService payableService;

    @InjectMocks
    private InvoiceXmlImportService importService;

    private Long companyId;
    private Long invoiceId;
    private UserPrincipal userPrincipal;
    private InvoiceEntity invoiceEntity;
    private CompanyResponse companyResponse;

    @BeforeEach
    void setUp() {
        companyId = 10L;
        invoiceId = 100L;

        userPrincipal = UserPrincipal.builder()
                .id(1L)
                .companyId(companyId)
                .email("user@company.com")
                .authorities(Collections.emptyList())
                .build();

        invoiceEntity = InvoiceEntity.builder()
                .id(invoiceId)
                .companyId(companyId)
                .partnerId(50L)
                .xmlUrl("https://r2.aura.company/xml/nfe.xml")
                .build();

        companyResponse = new CompanyResponse(
                companyId, "Minha Empresa Ltda", "Minha Empresa", "11111111000111",
                "123", null, 1,
                "Rua 1", "10", null, "Centro", "3550308", "São Paulo", "SP", "01001000",
                "1058", "Brasil"
        );
    }

    @Test
    @DisplayName("Deve criar itens identificáveis inexistentes, pular existentes e não criar não identificáveis")
    void importCatalogItemsSuccess() {
        InvoiceItemData newItem = InvoiceItemData.builder()
                .itemNumber(1)
                .productCode("SKU-NEW")
                .gtinEan("7891234567890")
                .description("Teclado Mecânico")
                .ncm("84716052")
                .cfop("5102")
                .unitOfMeasure("UN")
                .quantity(new BigDecimal("2"))
                .unitPrice(new BigDecimal("250.00"))
                .totalPrice(new BigDecimal("500.00"))
                .taxes(InvoiceItemTaxData.builder()
                        .origin(0)
                        .icmsCstOrCsosn("102")
                        .icmsRate(new BigDecimal("18.00"))
                        .build())
                .build();

        InvoiceItemData existingItem = InvoiceItemData.builder()
                .itemNumber(2)
                .productCode("SKU-EXIST")
                .gtinEan("SEM GTIN")
                .description("Mouse Óptico")
                .ncm("84716053")
                .cfop("5102")
                .unitOfMeasure("UN")
                .quantity(new BigDecimal("1"))
                .unitPrice(new BigDecimal("80.00"))
                .build();

        InvoiceItemData unidentifiableItem = InvoiceItemData.builder()
                .itemNumber(3)
                .productCode(null)
                .gtinEan("SEM GTIN")
                .description("Item Sem Código")
                .ncm("84716053")
                .cfop("5102")
                .unitOfMeasure("UN")
                .quantity(new BigDecimal("1"))
                .unitPrice(new BigDecimal("20.00"))
                .build();

        InvoiceItemData duplicateInXml = InvoiceItemData.builder()
                .itemNumber(4)
                .productCode("SKU-NEW")
                .gtinEan("7891234567890")
                .description("Teclado Mecânico")
                .ncm("84716052")
                .cfop("5102")
                .unitOfMeasure("UN")
                .quantity(new BigDecimal("1"))
                .unitPrice(new BigDecimal("250.00"))
                .build();

        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .items(List.of(newItem, existingItem, unidentifiableItem, duplicateInXml))
                .build();

        CatalogItemResponse savedNew = buildCatalogItemResponse(1001L, "SKU-NEW", "Teclado Mecânico", "250.00");
        CatalogItemResponse foundExisting = buildCatalogItemResponse(1002L, "SKU-EXIST", "Mouse Óptico", "80.00");

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(catalogItemService.findByXmlIdentifiers(companyId, "SKU-NEW", "7891234567890"))
                .thenReturn(Optional.empty());
        when(catalogItemService.findByXmlIdentifiers(companyId, "SKU-EXIST", "SEM GTIN"))
                .thenReturn(Optional.of(foundExisting));
        when(catalogItemService.savePhysical(any(CatalogPhysicalItemCreateRequest.class), eq(companyId)))
                .thenReturn(savedNew);

        InvoiceImportCatalogItemsRequest req = InvoiceImportCatalogItemsRequest.builder()
                .invoiceId(invoiceId)
                .categoryId(5L)
                .build();

        InvoiceCatalogItemsImportResponse response = importService.importCatalogItemsFromInvoice(req, userPrincipal);

        assertEquals(invoiceId, response.getInvoiceId());
        assertEquals(4, response.getTotalItemsInXml());
        assertEquals(1, response.getCreatedCount());
        assertEquals(1, response.getExistingCount());
        assertEquals(1, response.getSkippedCount());
        assertEquals(1001L, response.getCreatedItems().get(0).getId());
        assertEquals(1002L, response.getExistingItems().get(0).getId());
        assertEquals(3, response.getSkippedItems().get(0).getItemNumber());

        verify(catalogItemService, times(1)).savePhysical(any(CatalogPhysicalItemCreateRequest.class), eq(companyId));
    }

    @Test
    @DisplayName("Deve importar item de serviço de XML NFS-e usando cIntContrib como internalCode")
    void importCatalogItemsFromNfseSuccess() {
        InvoiceItemData newService = InvoiceItemData.builder()
                .itemNumber(1)
                .serviceItem(true)
                .productCode("SERV-INT-01")
                .internalContributorCode("SERV-INT-01")
                .lc116ServiceCode("01.07")
                .cityTaxCode("0107001")
                .description("Suporte técnico mensal")
                .unitOfMeasure("UN")
                .quantity(BigDecimal.ONE)
                .unitPrice(new BigDecimal("2000.00"))
                .totalPrice(new BigDecimal("2000.00"))
                .issRate(new BigDecimal("5.00"))
                .issWithheld(true)
                .build();

        ParsedInvoiceXml parsedNfse = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder().documentType(DocumentType.NFSE).build())
                .items(List.of(newService))
                .build();

        CatalogItemResponse savedService = buildServiceCatalogItemResponse(2001L, "SERV-INT-01", "Suporte técnico mensal", "2000.00");

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedNfse));
        when(catalogItemService.findByXmlIdentifiers(companyId, "SERV-INT-01", null))
                .thenReturn(Optional.empty());
        when(catalogItemService.saveService(any(CatalogServiceItemCreateRequest.class), eq(companyId)))
                .thenReturn(savedService);

        InvoiceImportCatalogItemsRequest req = InvoiceImportCatalogItemsRequest.builder()
                .invoiceId(invoiceId)
                .categoryId(9L)
                .build();

        InvoiceCatalogItemsImportResponse response = importService.importCatalogItemsFromInvoice(req, userPrincipal);

        assertEquals(1, response.getTotalItemsInXml());
        assertEquals(1, response.getCreatedCount());
        assertEquals(0, response.getSkippedCount());
        assertEquals(CatalogItemType.SERVICE, response.getCreatedItems().get(0).getType());

        ArgumentCaptor<CatalogServiceItemCreateRequest> captor = ArgumentCaptor.forClass(CatalogServiceItemCreateRequest.class);
        verify(catalogItemService, times(1)).saveService(captor.capture(), eq(companyId));
        verify(catalogItemService, never()).savePhysical(any(), anyLong());

        CatalogServiceItemCreateRequest captured = captor.getValue();
        assertEquals("SERV-INT-01", captured.getInternalCode());
        assertEquals("Suporte técnico mensal", captured.getDescription());
        assertEquals(new BigDecimal("2000.00"), captured.getUnitPrice());
        assertEquals("UN", captured.getUnitOfMeasure());
        assertNotNull(captured.getFiscalData());
        assertEquals("01.07", captured.getFiscalData().getLc116ServiceCode());
        assertEquals("0107001", captured.getFiscalData().getCityTaxCode());
        assertEquals(new BigDecimal("5.00"), captured.getFiscalData().getIssRate());
        assertTrue(captured.getFiscalData().getIssWithheld());
        assertEquals(9L, captured.getCategoryId());
    }

    @Test
    @DisplayName("Não deve recuperar nem cadastrar serviço de NFS-e quando cIntContrib estiver ausente")
    void importCatalogItemsFromNfseSkipsWhenCIntContribMissing() {
        InvoiceItemData serviceWithoutCIntContrib = InvoiceItemData.builder()
                .itemNumber(1)
                .serviceItem(true)
                .productCode(null)
                .internalContributorCode(null)
                .lc116ServiceCode("01.07")
                .cityTaxCode("0107001")
                .description("Suporte técnico mensal")
                .unitOfMeasure("UN")
                .quantity(BigDecimal.ONE)
                .unitPrice(new BigDecimal("2000.00"))
                .totalPrice(new BigDecimal("2000.00"))
                .issRate(new BigDecimal("5.00"))
                .issWithheld(false)
                .build();

        ParsedInvoiceXml parsedNfse = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder().documentType(DocumentType.NFSE).build())
                .items(List.of(serviceWithoutCIntContrib))
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedNfse));

        InvoiceImportCatalogItemsRequest req = InvoiceImportCatalogItemsRequest.builder()
                .invoiceId(invoiceId)
                .categoryId(9L)
                .build();

        InvoiceCatalogItemsImportResponse response = importService.importCatalogItemsFromInvoice(req, userPrincipal);

        assertEquals(1, response.getTotalItemsInXml());
        assertEquals(0, response.getCreatedCount());
        assertEquals(0, response.getExistingCount());
        assertEquals(1, response.getSkippedCount());
        assertNull(response.getSkippedItems().get(0).getProductCode());

        verify(catalogItemService, never()).findByXmlIdentifiers(anyLong(), any(), any());
        verify(catalogItemService, never()).saveService(any(), anyLong());
        verify(catalogItemService, never()).savePhysical(any(), anyLong());
    }

    @Test
    @DisplayName("Deve criar transportadora a partir do XML quando identificável e ainda não existente")
    void createCarrierFromInvoiceSuccess() {
        InvoiceCarrierData carrier = InvoiceCarrierData.builder()
                .personType(PersonType.PJ)
                .document("33333333000133")
                .name("Transportadora Rápida Ltda")
                .stateRegistration("99887766")
                .address("Rodovia Anhanguera Km 10")
                .city("Jundiaí")
                .state("SP")
                .build();

        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .freight(InvoiceFreightData.builder()
                        .freightModeCode(0)
                        .freightMode(FreightMode.SENDER)
                        .carrier(carrier)
                        .build())
                .build();

        PartnerResponse savedCarrier = buildPartnerResponse(300L, false, false, true, "33333333000133", "Transportadora Rápida Ltda");

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(partnerService.findByDocumentAndCompanyId("33333333000133", companyId))
                .thenReturn(Optional.empty());
        when(partnerService.save(any(PartnerCreateRequest.class), eq(companyId)))
                .thenReturn(savedCarrier);

        PartnerResponse result = importService.createCarrierFromInvoice(
                InvoiceImportCarrierRequest.builder().invoiceId(invoiceId).build(),
                userPrincipal
        );

        assertNotNull(result);
        assertEquals(300L, result.id());
        assertTrue(result.isCarrier());

        ArgumentCaptor<PartnerCreateRequest> captor = ArgumentCaptor.forClass(PartnerCreateRequest.class);
        verify(partnerService).save(captor.capture(), eq(companyId));
        assertFalse(captor.getValue().isCustomer());
        assertFalse(captor.getValue().isSupplier());
        assertTrue(captor.getValue().isCarrier());
        assertEquals("33333333000133", captor.getValue().document());
    }

    @Test
    @DisplayName("Não deve criar transportadora quando documento estiver ausente ou já cadastrada")
    void createCarrierErrorsWhenUnidentifiableOrExisting() {
        InvoiceCarrierData carrierWithoutDoc = InvoiceCarrierData.builder()
                .name("Frete Próprio")
                .document(null)
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, ParsedInvoiceXml.builder()
                        .freight(InvoiceFreightData.builder().carrier(carrierWithoutDoc).build())
                        .build()));

        ResponseStatusException unidentifiableEx = assertThrows(ResponseStatusException.class, () ->
                importService.createCarrierFromInvoice(
                        InvoiceImportCarrierRequest.builder().invoiceId(invoiceId).build(),
                        userPrincipal
                )
        );
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, unidentifiableEx.getStatusCode());

        InvoiceCarrierData existingCarrier = InvoiceCarrierData.builder()
                .name("Transportadora Existente")
                .document("33333333000133")
                .build();
        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, ParsedInvoiceXml.builder()
                        .freight(InvoiceFreightData.builder().carrier(existingCarrier).build())
                        .build()));
        when(partnerService.findByDocumentAndCompanyId("33333333000133", companyId))
                .thenReturn(Optional.of(buildPartnerResponse(300L, false, false, true, "33333333000133", "Transportadora Existente")));

        ResponseStatusException conflictEx = assertThrows(ResponseStatusException.class, () ->
                importService.createCarrierFromInvoice(
                        InvoiceImportCarrierRequest.builder().invoiceId(invoiceId).build(),
                        userPrincipal
                )
        );
        assertEquals(HttpStatus.CONFLICT, conflictEx.getStatusCode());
        verify(partnerService, never()).save(any(), anyLong());
    }

    @Test
    @DisplayName("Deve criar pedido quando parceiro, transportadora e todos os itens já existirem, sem duplicar cadastros")
    void createOrderFromInvoiceSuccess() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("44444444000144")
                .name("Fornecedor Exemplo SA")
                .build();
        InvoicePartnerData recipient = InvoicePartnerData.builder()
                .document("11111111000111")
                .name("Minha Empresa Ltda")
                .build();

        InvoiceItemData xmlItem = InvoiceItemData.builder()
                .itemNumber(1)
                .productCode("PROD-10")
                .gtinEan("7891000100103")
                .description("Cabo USB-C")
                .quantity(new BigDecimal("3"))
                .unitPrice(new BigDecimal("45.00"))
                .discountAmount(new BigDecimal("5.00"))
                .build();

        InvoiceCarrierData carrier = InvoiceCarrierData.builder()
                .document("33333333000133")
                .name("Transportadora Rápida")
                .build();

        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder().invoiceNumber(1234).build())
                .emitter(emitter)
                .recipient(recipient)
                .items(List.of(xmlItem))
                .totals(InvoiceTotalsData.builder().freightAmount(new BigDecimal("30.00")).build())
                .freight(InvoiceFreightData.builder()
                        .freightModeCode(0)
                        .freightMode(FreightMode.SENDER)
                        .carrier(carrier)
                        .vehiclePlate("ABC1D23")
                        .vehicleState("SP")
                        .volumes(List.of(InvoiceVolumeData.builder()
                                .quantity(2)
                                .species("CAIXA")
                                .grossWeightKg(new BigDecimal("4.500"))
                                .netWeightKg(new BigDecimal("4.000"))
                                .build()))
                        .build())
                .build();

        PartnerResponse partner = buildPartnerResponse(50L, false, true, false, "44444444000144", "Fornecedor Exemplo SA");
        PartnerResponse existingCarrier = buildPartnerResponse(60L, false, false, true, "33333333000133", "Transportadora Rápida");
        CatalogItemResponse catalogItem = buildCatalogItemResponse(700L, "PROD-10", "Cabo USB-C", "45.00");
        OrderResponse openedOrder = OrderResponse.builder()
                .id(900L)
                .companyId(companyId)
                .partnerId(50L)
                .status(OrderStatus.OPEN)
                .totalAmount(new BigDecimal("160.00"))
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedXml, "11111111000111"))
                .thenReturn(emitter);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId))
                .thenReturn(Optional.of(partner));
        when(partnerService.findByDocumentAndCompanyId("33333333000133", companyId))
                .thenReturn(Optional.of(existingCarrier));
        when(catalogItemService.findByXmlIdentifiers(companyId, "PROD-10", "7891000100103"))
                .thenReturn(Optional.of(catalogItem));
        when(orderService.openOrder(any(OrderCreateRequest.class), eq(companyId)))
                .thenReturn(openedOrder);

        OrderResponse result = importService.createOrderFromInvoice(
                InvoiceCreateOrderRequest.builder().invoiceId(invoiceId).build(),
                userPrincipal
        );

        assertNotNull(result);
        assertEquals(900L, result.getId());

        ArgumentCaptor<OrderCreateRequest> orderCaptor = ArgumentCaptor.forClass(OrderCreateRequest.class);
        verify(orderService, times(1)).openOrder(orderCaptor.capture(), eq(companyId));
        OrderCreateRequest createdReq = orderCaptor.getValue();
        assertEquals(50L, createdReq.getPartnerId());
        assertEquals(1, createdReq.getItems().size());
        assertEquals(700L, createdReq.getItems().get(0).getCatalogItemId());
        assertEquals(new BigDecimal("3"), createdReq.getItems().get(0).getQuantity());
        assertNotNull(createdReq.getShipping());
        assertEquals(60L, createdReq.getShipping().getCarrierId());
        assertEquals(new BigDecimal("30.00"), createdReq.getShipping().getFreightAmount());

        verify(partnerService, never()).save(any(), anyLong());
        verify(catalogItemService, never()).savePhysical(any(), anyLong());
        verify(catalogItemService, never()).saveService(any(), anyLong());
    }

    @Test
    @DisplayName("Deve cadastrar transportadora e item físico ausentes automaticamente ao criar pedido a partir do XML")
    void createOrderFromInvoiceAutoCreatesMissingCarrierAndPhysicalItem() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("44444444000144")
                .name("Fornecedor Exemplo SA")
                .build();
        InvoicePartnerData recipient = InvoicePartnerData.builder()
                .document("11111111000111")
                .name("Minha Empresa Ltda")
                .build();

        InvoiceItemData newItem = InvoiceItemData.builder()
                .itemNumber(1)
                .productCode("PROD-NEW")
                .gtinEan("7891000100999")
                .description("Monitor 27")
                .ncm("85285220")
                .cfop("5102")
                .unitOfMeasure("UN")
                .quantity(new BigDecimal("2"))
                .unitPrice(new BigDecimal("900.00"))
                .totalPrice(new BigDecimal("1800.00"))
                .build();

        InvoiceCarrierData newCarrier = InvoiceCarrierData.builder()
                .personType(PersonType.PJ)
                .document("33333333000133")
                .name("Transportadora Nova Ltda")
                .build();

        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder().invoiceNumber(4321).build())
                .emitter(emitter)
                .recipient(recipient)
                .items(List.of(newItem))
                .totals(InvoiceTotalsData.builder().freightAmount(new BigDecimal("50.00")).build())
                .freight(InvoiceFreightData.builder()
                        .freightModeCode(0)
                        .freightMode(FreightMode.SENDER)
                        .carrier(newCarrier)
                        .build())
                .build();

        PartnerResponse partner = buildPartnerResponse(50L, false, true, false, "44444444000144", "Fornecedor Exemplo SA");
        PartnerResponse savedCarrier = buildPartnerResponse(60L, false, false, true, "33333333000133", "Transportadora Nova Ltda");
        CatalogItemResponse savedItem = buildCatalogItemResponse(701L, "PROD-NEW", "Monitor 27", "900.00");
        OrderResponse openedOrder = OrderResponse.builder()
                .id(901L)
                .companyId(companyId)
                .partnerId(50L)
                .status(OrderStatus.OPEN)
                .totalAmount(new BigDecimal("1850.00"))
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedXml, "11111111000111"))
                .thenReturn(emitter);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId))
                .thenReturn(Optional.of(partner));
        when(partnerService.findByDocumentAndCompanyId("33333333000133", companyId))
                .thenReturn(Optional.empty());
        when(partnerService.save(any(PartnerCreateRequest.class), eq(companyId)))
                .thenReturn(savedCarrier);
        when(catalogItemService.findByXmlIdentifiers(companyId, "PROD-NEW", "7891000100999"))
                .thenReturn(Optional.empty(), Optional.of(savedItem));
        when(catalogItemService.savePhysical(any(CatalogPhysicalItemCreateRequest.class), eq(companyId)))
                .thenReturn(savedItem);
        when(orderService.openOrder(any(OrderCreateRequest.class), eq(companyId)))
                .thenReturn(openedOrder);

        OrderResponse result = importService.createOrderFromInvoice(
                InvoiceCreateOrderRequest.builder().invoiceId(invoiceId).build(),
                userPrincipal
        );

        assertNotNull(result);
        assertEquals(901L, result.getId());

        verify(partnerService, times(1)).save(any(PartnerCreateRequest.class), eq(companyId));
        verify(catalogItemService, times(1)).savePhysical(any(CatalogPhysicalItemCreateRequest.class), eq(companyId));

        ArgumentCaptor<OrderCreateRequest> orderCaptor = ArgumentCaptor.forClass(OrderCreateRequest.class);
        verify(orderService, times(1)).openOrder(orderCaptor.capture(), eq(companyId));
        OrderCreateRequest createdReq = orderCaptor.getValue();
        assertEquals(60L, createdReq.getShipping().getCarrierId());
        assertEquals(701L, createdReq.getItems().get(0).getCatalogItemId());
    }

    @Test
    @DisplayName("Deve criar pedido a partir de XML NFS-e recuperando serviço apenas por cIntContrib e sem frete")
    void createOrderFromNfseInvoiceSuccess() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("11111111000111")
                .name("Minha Empresa Ltda")
                .build();
        InvoicePartnerData recipient = InvoicePartnerData.builder()
                .document("66666666000166")
                .name("Cliente Tomador SA")
                .build();

        InvoiceItemData serviceItem = InvoiceItemData.builder()
                .itemNumber(1)
                .serviceItem(true)
                .productCode("SERV-INT-01")
                .internalContributorCode("SERV-INT-01")
                .lc116ServiceCode("01.07")
                .cityTaxCode("0107001")
                .description("Consultoria técnica mensal")
                .quantity(BigDecimal.ONE)
                .unitPrice(new BigDecimal("2000.00"))
                .discountAmount(new BigDecimal("100.00"))
                .build();

        ParsedInvoiceXml parsedNfse = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder()
                        .documentType(DocumentType.NFSE)
                        .invoiceNumber(550)
                        .build())
                .emitter(emitter)
                .recipient(recipient)
                .items(List.of(serviceItem))
                .totals(InvoiceTotalsData.builder().totalAmount(new BigDecimal("1900.00")).build())
                .freight(InvoiceFreightData.builder().build())
                .build();

        PartnerResponse customer = buildPartnerResponse(70L, true, false, false, "66666666000166", "Cliente Tomador SA");
        CatalogItemResponse serviceCatalogItem = buildServiceCatalogItemResponse(2001L, "SERV-INT-01", "Consultoria técnica mensal", "2000.00");
        OrderResponse openedOrder = OrderResponse.builder()
                .id(950L)
                .companyId(companyId)
                .partnerId(70L)
                .status(OrderStatus.OPEN)
                .totalAmount(new BigDecimal("1900.00"))
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedNfse));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedNfse, "11111111000111"))
                .thenReturn(recipient);
        when(partnerService.findByDocumentAndCompanyId("66666666000166", companyId))
                .thenReturn(Optional.of(customer));
        when(catalogItemService.findByXmlIdentifiers(companyId, "SERV-INT-01", null))
                .thenReturn(Optional.of(serviceCatalogItem));
        when(orderService.openOrder(any(OrderCreateRequest.class), eq(companyId)))
                .thenReturn(openedOrder);

        OrderResponse result = importService.createOrderFromInvoice(
                InvoiceCreateOrderRequest.builder().invoiceId(invoiceId).build(),
                userPrincipal
        );

        assertNotNull(result);
        assertEquals(950L, result.getId());

        ArgumentCaptor<OrderCreateRequest> orderCaptor = ArgumentCaptor.forClass(OrderCreateRequest.class);
        verify(orderService, times(1)).openOrder(orderCaptor.capture(), eq(companyId));
        OrderCreateRequest createdReq = orderCaptor.getValue();
        assertEquals(70L, createdReq.getPartnerId());
        assertEquals(1, createdReq.getItems().size());
        assertEquals(2001L, createdReq.getItems().get(0).getCatalogItemId());
        assertEquals(BigDecimal.ONE, createdReq.getItems().get(0).getQuantity());
        assertEquals(new BigDecimal("2000.00"), createdReq.getItems().get(0).getUnitPrice());
        assertEquals(new BigDecimal("100.00"), createdReq.getItems().get(0).getDiscountAmount());
        assertNull(createdReq.getShipping());
    }

    @Test
    @DisplayName("Deve cadastrar serviço de NFS-e automaticamente e criar pedido sem transportadora quando serviço não existir no catálogo")
    void createOrderFromNfseAutoCreatesMissingServiceItem() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("11111111000111")
                .name("Minha Empresa Ltda")
                .build();
        InvoicePartnerData recipient = InvoicePartnerData.builder()
                .document("66666666000166")
                .name("Cliente Tomador SA")
                .build();

        InvoiceItemData newServiceItem = InvoiceItemData.builder()
                .itemNumber(1)
                .serviceItem(true)
                .productCode("SERV-NEW-01")
                .internalContributorCode("SERV-NEW-01")
                .lc116ServiceCode("01.07")
                .cityTaxCode("0107001")
                .description("Implantação de sistema")
                .quantity(BigDecimal.ONE)
                .unitPrice(new BigDecimal("3500.00"))
                .issRate(new BigDecimal("5.00"))
                .issWithheld(true)
                .build();

        ParsedInvoiceXml parsedNfse = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder()
                        .documentType(DocumentType.NFSE)
                        .invoiceNumber(551)
                        .build())
                .emitter(emitter)
                .recipient(recipient)
                .items(List.of(newServiceItem))
                .totals(InvoiceTotalsData.builder().totalAmount(new BigDecimal("3500.00")).build())
                .freight(InvoiceFreightData.builder().build())
                .build();

        PartnerResponse customer = buildPartnerResponse(70L, true, false, false, "66666666000166", "Cliente Tomador SA");
        CatalogItemResponse savedServiceItem = buildServiceCatalogItemResponse(2002L, "SERV-NEW-01", "Implantação de sistema", "3500.00");
        OrderResponse openedOrder = OrderResponse.builder()
                .id(951L)
                .companyId(companyId)
                .partnerId(70L)
                .status(OrderStatus.OPEN)
                .totalAmount(new BigDecimal("3500.00"))
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedNfse));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedNfse, "11111111000111"))
                .thenReturn(recipient);
        when(partnerService.findByDocumentAndCompanyId("66666666000166", companyId))
                .thenReturn(Optional.of(customer));
        when(catalogItemService.findByXmlIdentifiers(companyId, "SERV-NEW-01", null))
                .thenReturn(Optional.empty(), Optional.of(savedServiceItem));
        when(catalogItemService.saveService(any(CatalogServiceItemCreateRequest.class), eq(companyId)))
                .thenReturn(savedServiceItem);
        when(orderService.openOrder(any(OrderCreateRequest.class), eq(companyId)))
                .thenReturn(openedOrder);

        OrderResponse result = importService.createOrderFromInvoice(
                InvoiceCreateOrderRequest.builder().invoiceId(invoiceId).build(),
                userPrincipal
        );

        assertNotNull(result);
        assertEquals(951L, result.getId());

        verify(partnerService, never()).save(any(), anyLong());
        verify(catalogItemService, times(1)).saveService(any(CatalogServiceItemCreateRequest.class), eq(companyId));

        ArgumentCaptor<OrderCreateRequest> orderCaptor = ArgumentCaptor.forClass(OrderCreateRequest.class);
        verify(orderService, times(1)).openOrder(orderCaptor.capture(), eq(companyId));
        assertEquals(2002L, orderCaptor.getValue().getItems().get(0).getCatalogItemId());
        assertNull(orderCaptor.getValue().getShipping());
    }

    @Test
    @DisplayName("Deve lançar erro ao criar pedido de NFS-e quando cIntContrib não estiver preenchido no XML")
    void createOrderFromNfseThrowsWhenCIntContribMissing() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("11111111000111")
                .name("Minha Empresa Ltda")
                .build();
        InvoicePartnerData recipient = InvoicePartnerData.builder()
                .document("66666666000166")
                .name("Cliente Tomador SA")
                .build();

        InvoiceItemData serviceWithoutCIntContrib = InvoiceItemData.builder()
                .itemNumber(1)
                .serviceItem(true)
                .productCode(null)
                .internalContributorCode(null)
                .lc116ServiceCode("01.07")
                .cityTaxCode("0107001")
                .description("Consultoria técnica mensal")
                .quantity(BigDecimal.ONE)
                .unitPrice(new BigDecimal("2000.00"))
                .build();

        ParsedInvoiceXml parsedNfse = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder()
                        .documentType(DocumentType.NFSE)
                        .invoiceNumber(550)
                        .build())
                .emitter(emitter)
                .recipient(recipient)
                .items(List.of(serviceWithoutCIntContrib))
                .build();

        PartnerResponse customer = buildPartnerResponse(70L, true, false, false, "66666666000166", "Cliente Tomador SA");

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedNfse));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedNfse, "11111111000111"))
                .thenReturn(recipient);
        when(partnerService.findByDocumentAndCompanyId("66666666000166", companyId))
                .thenReturn(Optional.of(customer));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                importService.createOrderFromInvoice(
                        InvoiceCreateOrderRequest.builder().invoiceId(invoiceId).build(),
                        userPrincipal
                )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        assertTrue(ex.getReason().contains("cIntContrib"));
        verify(catalogItemService, never()).findByXmlIdentifiers(anyLong(), any(), any());
        verify(orderService, never()).openOrder(any(), anyLong());
    }

    @Test
    @DisplayName("Não deve criar pedido nem parceiro quando o parceiro do XML não existir no sistema")
    void createOrderAbortWhenPartnerMissing() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("44444444000144")
                .name("Fornecedor Inexistente")
                .build();
        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .emitter(emitter)
                .items(List.of(InvoiceItemData.builder()
                        .itemNumber(1)
                        .productCode("PROD-10")
                        .quantity(BigDecimal.ONE)
                        .build()))
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedXml, "11111111000111"))
                .thenReturn(emitter);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId))
                .thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                importService.createOrderFromInvoice(
                        InvoiceCreateOrderRequest.builder().invoiceId(invoiceId).build(),
                        userPrincipal
                )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verify(partnerService, never()).save(any(), anyLong());
        verify(catalogItemService, never()).savePhysical(any(), anyLong());
        verify(orderService, never()).openOrder(any(), anyLong());
    }

    @Test
    @DisplayName("Não deve criar pedido nem itens quando algum item do XML não existir no catálogo e não puder ser cadastrado")
    void createOrderAbortWhenCatalogItemMissing() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("44444444000144")
                .name("Fornecedor Exemplo SA")
                .build();
        InvoiceItemData existingItem = InvoiceItemData.builder()
                .itemNumber(1)
                .productCode("PROD-10")
                .quantity(BigDecimal.ONE)
                .build();
        InvoiceItemData missingItem = InvoiceItemData.builder()
                .itemNumber(2)
                .productCode("PROD-MISSING")
                .description("Item Inexistente")
                .quantity(BigDecimal.ONE)
                .build();

        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .emitter(emitter)
                .items(List.of(existingItem, missingItem))
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedXml, "11111111000111"))
                .thenReturn(emitter);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId))
                .thenReturn(Optional.of(buildPartnerResponse(50L, false, true, false, "44444444000144", "Fornecedor Exemplo SA")));
        when(catalogItemService.findByXmlIdentifiers(companyId, "PROD-10", null))
                .thenReturn(Optional.of(buildCatalogItemResponse(700L, "PROD-10", "Item Existente", "10.00")));
        when(catalogItemService.findByXmlIdentifiers(companyId, "PROD-MISSING", null))
                .thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                importService.createOrderFromInvoice(
                        InvoiceCreateOrderRequest.builder().invoiceId(invoiceId).build(),
                        userPrincipal
                )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        assertTrue(ex.getReason().contains("PROD-MISSING"));
        verify(catalogItemService, never()).savePhysical(any(), anyLong());
        verify(partnerService, never()).save(any(), anyLong());
        verify(orderService, never()).openOrder(any(), anyLong());
    }

    @Test
    @DisplayName("Deve criar um payable separado para cada cobrança da nota com suas respectivas datas e valores")
    void createPayablesFromInvoiceMultipleInstallmentsSuccess() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("44444444000144")
                .name("Fornecedor Exemplo SA")
                .build();

        LocalDate dueDate1 = LocalDate.of(2026, 12, 27);
        LocalDate dueDate2 = LocalDate.of(2027, 1, 27);
        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder()
                        .documentType(DocumentType.NFE)
                        .invoiceNumber(1234)
                        .issuedAt(LocalDateTime.of(2026, 12, 1, 10, 0))
                        .build())
                .emitter(emitter)
                .billing(InvoiceBillingData.builder()
                        .invoiceSummary(InvoiceBillingSummaryData.builder()
                                .invoiceNumber("001")
                                .originalAmount(new BigDecimal("2200.00"))
                                .netAmount(new BigDecimal("2200.00"))
                                .build())
                        .installments(List.of(
                                InvoiceInstallmentData.builder()
                                        .installmentNumber("001")
                                        .dueDate(dueDate1)
                                        .amount(new BigDecimal("1000.00"))
                                        .build(),
                                InvoiceInstallmentData.builder()
                                        .installmentNumber("002")
                                        .dueDate(dueDate2)
                                        .amount(new BigDecimal("1200.00"))
                                        .build()
                        ))
                        .payments(List.of(InvoicePaymentData.builder()
                                .paymentMethod(PaymentMethod.BOLETO)
                                .description("Boleto parcelado")
                                .amount(new BigDecimal("2200.00"))
                                .build()))
                        .build())
                .build();

        PartnerResponse supplier = buildPartnerResponse(50L, false, true, false, "44444444000144", "Fornecedor Exemplo SA");
        PayableResponse resp1 = PayableResponse.builder()
                .id(800L)
                .companyId(companyId)
                .partnerId(50L)
                .originType(PayableOriginType.PURCHASE)
                .originId(invoiceId)
                .installmentNumber(1)
                .dueDate(dueDate1)
                .amount(new BigDecimal("1000.00"))
                .status(PayableStatus.PENDING)
                .build();
        PayableResponse resp2 = PayableResponse.builder()
                .id(801L)
                .companyId(companyId)
                .partnerId(50L)
                .originType(PayableOriginType.PURCHASE)
                .originId(invoiceId)
                .installmentNumber(2)
                .dueDate(dueDate2)
                .amount(new BigDecimal("1200.00"))
                .status(PayableStatus.PENDING)
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedXml, "11111111000111"))
                .thenReturn(emitter);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId))
                .thenReturn(Optional.of(supplier));
        when(payableService.createPayable(eq(companyId), any(PayableRequest.class)))
                .thenReturn(resp1, resp2);

        List<PayableResponse> result = importService.createPayablesFromInvoice(
                InvoiceCreatePayableRequest.builder().invoiceId(invoiceId).build(),
                userPrincipal
        );

        assertNotNull(result);
        assertEquals(2, result.size());
        assertEquals(800L, result.get(0).getId());
        assertEquals(801L, result.get(1).getId());

        ArgumentCaptor<PayableRequest> captor = ArgumentCaptor.forClass(PayableRequest.class);
        verify(payableService, times(2)).createPayable(eq(companyId), captor.capture());

        List<PayableRequest> capturedList = captor.getAllValues();
        PayableRequest first = capturedList.get(0);
        assertEquals(50L, first.getPartnerId());
        assertEquals(PayableOriginType.PURCHASE, first.getOriginType());
        assertEquals(invoiceId, first.getOriginId());
        assertEquals("NF-e nº 1234 (1/2) - Fornecedor Exemplo SA", first.getDescription());
        assertEquals(1, first.getInstallmentNumber());
        assertEquals(dueDate1, first.getDueDate());
        assertEquals(new BigDecimal("1000.00"), first.getAmount());
        assertEquals(PaymentMethod.BOLETO, first.getPaymentMethod());
        assertEquals(Boolean.FALSE, first.getPaid());
        assertEquals("Boleto parcelado", first.getNotes());

        PayableRequest second = capturedList.get(1);
        assertEquals(50L, second.getPartnerId());
        assertEquals(PayableOriginType.PURCHASE, second.getOriginType());
        assertEquals(invoiceId, second.getOriginId());
        assertEquals("NF-e nº 1234 (2/2) - Fornecedor Exemplo SA", second.getDescription());
        assertEquals(2, second.getInstallmentNumber());
        assertEquals(dueDate2, second.getDueDate());
        assertEquals(new BigDecimal("1200.00"), second.getAmount());
        assertEquals(PaymentMethod.BOLETO, second.getPaymentMethod());
        assertEquals(Boolean.FALSE, second.getPaid());
        assertEquals("Boleto parcelado", second.getNotes());
    }

    @Test
    @DisplayName("Deve criar payables separados por pagamento quando não houver duplicatas mas houver lista de pagamentos e vencimento na nota")
    void createPayablesFromInvoiceMultiplePaymentsWithoutInstallmentsSuccess() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("44444444000144")
                .name("Fornecedor Exemplo SA")
                .build();

        LocalDate invoiceDueDate = LocalDate.of(2026, 12, 20);
        InvoiceEntity invoiceWithBillingFields = InvoiceEntity.builder()
                .id(invoiceId)
                .companyId(companyId)
                .partnerId(50L)
                .documentType(DocumentType.NFE)
                .invoiceNumber(2025)
                .dueDate(invoiceDueDate)
                .xmlUrl("https://r2.aura.company/xml/nfe.xml")
                .build();

        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder()
                        .documentType(DocumentType.NFE)
                        .invoiceNumber(2025)
                        .build())
                .emitter(emitter)
                .billing(InvoiceBillingData.builder()
                        .payments(List.of(
                                InvoicePaymentData.builder()
                                        .paymentMethod(PaymentMethod.PIX)
                                        .description("Entrada via Pix")
                                        .amount(new BigDecimal("500.00"))
                                        .build(),
                                InvoicePaymentData.builder()
                                        .paymentMethod(PaymentMethod.BOLETO)
                                        .description("Saldo via Boleto")
                                        .amount(new BigDecimal("1500.00"))
                                        .build()
                        ))
                        .build())
                .build();

        PartnerResponse supplier = buildPartnerResponse(50L, false, true, false, "44444444000144", "Fornecedor Exemplo SA");
        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceWithBillingFields, parsedXml));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedXml, "11111111000111"))
                .thenReturn(emitter);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId))
                .thenReturn(Optional.of(supplier));
        when(payableService.createPayable(eq(companyId), any(PayableRequest.class)))
                .thenReturn(
                        PayableResponse.builder().id(810L).amount(new BigDecimal("500.00")).build(),
                        PayableResponse.builder().id(811L).amount(new BigDecimal("1500.00")).build()
                );

        List<PayableResponse> result = importService.createPayablesFromInvoice(
                InvoiceCreatePayableRequest.builder().invoiceId(invoiceId).build(),
                userPrincipal
        );

        assertEquals(2, result.size());
        ArgumentCaptor<PayableRequest> captor = ArgumentCaptor.forClass(PayableRequest.class);
        verify(payableService, times(2)).createPayable(eq(companyId), captor.capture());

        PayableRequest first = captor.getAllValues().get(0);
        assertEquals(PaymentMethod.PIX, first.getPaymentMethod());
        assertEquals(new BigDecimal("500.00"), first.getAmount());
        assertEquals(invoiceDueDate, first.getDueDate());
        assertEquals("Entrada via Pix", first.getNotes());

        PayableRequest second = captor.getAllValues().get(1);
        assertEquals(PaymentMethod.BOLETO, second.getPaymentMethod());
        assertEquals(new BigDecimal("1500.00"), second.getAmount());
        assertEquals(invoiceDueDate, second.getDueDate());
        assertEquals("Saldo via Boleto", second.getNotes());
    }

    @Test
    @DisplayName("Não deve criar contas a pagar quando o parceiro do XML não existir no sistema")
    void createPayablesAbortWhenPartnerMissing() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("44444444000144")
                .name("Fornecedor Inexistente")
                .build();
        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .emitter(emitter)
                .billing(InvoiceBillingData.builder()
                        .installments(List.of(InvoiceInstallmentData.builder()
                                .dueDate(LocalDate.of(2026, 12, 30))
                                .amount(new BigDecimal("100.00"))
                                .build()))
                        .build())
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedXml, "11111111000111"))
                .thenReturn(emitter);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId))
                .thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                importService.createPayablesFromInvoice(
                        InvoiceCreatePayableRequest.builder().invoiceId(invoiceId).build(),
                        userPrincipal
                )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verify(payableService, never()).createPayable(anyLong(), any());
    }

    @Test
    @DisplayName("Não deve criar contas a pagar quando os campos oficiais de pagamento estiverem ausentes mesmo com total da nota preenchido")
    void createPayablesAbortWhenOfficialPaymentAmountMissing() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("44444444000144")
                .name("Fornecedor Exemplo SA")
                .build();
        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .emitter(emitter)
                .totals(InvoiceTotalsData.builder().totalAmount(new BigDecimal("500.00")).build())
                .billing(InvoiceBillingData.builder().build())
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedXml, "11111111000111"))
                .thenReturn(emitter);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId))
                .thenReturn(Optional.of(buildPartnerResponse(50L, false, true, false, "44444444000144", "Fornecedor Exemplo SA")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                importService.createPayablesFromInvoice(
                        InvoiceCreatePayableRequest.builder().invoiceId(invoiceId).build(),
                        userPrincipal
                )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verify(payableService, never()).createPayable(anyLong(), any());
    }

    @Test
    @DisplayName("Não deve criar contas a pagar quando alguma cobrança da lista não tiver data de vencimento oficial")
    void createPayablesAbortWhenInstallmentDueDateMissing() {
        InvoicePartnerData emitter = InvoicePartnerData.builder()
                .document("44444444000144")
                .name("Fornecedor Exemplo SA")
                .build();
        ParsedInvoiceXml parsedXml = ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder()
                        .issuedAt(LocalDateTime.of(2026, 12, 1, 10, 0))
                        .build())
                .emitter(emitter)
                .billing(InvoiceBillingData.builder()
                        .installments(List.of(
                                InvoiceInstallmentData.builder()
                                        .installmentNumber("001")
                                        .dueDate(LocalDate.of(2026, 12, 20))
                                        .amount(new BigDecimal("250.00"))
                                        .build(),
                                InvoiceInstallmentData.builder()
                                        .installmentNumber("002")
                                        .dueDate(null)
                                        .amount(new BigDecimal("250.00"))
                                        .build()
                        ))
                        .build())
                .build();

        when(invoiceService.loadAndParseXml(invoiceId, companyId))
                .thenReturn(new LoadedInvoiceXml(invoiceEntity, parsedXml));
        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.resolveCounterpartyPartner(parsedXml, "11111111000111"))
                .thenReturn(emitter);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId))
                .thenReturn(Optional.of(buildPartnerResponse(50L, false, true, false, "44444444000144", "Fornecedor Exemplo SA")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                importService.createPayablesFromInvoice(
                        InvoiceCreatePayableRequest.builder().invoiceId(invoiceId).build(),
                        userPrincipal
                )
        );

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatusCode());
        verify(payableService, never()).createPayable(anyLong(), any());
    }

    private CatalogItemResponse buildCatalogItemResponse(Long id, String internalCode, String description, String price) {
        return new CatalogItemResponse(
                id,
                companyId,
                null,
                CatalogItemType.PHYSICAL,
                internalCode,
                "ACTIVE",
                description,
                new BigDecimal(price),
                "UN",
                new CatalogPhysicalItemResponse(id, "84716052", "5102", "102", "SEM GTIN", null, 0, BigDecimal.ZERO, null, null, null),
                null,
                LocalDateTime.now(),
                LocalDateTime.now()
        );
    }

    private CatalogItemResponse buildServiceCatalogItemResponse(Long id, String internalCode, String description, String price) {
        return new CatalogItemResponse(
                id,
                companyId,
                null,
                CatalogItemType.SERVICE,
                internalCode,
                "ACTIVE",
                description,
                new BigDecimal(price),
                "UN",
                null,
                new CatalogServiceItemResponse(id, "01.07", "0107001", new BigDecimal("5.00"), true),
                LocalDateTime.now(),
                LocalDateTime.now()
        );
    }

    private PartnerResponse buildPartnerResponse(
            Long id,
            boolean isCustomer,
            boolean isSupplier,
            boolean isCarrier,
            String document,
            String name
    ) {
        return new PartnerResponse(
                id, companyId, isCustomer, isSupplier, isCarrier, PersonType.PJ,
                document, name, 1, null, null, null, "ACTIVE", null, null,
                null, null, null, null, null, null, "1058", "Brasil",
                LocalDateTime.now(), LocalDateTime.now()
        );
    }
}
