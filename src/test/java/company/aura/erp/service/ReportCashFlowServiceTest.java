package company.aura.erp.service;

import company.aura.erp.dto.report.CashFlowDateAmountSummary;
import company.aura.erp.dto.report.CashFlowResponse;
import company.aura.erp.enums.CashFlowGroupBy;
import company.aura.erp.repository.PayableRepository;
import company.aura.erp.repository.PayableTransactionRepository;
import company.aura.erp.repository.PaymentTransactionRepository;
import company.aura.erp.repository.ReceivableRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportCashFlowServiceTest {

    @Mock
    private PaymentTransactionRepository paymentTransactionRepository;

    @Mock
    private PayableTransactionRepository payableTransactionRepository;

    @Mock
    private ReceivableRepository receivableRepository;

    @Mock
    private PayableRepository payableRepository;

    @Spy
    private ExecutorService executorService = Executors.newVirtualThreadPerTaskExecutor();

    @InjectMocks
    private ReportCashFlowService reportCashFlowService;

    @AfterEach
    void tearDown() {
        executorService.close();
    }

    @Test
    @DisplayName("Deve calcular fluxo de caixa diário com previsto, realizado e saldo acumulado")
    void shouldCalculateDailyCashFlowWithAccumulatedBalance() {
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDate end = LocalDate.of(2026, 12, 31);

        when(paymentTransactionRepository.summarizeDailyCashInflows(eq(10L), any(), any()))
                .thenReturn(List.of(new CashFlowDateAmountSummary(LocalDate.of(2026, 12, 1), new BigDecimal("1500.00"))));
        when(payableTransactionRepository.summarizeDailyCashOutflows(eq(10L), any(), any()))
                .thenReturn(List.of(new CashFlowDateAmountSummary(LocalDate.of(2026, 12, 1), new BigDecimal("500.00"))));
        when(receivableRepository.summarizeExpectedInflowsByDueDate(eq(10L), eq(start), eq(end), any()))
                .thenReturn(List.of(new CashFlowDateAmountSummary(LocalDate.of(2026, 12, 15), new BigDecimal("2100.00"))));
        when(payableRepository.summarizeExpectedOutflowsByDueDate(eq(10L), eq(start), eq(end), any()))
                .thenReturn(List.of(new CashFlowDateAmountSummary(LocalDate.of(2026, 12, 15), new BigDecimal("900.00"))));

        CashFlowResponse response = reportCashFlowService.getCashFlow(start, end, CashFlowGroupBy.DAILY, 10L);

        assertEquals(CashFlowGroupBy.DAILY, response.getPeriod().getGroupBy());
        assertEquals(new BigDecimal("1500.00"), response.getSummary().getRealizedInflows());
        assertEquals(new BigDecimal("500.00"), response.getSummary().getRealizedOutflows());
        assertEquals(new BigDecimal("1000.00"), response.getSummary().getRealizedNetBalance());
        assertEquals(new BigDecimal("2100.00"), response.getSummary().getExpectedInflows());
        assertEquals(new BigDecimal("900.00"), response.getSummary().getExpectedOutflows());
        assertEquals(new BigDecimal("1200.00"), response.getSummary().getExpectedNetBalance());
        assertEquals(new BigDecimal("2200.00"), response.getSummary().getProjectedNetBalance());

        assertEquals(2, response.getTimeline().size());
        assertEquals(new BigDecimal("1000.00"), response.getTimeline().get(0).getAccumulatedBalance());
        assertEquals(new BigDecimal("2200.00"), response.getTimeline().get(1).getAccumulatedBalance());
    }

    @Test
    @DisplayName("Deve agrupar movimentações por mês quando groupBy for MONTHLY")
    void shouldGroupCashFlowMonthly() {
        LocalDate start = LocalDate.of(2026, 11, 1);
        LocalDate end = LocalDate.of(2026, 12, 31);

        when(paymentTransactionRepository.summarizeDailyCashInflows(eq(10L), any(), any()))
                .thenReturn(List.of(
                        new CashFlowDateAmountSummary(LocalDate.of(2026, 12, 5), new BigDecimal("300.00")),
                        new CashFlowDateAmountSummary(LocalDate.of(2026, 12, 20), new BigDecimal("700.00"))
                ));
        when(payableTransactionRepository.summarizeDailyCashOutflows(eq(10L), any(), any())).thenReturn(List.of());
        when(receivableRepository.summarizeExpectedInflowsByDueDate(eq(10L), eq(start), eq(end), any())).thenReturn(List.of());
        when(payableRepository.summarizeExpectedOutflowsByDueDate(eq(10L), eq(start), eq(end), any())).thenReturn(List.of());

        CashFlowResponse response = reportCashFlowService.getCashFlow(start, end, CashFlowGroupBy.MONTHLY, 10L);

        assertEquals(1, response.getTimeline().size());
        assertEquals(LocalDate.of(2026, 12, 1), response.getTimeline().get(0).getDate());
        assertEquals(new BigDecimal("1000.00"), response.getTimeline().get(0).getRealizedInflows());
    }

    @Test
    @DisplayName("Deve usar mês atual como padrão quando datas forem omitidas e retornar zerado sem dados")
    void shouldUseCurrentMonthAsDefaultWhenDatesOmitted() {
        when(paymentTransactionRepository.summarizeDailyCashInflows(eq(10L), any(), any())).thenReturn(List.of());
        when(payableTransactionRepository.summarizeDailyCashOutflows(eq(10L), any(), any())).thenReturn(List.of());
        when(receivableRepository.summarizeExpectedInflowsByDueDate(eq(10L), any(), any(), any())).thenReturn(List.of());
        when(payableRepository.summarizeExpectedOutflowsByDueDate(eq(10L), any(), any(), any())).thenReturn(List.of());

        CashFlowResponse response = reportCashFlowService.getCashFlow(null, null, null, 10L);

        LocalDate today = LocalDate.now();
        assertEquals(today.withDayOfMonth(1), response.getPeriod().getStartDate());
        assertEquals(today.withDayOfMonth(today.lengthOfMonth()), response.getPeriod().getEndDate());
        assertEquals(CashFlowGroupBy.DAILY, response.getPeriod().getGroupBy());
        assertEquals(BigDecimal.ZERO.setScale(2), response.getSummary().getProjectedNetBalance());
        assertTrue(response.getTimeline().isEmpty());
    }

    @Test
    @DisplayName("Deve lançar 400 quando data inicial for posterior à data final")
    void shouldThrowBadRequestWhenStartDateAfterEndDate() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> reportCashFlowService.getCashFlow(
                        LocalDate.of(2026, 12, 20),
                        LocalDate.of(2026, 12, 10),
                        CashFlowGroupBy.DAILY,
                        10L
                ));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(paymentTransactionRepository, payableTransactionRepository, receivableRepository, payableRepository);
    }
}
