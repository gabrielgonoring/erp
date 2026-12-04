package company.aura.erp.repository;

import company.aura.erp.dto.payable.PayableSummaryResponse;
import company.aura.erp.entity.PartnerEntity;
import company.aura.erp.entity.PayableEntity;
import company.aura.erp.enums.PayableOriginType;
import company.aura.erp.enums.PayableStatus;
import company.aura.erp.enums.PaymentMethod;
import company.aura.erp.enums.PersonType;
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
class PayableRepositoryTest {

    @Autowired
    private PayableRepository payableRepository;

    @Autowired
    private PartnerRepository partnerRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("searchSummarized — Não deve retornar payables com status DELETED na listagem")
    void shouldExcludeDeletedPayablesFromSearchSummarized() {
        Long companyId = 10L;
        PartnerEntity partner = partnerRepository.saveAndFlush(
                PartnerEntity.builder()
                        .companyId(companyId)
                        .personType(PersonType.PJ)
                        .name("Fornecedor Teste")
                        .document("12345678000199")
                        .isSupplier(true)
                        .build()
        );

        PayableEntity pendingPayable = savePayable(companyId, partner.getId(), "Conta Pendente", PayableStatus.PENDING);
        PayableEntity paidPayable = savePayable(companyId, partner.getId(), "Conta Paga", PayableStatus.PAID);
        savePayable(companyId, partner.getId(), "Conta Deletada", PayableStatus.DELETED);

        entityManager.flush();
        entityManager.clear();

        Page<PayableSummaryResponse> defaultList = payableRepository.searchSummarized(
                companyId,
                null,
                false,
                false,
                false,
                null,
                null,
                false,
                List.of(PayableStatus.PENDING),
                false,
                null,
                PageRequest.of(0, 20)
        );
        assertEquals(2, defaultList.getTotalElements());
        assertEquals(List.of(pendingPayable.getId(), paidPayable.getId()),
                defaultList.getContent().stream().map(PayableSummaryResponse::getId).toList());

        Page<PayableSummaryResponse> filteredWithDeleted = payableRepository.searchSummarized(
                companyId,
                null,
                false,
                false,
                false,
                null,
                null,
                true,
                List.of(PayableStatus.PENDING, PayableStatus.DELETED),
                false,
                null,
                PageRequest.of(0, 20)
        );
        assertEquals(1, filteredWithDeleted.getTotalElements());
        assertEquals(pendingPayable.getId(), filteredWithDeleted.getContent().get(0).getId());

        Page<PayableSummaryResponse> filteredOnlyDeleted = payableRepository.searchSummarized(
                companyId,
                null,
                false,
                false,
                false,
                null,
                null,
                true,
                List.of(PayableStatus.DELETED),
                false,
                null,
                PageRequest.of(0, 20)
        );
        assertEquals(0, filteredOnlyDeleted.getTotalElements());
    }

    private PayableEntity savePayable(Long companyId, Long partnerId, String description, PayableStatus status) {
        return payableRepository.saveAndFlush(
                PayableEntity.builder()
                        .companyId(companyId)
                        .partnerId(partnerId)
                        .originType(PayableOriginType.MANUAL)
                        .description(description)
                        .installmentNumber(1)
                        .dueDate(LocalDate.of(2026, 12, 15))
                        .amount(new BigDecimal("100.00"))
                        .pendingAmount(status == PayableStatus.PAID ? BigDecimal.ZERO : new BigDecimal("100.00"))
                        .paymentMethod(PaymentMethod.PIX)
                        .status(status)
                        .build()
        );
    }
}
