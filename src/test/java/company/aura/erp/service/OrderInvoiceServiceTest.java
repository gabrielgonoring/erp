package company.aura.erp.service;

import company.aura.erp.dto.invoice.InvoiceResponse;
import company.aura.erp.dto.order.LinkOrderInvoice;
import company.aura.erp.dto.order.OrderInvoiceResponse;
import company.aura.erp.entity.OrderEntity;
import company.aura.erp.entity.OrderInvoiceEntity;
import company.aura.erp.enums.DocumentType;
import company.aura.erp.enums.InvoiceStatus;
import company.aura.erp.enums.InvoicePurpose;
import company.aura.erp.enums.OrderInvoiceStatus;
import company.aura.erp.enums.OrderStatus;
import company.aura.erp.repository.OrderInvoiceRepository;
import company.aura.erp.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderInvoiceServiceTest {

    @Mock
    private OrderInvoiceRepository orderInvoiceRepository;

    @Mock
    private InvoiceService invoiceService;

    @Mock
    private OrderInvoiceNotificationService notificationService;

    @InjectMocks
    private OrderInvoiceService orderInvoiceService;

    private Long companyId = 10L;
    private Long orderId = 100L;
    private UserPrincipal userPrincipal;
    private OrderEntity orderEntity;

    @BeforeEach
    void setUp() {
        userPrincipal = UserPrincipal.builder()
                .id(1L)
                .companyId(companyId)
                .email("admin@empresa.com")
                .name("Admin")
                .authorities(Collections.emptyList())
                .build();

        orderEntity = OrderEntity.builder()
                .id(orderId)
                .companyId(companyId)
                .partnerId(5L)
                .status(OrderStatus.OPEN)
                .totalAmount(BigDecimal.valueOf(250.00))
                .build();
    }

    @Test
    @DisplayName("linkInvoice - Deve vincular nota fiscal existente ao pedido com sucesso e enviar notificação")
    void shouldLinkInvoiceSuccess() {
        LinkOrderInvoice request = new LinkOrderInvoice("Nota de produtos");

        when(invoiceService.findById(200L, companyId))
                .thenReturn(InvoiceResponse.builder()
                        .id(200L)
                        .companyId(companyId)
                        .status(InvoiceStatus.ISSUED.name())
                        .build());
        when(orderInvoiceRepository.existsByOrderIdAndInvoiceIdAndInvoicePurpose(orderId, 200L, InvoicePurpose.UNSPECIFIED))
                .thenReturn(false);

        when(orderInvoiceRepository.save(any(OrderInvoiceEntity.class))).thenAnswer(inv -> {
            OrderInvoiceEntity entity = inv.getArgument(0);
            entity.setId(1L);
            return entity;
        });

        OrderInvoiceResponse response = orderInvoiceService.linkInvoice(200L, request, userPrincipal, orderEntity.getId());

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals(companyId, response.getCompanyId());
        assertEquals(orderId, response.getOrderId());
        assertEquals(200L, response.getInvoiceId());
        assertEquals(InvoicePurpose.UNSPECIFIED, response.getInvoicePurpose());
        assertEquals("Nota de produtos", response.getNotes());
        verify(orderInvoiceRepository).save(any(OrderInvoiceEntity.class));
        verify(notificationService).sendInvoiceToCustomer(companyId, orderId, 200L);
    }

    @Test
    @DisplayName("linkInvoice - Deve lançar CONFLICT se nota já estiver vinculada com a mesma finalidade")
    void shouldThrowConflictWhenLinkInvoiceAlreadyExists() {
        LinkOrderInvoice request = new LinkOrderInvoice("Nota duplicada");

        when(orderInvoiceRepository.existsByOrderIdAndInvoiceIdAndInvoicePurpose(orderId, 200L, InvoicePurpose.UNSPECIFIED))
                .thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                orderInvoiceService.linkInvoice(200L, request, userPrincipal, orderEntity.getId())
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(orderInvoiceRepository, never()).save(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("linkInvoice - Deve lançar UNPROCESSABLE_CONTENT quando a nota fiscal estiver com status DELETED")
    void shouldThrowUnprocessableContentWhenLinkingDeletedInvoice() {
        LinkOrderInvoice request = new LinkOrderInvoice("Nota excluída");

        when(invoiceService.findById(200L, companyId))
                .thenReturn(InvoiceResponse.builder()
                        .id(200L)
                        .companyId(companyId)
                        .status(InvoiceStatus.DELETED.name())
                        .build());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                orderInvoiceService.linkInvoice(200L, request, userPrincipal, orderEntity.getId())
        );

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, ex.getStatusCode());
        verify(orderInvoiceRepository, never()).existsByOrderIdAndInvoiceIdAndInvoicePurpose(any(), any(), any());
        verify(orderInvoiceRepository, never()).save(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("linkExternalInvoice - Deve vincular nota fiscal externa NFE com sucesso e enviar notificação")
    void shouldLinkExternalInvoiceNfeSuccess() {
        MockMultipartFile xmlFile = new MockMultipartFile("xmlFile", "nfe.xml", "application/xml", "<xml/>".getBytes());
        MockMultipartFile pdfFile = new MockMultipartFile("pdfFile", "danfe.pdf", "application/pdf", "%PDF".getBytes());
        LinkOrderInvoice request = LinkOrderInvoice.builder()
                .notes("Obs NFE")
                .build();

        InvoiceResponse invoiceResponse = InvoiceResponse.builder()
                .id(555L)
                .companyId(companyId)
                .partnerId(5L)
                .documentType(DocumentType.NFE)
                .status(InvoiceStatus.ISSUED.name())
                .totalAmount(BigDecimal.valueOf(250.00))
                .build();

        when(invoiceService.createExternalInvoice(eq(xmlFile), eq(pdfFile), eq(userPrincipal)))
                .thenReturn(invoiceResponse);
        when(invoiceService.findById(555L, companyId))
                .thenReturn(invoiceResponse);
        when(orderInvoiceRepository.existsByOrderIdAndInvoiceIdAndInvoicePurpose(orderId, 555L, InvoicePurpose.UNSPECIFIED))
                .thenReturn(false);
        when(orderInvoiceRepository.save(any(OrderInvoiceEntity.class))).thenAnswer(inv -> {
            OrderInvoiceEntity entity = inv.getArgument(0);
            entity.setId(10L);
            return entity;
        });

        InvoiceResponse response = orderInvoiceService.linkExternalInvoice(orderEntity, request, xmlFile, pdfFile, userPrincipal);

        assertNotNull(response);
        assertEquals(555L, response.getId());
        verify(orderInvoiceRepository).save(any(OrderInvoiceEntity.class));
        verify(notificationService, times(1)).sendInvoiceToCustomer(companyId, orderId, 555L);
    }

    @Test
    @DisplayName("linkExternalInvoice - Deve propagar BAD_REQUEST quando os arquivos externos forem inválidos ou ausentes")
    void shouldThrowBadRequestWhenDocumentTypeNull() {
        LinkOrderInvoice request = LinkOrderInvoice.builder()
                .build();

        when(invoiceService.createExternalInvoice(eq(null), eq(null), eq(userPrincipal)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "O arquivo XML da nota fiscal é obrigatório."));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                orderInvoiceService.linkExternalInvoice(orderEntity, request, null, null, userPrincipal)
        );

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(orderInvoiceRepository, never()).save(any());
        verifyNoInteractions(notificationService);
    }

    @Test
    @DisplayName("findInvoicesByOrderId - Deve retornar lista de notas do pedido")
    void shouldFindInvoicesByOrderId() {
        OrderInvoiceEntity entity = OrderInvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .orderId(orderId)
                .invoiceId(200L)
                .invoicePurpose(InvoicePurpose.UNSPECIFIED)
                .status(OrderInvoiceStatus.ACTIVE)
                .build();

        when(orderInvoiceRepository.findByCompanyIdAndOrderId(companyId, orderId))
                .thenReturn(List.of(entity));

        List<OrderInvoiceResponse> result = orderInvoiceService.findInvoicesByOrderId(orderId, companyId);

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals(200L, result.get(0).getInvoiceId());
        assertEquals(InvoicePurpose.UNSPECIFIED, result.get(0).getInvoicePurpose());
    }

    @Test
    @DisplayName("unlinkInvoice - Deve desvincular nota fiscal do pedido com sucesso")
    void shouldUnlinkInvoiceSuccess() {
        OrderInvoiceEntity entity = OrderInvoiceEntity.builder()
                .id(1L)
                .companyId(companyId)
                .orderId(orderId)
                .invoiceId(200L)
                .invoicePurpose(InvoicePurpose.UNSPECIFIED)
                .status(OrderInvoiceStatus.ACTIVE)
                .build();

        when(orderInvoiceRepository.findByCompanyIdAndOrderIdAndInvoiceId(companyId, orderId, 200L))
                .thenReturn(List.of(entity));

        orderInvoiceService.unlinkInvoice(orderId, 200L, companyId);

        verify(orderInvoiceRepository).deleteAll(List.of(entity));
    }

    @Test
    @DisplayName("unlinkInvoice - Deve lançar NOT_FOUND quando nota fiscal não estiver vinculada ao pedido")
    void shouldThrowNotFoundWhenUnlinkingNonExistingInvoice() {
        when(orderInvoiceRepository.findByCompanyIdAndOrderIdAndInvoiceId(companyId, orderId, 200L))
                .thenReturn(Collections.emptyList());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                orderInvoiceService.unlinkInvoice(orderId, 200L, companyId)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(orderInvoiceRepository, never()).deleteAll(any());
    }
}
