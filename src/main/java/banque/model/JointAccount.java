package banque.model;

import java.math.BigDecimal;

public class JointAccount extends Account {

    private BigDecimal dailyLimit;
    private BigDecimal withdrawnToday;

    public JointAccount(long id, String number, BigDecimal balance, AccountStatus status,
            BigDecimal dailyLimit) {
        super(id, number, balance, status);
        this.dailyLimit = dailyLimit;
        this.withdrawnToday = BigDecimal.ZERO;
    }

    public BigDecimal getDailyLimit() {
        return dailyLimit;
    }

    public void setDailyLimit(BigDecimal dailyLimit) {
        this.dailyLimit = dailyLimit;
    }

    public BigDecimal getWithdrawnToday() {
        return withdrawnToday;
    }

    public void setWithdrawnToday(BigDecimal withdrawnToday) {
        this.withdrawnToday = withdrawnToday;
    }

    @Override
    public boolean canWithdraw(BigDecimal amount) {
        if (getStatus() != AccountStatus.ACTIVE || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        return getBalance().compareTo(amount) >= 0 && getWithdrawnToday().add(amount).compareTo(getDailyLimit()) <= 0 ;
    }
}
