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
class PayableDueSoonAlertTest {

    @Mock
    private PayableRepository payableRepository;

    @InjectMocks
    private PayableDueSoonAlert payableDueSoonAlert;

    @Test
    @DisplayName("Deve retornar alerta no singular quando houver 1 conta a pagar vencendo nos próximos 3 dias")
    void shouldReturnSingularAlertWhenOnePayableDueSoonExists() {
        UserPrincipal principal = UserPrincipal.builder().id(1L).companyId(10L).build();
        when(payableRepository.summarizeDueBetweenByCompanyId(
                eq(10L), any(LocalDate.class), any(LocalDate.class), eq(DueAlertSupport.OPEN_PAYABLE_STATUSES)))
                .thenReturn(new DueAlertSummary(1L, new BigDecimal("300.00")));

        SystemAlertResponse response = payableDueSoonAlert.getAlert(principal);

        assertNotNull(response);
        assertEquals(SystemAlertCode.PAYABLES_DUE_SOON.getCode(), response.getCode());
        assertTrue(response.getMessage().contains("1 conta a pagar vencendo nos próximos 3 dias"));
        assertTrue(response.getMessage().contains("300,00"));
    }

    @Test
    @DisplayName("Deve retornar null quando não houver contas a pagar vencendo nos próximos 3 dias")
    void shouldReturnNullWhenNoPayablesDueSoonExist() {
        UserPrincipal principal = UserPrincipal.builder().id(1L).companyId(10L).build();
        when(payableRepository.summarizeDueBetweenByCompanyId(
                eq(10L), any(LocalDate.class), any(LocalDate.class), eq(DueAlertSupport.OPEN_PAYABLE_STATUSES)))
                .thenReturn(new DueAlertSummary(0L, BigDecimal.ZERO));

        assertNull(payableDueSoonAlert.getAlert(principal));
    }

    @Test
    @DisplayName("Deve retornar null quando UserPrincipal for nulo")
    void shouldReturnNullWhenUserPrincipalIsNull() {
        assertNull(payableDueSoonAlert.getAlert(null));
        verifyNoInteractions(payableRepository);
    }
}
