package banque.model;

import java.math.BigDecimal;
import java.util.Map;

public record SimulationReport(
        int operations,
        long refused,
        Map<String, Long> refusedByReason,
        Map<String, Long> opsByThread,
        BigDecimal totalBefore,
        BigDecimal totalAfter) {
}