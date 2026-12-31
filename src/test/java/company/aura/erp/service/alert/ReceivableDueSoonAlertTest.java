package company.aura.erp.service.alert;

import company.aura.erp.dto.dashboard.DueAlertSummary;
import company.aura.erp.dto.dashboard.SystemAlertResponse;
import company.aura.erp.enums.SystemAlertCode;
import company.aura.erp.repository.ReceivableRepository;
import company.aura.erp.security.UserPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReceivableDueSoonAlertTest {

    @Mock
    private ReceivableRepository receivableRepository;

    @InjectMocks
    private ReceivableDueSoonAlert receivableDueSoonAlert;

    @Test
    @DisplayName("Deve retornar alerta quando houver contas a receber vencendo nos próximos 3 dias")
    void shouldReturnAlertWhenReceivablesDueSoonExist() {
        UserPrincipal principal = UserPrincipal.builder().id(1L).companyId(10L).build();
        when(receivableRepository.summarizeDueBetweenByCompanyId(
                eq(10L), any(LocalDate.class), any(LocalDate.class), eq(DueAlertSupport.OPEN_RECEIVABLE_STATUSES)))
                .thenReturn(new DueAlertSummary(2L, new BigDecimal("850.90")));

        SystemAlertResponse response = receivableDueSoonAlert.getAlert(principal);

        assertNotNull(response);
        assertEquals(SystemAlertCode.RECEIVABLES_DUE_SOON.getCode(), response.getCode());
        assertTrue(response.getMessage().contains("2 contas a receber vencendo nos próximos 3 dias"));
        assertTrue(response.getMessage().contains("850,90"));
    }

    @Test
    @DisplayName("Deve retornar null quando não houver contas a receber vencendo nos próximos 3 dias")
    void shouldReturnNullWhenNoReceivablesDueSoonExist() {
        UserPrincipal principal = UserPrincipal.builder().id(1L).companyId(10L).build();
        when(receivableRepository.summarizeDueBetweenByCompanyId(
                eq(10L), any(LocalDate.class), any(LocalDate.class), eq(DueAlertSupport.OPEN_RECEIVABLE_STATUSES)))
                .thenReturn(new DueAlertSummary(0L, BigDecimal.ZERO));

        assertNull(receivableDueSoonAlert.getAlert(principal));
    }

    @Test
    @DisplayName("Deve retornar null quando UserPrincipal for nulo")
    void shouldReturnNullWhenUserPrincipalIsNull() {
        assertNull(receivableDueSoonAlert.getAlert(null));
        verifyNoInteractions(receivableRepository);
    }
}
