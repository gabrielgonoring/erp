package company.aura.erp.service;

import company.aura.erp.dto.report.CashFlowDateAmountSummary;
import company.aura.erp.dto.report.CashFlowResponse;
import company.aura.erp.enums.CashFlowGroupBy;
import company.aura.erp.enums.PayableStatus;
import company.aura.erp.enums.ReceivableStatus;
import company.aura.erp.repository.PayableRepository;
import company.aura.erp.repository.PayableTransactionRepository;
import company.aura.erp.repository.PaymentTransactionRepository;
import company.aura.erp.repository.ReceivableRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.function.BiConsumer;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportCashFlowService {

    private static final List<ReceivableStatus> OPEN_RECEIVABLE_STATUSES = List.of(
            ReceivableStatus.PENDING,
            ReceivableStatus.PARTIALLY_PAID,
            ReceivableStatus.OVERDUE
    );

    private static final List<PayableStatus> OPEN_PAYABLE_STATUSES = List.of(
            PayableStatus.PENDING,
            PayableStatus.PARTIALLY_PAID,
            PayableStatus.OVERDUE
    );

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PayableTransactionRepository payableTransactionRepository;
    private final ReceivableRepository receivableRepository;
    private final PayableRepository payableRepository;
    private final ExecutorService executorService;

    @Transactional(readOnly = true)
    public CashFlowResponse getCashFlow(
            LocalDate startDate,
            LocalDate endDate,
            CashFlowGroupBy groupBy,
            Long companyId
    ) {
        LocalDate today = LocalDate.now();
        LocalDate resolvedStart = startDate != null ? startDate : today.withDayOfMonth(1);
        LocalDate resolvedEnd = endDate != null ? endDate : today.withDayOfMonth(today.lengthOfMonth());
        CashFlowGroupBy resolvedGroupBy = groupBy != null ? groupBy : CashFlowGroupBy.DAILY;

        log.info("getCashFlow() - START - companyId={}, startDate={}, endDate={}, groupBy={}",
                companyId, resolvedStart, resolvedEnd, resolvedGroupBy);

        if (resolvedStart.isAfter(resolvedEnd)) {
            log.warn("getCashFlow() - Invalid date range - companyId={}, startDate={}, endDate={}",
                    companyId, resolvedStart, resolvedEnd);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data inicial não pode ser posterior à data final.");
        }

        LocalDateTime startDateTime = resolvedStart.atStartOfDay();
        LocalDateTime endDateTime = resolvedEnd.atTime(LocalTime.MAX);

        Map<LocalDate, CashFlowBucket> buckets = collectBuckets(
                companyId, resolvedStart, resolvedEnd, startDateTime, endDateTime, resolvedGroupBy
        );

        CashFlowResponse response = buildCashFlowResponse(resolvedStart, resolvedEnd, resolvedGroupBy, buckets);
        log.info("getCashFlow() - END - companyId={}, timelineSize={}, projectedNetBalance={}",
                companyId, response.getTimeline().size(), response.getSummary().getProjectedNetBalance());
        return response;
    }

    private Map<LocalDate, CashFlowBucket> collectBuckets(
            Long companyId,
            LocalDate startDate,
            LocalDate endDate,
            LocalDateTime startDateTime,
            LocalDateTime endDateTime,
            CashFlowGroupBy groupBy
    ) {
        try {
            CompletableFuture<List<CashFlowDateAmountSummary>> realizedInflowsFuture = CompletableFuture.supplyAsync(
                    () -> paymentTransactionRepository.summarizeDailyCashInflows(companyId, startDateTime, endDateTime),
                    executorService
            );
            CompletableFuture<List<CashFlowDateAmountSummary>> realizedOutflowsFuture = CompletableFuture.supplyAsync(
                    () -> payableTransactionRepository.summarizeDailyCashOutflows(companyId, startDateTime, endDateTime),
                    executorService
            );
            CompletableFuture<List<CashFlowDateAmountSummary>> expectedInflowsFuture = CompletableFuture.supplyAsync(
                    () -> receivableRepository.summarizeExpectedInflowsByDueDate(companyId, startDate, endDate, OPEN_RECEIVABLE_STATUSES),
                    executorService
            );
            CompletableFuture<List<CashFlowDateAmountSummary>> expectedOutflowsFuture = CompletableFuture.supplyAsync(
                    () -> payableRepository.summarizeExpectedOutflowsByDueDate(companyId, startDate, endDate, OPEN_PAYABLE_STATUSES),
                    executorService
            );

            CompletableFuture.allOf(
                    realizedInflowsFuture,
                    realizedOutflowsFuture,
                    expectedInflowsFuture,
                    expectedOutflowsFuture
            ).join();

            List<CashFlowDateAmountSummary> realizedInflows = safeList(realizedInflowsFuture.join());
            List<CashFlowDateAmountSummary> realizedOutflows = safeList(realizedOutflowsFuture.join());
            List<CashFlowDateAmountSummary> expectedInflows = safeList(expectedInflowsFuture.join());
            List<CashFlowDateAmountSummary> expectedOutflows = safeList(expectedOutflowsFuture.join());

            log.debug("collectBuckets() - companyId={}, realizedInflowRows={}, realizedOutflowRows={}, expectedInflowRows={}, expectedOutflowRows={}",
                    companyId, realizedInflows.size(), realizedOutflows.size(), expectedInflows.size(), expectedOutflows.size());

            Map<LocalDate, CashFlowBucket> buckets = new TreeMap<>();
            mergeEntries(buckets, realizedInflows, groupBy, CashFlowBucket::addRealizedInflow);
            mergeEntries(buckets, realizedOutflows, groupBy, CashFlowBucket::addRealizedOutflow);
            mergeEntries(buckets, expectedInflows, groupBy, CashFlowBucket::addExpectedInflow);
            mergeEntries(buckets, expectedOutflows, groupBy, CashFlowBucket::addExpectedOutflow);
            return buckets;
        } catch (CompletionException ex) {
            if (ex.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw ex;
        }
    }

    private void mergeEntries(
            Map<LocalDate, CashFlowBucket> buckets,
            List<CashFlowDateAmountSummary> entries,
            CashFlowGroupBy groupBy,
            BiConsumer<CashFlowBucket, BigDecimal> accumulator
    ) {
        for (CashFlowDateAmountSummary entry : entries) {
            if (entry == null || entry.date() == null) {
                continue;
            }
            LocalDate bucketDate = resolveBucketDate(entry.date(), groupBy);
            CashFlowBucket bucket = buckets.computeIfAbsent(bucketDate, k -> new CashFlowBucket());
            accumulator.accept(bucket, safeAmount(entry.totalAmount()));
        }
    }

    private CashFlowResponse buildCashFlowResponse(
            LocalDate startDate,
            LocalDate endDate,
            CashFlowGroupBy groupBy,
            Map<LocalDate, CashFlowBucket> buckets
    ) {
        BigDecimal totalRealizedInflows = BigDecimal.ZERO;
        BigDecimal totalRealizedOutflows = BigDecimal.ZERO;
        BigDecimal totalExpectedInflows = BigDecimal.ZERO;
        BigDecimal totalExpectedOutflows = BigDecimal.ZERO;
        BigDecimal accumulated = BigDecimal.ZERO;

        List<CashFlowResponse.TimelineItem> timeline = new ArrayList<>(buckets.size());

        for (Map.Entry<LocalDate, CashFlowBucket> entry : buckets.entrySet()) {
            CashFlowBucket bucket = entry.getValue();
            BigDecimal realizedIn = scale(bucket.realizedInflows);
            BigDecimal realizedOut = scale(bucket.realizedOutflows);
            BigDecimal realizedNet = scale(realizedIn.subtract(realizedOut));
            BigDecimal expectedIn = scale(bucket.expectedInflows);
            BigDecimal expectedOut = scale(bucket.expectedOutflows);
            BigDecimal expectedNet = scale(expectedIn.subtract(expectedOut));

            accumulated = scale(accumulated.add(realizedNet).add(expectedNet));

            totalRealizedInflows = totalRealizedInflows.add(realizedIn);
            totalRealizedOutflows = totalRealizedOutflows.add(realizedOut);
            totalExpectedInflows = totalExpectedInflows.add(expectedIn);
            totalExpectedOutflows = totalExpectedOutflows.add(expectedOut);

            timeline.add(CashFlowResponse.TimelineItem.builder()
                    .date(entry.getKey())
                    .realizedInflows(realizedIn)
                    .realizedOutflows(realizedOut)
                    .realizedNetBalance(realizedNet)
                    .expectedInflows(expectedIn)
                    .expectedOutflows(expectedOut)
                    .expectedNetBalance(expectedNet)
                    .accumulatedBalance(accumulated)
                    .build());
        }

        BigDecimal summaryRealizedNet = scale(totalRealizedInflows.subtract(totalRealizedOutflows));
        BigDecimal summaryExpectedNet = scale(totalExpectedInflows.subtract(totalExpectedOutflows));
        BigDecimal projectedNet = scale(summaryRealizedNet.add(summaryExpectedNet));

        CashFlowResponse.Summary summary = CashFlowResponse.Summary.builder()
                .realizedInflows(scale(totalRealizedInflows))
                .realizedOutflows(scale(totalRealizedOutflows))
                .realizedNetBalance(summaryRealizedNet)
                .expectedInflows(scale(totalExpectedInflows))
                .expectedOutflows(scale(totalExpectedOutflows))
                .expectedNetBalance(summaryExpectedNet)
                .projectedNetBalance(projectedNet)
                .build();

        return CashFlowResponse.builder()
                .period(CashFlowResponse.Period.builder()
                        .startDate(startDate)
                        .endDate(endDate)
                        .groupBy(groupBy)
                        .build())
                .summary(summary)
                .timeline(timeline)
                .build();
    }

    private LocalDate resolveBucketDate(LocalDate date, CashFlowGroupBy groupBy) {
        return groupBy == CashFlowGroupBy.MONTHLY ? date.withDayOfMonth(1) : date;
    }

    private List<CashFlowDateAmountSummary> safeList(List<CashFlowDateAmountSummary> list) {
        return list != null ? list : Collections.emptyList();
    }

    private BigDecimal safeAmount(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private BigDecimal scale(BigDecimal value) {
        return safeAmount(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static final class CashFlowBucket {
        private BigDecimal realizedInflows = BigDecimal.ZERO;
        private BigDecimal realizedOutflows = BigDecimal.ZERO;
        private BigDecimal expectedInflows = BigDecimal.ZERO;
        private BigDecimal expectedOutflows = BigDecimal.ZERO;

        void addRealizedInflow(BigDecimal amount) {
            realizedInflows = realizedInflows.add(amount);
        }

        void addRealizedOutflow(BigDecimal amount) {
            realizedOutflows = realizedOutflows.add(amount);
        }

        void addExpectedInflow(BigDecimal amount) {
            expectedInflows = expectedInflows.add(amount);
        }

        void addExpectedOutflow(BigDecimal amount) {
            expectedOutflows = expectedOutflows.add(amount);
        }
    }
}
