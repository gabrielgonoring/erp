package company.aura.erp.service;

import company.aura.erp.dto.invoice.InvoiceResponse;
import company.aura.erp.dto.order.LinkOrderInvoice;
import company.aura.erp.dto.order.OrderInvoiceResponse;
import company.aura.erp.entity.OrderEntity;
import company.aura.erp.entity.OrderInvoiceEntity;
import company.aura.erp.enums.InvoicePurpose;
import company.aura.erp.enums.InvoiceStatus;
import company.aura.erp.enums.OrderInvoiceStatus;
import company.aura.erp.mapper.OrderInvoiceMapper;
import company.aura.erp.repository.OrderInvoiceRepository;
import company.aura.erp.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderInvoiceService {

    private final OrderInvoiceRepository orderInvoiceRepository;
    private final InvoiceService invoiceService;
    private final OrderInvoiceNotificationService notificationService;

    public OrderInvoiceResponse linkInvoice(Long invoiceId, LinkOrderInvoice request, UserPrincipal currentUser, Long orderId) {
        log.info("linkInvoice() - START - orderId={}, invoiceId={}, companyId={}", orderId, invoiceId, currentUser.getCompanyId());

        InvoiceResponse invoice = invoiceService.findById(invoiceId, currentUser.getCompanyId());
        if (invoice != null && InvoiceStatus.DELETED.name().equalsIgnoreCase(invoice.getStatus())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Não é permitido vincular uma nota fiscal com status DELETED.");
        }

        if (orderInvoiceRepository.existsByOrderIdAndInvoiceIdAndInvoicePurpose(orderId, invoiceId, InvoicePurpose.UNSPECIFIED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta nota fiscal já está vinculada a este pedido com a mesma finalidade.");
        }

        OrderInvoiceEntity orderInvoice = OrderInvoiceEntity.builder()
                .companyId(currentUser.getCompanyId())
                .orderId(orderId)
                .invoiceId(invoiceId)
                .invoicePurpose(InvoicePurpose.UNSPECIFIED)
                .notes(request != null ? request.getNotes() : null)
                .status(OrderInvoiceStatus.ACTIVE)
                .build();

        OrderInvoiceEntity saved = orderInvoiceRepository.save(orderInvoice);

        notificationService.sendInvoiceToCustomer(currentUser.getCompanyId(), orderId, invoiceId);

        OrderInvoiceResponse response = OrderInvoiceMapper.fromEntity(saved);
        log.info("linkInvoice() - END - orderId={}, invoiceId={}, orderInvoiceId={}", orderId, invoiceId, response != null ? response.getId() : null);
        return response;
    }

    @Transactional
    public InvoiceResponse linkExternalInvoice(OrderEntity order, LinkOrderInvoice request, MultipartFile xmlFile, MultipartFile pdfFile, UserPrincipal currentUser) {
        log.info("linkExternalInvoice() - START - orderId={}, companyId={}", order.getId(), currentUser.getCompanyId());

        InvoiceResponse invoiceResponse = invoiceService.createExternalInvoice(xmlFile, pdfFile, currentUser);

        linkInvoice(invoiceResponse.getId(), request, currentUser, order.getId());

        log.info("linkExternalInvoice() - END - orderId={}, invoiceId={}", order.getId(), invoiceResponse.getId());
        return invoiceResponse;
    }


    public List<OrderInvoiceResponse> findInvoicesByOrderId(Long orderId, Long companyId) {
        return orderInvoiceRepository.findByCompanyIdAndOrderId(companyId, orderId)
                .stream()
                .map(OrderInvoiceMapper::fromEntity)
                .toList();
    }

    @Transactional
    public void unlinkInvoice(Long orderId, Long invoiceId, Long companyId) {
        List<OrderInvoiceEntity> orderInvoices = orderInvoiceRepository
                .findByCompanyIdAndOrderIdAndInvoiceId(companyId, orderId, invoiceId);

        if (orderInvoices.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nota fiscal não encontrada no pedido com ID: " + invoiceId);
        }

        orderInvoiceRepository.deleteAll(orderInvoices);
    }

    public boolean existsByInvoiceId(Long id) {
        return orderInvoiceRepository.existsByInvoiceId(id);
    }
}
