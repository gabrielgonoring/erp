package company.aura.erp.dto.report;

import company.aura.erp.enums.CashFlowGroupBy;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CashFlowResponse {

    private Period period;
    private Summary summary;
    private List<TimelineItem> timeline;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Period {
        private LocalDate startDate;
        private LocalDate endDate;
        private CashFlowGroupBy groupBy;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Summary {
        private BigDecimal realizedInflows;
        private BigDecimal realizedOutflows;
        private BigDecimal realizedNetBalance;
        private BigDecimal expectedInflows;
        private BigDecimal expectedOutflows;
        private BigDecimal expectedNetBalance;
        private BigDecimal projectedNetBalance;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TimelineItem {
        private LocalDate date;
        private BigDecimal realizedInflows;
        private BigDecimal realizedOutflows;
        private BigDecimal realizedNetBalance;
        private BigDecimal expectedInflows;
        private BigDecimal expectedOutflows;
        private BigDecimal expectedNetBalance;
        private BigDecimal accumulatedBalance;
    }
}
