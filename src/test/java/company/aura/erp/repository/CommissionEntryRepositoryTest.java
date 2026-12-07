package company.aura.erp.repository;

import company.aura.erp.entity.CommissionEntryEntity;
import company.aura.erp.enums.CommissionEntryStatus;
import company.aura.erp.enums.CommissionRuleSource;
import company.aura.erp.enums.CommissionSourceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DataJpaTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class CommissionEntryRepositoryTest {

    @Autowired
    private CommissionEntryRepository commissionEntryRepository;

    @Test
    @DisplayName("searchEntries — Nunca deve retornar entries com status DELETED")
    void shouldNeverReturnDeletedEntriesInSearchEntries() {
        Long companyId = 1L;
        LocalDateTime occurredAt = LocalDateTime.of(2026, 11, 20, 10, 0);

        CommissionEntryEntity pending = saveEntry(companyId, 10L, 1L, CommissionEntryStatus.PENDING, occurredAt);
        CommissionEntryEntity approved = saveEntry(companyId, 10L, 2L, CommissionEntryStatus.APPROVED, occurredAt);
        saveEntry(companyId, 10L, 3L, CommissionEntryStatus.DELETED, occurredAt);

        Page<CommissionEntryEntity> allNonDeleted = commissionEntryRepository.searchEntries(
                companyId,
                null,
                null,
                null,
                false,
                List.of(CommissionEntryStatus.PENDING),
                null,
                false,
                false,
                false,
                null,
                null,
                PageRequest.of(0, 20)
        );

        assertEquals(2, allNonDeleted.getTotalElements());
        assertEquals(List.of(pending.getId(), approved.getId()),
                allNonDeleted.getContent().stream().map(CommissionEntryEntity::getId).toList());

        Page<CommissionEntryEntity> filteringDeletedExplicitly = commissionEntryRepository.searchEntries(
                companyId,
                null,
                null,
                null,
                true,
                List.of(CommissionEntryStatus.DELETED, CommissionEntryStatus.PENDING),
                null,
                false,
                false,
                false,
                null,
                null,
                PageRequest.of(0, 20)
        );

        assertEquals(1, filteringDeletedExplicitly.getTotalElements());
        assertEquals(pending.getId(), filteringDeletedExplicitly.getContent().get(0).getId());
    }

    @Test
    @DisplayName("saveAndFlush — Deve permitir múltiplos lançamentos MANUAL sem sourceDocumentId e sourceItemId")
    void shouldAllowMultipleManualEntriesWithNullSourceIds() {
        Long companyId = 1L;
        LocalDateTime occurredAt = LocalDateTime.of(2026, 11, 20, 10, 0);

        CommissionEntryEntity first = commissionEntryRepository.saveAndFlush(
                CommissionEntryEntity.builder()
                        .companyId(companyId)
                        .collaboratorId(10L)
                        .collaboratorName("João")
                        .sourceType(CommissionSourceType.MANUAL)
                        .itemDescription("Bônus 1")
                        .baseAmount(new BigDecimal("100.00"))
                        .appliedPercentage(new BigDecimal("10.00"))
                        .commissionAmount(new BigDecimal("10.00"))
                        .ruleSource(CommissionRuleSource.MANUAL)
                        .status(CommissionEntryStatus.PENDING)
                        .occurredAt(occurredAt)
                        .build()
        );

        CommissionEntryEntity second = commissionEntryRepository.saveAndFlush(
                CommissionEntryEntity.builder()
                        .companyId(companyId)
                        .collaboratorId(10L)
                        .collaboratorName("João")
                        .sourceType(CommissionSourceType.MANUAL)
                        .itemDescription("Bônus 2")
                        .baseAmount(new BigDecimal("200.00"))
                        .appliedPercentage(new BigDecimal("10.00"))
                        .commissionAmount(new BigDecimal("20.00"))
                        .ruleSource(CommissionRuleSource.MANUAL)
                        .status(CommissionEntryStatus.PENDING)
                        .occurredAt(occurredAt)
                        .build()
        );

        assertNotNull(first.getId());
        assertNotNull(second.getId());
    }

    private CommissionEntryEntity saveEntry(
            Long companyId,
            Long collaboratorId,
            Long sourceItemId,
            CommissionEntryStatus status,
            LocalDateTime occurredAt
    ) {
        return commissionEntryRepository.saveAndFlush(
                CommissionEntryEntity.builder()
                        .companyId(companyId)
                        .collaboratorId(collaboratorId)
                        .collaboratorName("João")
                        .sourceType(CommissionSourceType.ORDER_ITEM)
                        .sourceDocumentId(100L)
                        .sourceItemId(sourceItemId)
                        .itemDescription("Produto Teste")
                        .baseAmount(new BigDecimal("100.00"))
                        .appliedPercentage(new BigDecimal("10.00"))
                        .commissionAmount(new BigDecimal("10.00"))
                        .ruleSource(CommissionRuleSource.COMPANY_DEFAULT)
                        .status(status)
                        .occurredAt(occurredAt)
                        .build()
        );
    }
}
