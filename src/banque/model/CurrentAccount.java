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
}
