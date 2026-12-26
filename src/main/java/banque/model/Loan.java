package banque.model;

import java.math.BigDecimal;

// Represents an actual approved loan that the client has to pay back over time.
public class Loan {
    // These never change after the loan is created, so they are final.
    private final long id;
    private final Client client;
    private final CurrentAccount account;
    private final BigDecimal principal;
    // Not final because every time the client makes a payment, the remaining balance goes down.
    private BigDecimal remaining;
    private final BigDecimal annualRate;

    public Loan(long id, Client client, CurrentAccount account, BigDecimal principal, BigDecimal annualRate) {
        this.id = id;
        this.client = client;
        this.account = account;
        this.principal = principal;
        // At the start, the client still owes the full amount they borrowed.
        this.remaining = principal;
        this.annualRate = annualRate;
    }

    // Only remaining has a setter because it's the only field that isn't final.
    public long getId() { return id; }

    public Client getClient() { return client; }

    public CurrentAccount getAccount() { return account; }

    public BigDecimal getPrincipal() { return principal; }

    public BigDecimal getRemaining() { return remaining; }

    public void setRemaining(BigDecimal remaining) { this.remaining = remaining; }

    public BigDecimal getAnnualRate() { return annualRate; }
}