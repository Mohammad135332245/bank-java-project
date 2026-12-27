package banque.model;

import java.math.BigDecimal;
import java.util.concurrent.locks.ReentrantLock;

public abstract class Account {

    private long id;
    private String number;
    private BigDecimal balance;
    private AccountStatus status;
    private final ReentrantLock lock = new ReentrantLock();

    protected Account(long id, String number, BigDecimal balance, AccountStatus status) {
        this.id = id;
        this.number = number;
        this.balance = balance;
        this.status = status;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getNumber() {
        return number;
    }

    public void setNumber(String number) {
        this.number = number;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public void setStatus(AccountStatus status) {
        this.status = status;
    }

    public ReentrantLock getLock() {
        return lock;
    }

    public abstract boolean canWithdraw(BigDecimal amount);
}
