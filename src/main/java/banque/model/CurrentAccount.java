package banque.model;

import java.math.BigDecimal;

public class CurrentAccount extends Account {

    private BigDecimal overdraftLimit;

    public CurrentAccount(long id, String number, BigDecimal balance, AccountStatus status,
            BigDecimal overdraftLimit) {
        super(id, number, balance, status);
        this.overdraftLimit = overdraftLimit;
    }

    public BigDecimal getOverdraftLimit() {
        return overdraftLimit;
    }

    public void setOverdraftLimit(BigDecimal overdraftLimit) {
        this.overdraftLimit = overdraftLimit;
    }

    @Override
    public boolean canWithdraw(BigDecimal amount) {
        if (getStatus() != AccountStatus.ACTIVE || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        return getBalance().add(getOverdraftLimit()).compareTo(amount) >= 0;
    }
}
