package company.aura.erp.repository;

import company.aura.erp.dto.order.ReceivableSummaryResponse;
import company.aura.erp.entity.PartnerEntity;
import company.aura.erp.entity.ReceivableEntity;
import company.aura.erp.enums.PaymentMethod;
import company.aura.erp.enums.PersonType;
import company.aura.erp.enums.ReceivableOriginType;
import company.aura.erp.enums.ReceivableStatus;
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
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class ReceivableRepositoryTest {

    @Autowired
    private ReceivableRepository receivableRepository;

    @Autowired
    private PartnerRepository partnerRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("searchSummarized — Não deve retornar receivables com status DELETED na listagem")
    void shouldExcludeDeletedReceivablesFromSearchSummarized() {
        Long companyId = 10L;
        PartnerEntity partner = partnerRepository.saveAndFlush(
                PartnerEntity.builder()
                        .companyId(companyId)
                        .personType(PersonType.PF)
                        .name("Cliente Teste")
                        .document("12345678901")
                        .isCustomer(true)
                        .build()
        );

        ReceivableEntity pendingReceivable = saveReceivable(companyId, partner.getId(), ReceivableStatus.PENDING);
        ReceivableEntity paidReceivable = saveReceivable(companyId, partner.getId(), ReceivableStatus.PAID);
        saveReceivable(companyId, partner.getId(), ReceivableStatus.DELETED);

        entityManager.flush();
        entityManager.clear();

        Page<ReceivableSummaryResponse> defaultList = receivableRepository.searchSummarized(
                companyId,
                null,
                false,
                false,
                false,
                null,
                null,
                false,
                List.of(ReceivableStatus.PENDING),
                false,
                null,
                PageRequest.of(0, 20)
        );
        assertEquals(2, defaultList.getTotalElements());
        assertEquals(List.of(pendingReceivable.getId(), paidReceivable.getId()),
                defaultList.getContent().stream().map(ReceivableSummaryResponse::getId).toList());

        Page<ReceivableSummaryResponse> filteredWithDeleted = receivableRepository.searchSummarized(
                companyId,
                null,
                false,
                false,
                false,
                null,
                null,
                true,
                List.of(ReceivableStatus.PENDING, ReceivableStatus.DELETED),
                false,
                null,
                PageRequest.of(0, 20)
        );
        assertEquals(1, filteredWithDeleted.getTotalElements());
        assertEquals(pendingReceivable.getId(), filteredWithDeleted.getContent().get(0).getId());

        Page<ReceivableSummaryResponse> filteredOnlyDeleted = receivableRepository.searchSummarized(
                companyId,
                null,
                false,
                false,
                false,
                null,
                null,
                true,
                List.of(ReceivableStatus.DELETED),
                false,
                null,
                PageRequest.of(0, 20)
        );
        assertEquals(0, filteredOnlyDeleted.getTotalElements());
    }

    private ReceivableEntity saveReceivable(Long companyId, Long partnerId, ReceivableStatus status) {
        return receivableRepository.saveAndFlush(
                ReceivableEntity.builder()
                        .companyId(companyId)
                        .partnerId(partnerId)
                        .originType(ReceivableOriginType.MANUAL)
                        .installmentNumber(1)
                        .dueDate(LocalDate.of(2026, 12, 15))
                        .amount(new BigDecimal("100.00"))
                        .pendingAmount(status == ReceivableStatus.PAID ? BigDecimal.ZERO : new BigDecimal("100.00"))
                        .paymentMethod(PaymentMethod.PIX)
                        .status(status)
                        .build()
        );
    }
}
