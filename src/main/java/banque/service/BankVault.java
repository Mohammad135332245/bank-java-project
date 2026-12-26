package banque.service;

import java.math.BigDecimal;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class BankVault {

    private BigDecimal cash;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition cashAvailable = lock.newCondition();

    public BankVault(BigDecimal cash) {
        this.cash = cash;
    }

    public BigDecimal getCash() {
        return cash;
    }

    public void setCash(BigDecimal cash) {
        this.cash = cash;
    }
}
