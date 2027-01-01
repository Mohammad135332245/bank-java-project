package banque.model;

import java.math.BigDecimal;

public class OpResult {

    private boolean success;
    private String reason;
    private String threadName;
    private BigDecimal newBalance;

    public OpResult(boolean success, String reason, String threadName, BigDecimal newBalance) {
        this.success = success;
        this.reason = reason;
        this.threadName = threadName;
        this.newBalance = newBalance;
    }

    public boolean isSuccess() {
        return success;
    }
    public void setSuccess(boolean success) {
        this.success = success;
    }
    public String getReason() {
        return reason;
    }
    public void setReason(String reason) {
        this.reason = reason;
    }
    public String getThreadName() {
        return threadName;
    }
    public void setThreadName(String threadName) {
        this.threadName = threadName;
    }
    public BigDecimal getNewBalance() {
        return newBalance;
    }
    public void setNewBalance(BigDecimal newBalance) {
        this.newBalance = newBalance;
    }


}
