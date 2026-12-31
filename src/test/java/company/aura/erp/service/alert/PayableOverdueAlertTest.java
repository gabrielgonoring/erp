package company.aura.erp.service.alert;

import company.aura.erp.dto.dashboard.DueAlertSummary;
import company.aura.erp.dto.dashboard.SystemAlertResponse;
import company.aura.erp.enums.SystemAlertCode;
import company.aura.erp.repository.PayableRepository;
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
class PayableOverdueAlertTest {

    @Mock
    private PayableRepository payableRepository;

    @InjectMocks
    private PayableOverdueAlert payableOverdueAlert;

    @Test
    @DisplayName("Deve retornar alerta quando houver contas a pagar vencidas")
    void shouldReturnAlertWhenOverduePayablesExist() {
        UserPrincipal principal = UserPrincipal.builder().id(1L).companyId(10L).build();
        when(payableRepository.summarizeOverdueByCompanyId(eq(10L), any(LocalDate.class), eq(DueAlertSupport.OPEN_PAYABLE_STATUSES)))
                .thenReturn(new DueAlertSummary(2L, new BigDecimal("1250.50")));

        SystemAlertResponse response = payableOverdueAlert.getAlert(principal);

        assertNotNull(response);
        assertEquals(SystemAlertCode.PAYABLES_OVERDUE.getCode(), response.getCode());
        assertTrue(response.getMessage().contains("2 contas a pagar vencidas"));
        assertTrue(response.getMessage().contains("1.250,50"));
    }

    @Test
    @DisplayName("Deve retornar null quando não houver contas a pagar vencidas")
    void shouldReturnNullWhenNoOverduePayablesExist() {
        UserPrincipal principal = UserPrincipal.builder().id(1L).companyId(10L).build();
        when(payableRepository.summarizeOverdueByCompanyId(eq(10L), any(LocalDate.class), eq(DueAlertSupport.OPEN_PAYABLE_STATUSES)))
                .thenReturn(new DueAlertSummary(0L, BigDecimal.ZERO));

        SystemAlertResponse response = payableOverdueAlert.getAlert(principal);

        assertNull(response);
    }

    @Test
    @DisplayName("Deve retornar null quando UserPrincipal ou companyId for nulo")
    void shouldReturnNullWhenUserPrincipalOrCompanyIdIsNull() {
        assertNull(payableOverdueAlert.getAlert(null));
        assertNull(payableOverdueAlert.getAlert(UserPrincipal.builder().id(1L).build()));
        verifyNoInteractions(payableRepository);
    }
}
