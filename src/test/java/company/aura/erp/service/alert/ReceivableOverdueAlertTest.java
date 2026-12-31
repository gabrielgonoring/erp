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
class ReceivableOverdueAlertTest {

    @Mock
    private ReceivableRepository receivableRepository;

    @InjectMocks
    private ReceivableOverdueAlert receivableOverdueAlert;

    @Test
    @DisplayName("Deve retornar alerta quando houver contas a receber vencidas")
    void shouldReturnAlertWhenOverdueReceivablesExist() {
        UserPrincipal principal = UserPrincipal.builder().id(1L).companyId(10L).build();
        when(receivableRepository.summarizeOverdueByCompanyId(eq(10L), any(LocalDate.class), eq(DueAlertSupport.OPEN_RECEIVABLE_STATUSES)))
                .thenReturn(new DueAlertSummary(3L, new BigDecimal("2400.00")));

        SystemAlertResponse response = receivableOverdueAlert.getAlert(principal);

        assertNotNull(response);
        assertEquals(SystemAlertCode.RECEIVABLES_OVERDUE.getCode(), response.getCode());
        assertTrue(response.getMessage().contains("3 contas a receber vencidas"));
        assertTrue(response.getMessage().contains("2.400,00"));
    }

    @Test
    @DisplayName("Deve retornar null quando não houver contas a receber vencidas")
    void shouldReturnNullWhenNoOverdueReceivablesExist() {
        UserPrincipal principal = UserPrincipal.builder().id(1L).companyId(10L).build();
        when(receivableRepository.summarizeOverdueByCompanyId(eq(10L), any(LocalDate.class), eq(DueAlertSupport.OPEN_RECEIVABLE_STATUSES)))
                .thenReturn(new DueAlertSummary(0L, BigDecimal.ZERO));

        assertNull(receivableOverdueAlert.getAlert(principal));
    }

    @Test
    @DisplayName("Deve retornar null quando UserPrincipal ou companyId for nulo")
    void shouldReturnNullWhenUserPrincipalOrCompanyIdIsNull() {
        assertNull(receivableOverdueAlert.getAlert(null));
        assertNull(receivableOverdueAlert.getAlert(UserPrincipal.builder().id(1L).build()));
        verifyNoInteractions(receivableRepository);
    }
}
