package company.aura.erp.repository;

import company.aura.erp.entity.InvoiceEntity;
import company.aura.erp.entity.OrderInvoiceEntity;
import company.aura.erp.enums.DocumentType;
import company.aura.erp.enums.EnvironmentType;
import company.aura.erp.enums.InvoicePurpose;
import company.aura.erp.enums.InvoiceStatus;
import company.aura.erp.enums.OrderInvoiceStatus;
import company.aura.erp.specification.InvoiceSpecification;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class InvoiceRepositoryTest {

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private OrderInvoiceRepository orderInvoiceRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("isLinkedToOrder — Deve retornar true quando existir vínculo em OrderInvoiceEntity e false caso contrário")
    void shouldCheckIfInvoiceIsLinkedToOrder() {
        InvoiceEntity linkedInvoice = invoiceRepository.saveAndFlush(
                InvoiceEntity.builder()
                        .companyId(10L)
                        .partnerId(5L)
                        .documentType(DocumentType.NFE)
                        .environment(EnvironmentType.PRD)
                        .status("AUTHORIZED")
                        .totalAmount(new BigDecimal("150.00"))
                        .build()
        );

        InvoiceEntity unlinkedInvoice = invoiceRepository.saveAndFlush(
                InvoiceEntity.builder()
                        .companyId(10L)
                        .partnerId(5L)
                        .documentType(DocumentType.NFE)
                        .environment(EnvironmentType.PRD)
                        .status("AUTHORIZED")
                        .totalAmount(new BigDecimal("250.00"))
                        .build()
        );

        orderInvoiceRepository.saveAndFlush(
                OrderInvoiceEntity.builder()
                        .companyId(10L)
                        .orderId(100L)
                        .invoiceId(linkedInvoice.getId())
                        .invoicePurpose(InvoicePurpose.PRODUCT)
                        .status(OrderInvoiceStatus.ACTIVE)
                        .build()
        );

        entityManager.flush();
        entityManager.clear();

        assertTrue(invoiceRepository.isLinkedToOrder(linkedInvoice.getId()));
        assertFalse(invoiceRepository.isLinkedToOrder(unlinkedInvoice.getId()));
        assertFalse(invoiceRepository.isLinkedToOrder(999999L));
    }

    @Test
    @DisplayName("InvoiceSpecification.filter — Não deve retornar notas fiscais com status DELETED na listagem")
    void shouldExcludeDeletedInvoicesInSpecificationFilter() {
        InvoiceEntity activeInvoice = invoiceRepository.saveAndFlush(
                InvoiceEntity.builder()
                        .companyId(10L)
                        .partnerId(5L)
                        .documentType(DocumentType.NFE)
                        .environment(EnvironmentType.PRD)
                        .status(InvoiceStatus.ISSUED.name())
                        .totalAmount(new BigDecimal("150.00"))
                        .build()
        );

        invoiceRepository.saveAndFlush(
                InvoiceEntity.builder()
                        .companyId(10L)
                        .partnerId(5L)
                        .documentType(DocumentType.NFE)
                        .environment(EnvironmentType.PRD)
                        .status(InvoiceStatus.DELETED.name())
                        .totalAmount(new BigDecimal("250.00"))
                        .build()
        );

        entityManager.flush();
        entityManager.clear();

        Page<InvoiceEntity> defaultList = invoiceRepository.findAll(
                InvoiceSpecification.filter(10L, null, null, null, null, null),
                PageRequest.of(0, 20)
        );
        assertEquals(1, defaultList.getTotalElements());
        assertEquals(activeInvoice.getId(), defaultList.getContent().get(0).getId());

        Page<InvoiceEntity> deletedFilterList = invoiceRepository.findAll(
                InvoiceSpecification.filter(10L, null, null, null, null, "DELETED"),
                PageRequest.of(0, 20)
        );
        assertEquals(0, deletedFilterList.getTotalElements());
    }
}
