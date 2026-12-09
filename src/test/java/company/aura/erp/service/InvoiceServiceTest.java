package company.aura.erp.service;

import company.aura.erp.dto.company.CompanyResponse;
import company.aura.erp.dto.invoice.InvoiceResponse;
import company.aura.erp.dto.partner.PartnerCreateRequest;
import company.aura.erp.dto.partner.PartnerResponse;
import company.aura.erp.entity.InvoiceEntity;
import company.aura.erp.enums.DocumentType;
import company.aura.erp.enums.EnvironmentType;
import company.aura.erp.enums.InvoiceStatus;
import company.aura.erp.enums.PaymentMethod;
import company.aura.erp.enums.PersonType;
import company.aura.erp.modules.bucket.service.CloudflareR2Service;
import company.aura.erp.modules.invoice.domain.InvoiceAdditionalInfoData;
import company.aura.erp.modules.invoice.domain.InvoiceAddressData;
import company.aura.erp.modules.invoice.domain.InvoiceBillingData;
import company.aura.erp.modules.invoice.domain.InvoiceFreightData;
import company.aura.erp.modules.invoice.domain.InvoiceIdentificationData;
import company.aura.erp.modules.invoice.domain.InvoiceInstallmentData;
import company.aura.erp.modules.invoice.domain.InvoicePartnerData;
import company.aura.erp.modules.invoice.domain.InvoicePaymentData;
import company.aura.erp.modules.invoice.domain.InvoiceProtocolData;
import company.aura.erp.modules.invoice.domain.InvoiceTotalsData;
import company.aura.erp.modules.invoice.domain.ParsedInvoiceXml;
import company.aura.erp.modules.invoice.enumerate.FreightMode;
import company.aura.erp.modules.invoice.exception.InvoiceXmlParseException;
import company.aura.erp.modules.invoice.service.InvoiceXmlReaderService;
import company.aura.erp.repository.InvoiceRepository;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private PartnerService partnerService;

    @Mock
    private CompanyService companyService;

    @Mock
    private CloudflareR2Service r2Service;

    @Mock
    private InvoiceXmlReaderService invoiceXmlReaderService;

    @InjectMocks
    private InvoiceService invoiceService;

    private Long companyId;
    private Long partnerId;
    private UserPrincipal userPrincipal;
    private CompanyResponse companyResponse;
    private MockMultipartFile xmlFile;
    private MockMultipartFile danfePdf;
    private ParsedInvoiceXml parsedInvoiceXml;

    @BeforeEach
    void setUp() {
        companyId = 10L;
        partnerId = 5L;

        userPrincipal = UserPrincipal.builder()
                .id(1L)
                .companyId(companyId)
                .email("user@company.com")
                .authorities(Collections.emptyList())
                .build();

        companyResponse = new CompanyResponse(
                companyId, "Minha Empresa Ltda", "Minha Empresa", "11111111000111",
                "123", null, 1,
                "Rua 1", "10", null, "Centro", "3550308", "São Paulo", "SP", "01001000",
                "1058", "Brasil"
        );

        xmlFile = new MockMultipartFile(
                "xmlFile",
                "nfe.xml",
                "application/xml",
                "<xml>teste</xml>".getBytes()
        );

        danfePdf = new MockMultipartFile(
                "danfePdf",
                "danfe.pdf",
                "application/pdf",
                "%PDF-1.4 teste".getBytes()
        );

        parsedInvoiceXml = buildParsedXml(
                1,
                buildPartnerData("11111111000111", "Minha Empresa Ltda", PersonType.PJ),
                buildPartnerData("22222222000122", "Cliente Destinatário Ltda", PersonType.PJ)
        );
    }

    @Test
    @DisplayName("Deve criar nota de saída recuperando customer existente pelo CNPJ/CPF do XML")
    void createExternalInvoiceOutboundWithExistingCustomer() {
        PartnerResponse existingCustomer = buildPartnerResponse(partnerId, true, false, false, "22222222000122", "Cliente Destinatário Ltda");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(parsedInvoiceXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(companyId, "35261100000000000000550010000001011000000001", List.of(InvoiceStatus.DELETED.toString()))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("22222222000122", companyId)).thenReturn(Optional.of(existingCustomer));
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(1L);
            entity.setCreatedAt(LocalDateTime.now());
            entity.setUpdatedAt(LocalDateTime.now());
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals(companyId, response.getCompanyId());
        assertEquals(partnerId, response.getPartnerId());
        assertEquals("35261100000000000000550010000001011000000001", response.getAccessKey());
        assertEquals("135260000000001", response.getAuthorizationProtocol());
        assertEquals(101, response.getInvoiceNumber());
        assertEquals(1, response.getSeries());
        assertEquals(DocumentType.NFE, response.getDocumentType());
        assertEquals(EnvironmentType.PRD, response.getEnvironment());
        assertEquals("PIX", response.getPaymentMethod());
        assertEquals(new BigDecimal("1500.00"), response.getTotalAmount());
        assertEquals("Informações adicionais da nota", response.getAdditionalInformation());
        assertNotNull(response.getXmlUrl());
        assertNotNull(response.getPdfUrl());

        verify(partnerService, never()).save(any(), anyLong());
        verify(partnerService, never()).ensureRole(anyLong(), anyLong(), anyBoolean(), anyBoolean());
        verify(invoiceXmlReaderService, times(1)).read(xmlFile);
        verify(r2Service, times(2)).upload(anyString(), any(InputStream.class), anyLong(), anyString());
        verify(invoiceRepository, times(1)).save(any(InvoiceEntity.class));
    }

    @Test
    @DisplayName("Deve criar nota de saída criando novo partner tipo customer quando não existir")
    void createExternalInvoiceOutboundCreatesCustomerWhenMissing() {
        PartnerResponse createdCustomer = buildPartnerResponse(77L, true, false, false, "22222222000122", "Cliente Destinatário Ltda");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(parsedInvoiceXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("22222222000122", companyId)).thenReturn(Optional.empty());
        when(partnerService.save(any(PartnerCreateRequest.class), eq(companyId))).thenReturn(createdCustomer);
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(2L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(77L, response.getPartnerId());

        ArgumentCaptor<PartnerCreateRequest> partnerCaptor = ArgumentCaptor.forClass(PartnerCreateRequest.class);
        verify(partnerService).save(partnerCaptor.capture(), eq(companyId));
        assertTrue(partnerCaptor.getValue().isCustomer());
        assertFalse(partnerCaptor.getValue().isSupplier());
        assertFalse(partnerCaptor.getValue().isCarrier());
        assertEquals("22222222000122", partnerCaptor.getValue().document());
        assertEquals("Cliente Destinatário Ltda", partnerCaptor.getValue().name());
    }

    @Test
    @DisplayName("Deve criar nota de entrada recuperando supplier existente pelo CNPJ/CPF do XML")
    void createExternalInvoiceInboundWithExistingSupplier() {
        ParsedInvoiceXml inboundXml = buildParsedXml(
                0,
                buildPartnerData("33333333000133", "Fornecedor Exemplo SA", PersonType.PJ),
                buildPartnerData("11111111000111", "Minha Empresa Ltda", PersonType.PJ)
        );
        PartnerResponse existingSupplier = buildPartnerResponse(88L, false, true, false, "33333333000133", "Fornecedor Exemplo SA");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(inboundXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("33333333000133", companyId)).thenReturn(Optional.of(existingSupplier));
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(3L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(88L, response.getPartnerId());
        assertEquals(0, response.getOperationType());
        verify(partnerService, never()).save(any(), anyLong());
        verify(partnerService, never()).ensureRole(anyLong(), anyLong(), anyBoolean(), anyBoolean());
    }

    @Test
    @DisplayName("Deve garantir papel de supplier quando parceiro existente em nota de entrada for apenas customer")
    void createExternalInvoiceInboundWithExistingCustomerEnsuresSupplierRole() {
        ParsedInvoiceXml inboundXml = buildParsedXml(
                1,
                buildPartnerData("33333333000133", "Parceiro Exemplo SA", PersonType.PJ),
                buildPartnerData("11111111000111", "Minha Empresa Ltda", PersonType.PJ)
        );
        PartnerResponse existingCustomerOnly = buildPartnerResponse(88L, true, false, false, "33333333000133", "Parceiro Exemplo SA");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(inboundXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("33333333000133", companyId)).thenReturn(Optional.of(existingCustomerOnly));
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(3L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(88L, response.getPartnerId());
        verify(partnerService).ensureRole(88L, companyId, false, true);
        verify(partnerService, never()).save(any(), anyLong());
    }

    @Test
    @DisplayName("Deve garantir papel de customer quando parceiro existente em nota de saída for apenas supplier")
    void createExternalInvoiceOutboundWithExistingSupplierEnsuresCustomerRole() {
        PartnerResponse existingSupplierOnly = buildPartnerResponse(partnerId, false, true, false, "22222222000122", "Cliente Destinatário Ltda");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(parsedInvoiceXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("22222222000122", companyId)).thenReturn(Optional.of(existingSupplierOnly));
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(4L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(partnerId, response.getPartnerId());
        verify(partnerService).ensureRole(partnerId, companyId, true, false);
        verify(partnerService, never()).save(any(), anyLong());
    }

    @Test
    @DisplayName("Deve criar nota de entrada criando novo partner tipo supplier quando não existir")
    void createExternalInvoiceInboundCreatesSupplierWhenMissing() {
        ParsedInvoiceXml inboundXml = buildParsedXml(
                0,
                buildPartnerData("33333333000133", "Fornecedor Novo Ltda", PersonType.PJ),
                buildPartnerData("99999999000199", "Outro Destinatário", PersonType.PJ)
        );
        PartnerResponse createdSupplier = buildPartnerResponse(99L, false, true, false, "33333333000133", "Fornecedor Novo Ltda");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(inboundXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("33333333000133", companyId)).thenReturn(Optional.empty());
        when(partnerService.save(any(PartnerCreateRequest.class), eq(companyId))).thenReturn(createdSupplier);
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(4L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(99L, response.getPartnerId());

        ArgumentCaptor<PartnerCreateRequest> partnerCaptor = ArgumentCaptor.forClass(PartnerCreateRequest.class);
        verify(partnerService).save(partnerCaptor.capture(), eq(companyId));
        assertFalse(partnerCaptor.getValue().isCustomer());
        assertTrue(partnerCaptor.getValue().isSupplier());
        assertFalse(partnerCaptor.getValue().isCarrier());
        assertEquals("33333333000133", partnerCaptor.getValue().document());
        assertEquals("Fornecedor Novo Ltda", partnerCaptor.getValue().name());
    }

    @Test
    @DisplayName("Deve tratar nota de fornecedor com tpNF=1 e empresa como destinatária criando partner tipo supplier para o emitente")
    void createExternalInvoiceSupplierNfeWithCompanyAsRecipientCreatesSupplier() {
        ParsedInvoiceXml supplierNfeXml = buildParsedXml(
                1,
                buildPartnerData("44444444000144", "Distribuidora Fornecedora SA", PersonType.PJ),
                buildPartnerData("11111111000111", "Minha Empresa Ltda", PersonType.PJ)
        );
        PartnerResponse createdSupplier = buildPartnerResponse(105L, false, true, false, "44444444000144", "Distribuidora Fornecedora SA");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(supplierNfeXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("44444444000144", companyId)).thenReturn(Optional.empty());
        when(partnerService.save(any(PartnerCreateRequest.class), eq(companyId))).thenReturn(createdSupplier);
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(5L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(105L, response.getPartnerId());

        ArgumentCaptor<PartnerCreateRequest> partnerCaptor = ArgumentCaptor.forClass(PartnerCreateRequest.class);
        verify(partnerService).save(partnerCaptor.capture(), eq(companyId));
        assertFalse(partnerCaptor.getValue().isCustomer());
        assertTrue(partnerCaptor.getValue().isSupplier());
        assertEquals("44444444000144", partnerCaptor.getValue().document());
    }

    @Test
    @DisplayName("Deve tratar nota com empresa como emitente como saída criando customer mesmo com tpNF=0")
    void createExternalInvoiceCompanyAsEmitterWithTpNf0CreatesCustomer() {
        ParsedInvoiceXml emitterOwnCompanyXml = buildParsedXml(
                0,
                buildPartnerData("11111111000111", "Minha Empresa Ltda", PersonType.PJ),
                buildPartnerData("55555555000155", "Cliente Destinatário SA", PersonType.PJ)
        );
        PartnerResponse createdCustomer = buildPartnerResponse(106L, true, false, false, "55555555000155", "Cliente Destinatário SA");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(emitterOwnCompanyXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("55555555000155", companyId)).thenReturn(Optional.empty());
        when(partnerService.save(any(PartnerCreateRequest.class), eq(companyId))).thenReturn(createdCustomer);
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(6L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(106L, response.getPartnerId());

        ArgumentCaptor<PartnerCreateRequest> partnerCaptor = ArgumentCaptor.forClass(PartnerCreateRequest.class);
        verify(partnerService).save(partnerCaptor.capture(), eq(companyId));
        assertTrue(partnerCaptor.getValue().isCustomer());
        assertFalse(partnerCaptor.getValue().isSupplier());
        assertEquals("55555555000155", partnerCaptor.getValue().document());
    }

    @Test
    @DisplayName("Deve usar tag tpNF=1 como fallback para saída quando CNPJ da empresa não estiver no emitente nem no destinatário")
    void createExternalInvoiceFallbackToOperationTypeOutboundWhenCompanyCnpjAbsentInXml() {
        ParsedInvoiceXml thirdPartyOutboundXml = buildParsedXml(
                1,
                buildPartnerData("33333333000133", "Emitente Terceiro SA", PersonType.PJ),
                buildPartnerData("88888888000188", "Destinatário Terceiro Ltda", PersonType.PJ)
        );
        PartnerResponse createdCustomer = buildPartnerResponse(107L, true, false, false, "88888888000188", "Destinatário Terceiro Ltda");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(thirdPartyOutboundXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("88888888000188", companyId)).thenReturn(Optional.empty());
        when(partnerService.save(any(PartnerCreateRequest.class), eq(companyId))).thenReturn(createdCustomer);
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(7L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(107L, response.getPartnerId());

        ArgumentCaptor<PartnerCreateRequest> partnerCaptor = ArgumentCaptor.forClass(PartnerCreateRequest.class);
        verify(partnerService).save(partnerCaptor.capture(), eq(companyId));
        assertTrue(partnerCaptor.getValue().isCustomer());
        assertFalse(partnerCaptor.getValue().isSupplier());
        assertEquals("88888888000188", partnerCaptor.getValue().document());
    }

    @Test
    @DisplayName("Deve importar NFS-e emitida pela empresa criando customer para o tomador")
    void createExternalInvoiceNfseOutboundCreatesCustomer() {
        ParsedInvoiceXml nfseOutbound = buildParsedNfseXml(
                buildPartnerData("11111111000111", "Minha Empresa Ltda", PersonType.PJ),
                buildPartnerData("66666666000166", "Cliente Tomador SA", PersonType.PJ)
        );
        PartnerResponse createdCustomer = buildPartnerResponse(120L, true, false, false, "66666666000166", "Cliente Tomador SA");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(nfseOutbound);
        when(partnerService.findByDocumentAndCompanyId("66666666000166", companyId)).thenReturn(Optional.empty());
        when(partnerService.save(any(PartnerCreateRequest.class), eq(companyId))).thenReturn(createdCustomer);
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(10L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(DocumentType.NFSE, response.getDocumentType());
        assertEquals(120L, response.getPartnerId());
        assertNull(response.getAccessKey());

        ArgumentCaptor<PartnerCreateRequest> captor = ArgumentCaptor.forClass(PartnerCreateRequest.class);
        verify(partnerService).save(captor.capture(), eq(companyId));
        assertTrue(captor.getValue().isCustomer());
        assertFalse(captor.getValue().isSupplier());
        assertEquals("66666666000166", captor.getValue().document());
    }

    @Test
    @DisplayName("Deve importar NFS-e recebida pela empresa criando supplier para o prestador")
    void createExternalInvoiceNfseInboundCreatesSupplier() {
        ParsedInvoiceXml nfseInbound = buildParsedNfseXml(
                buildPartnerData("77777777000177", "Prestador Externo Ltda", PersonType.PJ),
                buildPartnerData("11111111000111", "Minha Empresa Ltda", PersonType.PJ)
        );
        PartnerResponse createdSupplier = buildPartnerResponse(121L, false, true, false, "77777777000177", "Prestador Externo Ltda");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(nfseInbound);
        when(partnerService.findByDocumentAndCompanyId("77777777000177", companyId)).thenReturn(Optional.empty());
        when(partnerService.save(any(PartnerCreateRequest.class), eq(companyId))).thenReturn(createdSupplier);
        when(r2Service.getFileUrl(anyString())).thenReturn("https://r2.storage/mock-url");
        when(invoiceRepository.save(any(InvoiceEntity.class))).thenAnswer(invocation -> {
            InvoiceEntity entity = invocation.getArgument(0);
            entity.setId(11L);
            return entity;
        });

        InvoiceResponse response = invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal);

        assertNotNull(response);
        assertEquals(DocumentType.NFSE, response.getDocumentType());
        assertEquals(121L, response.getPartnerId());

        ArgumentCaptor<PartnerCreateRequest> captor = ArgumentCaptor.forClass(PartnerCreateRequest.class);
        verify(partnerService).save(captor.capture(), eq(companyId));
        assertFalse(captor.getValue().isCustomer());
        assertTrue(captor.getValue().isSupplier());
        assertEquals("77777777000177", captor.getValue().document());
    }

    @Test
    @DisplayName("Deve lançar UNPROCESSABLE_ENTITY quando não for possível identificar CPF/CNPJ do parceiro no XML")
    void createExternalInvoiceMissingPartnerDocumentInXml() {
        ParsedInvoiceXml xmlWithoutRecipientDoc = buildParsedXml(
                1,
                buildPartnerData("11111111000111", "Minha Empresa Ltda", PersonType.PJ),
                buildPartnerData(null, "Consumidor Sem Documento", PersonType.PF)
        );

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(xmlWithoutRecipientDoc);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal)
        );

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, ex.getStatusCode());
        verify(r2Service, never()).upload(anyString(), any(InputStream.class), anyLong(), anyString());
        verify(invoiceRepository, never()).save(any(InvoiceEntity.class));
    }

    @Test
    @DisplayName("Deve carregar e interpretar o XML de uma nota fiscal existente no R2")
    void loadAndParseXmlSuccess() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .xmlUrl("https://r2.aura.company/invoices/10/xml/nota.xml")
                .build();
        byte[] xmlBytes = "<NFe/>".getBytes(StandardCharsets.UTF_8);

        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.of(invoice));
        when(r2Service.extractKeyFromUrl("https://r2.aura.company/invoices/10/xml/nota.xml"))
                .thenReturn("invoices/10/xml/nota.xml");
        when(r2Service.download("invoices/10/xml/nota.xml")).thenReturn(xmlBytes);
        when(invoiceXmlReaderService.read(xmlBytes)).thenReturn(parsedInvoiceXml);

        LoadedInvoiceXml loaded = invoiceService.loadAndParseXml(1L, companyId);

        assertNotNull(loaded);
        assertEquals(invoice, loaded.invoice());
        assertEquals(parsedInvoiceXml, loaded.parsedXml());
        verify(r2Service).download("invoices/10/xml/nota.xml");
        verify(invoiceXmlReaderService).read(xmlBytes);
    }

    @Test
    @DisplayName("Deve lançar NOT_FOUND ao carregar XML de nota inexistente")
    void loadAndParseXmlInvoiceNotFound() {
        when(invoiceRepository.findByIdAndCompanyId(999L, companyId)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.loadAndParseXml(999L, companyId)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("Deve lançar NOT_FOUND ao carregar XML de nota pertencente a outra empresa")
    void loadAndParseXmlForbidden() {
        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.loadAndParseXml(1L, companyId)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("Deve lançar NOT_FOUND ao carregar XML quando xmlUrl estiver ausente")
    void loadAndParseXmlMissingUrl() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .xmlUrl("  ")
                .build();
        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.of(invoice));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.loadAndParseXml(1L, companyId)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("Deve lançar BAD_REQUEST se o XML da nota estiver ausente ou vazio")
    void createExternalInvoiceMissingXml() {
        MockMultipartFile emptyXml = new MockMultipartFile("xmlFile", "", "application/xml", new byte[0]);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.createExternalInvoice(emptyXml, danfePdf, userPrincipal)
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("O arquivo XML da nota fiscal é obrigatório"));
    }

    @Test
    @DisplayName("Deve lançar BAD_REQUEST se o PDF da DANFE estiver ausente ou vazio")
    void createExternalInvoiceMissingPdf() {
        MockMultipartFile emptyPdf = new MockMultipartFile("danfePdf", "", "application/pdf", new byte[0]);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.createExternalInvoice(xmlFile, emptyPdf, userPrincipal)
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("O arquivo PDF da DANFE é obrigatório"));
    }

    @Test
    @DisplayName("Deve propagar InvoiceXmlParseException quando XML for inválido")
    void createExternalInvoiceInvalidXml() {
        when(invoiceXmlReaderService.read(xmlFile)).thenThrow(new InvoiceXmlParseException("XML inválido"));

        assertThrows(InvoiceXmlParseException.class, () ->
                invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal)
        );

        verify(r2Service, never()).upload(anyString(), any(InputStream.class), anyLong(), anyString());
        verify(invoiceRepository, never()).save(any(InvoiceEntity.class));
    }

    @Test
    @DisplayName("Deve lançar CONFLICT se já existir nota com a mesma chave de acesso na empresa")
    void createExternalInvoiceAlreadyExists() {
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(parsedInvoiceXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal)
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Já existe uma nota fiscal cadastrada com a chave de acesso"));
    }

    @Test
    @DisplayName("Deve fazer rollback/limpeza dos arquivos no R2 quando falhar o upload do PDF")
    void createExternalInvoiceRollbackOnUploadFailure() throws Exception {
        PartnerResponse existingCustomer = buildPartnerResponse(partnerId, true, false, false, "22222222000122", "Cliente Destinatário Ltda");

        when(companyService.findById(userPrincipal)).thenReturn(companyResponse);
        when(invoiceXmlReaderService.read(xmlFile)).thenReturn(parsedInvoiceXml);
        when(invoiceRepository.existsByCompanyIdAndAccessKeyAndStatusNotIn(eq(companyId), anyString(), eq(List.of(InvoiceStatus.DELETED.toString())))).thenReturn(false);
        when(partnerService.findByDocumentAndCompanyId("22222222000122", companyId)).thenReturn(Optional.of(existingCustomer));

        when(r2Service.upload(anyString(), any(InputStream.class), anyLong(), anyString()))
                .thenReturn("mock-key")
                .thenThrow(new RuntimeException("Simulated S3 network failure"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.createExternalInvoice(xmlFile, danfePdf, userPrincipal)
        );

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Não foi possível fazer o upload do arquivo"));

        verify(r2Service, times(2)).delete(anyString());
        verify(invoiceRepository, never()).save(any(InvoiceEntity.class));
    }

    @Test
    @DisplayName("Deve buscar nota fiscal por ID pertencente à empresa com sucesso")
    void findByIdSuccess() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .partnerId(partnerId)
                .totalAmount(new BigDecimal("500.00"))
                .documentType(DocumentType.NFE)
                .environment(EnvironmentType.STG)
                .status("ISSUED")
                .build();

        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.of(invoice));

        InvoiceResponse response = invoiceService.findById(1L, companyId);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals(companyId, response.getCompanyId());
    }

    @Test
    @DisplayName("Deve lançar NOT_FOUND ao buscar por ID se a nota não existir")
    void findByIdNotFound() {
        when(invoiceRepository.findByIdAndCompanyId(999L, companyId)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.findById(999L, companyId)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("Deve listar notas fiscais filtradas e paginadas com sucesso")
    void listWithFiltersAndPageableSuccess() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .partnerId(partnerId)
                .externalReference("EXT-123")
                .operationType(1)
                .documentType(DocumentType.NFE)
                .environment(EnvironmentType.STG)
                .status("ISSUED")
                .totalAmount(new BigDecimal("100.00"))
                .build();

        Page<InvoiceEntity> invoicePage = new PageImpl<>(List.of(invoice));
        Pageable pageable = PageRequest.of(0, 20);

        when(invoiceRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(invoicePage);

        Page<InvoiceResponse> page = invoiceService.list(companyId, List.of(partnerId), "EXT-123", 1, DocumentType.NFE, "ISSUED", pageable);

        assertNotNull(page);
        assertEquals(1, page.getTotalElements());
        assertEquals(1L, page.getContent().get(0).getId());
        assertEquals("EXT-123", page.getContent().get(0).getExternalReference());
        verify(invoiceRepository, times(1)).findAll(any(Specification.class), eq(pageable));
    }

    @Test
    @DisplayName("Deve gerar link temporário de 5 minutos para PDF com sucesso")
    void getPdfUrlSuccess() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .pdfUrl("https://r2.aura.company/invoices/10/pdf/danfe.pdf")
                .build();

        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.of(invoice));
        when(r2Service.generateTemporaryUrl("https://r2.aura.company/invoices/10/pdf/danfe.pdf", Duration.ofMinutes(5)))
                .thenReturn("https://signed-url/danfe.pdf?exp=300");

        String temporaryUrl = invoiceService.getPdfUrl(1L, userPrincipal);

        assertEquals("https://signed-url/danfe.pdf?exp=300", temporaryUrl);
        verify(r2Service, times(1)).generateTemporaryUrl("https://r2.aura.company/invoices/10/pdf/danfe.pdf", Duration.ofMinutes(5));
    }

    @Test
    @DisplayName("Deve lançar NOT_FOUND ao obter URL do PDF se a nota pertencer a outra empresa")
    void getPdfUrlForbidden() {
        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.getPdfUrl(1L, userPrincipal)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("Deve lançar NOT_FOUND ao obter URL do PDF se o campo pdfUrl estiver vazio")
    void getPdfUrlNotFoundWhenFieldBlank() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .pdfUrl(null)
                .build();

        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.of(invoice));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.getPdfUrl(1L, userPrincipal)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Arquivo PDF não encontrado"));
    }

    @Test
    @DisplayName("Deve gerar link temporário de 5 minutos para XML com sucesso")
    void getXmlUrlSuccess() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .xmlUrl("https://r2.aura.company/invoices/10/xml/nota.xml")
                .build();

        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.of(invoice));
        when(r2Service.generateTemporaryUrl("https://r2.aura.company/invoices/10/xml/nota.xml", Duration.ofMinutes(5)))
                .thenReturn("https://signed-url/nota.xml?exp=300");

        String temporaryUrl = invoiceService.getXmlUrl(1L, userPrincipal);

        assertEquals("https://signed-url/nota.xml?exp=300", temporaryUrl);
        verify(r2Service, times(1)).generateTemporaryUrl("https://r2.aura.company/invoices/10/xml/nota.xml", Duration.ofMinutes(5));
    }

    @Test
    @DisplayName("Deve lançar NOT_FOUND ao obter URL do XML se a nota pertencer a outra empresa")
    void getXmlUrlForbidden() {
        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.getXmlUrl(1L, userPrincipal)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("Deve lançar NOT_FOUND ao obter URL do XML se o campo xmlUrl estiver vazio")
    void getXmlUrlNotFoundWhenFieldBlank() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .xmlUrl("   ")
                .build();

        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.of(invoice));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.getXmlUrl(1L, userPrincipal)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Arquivo XML não encontrado"));
    }

    @Test
    @DisplayName("Deve lançar UNPROCESSABLE_CONTENT ao excluir nota fiscal vinculada a um pedido")
    void deleteInvoiceLinkedToOrderThrowsUnprocessableContent() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .status("AUTHORIZED")
                .xmlUrl("https://r2.aura.company/invoices/10/xml/nota.xml")
                .pdfUrl("https://r2.aura.company/invoices/10/pdf/danfe.pdf")
                .build();

        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.isLinkedToOrder(1L)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                invoiceService.deleteInvoice(1L, userPrincipal)
        );

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, ex.getStatusCode());
        verify(r2Service, never()).deleteByUrl(anyString());
        verify(invoiceRepository, never()).save(any(InvoiceEntity.class));
    }

    @Test
    @DisplayName("Deve marcar nota como DELETED e remover XML e PDF do R2 quando não vinculada a pedido")
    void deleteInvoiceSuccess() {
        InvoiceEntity invoice = InvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .status("AUTHORIZED")
                .xmlUrl("https://r2.aura.company/invoices/10/xml/nota.xml")
                .pdfUrl("https://r2.aura.company/invoices/10/pdf/danfe.pdf")
                .build();

        when(invoiceRepository.findByIdAndCompanyId(1L, companyId)).thenReturn(Optional.of(invoice));
        when(invoiceRepository.isLinkedToOrder(1L)).thenReturn(false);

        invoiceService.deleteInvoice(1L, userPrincipal);

        assertEquals(InvoiceStatus.DELETED.name(), invoice.getStatus());
        verify(r2Service).deleteByUrl("https://r2.aura.company/invoices/10/xml/nota.xml");
        verify(r2Service).deleteByUrl("https://r2.aura.company/invoices/10/pdf/danfe.pdf");
        verify(invoiceRepository).save(invoice);
    }

    private ParsedInvoiceXml buildParsedXml(
            int operationType,
            InvoicePartnerData emitter,
            InvoicePartnerData recipient
    ) {
        LocalDate dueDate = LocalDate.now().plusDays(30);
        LocalDateTime issuedAt = LocalDateTime.of(2026, 11, 27, 10, 0);

        return ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder()
                        .accessKey("35261100000000000000550010000001011000000001")
                        .documentType(DocumentType.NFE)
                        .environment(EnvironmentType.PRD)
                        .operationType(operationType)
                        .invoiceNumber(101)
                        .series(1)
                        .issuedAt(issuedAt)
                        .build())
                .protocol(InvoiceProtocolData.builder()
                        .authorizationProtocol("135260000000001")
                        .authorized(true)
                        .build())
                .emitter(emitter)
                .recipient(recipient)
                .totals(InvoiceTotalsData.builder()
                        .productsAmount(new BigDecimal("1500.00"))
                        .freightAmount(BigDecimal.ZERO)
                        .additionalExpenses(BigDecimal.ZERO)
                        .discountAmount(BigDecimal.ZERO)
                        .totalAmount(new BigDecimal("1500.00"))
                        .build())
                .freight(InvoiceFreightData.builder()
                        .freightModeCode(9)
                        .freightMode(FreightMode.NO_FREIGHT)
                        .build())
                .billing(InvoiceBillingData.builder()
                        .payments(List.of(InvoicePaymentData.builder()
                                .paymentMethod(PaymentMethod.PIX)
                                .amount(new BigDecimal("1500.00"))
                                .build()))
                        .installments(List.of(InvoiceInstallmentData.builder()
                                .installmentNumber("001")
                                .dueDate(dueDate)
                                .amount(new BigDecimal("1500.00"))
                                .build()))
                        .build())
                .additionalInfo(InvoiceAdditionalInfoData.builder()
                        .taxpayerInfo("Informações adicionais da nota")
                        .build())
                .build();
    }

    private ParsedInvoiceXml buildParsedNfseXml(
            InvoicePartnerData emitter,
            InvoicePartnerData recipient
    ) {
        return ParsedInvoiceXml.builder()
                .identification(InvoiceIdentificationData.builder()
                        .documentType(DocumentType.NFSE)
                        .environment(EnvironmentType.PRD)
                        .operationType(1)
                        .invoiceNumber(550)
                        .issuedAt(LocalDateTime.of(2026, 11, 28, 10, 0))
                        .build())
                .protocol(InvoiceProtocolData.builder()
                        .authorizationProtocol("ABC1-9988")
                        .authorized(true)
                        .build())
                .emitter(emitter)
                .recipient(recipient)
                .totals(InvoiceTotalsData.builder()
                        .totalAmount(new BigDecimal("1900.00"))
                        .discountAmount(new BigDecimal("100.00"))
                        .build())
                .freight(InvoiceFreightData.builder()
                        .freightModeCode(9)
                        .freightMode(FreightMode.NO_FREIGHT)
                        .build())
                .build();
    }

    private InvoicePartnerData buildPartnerData(String document, String name, PersonType personType) {
        return InvoicePartnerData.builder()
                .personType(personType)
                .document(document)
                .name(name)
                .indicatorIe(1)
                .stateRegistration("11223344")
                .email("contato@parceiro.com")
                .phone("11999990000")
                .address(InvoiceAddressData.builder()
                        .street("Av Paulista")
                        .number("1000")
                        .neighborhood("Bela Vista")
                        .ibgeCityCode("3550308")
                        .city("São Paulo")
                        .state("SP")
                        .zipCode("01310100")
                        .countryCode("1058")
                        .countryName("Brasil")
                        .build())
                .build();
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
