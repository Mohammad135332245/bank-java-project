package banque.model;

import java.math.BigDecimal;

// Result of one operation. A record cannot change after it is created.
public record OpResult(boolean success, String reason, String threadName, BigDecimal newBalance) {
}