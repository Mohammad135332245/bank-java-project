package banque.model;

import java.math.BigDecimal;

// A request from a client asking to borrow money into their current account.
public class LoanRequest extends Request {
    // All three are final so the loan terms can't be secretly changed while waiting in the queue.
    private final CurrentAccount account;
    private final BigDecimal amount;
    private final int months;

    public LoanRequest(long id, Client client, CurrentAccount account, BigDecimal amount, int months) {
        super(id, client);
        this.account = account;
        this.amount = amount;
        this.months = months;
    }

    // No setters because all values are final.
    public CurrentAccount getAccount() { return account; }

    public BigDecimal getAmount() { return amount; }

    public int getMonths() { return months; }
}